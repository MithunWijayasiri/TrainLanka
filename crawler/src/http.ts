import { spawn } from 'node:child_process';
import { createHash } from 'node:crypto';
import { mkdir, readFile, writeFile } from 'node:fs/promises';
import { createInterface } from 'node:readline';
import { fileURLToPath } from 'node:url';

if (!process.env.SOURCE_URL) throw new Error('Set SOURCE_URL: crawler/.env locally, repo secret in CI');
const BASE = process.env.SOURCE_URL;
const USER_AGENT = 'TrainLankaCrawler/1.0 (+https://github.com/MithunWijayasiri/TrainLanka)';
// CI only: plain fetch gets a Cloudflare challenge there, so pages load through browser.py
// with randomized delays and occasional longer breaks instead of a steady 1 request/s.
const USE_BROWSER = process.env.USE_BROWSER === '1';
const DELAY_MS = 1000;
const BROWSER_DELAY_MS = [1500, 5000];
const BREAK_EVERY = [40, 90];
const BREAK_MS = [30_000, 150_000];
const ATTEMPTS = 3;
const TIMEOUT_MS = 30_000;
// Dev only: set CACHE_DIR to reuse responses across runs.
const CACHE_DIR = process.env.CACHE_DIR;

let lastRequestAt = 0;
let requestCount = 0;

const sleep = (ms: number) => new Promise((r) => setTimeout(r, ms));
const between = ([min, max]: number[]) => min + Math.random() * (max - min);
let nextBreakAt = between(BREAK_EVERY);

type Reply = { status: number; body: string };

let helper: { stdin: NodeJS.WritableStream; lines: AsyncIterator<string>; kill: () => void } | undefined;

function startBrowser() {
  const child = spawn('python3', [fileURLToPath(new URL('../browser.py', import.meta.url))], {
    stdio: ['pipe', 'pipe', 'inherit'],
  });
  // A write to an exited child emits EPIPE; the EOF on stdout reports it as 'browser helper exited'.
  child.stdin.on('error', () => {});
  const lines = createInterface({ input: child.stdout })[Symbol.asyncIterator]();
  return { stdin: child.stdin, lines, kill: () => child.kill() };
}

/** Stops the browser helper; call once all requests are done. */
export function closeBrowser() {
  helper?.kill();
}

async function browserGet(url: URL): Promise<Reply> {
  helper ??= startBrowser();
  helper.stdin.write(JSON.stringify({ url: url.href }) + '\n');
  const { value } = await helper.lines.next();
  if (value === undefined) {
    helper = undefined; // exited: the retry starts a fresh one instead of reusing the dead child
    throw new Error('browser helper exited');
  }
  const reply = JSON.parse(value);
  if (reply.error) throw new Error(reply.error);
  return reply;
}

async function fetchGet(url: URL): Promise<Reply> {
  const res = await fetch(url, { headers: { 'User-Agent': USER_AGENT }, signal: AbortSignal.timeout(TIMEOUT_MS) });
  return { status: res.status, body: await res.text() };
}

async function pace() {
  if (USE_BROWSER && requestCount >= nextBreakAt) {
    nextBreakAt = requestCount + between(BREAK_EVERY);
    await sleep(between(BREAK_MS));
  }
  await sleep(lastRequestAt + (USE_BROWSER ? between(BROWSER_DELAY_MS) : DELAY_MS) - Date.now());
}

export const requestsMade = () => requestCount;

export async function get(path: string): Promise<string> {
  const cacheFile = CACHE_DIR && `${CACHE_DIR}/${createHash('sha1').update(path).digest('hex')}.html`;
  if (cacheFile) {
    const cached = await readFile(cacheFile, 'utf8').catch(() => undefined);
    if (cached !== undefined) return cached;
  }

  for (let attempt = 1; ; attempt++) {
    await pace();
    lastRequestAt = Date.now();
    requestCount++;

    let retryReason: string;
    try {
      const { status, body } = await (USE_BROWSER ? browserGet : fetchGet)(new URL(path, BASE));
      if (status >= 200 && status < 300) {
        if (cacheFile) {
          await mkdir(CACHE_DIR!, { recursive: true });
          await writeFile(cacheFile, body);
        }
        return body;
      }
      if (status < 500) throw new Error(`HTTP ${status} for ${path}`);
      retryReason = `HTTP ${status}`;
    } catch (e) {
      if (e instanceof Error && e.message.startsWith('HTTP ')) throw e;
      retryReason = String(e);
    }
    if (attempt === ATTEMPTS) throw new Error(`${retryReason} for ${path} after ${ATTEMPTS} attempts`);
    await sleep(5000 * attempt);
  }
}

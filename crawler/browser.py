"""Page fetcher for CI, where plain fetch gets a Cloudflare challenge.

Protocol (driven by src/http.ts): one JSON line {"url": ...} on stdin,
one JSON line {"status": n, "body": "..."} or {"error": "..."} on stdout.
"""
import json
import sys

from invisible_playwright import InvisiblePlaywright

# The library may print; keep stdout for protocol lines only.
out = sys.stdout
sys.stdout = sys.stderr

with InvisiblePlaywright() as browser:
    page = browser.new_page()
    for line in sys.stdin:
        url = json.loads(line)["url"]
        try:
            res = page.goto(url, wait_until="domcontentloaded", timeout=30_000)
            reply = {"status": res.status, "body": res.text()}
        except Exception as e:
            reply = {"error": str(e)}
        print(json.dumps(reply), file=out, flush=True)

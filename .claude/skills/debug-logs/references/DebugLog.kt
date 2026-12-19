package lk.trainlanka.app

import android.util.Log

/**
 * Temporary log for device testing, read with `adb logcat -s TrainLanka`.
 * Removed before release: delete this file, `debugLog` calls/imports, lines ending `// debug-log`,
 * and `// debug-log start` … `// debug-log end` blocks including the code between them.
 */
fun debugLog(
    message: String,
    error: Throwable? = null,
) {
    Log.i("TrainLanka", message, error)
}

package nidomiro.kdataloader

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.test.TestResult
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.withContext

actual fun log(msg: String) = println(" $msg")

/**
 * Workaround for suspending functions in tests.
 * `withContext(Dispatchers.Default)` leaves the virtual time of `runTest`, so delays and timeouts run in real time.
 */
actual fun runCoroutineTest(block: suspend (scope: CoroutineScope) -> Unit): TestResult =
    runTest { withContext(Dispatchers.Default) { block(this) } }

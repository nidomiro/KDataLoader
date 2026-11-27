package nidomiro.kdataloader

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.MainScope
import kotlinx.coroutines.promise
import kotlinx.coroutines.test.TestResult


actual fun log(msg: String) = println(" $msg")

/**
 * Workaround for suspending functions in tests
 */
actual fun runCoroutineTest(block: suspend (scope: CoroutineScope) -> Unit): TestResult =
    MainScope().promise { block(this) }.unsafeCast<TestResult>()
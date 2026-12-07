package nidomiro.kdataloader

import assertk.assertThat
import assertk.assertions.*
import kotlinx.coroutines.*
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.currentTime
import kotlinx.coroutines.test.runTest
import kotlin.test.Test

// Virtual time (runTest + the test dispatcher passed to the loader): delays are exact and independent of the
// machine's speed; the default waitInterval is 100 ms.
@OptIn(ExperimentalCoroutinesApi::class) // currentTime
class TimedAutoDispatcherDataLoaderTest {

    @Test
    fun load_One_to_test_basic_functionality() = runTest {
        val dataLoader = TimedAutoDispatcherImpl<Int, Int>(
            TimedAutoDispatcherDataLoaderOptions(),
            identityBatchLoader<Int>(),
            null,
            StandardTestDispatcher(testScheduler),
        )

        val deferredOne = dataLoader.loadAsync(1)
        delay(99)
        assertThat(deferredOne.isCompleted).isFalse()

        assertThat(deferredOne.await() to currentTime).isEqualTo(1 to 100L)
        dataLoader.cancel()
    }

    @Test
    fun load_Multiple_to_test_with_delay() = runTest {
        val dataLoader = TimedAutoDispatcherImpl<Int, Int>(
            TimedAutoDispatcherDataLoaderOptions(),
            identityBatchLoader<Int>(),
            null,
            StandardTestDispatcher(testScheduler),
        )

        // every load within the wait interval restarts it, so all four are dispatched 100 ms after the last one
        val deferredOne = dataLoader.loadAsync(1)
        delay(50)
        val deferredTwo = dataLoader.loadAsync(2)
        delay(75)
        val deferredThree = dataLoader.loadAsync(3)
        delay(95)
        val deferredFour = dataLoader.loadAsync(4)
        delay(99)
        val all = listOf(deferredOne, deferredTwo, deferredThree, deferredFour)
        assertThat(all.map { it.isCompleted }).isEqualTo(listOf(false, false, false, false))

        assertThat(all.awaitAll() to currentTime).isEqualTo(listOf(1, 2, 3, 4) to 320L)
        dataLoader.cancel()
    }

    @Test
    fun validate_that_it_will_close_upon_coroutine_context() = runTest {
        val dataLoader = TimedAutoDispatcherImpl<Int, Int>(
            TimedAutoDispatcherDataLoaderOptions(),
            identityBatchLoader<Int>(),
            Job(),
            StandardTestDispatcher(testScheduler),
        )

        val res = dataLoader.loadAsync(25)
        delay(99)
        assertThat(dataLoader.createStatisticsSnapshot().dispatchMethodCalled).isEqualTo(0)
        delay(2)
        assertThat(dataLoader.createStatisticsSnapshot().dispatchMethodCalled).isEqualTo(1)

        // cancel() dispatches once more; afterwards the timer must not dispatch again
        dataLoader.cancel()
        delay(1_000)
        assertThat(dataLoader.createStatisticsSnapshot().dispatchMethodCalled).isEqualTo(2)

        assertThat(res.await()).isEqualTo(25)
    }

    @Test
    fun a_load_during_a_running_batch_does_not_cancel_that_batch() = runTest {
        val dataLoader = TimedAutoDispatcherImpl<Int, Int>(
            TimedAutoDispatcherDataLoaderOptions(waitInterval = 10),
            { ids: List<Int> ->
                delay(200)
                ids.map { ExecutionResult.Success(it) }
            },
            null,
            StandardTestDispatcher(testScheduler),
        )

        val first = dataLoader.loadAsync(1)
        delay(50) // the batch containing key 1 is running now
        val second = dataLoader.loadAsync(2)

        assertThat(listOf(first.await(), second.await())).isEqualTo(listOf(1, 2))
        dataLoader.cancel()
    }

}

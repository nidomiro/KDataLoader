package nidomiro.kdataloader

import assertk.all
import assertk.assertThat
import assertk.assertions.*
import kotlin.test.Test
import kotlinx.coroutines.*
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.currentTime
import kotlinx.coroutines.test.runTest
import nidomiro.kdataloader.statistics.DataLoaderStatistics
import nidomiro.kdataloader.statistics.SimpleStatisticsCollector

// Virtual time (runTest + backgroundScope, which runs on the test scheduler): delays are exact and
// independent of the
// machine's speed; the default waitInterval is 100 ms.
@OptIn(ExperimentalCoroutinesApi::class) // currentTime
class TimedAutoDispatcherDataLoaderTest {

    @Test
    fun load_One_to_test_basic_functionality() = runTest {
        val dataLoader =
            TimedAutoDispatcherImpl<Int, Int>(
                TimedAutoDispatcherDataLoaderOptions(),
                identityBatchLoader<Int>(),
                backgroundScope,
            )

        val deferredOne = dataLoader.loadAsync(1)
        delay(99)
        assertThat(deferredOne.isCompleted).isFalse()

        assertThat(deferredOne.await() to currentTime).isEqualTo(1 to 100L)
        dataLoader.cancel()
    }

    @Test
    fun load_Multiple_to_test_with_delay() = runTest {
        val dataLoader =
            TimedAutoDispatcherImpl<Int, Int>(
                TimedAutoDispatcherDataLoaderOptions(),
                identityBatchLoader<Int>(),
                backgroundScope,
            )

        // every load within the wait interval restarts it, so all four are dispatched 100 ms after
        // the last one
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
        val dataLoader =
            TimedAutoDispatcherImpl<Int, Int>(
                TimedAutoDispatcherDataLoaderOptions(),
                identityBatchLoader<Int>(),
                backgroundScope,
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
    fun loadAsync_after_scope_cancellation_fails_fast_instead_of_hanging() = runTest {
        val scope = CoroutineScope(Job() + StandardTestDispatcher(testScheduler))
        val dataLoader =
            TimedAutoDispatcherImpl<Int, Int>(
                TimedAutoDispatcherDataLoaderOptions(),
                identityBatchLoader<Int>(),
                scope,
            )
        scope.cancel()
        testScheduler.runCurrent()

        val result = runCatching { withTimeout(1_000) { dataLoader.loadAsync(1) } }

        assertThat(result.exceptionOrNull()).isNotNull().all {
            isInstanceOf<IllegalStateException>()
            hasMessage("TimedAutoDispatcherImpl is cancelled")
        }
    }

    @Test
    fun loadAsync_after_cancel_fails_without_orphaning_a_cache_entry() = runTest {
        val dataLoader =
            TimedAutoDispatcherImpl<Int, Int>(
                TimedAutoDispatcherDataLoaderOptions(),
                identityBatchLoader<Int>(),
                backgroundScope,
            )
        dataLoader.cancel()

        val failure = runCatching { dataLoader.loadAsync(1) }.exceptionOrNull()
        val statistics = dataLoader.createStatisticsSnapshot()

        assertThat(failure).isNotNull().isInstanceOf<IllegalStateException>()
        assertThat(failure!!.message).isEqualTo("TimedAutoDispatcherImpl is cancelled")
        assertThat(statistics.loadAsyncMethodCalled to statistics.objectsRequested)
            .isEqualTo(0L to 0L)
    }

    @Test
    fun cancel_does_not_throw_when_the_batch_loader_fails_and_exceptions_are_not_cached() =
        runTest {
            val dataLoader =
                TimedAutoDispatcherImpl<Int, Int>(
                    TimedAutoDispatcherDataLoaderOptions(cacheExceptions = false),
                    identityBatchLoaderThatThrowsOnOddNumber(),
                    backgroundScope,
                )
            val deferred = dataLoader.loadAsync(1)

            val cancelResult = runCatching { dataLoader.cancel() }

            assertThat(cancelResult.exceptionOrNull()).isNull()
            assertThat(runCatching { deferred.await() }.exceptionOrNull())
                .isNotNull()
                .isInstanceOf<IllegalStateException>()
        }

    @Test
    fun internal_clear_after_a_failed_dispatch_does_not_rearm_the_timer() = runTest {
        val dataLoader =
            TimedAutoDispatcherImpl<Int, Int>(
                TimedAutoDispatcherDataLoaderOptions(cacheExceptions = false),
                identityBatchLoaderThatFailsCompletely(),
                backgroundScope,
            )
        val deferred = dataLoader.loadAsync(1)
        deferred.join()

        delay(1_000)

        assertThat(dataLoader.createStatisticsSnapshot().dispatchMethodCalled).isEqualTo(1)
        dataLoader.cancel()
    }

    @Test
    fun a_load_during_a_running_batch_does_not_cancel_that_batch() = runTest {
        val dataLoader =
            TimedAutoDispatcherImpl<Int, Int>(
                TimedAutoDispatcherDataLoaderOptions(waitInterval = 10),
                { ids: List<Int> ->
                    delay(200)
                    ids.map { ExecutionResult.Success(it) }
                },
                backgroundScope,
            )

        val first = dataLoader.loadAsync(1)
        delay(50) // the batch containing key 1 is running now
        val second = dataLoader.loadAsync(2)

        assertThat(listOf(first.await(), second.await())).isEqualTo(listOf(1, 2))
        dataLoader.cancel()
    }

    @Test
    fun a_steady_stream_of_loads_is_dispatched_after_maxWaitInterval() = runTest {
        val batches = mutableListOf<Pair<Long, List<Int>>>()
        val dataLoader =
            TimedAutoDispatcherImpl<Int, Int>(
                TimedAutoDispatcherDataLoaderOptions(), // waitInterval = 100, maxWaitInterval =
                // 1_000
                { ids ->
                    batches += currentTime to ids
                    ids.map { ExecutionResult.Success(it) }
                },
                backgroundScope,
            )

        // a load every 60 ms keeps restarting the wait interval
        val loads = (0 until 25).map { key -> dataLoader.loadAsync(key).also { delay(60) } }
        loads.awaitAll()

        // first batch: maxWaitInterval after key 0 (loads at 0..960 ms); second: waitInterval after
        // key 24 (1_440 ms)
        assertThat(batches)
            .isEqualTo(listOf(1_000L to (0..16).toList(), 1_540L to (17..24).toList()))
        dataLoader.cancel()
    }

    @Test
    fun without_maxWaitInterval_only_the_wait_interval_counts() = runTest {
        val batches = mutableListOf<Pair<Long, List<Int>>>()
        val dataLoader =
            TimedAutoDispatcherImpl<Int, Int>(
                TimedAutoDispatcherDataLoaderOptions(maxWaitInterval = null),
                { ids ->
                    batches += currentTime to ids
                    ids.map { ExecutionResult.Success(it) }
                },
                backgroundScope,
            )

        val loads = (0 until 25).map { key -> dataLoader.loadAsync(key).also { delay(60) } }
        loads.awaitAll()

        assertThat(batches).isEqualTo(listOf(1_540L to (0..24).toList()))
        dataLoader.cancel()
    }

    @Test
    fun loads_are_dispatched_immediately_once_maxBatchSize_loads_are_queued() = runTest {
        val batches = mutableListOf<Pair<Long, List<Int>>>()
        val dataLoader =
            TimedAutoDispatcherImpl<Int, Int>(
                TimedAutoDispatcherDataLoaderOptions(maxBatchSize = 3),
                { ids ->
                    batches += currentTime to ids
                    ids.map { ExecutionResult.Success(it) }
                },
                backgroundScope,
            )

        (1..3).map { dataLoader.loadAsync(it) }.awaitAll()
        delay(10)
        dataLoader.loadAsync(4).await()

        assertThat(batches to dataLoader.createStatisticsSnapshot().dispatchMethodCalled)
            .isEqualTo(listOf(0L to listOf(1, 2, 3), 110L to listOf(4)) to 2L)
        dataLoader.cancel()
    }

    @Test
    fun cache_hits_restart_a_running_wait() = runTest {
        val batches = mutableListOf<Pair<Long, List<Int>>>()
        val dataLoader =
            TimedAutoDispatcherImpl<Int, Int>(
                TimedAutoDispatcherDataLoaderOptions(), // waitInterval = 100
                { ids ->
                    batches += currentTime to ids
                    ids.map { ExecutionResult.Success(it) }
                },
                backgroundScope,
            )

        // new keys 240 ms apart would be dispatched separately; the cache hits in between show that
        // loading goes on
        val first = dataLoader.loadAsync(1)
        delay(80)
        dataLoader.loadAsync(1)
        delay(80)
        dataLoader.loadAsync(1)
        delay(80)
        val second = dataLoader.loadAsync(2)

        assertThat(listOf(first.await(), second.await()) to batches)
            .isEqualTo(listOf(1, 2) to listOf(340L to listOf(1, 2)))
        dataLoader.cancel()
    }

    @Test
    fun cache_hits_do_not_postpone_the_dispatch_beyond_maxWaitInterval() = runTest {
        val batches = mutableListOf<Pair<Long, List<Int>>>()
        val dataLoader =
            TimedAutoDispatcherImpl<Int, Int>(
                TimedAutoDispatcherDataLoaderOptions(), // waitInterval = 100, maxWaitInterval =
                // 1_000
                { ids ->
                    batches += currentTime to ids
                    ids.map { ExecutionResult.Success(it) }
                },
                backgroundScope,
            )

        val load = dataLoader.loadAsync(1)
        // a cache hit every 60 ms until 1_200 ms
        repeat(20) {
            delay(60)
            dataLoader.loadAsync(1)
        }

        assertThat(load.await() to batches).isEqualTo(1 to listOf(1_000L to listOf(1)))
        dataLoader.cancel()
    }

    @Test
    fun a_cache_hit_without_queued_loads_does_not_dispatch() = runTest {
        val dataLoader =
            TimedAutoDispatcherImpl<Int, Int>(
                TimedAutoDispatcherDataLoaderOptions(),
                identityBatchLoader<Int>(),
                backgroundScope,
            )
        dataLoader.loadAsync(1).await()

        val cacheHit = dataLoader.loadAsync(1)
        delay(1_000)

        assertThat(cacheHit.await() to dataLoader.createStatisticsSnapshot().dispatchMethodCalled)
            .isEqualTo(1 to 1L)
        dataLoader.cancel()
    }

    @Test
    fun primes_and_clears_do_not_restart_the_wait() = runTest {
        val dataLoader =
            TimedAutoDispatcherImpl<Int, Int>(
                TimedAutoDispatcherDataLoaderOptions(),
                identityBatchLoader<Int>(),
                backgroundScope,
            )

        val first = dataLoader.loadAsync(1)
        delay(50)
        dataLoader.prime(2, 2)
        dataLoader.clear(3)

        assertThat(first.await() to currentTime).isEqualTo(1 to 100L)
        dataLoader.cancel()
    }

    @Test
    fun failed_results_fail_only_their_loads() = runTest {
        val dataLoader =
            TimedAutoDispatcherImpl<Int, Int>(
                TimedAutoDispatcherDataLoaderOptions(),
                identityBatchLoaderThatThrowsOnOddNumber(),
                backgroundScope,
            )

        val results =
            listOf(dataLoader.loadAsync(1), dataLoader.loadAsync(2)).map { deferred ->
                runCatching { deferred.await() }
                    .fold({ "value $it" }, { "${it::class.simpleName}: ${it.message}" })
            }

        assertThat(results).isEqualTo(listOf("IllegalStateException: Test", "value 2"))
        dataLoader.cancel()
    }

    @Test
    fun uses_the_given_statistics_collector() = runTest {
        val statisticsCollector = SimpleStatisticsCollector()
        val dataLoader =
            TimedAutoDispatcherImpl<Int, Int>(
                TimedAutoDispatcherDataLoaderOptions(),
                identityBatchLoader<Int>(),
                backgroundScope,
                statisticsCollector,
            )

        dataLoader.loadAsync(1).await()

        assertThat(statisticsCollector.createStatisticsSnapshot())
            .isEqualTo(
                DataLoaderStatistics(
                    loadAsyncMethodCalled = 1,
                    objectsRequested = 1,
                    dispatchMethodCalled = 1,
                    batchCallsExecuted = 1,
                ),
            )
        dataLoader.cancel()
    }

    @Test
    fun options_reject_negative_intervals_and_a_maxBatchSize_below_1() {
        val failures =
            listOf(
                    runCatching {
                        TimedAutoDispatcherDataLoaderOptions<Int, Int>(waitInterval = -1)
                    },
                    runCatching {
                        TimedAutoDispatcherDataLoaderOptions<Int, Int>(maxWaitInterval = -1)
                    },
                    runCatching {
                        TimedAutoDispatcherDataLoaderOptions<Int, Int>(maxBatchSize = 0)
                    },
                )
                .map { it.exceptionOrNull()?.message }

        assertThat(failures)
            .isEqualTo(
                listOf(
                    "waitInterval must not be negative, was -1",
                    "maxWaitInterval must not be negative or null, was -1",
                    "maxBatchSize must be greater than 0 or null, was 0",
                ),
            )
    }

    @Test
    fun cancel_stops_only_the_loader_and_leaves_the_scope_running() = runTest {
        val scope = CoroutineScope(Job() + StandardTestDispatcher(testScheduler))
        val dataLoader =
            TimedAutoDispatcherImpl<Int, Int>(
                TimedAutoDispatcherDataLoaderOptions(),
                identityBatchLoader<Int>(),
                scope,
            )

        dataLoader.cancel()

        assertThat(scope.isActive).isTrue()
        scope.cancel()
    }
}

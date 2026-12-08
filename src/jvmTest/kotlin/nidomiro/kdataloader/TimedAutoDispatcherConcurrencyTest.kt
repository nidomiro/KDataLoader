package nidomiro.kdataloader

import assertk.assertThat
import assertk.assertions.isEqualTo
import java.util.concurrent.ConcurrentLinkedQueue
import kotlin.test.Test
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.plus
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import nidomiro.kdataloader.statistics.DataLoaderStatistics

// Real threads and real time: the timed loader as a request handler on Dispatchers.Default uses it
class TimedAutoDispatcherConcurrencyTest {

    @Test
    fun concurrent_loads_on_many_threads_end_up_in_one_batch_with_exact_statistics() = runBlocking {
        val batches = ConcurrentLinkedQueue<List<Int>>()

        val (results, statistics) =
            withTimeout(10_000) {
                coroutineScope {
                    val dataLoader =
                        TimedAutoDispatcherImpl<Int, Int>(
                            // generous: the loads below take a few milliseconds, so they must all
                            // end up in one dispatch
                            TimedAutoDispatcherDataLoaderOptions(
                                waitInterval = 1_000,
                                maxWaitInterval = null,
                            ),
                            { ids ->
                                batches += ids
                                ids.map { ExecutionResult.Success(it) }
                            },
                            this + Dispatchers.Default,
                        )
                    try {
                        // 100 callers load the keys 0..99 each, starting at different keys
                        val results =
                            (0 until 100)
                                .map { caller ->
                                    async(Dispatchers.Default) {
                                        (0 until 100)
                                            .map { i -> dataLoader.loadAsync((caller + i) % 100) }
                                            .awaitAll()
                                    }
                                }
                                .awaitAll()
                        results to dataLoader.createStatisticsSnapshot()
                    } finally {
                        dataLoader.cancel()
                    }
                }
            }

        assertThat(results).isEqualTo(List(100) { caller -> List(100) { i -> (caller + i) % 100 } })
        assertThat(batches.map { it.sorted() }).isEqualTo(listOf((0 until 100).toList()))
        assertThat(statistics)
            .isEqualTo(
                DataLoaderStatistics(
                    loadAsyncMethodCalled = 10_000,
                    objectsRequested = 10_000,
                    cacheHitCount = 9_900,
                    dispatchMethodCalled = 1,
                    batchCallsExecuted = 1,
                ),
            )
    }
}

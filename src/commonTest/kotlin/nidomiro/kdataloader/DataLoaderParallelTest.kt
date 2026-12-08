package nidomiro.kdataloader

import assertk.assertThat
import assertk.assertions.isEqualTo
import kotlin.test.Test
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import nidomiro.kdataloader.statistics.DataLoaderStatistics

class DataLoaderParallelTest {

    @Test
    fun test_calling_dispatch_in_parallel() = runBlockingWithTimeout {
        val loadCalls = mutableListOf<List<Int>>()
        val dataLoader =
            SimpleDataLoaderImpl(
                DataLoaderOptions(cache = null),
                identityBatchLoader(loadCalls),
            )

        val elementCount = 100

        (1..elementCount).forEach {
            @Suppress("DeferredResultUnused") dataLoader.loadAsync(it)
        }

        val job1 =
            launch(Dispatchers.Default) {
                log("Job1 Start")
                dataLoader.dispatch()
                dataLoader.dispatch()
                log("Job1 End")
            }
        val job2 =
            launch(Dispatchers.Default) {
                log("Job2 Start")
                dataLoader.dispatch()
                dataLoader.dispatch()
                log("Job2 End")
            }

        job1.join()
        job2.join()

        assertThat(loadCalls).isEqualTo(listOf((1..elementCount).toList()))
    }

    @Test
    fun concurrent_loads_and_dispatches_with_cache_load_every_key_once() =
        runBlockingWithTimeout(10_000) {
            val loadedKeysMutex = Mutex()
            val loadedKeys = mutableListOf<Int>()
            val dataLoader =
                SimpleDataLoaderImpl<Int, Int> { ids ->
                    loadedKeysMutex.withLock { loadedKeys.addAll(ids) }
                    ids.map { ExecutionResult.Success(it) }
                }
            val keys = (1..100).toList()

            // 10 coroutines load the same keys and dispatch concurrently
            val results =
                (1..10)
                    .map {
                        async(Dispatchers.Default) {
                            val deferreds = keys.map { dataLoader.loadAsync(it) }
                            dataLoader.dispatch()
                            deferreds.awaitAll()
                        }
                    }
                    .awaitAll()

            assertThat(results).isEqualTo(List(10) { keys })
            assertThat(loadedKeys.sorted()).isEqualTo(keys)
            // how the keys are split into batch calls depends on the interleaving of the dispatches
            assertThat(dataLoader.createStatisticsSnapshot().copy(batchCallsExecuted = 0))
                .isEqualTo(
                    DataLoaderStatistics(
                        loadAsyncMethodCalled = 1_000,
                        objectsRequested = 1_000,
                        cacheHitCount = 900,
                        dispatchMethodCalled = 10,
                    ),
                )
        }
}

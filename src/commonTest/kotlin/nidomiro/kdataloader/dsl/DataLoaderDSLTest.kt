package nidomiro.kdataloader.dsl

import assertk.assertThat
import assertk.assertions.isEqualTo
import kotlin.test.Test
import nidomiro.kdataloader.BatchMode
import nidomiro.kdataloader.CoroutineMapCache
import nidomiro.kdataloader.ExecutionResult
import nidomiro.kdataloader.runBlockingWithTimeout
import nidomiro.kdataloader.statistics.DataLoaderStatistics
import nidomiro.kdataloader.statistics.SimpleStatisticsCollector

class DataLoaderDSLTest {

    @Test
    fun create_a_basic_DataLoader() = runBlockingWithTimeout {
        val dataLoader =
            dataLoader(
                { keys: List<Int> ->
                    keys.map {
                        ExecutionResult.Success(it.toString())
                    }
                },
            )

        val deferred1 = dataLoader.loadAsync(1)
        dataLoader.dispatch()
        assertThat(deferred1.await()).isEqualTo("1")
    }

    @Test
    fun create_DataLoader_with_prime() = runBlockingWithTimeout {
        val dataLoader =
            dataLoader(
                { keys: List<Int> ->
                    keys.map {
                        ExecutionResult.Success(it.toString())
                    }
                },
            ) {
                prime(
                    1 to "1",
                    2 to "2",
                )
            }

        val deferred1 = dataLoader.loadAsync(1)
        val deferred2 = dataLoader.loadAsync(2)
        assertThat(listOf(deferred1.await(), deferred2.await())).isEqualTo(listOf("1", "2"))
    }

    @Test
    fun create_DataLoader_with_prime_throwables() = runBlockingWithTimeout {
        val dataLoader =
            dataLoader(
                { keys: List<Int> ->
                    keys.map {
                        ExecutionResult.Success(
                            it.toString(),
                        )
                    }
                },
            ) {
                prime(
                    1 to IllegalArgumentException("1"),
                    2 to IllegalArgumentException("2"),
                )
            }

        val failures =
            listOf(dataLoader.loadAsync(1), dataLoader.loadAsync(2)).map { deferred ->
                runCatching { deferred.await() }
                    .exceptionOrNull()
                    ?.let { "${it::class.simpleName}: ${it.message}" }
            }

        assertThat(failures)
            .isEqualTo(listOf("IllegalArgumentException: 1", "IllegalArgumentException: 2"))
    }

    @Test
    fun create_a_basic_DataLoader_with_options() = runBlockingWithTimeout {
        val dataLoader =
            dataLoader(
                { keys: List<Int> ->
                    keys.map {
                        ExecutionResult.Success(
                            it.toString(),
                        )
                    }
                },
            ) {
                configure {
                    cache {
                        enabled = false
                        cacheExceptions = false
                    }
                    batchMode = BatchMode.LoadInBatch(batchSize = 1)
                }
            }

        assertThat(dataLoader.options.let { Triple(it.batchMode, it.cache, it.cacheExceptions) })
            .isEqualTo(Triple(BatchMode.LoadInBatch(batchSize = 1), null, false))
    }

    @Test
    fun configure_blocks_are_applied_in_order() = runBlockingWithTimeout {
        val dataLoader =
            dataLoader({ keys: List<Int> -> keys.map { ExecutionResult.Success(it) } }) {
                configure {
                    batchMode = BatchMode.LoadInBatch(batchSize = 1)
                    cache { cacheExceptions = false }
                }
                configure {
                    batchMode = BatchMode.LoadInBatch(batchSize = 2)
                    cache { enabled = false }
                }
            }

        assertThat(dataLoader.options.let { Triple(it.batchMode, it.cache, it.cacheExceptions) })
            .isEqualTo(Triple(BatchMode.LoadInBatch(batchSize = 2), null, false))
    }

    @Test
    fun disabling_the_cache_wins_over_an_implementation() = runBlockingWithTimeout {
        val dataLoader =
            dataLoader({ keys: List<Int> -> keys.map { ExecutionResult.Success(it) } }) {
                configure {
                    cache {
                        enabled = false
                        implementation { CoroutineMapCache() }
                    }
                }
            }

        assertThat(dataLoader.options.cache).isEqualTo(null)
    }

    @Test
    fun uses_the_configured_statistics_collector() = runBlockingWithTimeout {
        val statisticsCollector = SimpleStatisticsCollector()
        val dataLoader =
            dataLoader({ keys: List<Int> -> keys.map { ExecutionResult.Success(it) } }) {
                statisticsCollector { statisticsCollector }
            }

        dataLoader.loadAsync(1)

        assertThat(statisticsCollector.createStatisticsSnapshot())
            .isEqualTo(DataLoaderStatistics(loadAsyncMethodCalled = 1, objectsRequested = 1))
    }
}

package nidomiro.kdataloader.dsl

import assertk.assertThat
import assertk.assertions.*
import kotlin.test.Test
import nidomiro.kdataloader.BatchMode
import nidomiro.kdataloader.CoroutineMapCache
import nidomiro.kdataloader.ExecutionResult
import nidomiro.kdataloader.runBlockingWithTimeout
import nidomiro.kdataloader.statistics.DataLoaderStatistics
import nidomiro.kdataloader.statistics.SimpleStatisticsCollector

class DataLoaderFactoryDSLTest {

    @Test
    fun assure_Factory_creates_new_instances() = runBlockingWithTimeout {
        val dataLoaderFactory =
            dataLoaderFactory(
                { keys: List<Int> -> keys.map { ExecutionResult.Success(it.toString()) } },
            )

        assertThat(dataLoaderFactory.constructNew()).isNotEqualTo(dataLoaderFactory.constructNew())
    }

    @Test
    fun assure_Factory_honors_options() = runBlockingWithTimeout {
        val dataLoaderFactory =
            dataLoaderFactory(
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
                    batchMode = BatchMode.LoadInBatch(1)
                }
            }
        val dataLoader = dataLoaderFactory.constructNew()

        assertThat(dataLoader.options.let { Triple(it.batchMode, it.cache, it.cacheExceptions) })
            .isEqualTo(Triple(BatchMode.LoadInBatch(1), null, false))
    }

    @Test
    fun assure_Factory_honors_nonDefault_Cache() = runBlockingWithTimeout {
        val myCacheInstance = CoroutineMapCache<Int, String>()

        val dataLoaderFactory =
            dataLoaderFactory(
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
                        implementation { myCacheInstance }
                        cacheExceptions = false
                    }

                    batchMode = BatchMode.LoadInBatch(1)
                }
            }
        val dataLoader = dataLoaderFactory.constructNew()

        assertThat(dataLoader.options.let { Triple(it.batchMode, it.cache, it.cacheExceptions) })
            .isEqualTo(Triple(BatchMode.LoadInBatch(1), myCacheInstance, false))
    }

    @Test
    fun the_cache_implementation_is_created_once_per_loader() = runBlockingWithTimeout {
        val createdCaches = mutableListOf<CoroutineMapCache<Int, String>>()
        val dataLoaderFactory =
            dataLoaderFactory(
                { keys: List<Int> ->
                    keys.map { ExecutionResult.Success(it.toString()) }
                },
            ) {
                configure {
                    cache {
                        implementation {
                            CoroutineMapCache<Int, String>().also { createdCaches += it }
                        }
                    }
                }
            }

        val loaders = listOf(dataLoaderFactory.constructNew(), dataLoaderFactory.constructNew())

        assertThat(loaders.map { it.options.cache }).isEqualTo(createdCaches)
        assertThat(createdCaches[0]).isNotSameInstanceAs(createdCaches[1])
    }

    @Test
    fun the_statistics_collector_is_created_once_per_loader() = runBlockingWithTimeout {
        val createdCollectors = mutableListOf<SimpleStatisticsCollector>()
        val dataLoaderFactory =
            dataLoaderFactory(
                { keys: List<Int> ->
                    keys.map { ExecutionResult.Success(it.toString()) }
                },
            ) {
                statisticsCollector { SimpleStatisticsCollector().also { createdCollectors += it } }
            }
        val loader1 = dataLoaderFactory.constructNew()
        dataLoaderFactory.constructNew()

        loader1.loadAsync(1)

        assertThat(createdCollectors.map { it.createStatisticsSnapshot() })
            .isEqualTo(
                listOf(
                    DataLoaderStatistics(loadAsyncMethodCalled = 1, objectsRequested = 1),
                    DataLoaderStatistics(),
                ),
            )
    }

    @Test
    fun assure_Factory_honors_primes() = runBlockingWithTimeout {
        val dataLoaderFactory =
            dataLoaderFactory(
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
        val dataLoader = dataLoaderFactory.constructNew()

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
    fun assure_factory_doesnt_pass_cache() = runBlockingWithTimeout {
        val dataLoaderFactory =
            dataLoaderFactory(
                { keys: List<Int> -> keys.map { ExecutionResult.Success(it.toString()) } },
            )

        val loader1 = dataLoaderFactory.constructNew()
        val loader2 = dataLoaderFactory.constructNew()

        val res1 = loader1.loadAsync(2)
        val res2 = loader2.loadAsync(2)
        val res3 = loader2.loadAsync(2)

        assertThat(listOf(loader1.createStatisticsSnapshot(), loader2.createStatisticsSnapshot()))
            .isEqualTo(
                listOf(
                    DataLoaderStatistics(
                        loadAsyncMethodCalled = 1,
                        objectsRequested = 1,
                        cacheHitCount = 0,
                    ),
                    DataLoaderStatistics(
                        loadAsyncMethodCalled = 2,
                        objectsRequested = 2,
                        cacheHitCount = 1,
                    ),
                ),
            )

        loader1.dispatch()
        loader2.dispatch()
        assertThat(listOf(res1.await(), res2.await(), res3.await()))
            .isEqualTo(listOf("2", "2", "2"))
    }
}

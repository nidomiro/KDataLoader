package nidomiro.kdataloader.dsl

import assertk.assertThat
import assertk.assertions.isEqualTo
import kotlin.test.Test
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancel
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.currentTime
import kotlinx.coroutines.test.runTest
import nidomiro.kdataloader.BatchMode
import nidomiro.kdataloader.ExecutionResult
import nidomiro.kdataloader.identityBatchLoader

@OptIn(ExperimentalCoroutinesApi::class) // currentTime
class TimedDataLoaderDSLTest {

    @Test
    fun timedDataLoader_honors_options() = runTest {
        val dataLoader =
            timedDataLoader(identityBatchLoader<Int>(), backgroundScope) {
                configure {
                    waitInterval = 5
                    maxWaitInterval = 50
                    maxBatchSize = 2
                    cache {
                        enabled = false
                        cacheExceptions = false
                    }
                    batchMode = BatchMode.LoadInBatch(1)
                }
            }

        assertThat(
                dataLoader.options.let {
                    listOf(
                        it.waitInterval,
                        it.maxWaitInterval,
                        it.maxBatchSize,
                        it.cache,
                        it.cacheExceptions,
                        it.batchMode,
                    )
                },
            )
            .isEqualTo(listOf(5L, 50L, 2, null, false, BatchMode.LoadInBatch(1)))
    }

    @Test
    fun timedDataLoader_without_configuration_uses_the_default_options() = runTest {
        val dataLoader = timedDataLoader(identityBatchLoader<Int>(), backgroundScope)

        assertThat(
                dataLoader.options.let {
                    listOf(it.waitInterval, it.maxWaitInterval, it.maxBatchSize)
                },
            )
            .isEqualTo(listOf(100L, 1_000L, null))
    }

    @Test
    fun timedDataLoader_dispatches_on_its_own_on_the_scopes_dispatcher_and_honors_primes() =
        runTest {
            val dataLoader =
                timedDataLoader(
                    { keys: List<Int> -> keys.map { ExecutionResult.Success(it.toString()) } },
                    backgroundScope,
                ) {
                    configure { waitInterval = 10 }
                    prime(1 to "primed")
                }

            val values = listOf(dataLoader.loadAsync(1).await(), dataLoader.loadAsync(2).await())

            // virtual time of backgroundScope: the dispatch of key 2 happened exactly waitInterval
            // after its load
            assertThat(values to currentTime).isEqualTo(listOf("primed", "2") to 10L)
        }

    @Test
    fun timedDataLoaderFactory_constructs_loaders_in_the_given_scope() = runTest {
        val scope = CoroutineScope(Job() + StandardTestDispatcher(testScheduler))
        val factory = timedDataLoaderFactory(identityBatchLoader<Int>())
        val dataLoader = factory.constructNew(scope)

        scope.cancel()

        assertThat(runCatching { dataLoader.loadAsync(1) }.exceptionOrNull()?.message)
            .isEqualTo("TimedAutoDispatcherImpl is cancelled")
    }
}

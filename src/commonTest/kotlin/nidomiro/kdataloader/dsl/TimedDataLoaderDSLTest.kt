package nidomiro.kdataloader.dsl

import assertk.assertThat
import assertk.assertions.isEqualTo
import kotlinx.coroutines.Job
import nidomiro.kdataloader.BatchMode
import nidomiro.kdataloader.ExecutionResult
import nidomiro.kdataloader.identityBatchLoader
import nidomiro.kdataloader.runBlockingWithTimeout
import kotlin.test.Test

class TimedDataLoaderDSLTest {

    @Test
    fun timedDataLoader_honors_options() = runBlockingWithTimeout {
        val dataLoader = timedDataLoader(identityBatchLoader<Int>()) {
            configure {
                waitInterval = 5
                maxWaitInterval = 50
                maxBatchSize = 2
                cache { enabled = false; cacheExceptions = false }
                batchMode = BatchMode.LoadInBatch(1)
            }
        }
        dataLoader.cancel()

        assertThat(dataLoader.options.let {
            listOf(it.waitInterval, it.maxWaitInterval, it.maxBatchSize, it.cache, it.cacheExceptions, it.batchMode)
        }).isEqualTo(listOf(5L, 50L, 2, null, false, BatchMode.LoadInBatch(1)))
    }

    @Test
    fun timedDataLoader_without_configuration_uses_the_default_options() = runBlockingWithTimeout {
        val dataLoader = timedDataLoader(identityBatchLoader<Int>())
        dataLoader.cancel()

        assertThat(dataLoader.options.let { listOf(it.waitInterval, it.maxWaitInterval, it.maxBatchSize) })
            .isEqualTo(listOf(100L, 1_000L, null))
    }

    @Test
    fun timedDataLoader_dispatches_on_its_own_and_honors_primes() = runBlockingWithTimeout {
        val dataLoader = timedDataLoader({ keys: List<Int> -> keys.map { ExecutionResult.Success(it.toString()) } }) {
            configure { waitInterval = 10 }
            prime(1 to "primed")
        }

        val values = listOf(dataLoader.loadAsync(1).await(), dataLoader.loadAsync(2).await())
        dataLoader.cancel()

        assertThat(values).isEqualTo(listOf("primed", "2"))
    }

    @Test
    fun timedDataLoaderFactory_constructs_loaders_with_the_parent_job() = runBlockingWithTimeout {
        val parent = Job()
        val factory = timedDataLoaderFactory(identityBatchLoader<Int>(), parent)
        val dataLoader = factory.constructNew()

        parent.cancel()

        assertThat(runCatching { dataLoader.loadAsync(1) }.exceptionOrNull()?.message)
            .isEqualTo("TimedAutoDispatcherImpl is cancelled")
    }
}

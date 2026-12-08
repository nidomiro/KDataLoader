package nidomiro.kdataloader.factories

import assertk.assertThat
import assertk.assertions.isEqualTo
import kotlinx.coroutines.Job
import nidomiro.kdataloader.ExecutionResult
import nidomiro.kdataloader.TimedAutoDispatcherDataLoaderOptions
import nidomiro.kdataloader.identityBatchLoader
import nidomiro.kdataloader.runBlockingWithTimeout
import kotlin.test.Test

class TimedAutoDispatcherDataLoaderFactoryTest {

    @Test
    fun constructNew_calls_the_options_factory_once_per_loader() = runBlockingWithTimeout {
        var optionsCreated = 0
        val factory = TimedAutoDispatcherDataLoaderFactory(
            { optionsCreated++; TimedAutoDispatcherDataLoaderOptions<Int, Int>() },
            emptyMap(),
            identityBatchLoader(),
            null,
        )

        factory.constructNew().cancel()
        factory.constructNew().cancel()

        assertThat(optionsCreated).isEqualTo(2)
    }

    @Test
    fun constructed_loaders_are_primed_and_have_their_own_cache() = runBlockingWithTimeout {
        val loadCalls = mutableListOf<List<Int>>()
        val factory = TimedAutoDispatcherDataLoaderFactory(
            { TimedAutoDispatcherDataLoaderOptions<Int, Int>(waitInterval = 10) },
            mapOf(1 to ExecutionResult.Success(-1)),
            identityBatchLoader(loadCalls),
            null,
        )
        val loader1 = factory.constructNew()
        val loader2 = factory.constructNew()

        val values = listOf(loader1.loadAsync(1).await(), loader1.loadAsync(2).await(), loader2.loadAsync(2).await())
        loader1.cancel()
        loader2.cancel()

        assertThat(values to loadCalls).isEqualTo(listOf(-1, 2, 2) to listOf(listOf(2), listOf(2)))
    }

    @Test
    fun cancelling_the_parent_cancels_every_constructed_loader() = runBlockingWithTimeout {
        val parent = Job()
        val factory = TimedAutoDispatcherDataLoaderFactory(
            { TimedAutoDispatcherDataLoaderOptions<Int, Int>() },
            emptyMap(),
            identityBatchLoader(),
            parent,
        )
        val loaders = listOf(factory.constructNew(), factory.constructNew())

        parent.cancel()

        assertThat(loaders.map { runCatching { it.loadAsync(1) }.exceptionOrNull()?.message })
            .isEqualTo(listOf("TimedAutoDispatcherImpl is cancelled", "TimedAutoDispatcherImpl is cancelled"))
    }
}

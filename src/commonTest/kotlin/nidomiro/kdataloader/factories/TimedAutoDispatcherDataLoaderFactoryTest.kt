package nidomiro.kdataloader.factories

import assertk.assertThat
import assertk.assertions.isEqualTo
import kotlin.test.Test
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancel
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.currentTime
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.withTimeout
import nidomiro.kdataloader.ExecutionResult
import nidomiro.kdataloader.TimedAutoDispatcherDataLoaderOptions
import nidomiro.kdataloader.identityBatchLoader

class TimedAutoDispatcherDataLoaderFactoryTest {

    // The per-request pattern of the README: a loader in the request's coroutineScope, cancelled in
    // finally
    @OptIn(ExperimentalCoroutinesApi::class) // currentTime
    @Test
    fun a_request_scope_returns_once_its_loader_is_cancelled() = runTest {
        val factory =
            TimedAutoDispatcherDataLoaderFactory(
                { TimedAutoDispatcherDataLoaderOptions<Int, Int>() },
                emptyMap(),
                identityBatchLoader(),
            )

        // virtual time: a request that never returns fails with a timeout instead of hanging the
        // test
        val value =
            withTimeout(10_000) {
                coroutineScope {
                    val dataLoader = factory.constructNew(this)
                    try {
                        dataLoader.loadAsync(1).await()
                    } finally {
                        dataLoader.cancel()
                    }
                }
            }

        assertThat(value to currentTime).isEqualTo(1 to 100L)
    }

    @Test
    fun constructNew_calls_the_options_factory_once_per_loader() = runTest {
        var optionsCreated = 0
        val factory =
            TimedAutoDispatcherDataLoaderFactory(
                {
                    optionsCreated++
                    TimedAutoDispatcherDataLoaderOptions<Int, Int>()
                },
                emptyMap(),
                identityBatchLoader(),
            )

        factory.constructNew(backgroundScope)
        factory.constructNew(backgroundScope)

        assertThat(optionsCreated).isEqualTo(2)
    }

    @Test
    fun constructed_loaders_are_primed_and_have_their_own_cache() = runTest {
        val loadCalls = mutableListOf<List<Int>>()
        val factory =
            TimedAutoDispatcherDataLoaderFactory(
                { TimedAutoDispatcherDataLoaderOptions<Int, Int>() },
                mapOf(1 to ExecutionResult.Success(-1)),
                identityBatchLoader(loadCalls),
            )
        val loader1 = factory.constructNew(backgroundScope)
        val loader2 = factory.constructNew(backgroundScope)

        val values =
            listOf(
                loader1.loadAsync(1).await(),
                loader1.loadAsync(2).await(),
                loader2.loadAsync(2).await(),
            )

        assertThat(values to loadCalls).isEqualTo(listOf(-1, 2, 2) to listOf(listOf(2), listOf(2)))
    }

    @Test
    fun each_loader_runs_in_the_scope_passed_to_constructNew() = runTest {
        val request1 = CoroutineScope(Job() + StandardTestDispatcher(testScheduler))
        val request2 = CoroutineScope(Job() + StandardTestDispatcher(testScheduler))
        val factory =
            TimedAutoDispatcherDataLoaderFactory(
                { TimedAutoDispatcherDataLoaderOptions<Int, Int>() },
                emptyMap(),
                identityBatchLoader(),
            )
        val loader1 = factory.constructNew(request1)
        val loader2 = factory.constructNew(request2)

        request1.cancel()

        val results =
            listOf(loader1, loader2).map { loader ->
                runCatching { loader.loadAsync(1).await() }.fold({ it.toString() }, { it.message })
            }
        assertThat(results).isEqualTo(listOf("TimedAutoDispatcherImpl is cancelled", "1"))
        request2.cancel()
    }
}

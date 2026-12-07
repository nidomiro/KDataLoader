package nidomiro.kdataloader


import assertk.assertThat
import assertk.assertions.isEqualTo
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlin.test.Test

class DataLoaderParallelTest {

    @Test
    fun test_calling_dispatch_in_parallel() = runBlockingWithTimeout {
        val loadCalls = mutableListOf<List<Int>>()
        val dataLoader = SimpleDataLoaderImpl(
            DataLoaderOptions(cache = null),
            identityBatchLoader(loadCalls)
        )

        val elementCount = 100

        (1..elementCount).forEach {
            @Suppress("DeferredResultUnused")
            dataLoader.loadAsync(it)
        }

        val job1 = launch(Dispatchers.Default) {
            log("Job1 Start")
            dataLoader.dispatch()
            dataLoader.dispatch()
            log("Job1 End")
        }
        val job2 = launch(Dispatchers.Default) {
            log("Job2 Start")
            dataLoader.dispatch()
            dataLoader.dispatch()
            log("Job2 End")
        }

        job1.join()
        job2.join()

        assertThat(loadCalls.size).isEqualTo(1)
        assertThat(loadCalls[0].size).isEqualTo(elementCount)
    }
}
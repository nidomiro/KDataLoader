package nidomiro.kdataloader

import kotlinx.coroutines.*
import kotlinx.coroutines.channels.*
import nidomiro.kdataloader.statistics.SimpleStatisticsCollector
import kotlin.coroutines.CoroutineContext
import kotlin.coroutines.EmptyCoroutineContext

class TimedAutoDispatcherImpl<K, R> internal constructor(
    options: TimedAutoDispatcherDataLoaderOptions<K, R>,
    batchLoader: BatchLoader<K, R>,
    parent: Job?,
    // Runs the wait-and-dispatch coroutines; tests pass a TestDispatcher to use virtual time
    dispatcher: CoroutineContext,
) : SimpleDataLoaderImpl<K, R>(options, SimpleStatisticsCollector(), batchLoader), CoroutineScope {

    constructor(
        options: TimedAutoDispatcherDataLoaderOptions<K, R>,
        batchLoader: BatchLoader<K, R>,
        parent: Job? = null,
    ) : this(options, batchLoader, parent, EmptyCoroutineContext)

    // Conflated + trySend: signalling never suspends, so a cancelled loader can neither hang nor throw here
    private val autoChannel = Channel<Unit>(Channel.CONFLATED)
    override val coroutineContext = Job(parent)

    init {
        val scope = CoroutineScope(coroutineContext + dispatcher)
        scope.launch {
            var timer: Job? = null
            for (msg in autoChannel) {
                // only the pending wait is restarted; a dispatch that already started must run to completion
                timer?.cancel()
                timer = launch {
                    delay(options.waitInterval)
                    scope.launch { dispatch() }
                }
            }
        }
    }

    suspend fun cancel() {
        coroutineContext.cancel()
        autoChannel.close()
        dispatch()
    }

    private fun ensureActive() {
        check(coroutineContext.isActive) { "TimedAutoDispatcherImpl is cancelled" }
    }

    private fun rearmTimer() {
        autoChannel.trySend(Unit)
    }

    override suspend fun loadAsync(key: K): Deferred<R> {
        ensureActive()
        return super.loadAsync(key).also { rearmTimer() }
    }

    override suspend fun loadManyAsync(vararg keys: K): Deferred<List<R>> {
        ensureActive()
        return super.loadManyAsync(*keys).also { rearmTimer() }
    }

    override suspend fun clear(key: K) {
        super.clear(key).also { rearmTimer() }
    }

    override suspend fun clearAll() {
        super.clearAll().also { rearmTimer() }
    }

    override suspend fun prime(key: K, value: R) {
        super.prime(key, value).also { rearmTimer() }
    }

    override suspend fun prime(key: K, value: Throwable) {
        super.prime(key, value).also { rearmTimer() }
    }

}

package nidomiro.kdataloader

import kotlinx.coroutines.*
import kotlinx.coroutines.channels.*
import nidomiro.kdataloader.statistics.SimpleStatisticsCollector
import nidomiro.kdataloader.statistics.StatisticsCollector

/**
 * [TimedDataLoader] on top of [SimpleDataLoaderImpl]. Its timers and dispatches run in [scope] (its
 * job and dispatcher).
 */
internal class TimedAutoDispatcherImpl<K, R>(
    override val options: TimedAutoDispatcherDataLoaderOptions<K, R>,
    batchLoader: BatchLoader<K, R>,
    scope: CoroutineScope,
    statisticsCollector: StatisticsCollector = SimpleStatisticsCollector(),
) : SimpleDataLoaderImpl<K, R>(options, statisticsCollector, batchLoader), TimedDataLoader<K, R> {

    private sealed interface Signal {
        data object LoadQueued : Signal

        data object CacheHit : Signal

        data object BatchFull : Signal

        class Elapsed(val generation: Int) : Signal
    }

    // Unlimited + trySend: signalling never suspends, so a cancelled loader can neither hang nor
    // throw here
    private val signals = Channel<Signal>(Channel.UNLIMITED)
    // Child of the scope's job: cancelling the scope cancels the loader, cancel() leaves the scope
    // running
    private val job = Job(scope.coroutineContext[Job])

    init {
        val loaderScope = CoroutineScope(scope.coroutineContext + job)
        loaderScope.launch {
            // All timer state lives in this loop; the timers only send signals back to it.
            // Every dispatch starts a new generation, so a timer of an earlier generation cannot
            // dispatch again.
            var generation = 0
            var waitTimer: Job? = null
            var maxWaitTimer: Job? = null

            fun elapseAfter(millis: Long): Job {
                val timerGeneration = generation
                return launch {
                    delay(millis)
                    signals.trySend(Signal.Elapsed(timerGeneration))
                }
            }

            for (signal in signals) {
                val dispatchNow =
                    when (signal) {
                        Signal.LoadQueued -> {
                            waitTimer?.cancel()
                            waitTimer = elapseAfter(options.waitInterval)
                            if (maxWaitTimer == null) {
                                maxWaitTimer = options.maxWaitInterval?.let { elapseAfter(it) }
                            }
                            false
                        }

                        // A cache hit shows that the callers are still loading: it keeps a running
                        // wait going, but starts
                        // none (nothing is queued) and leaves maxWaitInterval alone, so hits cannot
                        // postpone a dispatch forever
                        Signal.CacheHit -> {
                            waitTimer?.let {
                                it.cancel()
                                waitTimer = elapseAfter(options.waitInterval)
                            }
                            false
                        }

                        Signal.BatchFull -> true
                        is Signal.Elapsed -> signal.generation == generation
                    }
                if (dispatchNow) {
                    generation++
                    waitTimer?.cancel()
                    maxWaitTimer?.cancel()
                    waitTimer = null
                    maxWaitTimer = null
                    // Outside of this loop: a dispatch that already started must run to completion
                    loaderScope.launch { dispatch() }
                }
            }
        }
    }

    override suspend fun cancel() {
        job.cancel()
        signals.close()
        dispatch()
    }

    private fun ensureActive() {
        check(job.isActive) { "TimedDataLoader is cancelled" }
    }

    override fun onLoadQueued(pendingLoads: Int) {
        // == instead of >=: the count passes maxBatchSize once per dispatch, so it triggers exactly
        // one dispatch
        signals.trySend(
            if (pendingLoads == options.maxBatchSize) Signal.BatchFull else Signal.LoadQueued,
        )
    }

    override fun onCacheHit() {
        signals.trySend(Signal.CacheHit)
    }

    override suspend fun loadAsync(key: K): Deferred<R> {
        ensureActive()
        return super.loadAsync(key)
    }

    override suspend fun loadManyAsync(vararg keys: K): Deferred<List<R>> {
        ensureActive()
        return super.loadManyAsync(*keys)
    }
}

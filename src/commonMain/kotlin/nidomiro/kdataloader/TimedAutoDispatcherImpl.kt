package nidomiro.kdataloader

import kotlinx.coroutines.*
import kotlinx.coroutines.channels.*
import nidomiro.kdataloader.statistics.SimpleStatisticsCollector
import nidomiro.kdataloader.statistics.StatisticsCollector
import kotlin.coroutines.CoroutineContext
import kotlin.coroutines.EmptyCoroutineContext

/**
 * A [DataLoader] that dispatches on its own, see [TimedAutoDispatcherDataLoaderOptions] for when.
 * Call [cancel] (or cancel `parent`) when it is not needed anymore.
 */
public class TimedAutoDispatcherImpl<K, R> internal constructor(
    override val options: TimedAutoDispatcherDataLoaderOptions<K, R>,
    batchLoader: BatchLoader<K, R>,
    parent: Job?,
    // Runs the timers and dispatches; tests pass a TestDispatcher to use virtual time
    dispatcher: CoroutineContext,
    statisticsCollector: StatisticsCollector = SimpleStatisticsCollector(),
) : SimpleDataLoaderImpl<K, R>(options, statisticsCollector, batchLoader), CoroutineScope {

    public constructor(
        options: TimedAutoDispatcherDataLoaderOptions<K, R>,
        batchLoader: BatchLoader<K, R>,
        parent: Job? = null,
        statisticsCollector: StatisticsCollector = SimpleStatisticsCollector(),
    ) : this(options, batchLoader, parent, EmptyCoroutineContext, statisticsCollector)

    private sealed interface Signal {
        data object LoadQueued : Signal
        data object BatchFull : Signal
        class Elapsed(val generation: Int) : Signal
    }

    // Unlimited + trySend: signalling never suspends, so a cancelled loader can neither hang nor throw here
    private val signals = Channel<Signal>(Channel.UNLIMITED)
    override val coroutineContext: CoroutineContext = Job(parent)

    init {
        val scope = CoroutineScope(coroutineContext + dispatcher)
        scope.launch {
            // All timer state lives in this loop; the timers only send signals back to it.
            // Every dispatch starts a new generation, so a timer of an earlier generation cannot dispatch again.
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
                val dispatchNow = when (signal) {
                    Signal.LoadQueued -> {
                        waitTimer?.cancel()
                        waitTimer = elapseAfter(options.waitInterval)
                        if (maxWaitTimer == null) maxWaitTimer = options.maxWaitInterval?.let { elapseAfter(it) }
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
                    scope.launch { dispatch() }
                }
            }
        }
    }

    /**
     * Stops the timers and dispatches the loads queued so far; afterwards new loads fail.
     */
    public suspend fun cancel() {
        coroutineContext.cancel()
        signals.close()
        dispatch()
    }

    private fun ensureActive() {
        check(coroutineContext.isActive) { "TimedAutoDispatcherImpl is cancelled" }
    }

    override fun onLoadQueued(pendingLoads: Int) {
        // == instead of >=: the count passes maxBatchSize once per dispatch, so it triggers exactly one dispatch
        signals.trySend(if (pendingLoads == options.maxBatchSize) Signal.BatchFull else Signal.LoadQueued)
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

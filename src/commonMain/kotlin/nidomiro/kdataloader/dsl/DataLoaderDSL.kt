package nidomiro.kdataloader.dsl

import kotlin.jvm.JvmName
import kotlinx.coroutines.CoroutineScope
import nidomiro.kdataloader.BatchLoader
import nidomiro.kdataloader.DataLoader
import nidomiro.kdataloader.ExecutionResult
import nidomiro.kdataloader.TimedAutoDispatcherImpl
import nidomiro.kdataloader.factories.SimpleDataLoaderFactory
import nidomiro.kdataloader.factories.TimedAutoDispatcherDataLoaderFactory
import nidomiro.kdataloader.prime
import nidomiro.kdataloader.statistics.SimpleStatisticsCollector
import nidomiro.kdataloader.statistics.StatisticsCollector

/**
 * The configuration shared by [DataLoaderDSL] and [TimedDataLoaderDSL]; [O] is the options DSL of
 * [configure].
 */
public abstract class BaseDataLoaderDSL<K, R, O : DataLoaderOptionsDSL<K, R>>
internal constructor() {

    private val optionsBlocks = mutableListOf<O.() -> Unit>()
    internal val cachePrimes = mutableMapOf<K, ExecutionResult<R>>()
    internal var statisticsCollectorFactory: () -> StatisticsCollector = {
        SimpleStatisticsCollector()
    }

    /**
     * Lets you configure the [DataLoader]; multiple blocks are applied in the order they were added
     */
    public fun configure(block: O.() -> Unit) {
        optionsBlocks += block
    }

    /**
     * Primes the cache with the given value(s), if you have duplicate keys, the last one counts
     * (includes [prime] with [Throwable])
     */
    public fun prime(vararg pairs: Pair<K, R>) {
        pairs.forEach { pair ->
            cachePrimes[pair.first] = ExecutionResult.Success(pair.second)
        }
    }

    /**
     * Primes the cache with the given value(s), if you have duplicate keys, the last one counts
     * (includes [prime] with [R])
     */
    @JvmName("primeError")
    public fun prime(vararg pairs: Pair<K, Throwable>) {
        pairs.forEach { pair ->
            cachePrimes[pair.first] = ExecutionResult.Failure(pair.second)
        }
    }

    /**
     * The statistics collector (default: [SimpleStatisticsCollector]); [factory] is called once per
     * [DataLoader]
     */
    public fun statisticsCollector(factory: () -> StatisticsCollector) {
        statisticsCollectorFactory = factory
    }

    internal fun O.applyConfiguration(): O = apply { optionsBlocks.forEach { it() } }
}

public class DataLoaderDSL<K, R>
internal constructor(
    private val batchLoader: BatchLoader<K, R>,
) : BaseDataLoaderDSL<K, R, DataLoaderOptionsDSL<K, R>>() {

    internal fun toDataLoaderFactory(): SimpleDataLoaderFactory<K, R> =
        SimpleDataLoaderFactory(
            { DataLoaderOptionsDSL<K, R>().applyConfiguration().toDataLoaderOptions() },
            cachePrimes.toMap(),
            batchLoader,
            statisticsCollectorFactory,
        )
}

public class TimedDataLoaderDSL<K, R>
internal constructor(
    private val batchLoader: BatchLoader<K, R>,
) : BaseDataLoaderDSL<K, R, TimedDataLoaderOptionsDSL<K, R>>() {

    internal fun toDataLoaderFactory() =
        TimedAutoDispatcherDataLoaderFactory(
            {
                TimedDataLoaderOptionsDSL<K, R>()
                    .applyConfiguration()
                    .toTimedAutoDispatcherDataLoaderOptions()
            },
            cachePrimes.toMap(),
            batchLoader,
            statisticsCollectorFactory,
        )
}

public suspend fun <K, R> dataLoader(
    batchLoader: BatchLoader<K, R>,
    block: (DataLoaderDSL<K, R>.() -> Unit)? = null,
): DataLoader<K, R> {
    return dataLoaderFactory(batchLoader, block).constructNew()
}

public fun <K, R> dataLoaderFactory(
    batchLoader: BatchLoader<K, R>,
    block: (DataLoaderDSL<K, R>.() -> Unit)? = null,
): SimpleDataLoaderFactory<K, R> {
    val dataLoaderDSL = DataLoaderDSL(batchLoader)
    block?.let { dataLoaderDSL.apply(it) }
    return dataLoaderDSL.toDataLoaderFactory()
}

/**
 * Creates a [DataLoader] that dispatches on its own, see [TimedDataLoaderOptionsDSL]. It runs in
 * [scope] (its job and dispatcher) until [scope] or the loader ([TimedAutoDispatcherImpl.cancel])
 * is cancelled; in tests, pass `backgroundScope` of `runTest` to run on virtual time.
 */
public suspend fun <K, R> timedDataLoader(
    batchLoader: BatchLoader<K, R>,
    scope: CoroutineScope,
    block: (TimedDataLoaderDSL<K, R>.() -> Unit)? = null,
): TimedAutoDispatcherImpl<K, R> {
    return timedDataLoaderFactory(batchLoader, block).constructNew(scope)
}

/**
 * Creates a factory for [timedDataLoader]s; each loader runs in the scope passed to
 * [TimedAutoDispatcherDataLoaderFactory.constructNew], e.g. the scope of one request.
 */
public fun <K, R> timedDataLoaderFactory(
    batchLoader: BatchLoader<K, R>,
    block: (TimedDataLoaderDSL<K, R>.() -> Unit)? = null,
): TimedAutoDispatcherDataLoaderFactory<K, R> {
    val dataLoaderDSL = TimedDataLoaderDSL(batchLoader)
    block?.let { dataLoaderDSL.apply(it) }
    return dataLoaderDSL.toDataLoaderFactory()
}

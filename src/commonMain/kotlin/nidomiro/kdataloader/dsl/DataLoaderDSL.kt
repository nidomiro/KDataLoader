package nidomiro.kdataloader.dsl

import kotlinx.coroutines.Job
import nidomiro.kdataloader.BatchLoader
import nidomiro.kdataloader.DataLoader
import nidomiro.kdataloader.ExecutionResult
import nidomiro.kdataloader.TimedAutoDispatcherImpl
import nidomiro.kdataloader.factories.DataLoaderFactory
import nidomiro.kdataloader.factories.SimpleDataLoaderFactory
import nidomiro.kdataloader.factories.TimedAutoDispatcherDataLoaderFactory
import nidomiro.kdataloader.prime
import nidomiro.kdataloader.statistics.SimpleStatisticsCollector
import nidomiro.kdataloader.statistics.StatisticsCollector
import kotlin.jvm.JvmName

/**
 * The configuration shared by [DataLoaderDSL] and [TimedDataLoaderDSL]; [O] is the options DSL of [configure].
 */
abstract class BaseDataLoaderDSL<K, R, O : DataLoaderOptionsDSL<K, R>> {

    private val optionsBlocks = mutableListOf<O.() -> Unit>()
    internal val cachePrimes = mutableMapOf<K, ExecutionResult<R>>()
    internal var statisticsCollectorFactory: () -> StatisticsCollector = { SimpleStatisticsCollector() }

    /**
     * Lets you configure the [DataLoader]; multiple blocks are applied in the order they were added
     */
    fun configure(block: O.() -> Unit) {
        optionsBlocks += block
    }

    /**
     * Primes the cache with the given value(s), if you have duplicate keys, the last one counts (includes [prime] with [Throwable])
     */
    fun prime(vararg pairs: Pair<K, R>) {
        pairs.forEach { pair ->
            cachePrimes[pair.first] = ExecutionResult.Success(pair.second)
        }
    }

    /**
     * Primes the cache with the given value(s), if you have duplicate keys, the last one counts (includes [prime] with [R])
     */
    @JvmName("primeError")
    fun prime(vararg pairs: Pair<K, Throwable>) {
        pairs.forEach { pair ->
            cachePrimes[pair.first] = ExecutionResult.Failure(pair.second)
        }
    }

    /**
     * The statistics collector (default: [SimpleStatisticsCollector]); [factory] is called once per [DataLoader]
     */
    fun statisticsCollector(factory: () -> StatisticsCollector) {
        statisticsCollectorFactory = factory
    }

    internal fun O.applyConfiguration(): O = apply { optionsBlocks.forEach { it() } }
}

class DataLoaderDSL<K, R>(
    private val batchLoader: BatchLoader<K, R>
) : BaseDataLoaderDSL<K, R, DataLoaderOptionsDSL<K, R>>() {

    internal fun toDataLoaderFactory(): DataLoaderFactory<K, R> = SimpleDataLoaderFactory(
        { DataLoaderOptionsDSL<K, R>().applyConfiguration().toDataLoaderOptions() },
        cachePrimes.toMap(),
        batchLoader,
        statisticsCollectorFactory,
    )
}

class TimedDataLoaderDSL<K, R>(
    private val batchLoader: BatchLoader<K, R>,
    private val parent: Job?,
) : BaseDataLoaderDSL<K, R, TimedDataLoaderOptionsDSL<K, R>>() {

    internal fun toDataLoaderFactory() = TimedAutoDispatcherDataLoaderFactory(
        { TimedDataLoaderOptionsDSL<K, R>().applyConfiguration().toTimedAutoDispatcherDataLoaderOptions() },
        cachePrimes.toMap(),
        batchLoader,
        parent,
        statisticsCollectorFactory,
    )
}


suspend fun <K, R> dataLoader(
    batchLoader: BatchLoader<K, R>,
    block: (DataLoaderDSL<K, R>.() -> Unit)? = null
): DataLoader<K, R> {
    return dataLoaderFactory(batchLoader, block).constructNew()
}

fun <K, R> dataLoaderFactory(
    batchLoader: BatchLoader<K, R>,
    block: (DataLoaderDSL<K, R>.() -> Unit)? = null
): DataLoaderFactory<K, R> {
    val dataLoaderDSL = DataLoaderDSL(batchLoader)
    block?.let { dataLoaderDSL.apply(it) }
    return dataLoaderDSL.toDataLoaderFactory()
}

/**
 * Creates a [DataLoader] that dispatches on its own, see [TimedDataLoaderOptionsDSL];
 * call [TimedAutoDispatcherImpl.cancel] (or cancel [parent]) when it is not needed anymore.
 */
suspend fun <K, R> timedDataLoader(
    batchLoader: BatchLoader<K, R>,
    parent: Job? = null,
    block: (TimedDataLoaderDSL<K, R>.() -> Unit)? = null
): TimedAutoDispatcherImpl<K, R> {
    return timedDataLoaderFactory(batchLoader, parent, block).constructNew()
}

/**
 * Creates a factory for [timedDataLoader]s; every loader it constructs has [parent] as parent job.
 */
fun <K, R> timedDataLoaderFactory(
    batchLoader: BatchLoader<K, R>,
    parent: Job? = null,
    block: (TimedDataLoaderDSL<K, R>.() -> Unit)? = null
): TimedAutoDispatcherDataLoaderFactory<K, R> {
    val dataLoaderDSL = TimedDataLoaderDSL(batchLoader, parent)
    block?.let { dataLoaderDSL.apply(it) }
    return dataLoaderDSL.toDataLoaderFactory()
}

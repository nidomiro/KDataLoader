package nidomiro.kdataloader.factories

import kotlinx.coroutines.CoroutineScope
import nidomiro.kdataloader.BatchLoader
import nidomiro.kdataloader.ExecutionResult
import nidomiro.kdataloader.TimedAutoDispatcherDataLoaderOptions
import nidomiro.kdataloader.TimedAutoDispatcherImpl
import nidomiro.kdataloader.TimedDataLoader
import nidomiro.kdataloader.statistics.SimpleStatisticsCollector
import nidomiro.kdataloader.statistics.StatisticsCollector

/**
 * Creates [TimedDataLoader]s; [optionsFactory] and [statisticsCollectorFactory] are called once per
 * loader.
 */
public class TimedAutoDispatcherDataLoaderFactory<K, R>(
    private val optionsFactory: () -> TimedAutoDispatcherDataLoaderOptions<K, R>,
    cachePrimes: Map<K, ExecutionResult<R>>,
    private val batchLoader: BatchLoader<K, R>,
    private val statisticsCollectorFactory: () -> StatisticsCollector = {
        SimpleStatisticsCollector()
    },
) : DataLoaderFactory<K, R>(cachePrimes) {

    /**
     * Creates a loader that runs in [scope], e.g. the scope of one request; see [TimedDataLoader]
     * for how [scope] and the loader's lifecycle relate.
     */
    public suspend fun constructNew(scope: CoroutineScope): TimedDataLoader<K, R> =
        TimedAutoDispatcherImpl(optionsFactory(), batchLoader, scope, statisticsCollectorFactory())
            .withPrimes()
}

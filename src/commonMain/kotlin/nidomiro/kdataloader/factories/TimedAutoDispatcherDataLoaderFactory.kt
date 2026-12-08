package nidomiro.kdataloader.factories

import kotlinx.coroutines.Job
import nidomiro.kdataloader.BatchLoader
import nidomiro.kdataloader.ExecutionResult
import nidomiro.kdataloader.TimedAutoDispatcherDataLoaderOptions
import nidomiro.kdataloader.TimedAutoDispatcherImpl
import nidomiro.kdataloader.statistics.SimpleStatisticsCollector
import nidomiro.kdataloader.statistics.StatisticsCollector

/**
 * Creates [TimedAutoDispatcherImpl]s with [parent] as parent job;
 * [optionsFactory] and [statisticsCollectorFactory] are called once per loader.
 */
public class TimedAutoDispatcherDataLoaderFactory<K, R>(
    private val optionsFactory: () -> TimedAutoDispatcherDataLoaderOptions<K, R>,
    cachePrimes: Map<K, ExecutionResult<R>>,
    private val batchLoader: BatchLoader<K, R>,
    private val parent: Job?,
    private val statisticsCollectorFactory: () -> StatisticsCollector = { SimpleStatisticsCollector() },
) : DataLoaderFactory<K, R>(cachePrimes) {

    override suspend fun constructNew(): TimedAutoDispatcherImpl<K, R> =
        TimedAutoDispatcherImpl(optionsFactory(), batchLoader, parent, statisticsCollectorFactory()).withPrimes()
}

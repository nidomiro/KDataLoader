package nidomiro.kdataloader.factories

import nidomiro.kdataloader.BatchLoader
import nidomiro.kdataloader.DataLoader
import nidomiro.kdataloader.DataLoaderOptions
import nidomiro.kdataloader.ExecutionResult
import nidomiro.kdataloader.SimpleDataLoaderImpl
import nidomiro.kdataloader.statistics.SimpleStatisticsCollector
import nidomiro.kdataloader.statistics.StatisticsCollector

/**
 * Creates [DataLoader]s; [optionsFactory] and [statisticsCollectorFactory] are called once per
 * loader.
 */
public class SimpleDataLoaderFactory<K, R>(
    private val optionsFactory: () -> DataLoaderOptions<K, R>,
    cachePrimes: Map<K, ExecutionResult<R>>,
    private val batchLoader: BatchLoader<K, R>,
    private val statisticsCollectorFactory: () -> StatisticsCollector = {
        SimpleStatisticsCollector()
    },
) : DataLoaderFactory<K, R>(cachePrimes) {

    public suspend fun constructNew(): DataLoader<K, R> =
        SimpleDataLoaderImpl(optionsFactory(), statisticsCollectorFactory(), batchLoader)
            .withPrimes()
}

@file:Suppress("MemberVisibilityCanBePrivate")

package nidomiro.kdataloader.dsl

import nidomiro.kdataloader.BatchMode
import nidomiro.kdataloader.DEFAULT_MAX_WAIT_INTERVAL
import nidomiro.kdataloader.DEFAULT_WAIT_INTERVAL
import nidomiro.kdataloader.DataLoaderOptions
import nidomiro.kdataloader.TimedAutoDispatcherDataLoaderOptions

open class DataLoaderOptionsDSL<K, R> {

    internal val cacheDefinitionDSL = CacheDefinitionDSL<K, R>()

    /**
     * The mode of batching
     */
    var batchMode: BatchMode = BatchMode.LoadInBatch()

    /**
     * The cache implementation definition
     */
    fun cache(block: CacheDefinitionDSL<K, R>.() -> Unit) {
        cacheDefinitionDSL.block()
    }


    internal fun toDataLoaderOptions() = DataLoaderOptions(
        cache = cacheDefinitionDSL.createCache(),
        cacheExceptions = cacheDefinitionDSL.cacheExceptions,
        batchMode = batchMode
    )

}

class TimedDataLoaderOptionsDSL<K, R> : DataLoaderOptionsDSL<K, R>() {

    /**
     * See [TimedAutoDispatcherDataLoaderOptions.waitInterval]
     */
    var waitInterval: Long = DEFAULT_WAIT_INTERVAL

    /**
     * See [TimedAutoDispatcherDataLoaderOptions.maxWaitInterval]
     */
    var maxWaitInterval: Long? = DEFAULT_MAX_WAIT_INTERVAL

    /**
     * See [TimedAutoDispatcherDataLoaderOptions.maxBatchSize]
     */
    var maxBatchSize: Int? = null

    internal fun toTimedAutoDispatcherDataLoaderOptions() = TimedAutoDispatcherDataLoaderOptions(
        waitInterval = waitInterval,
        cache = cacheDefinitionDSL.createCache(),
        cacheExceptions = cacheDefinitionDSL.cacheExceptions,
        batchMode = batchMode,
        maxWaitInterval = maxWaitInterval,
        maxBatchSize = maxBatchSize,
    )
}

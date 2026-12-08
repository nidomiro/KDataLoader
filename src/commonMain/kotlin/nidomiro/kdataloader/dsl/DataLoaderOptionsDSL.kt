@file:Suppress("MemberVisibilityCanBePrivate")

package nidomiro.kdataloader.dsl

import nidomiro.kdataloader.BatchMode
import nidomiro.kdataloader.DEFAULT_MAX_WAIT_INTERVAL
import nidomiro.kdataloader.DEFAULT_WAIT_INTERVAL
import nidomiro.kdataloader.DataLoaderOptions
import nidomiro.kdataloader.TimedAutoDispatcherDataLoaderOptions

public open class DataLoaderOptionsDSL<K, R> internal constructor() {

    internal val cacheDefinitionDSL = CacheDefinitionDSL<K, R>()

    /**
     * The mode of batching
     */
    public var batchMode: BatchMode = BatchMode.LoadInBatch()

    /**
     * The cache implementation definition
     */
    public fun cache(block: CacheDefinitionDSL<K, R>.() -> Unit) {
        cacheDefinitionDSL.block()
    }


    internal fun toDataLoaderOptions() = DataLoaderOptions(
        cache = cacheDefinitionDSL.createCache(),
        cacheExceptions = cacheDefinitionDSL.cacheExceptions,
        batchMode = batchMode
    )

}

public class TimedDataLoaderOptionsDSL<K, R> internal constructor() : DataLoaderOptionsDSL<K, R>() {

    /**
     * See [TimedAutoDispatcherDataLoaderOptions.waitInterval]
     */
    public var waitInterval: Long = DEFAULT_WAIT_INTERVAL

    /**
     * See [TimedAutoDispatcherDataLoaderOptions.maxWaitInterval]
     */
    public var maxWaitInterval: Long? = DEFAULT_MAX_WAIT_INTERVAL

    /**
     * See [TimedAutoDispatcherDataLoaderOptions.maxBatchSize]
     */
    public var maxBatchSize: Int? = null

    internal fun toTimedAutoDispatcherDataLoaderOptions() = TimedAutoDispatcherDataLoaderOptions(
        waitInterval = waitInterval,
        cache = cacheDefinitionDSL.createCache(),
        cacheExceptions = cacheDefinitionDSL.cacheExceptions,
        batchMode = batchMode,
        maxWaitInterval = maxWaitInterval,
        maxBatchSize = maxBatchSize,
    )
}

package nidomiro.kdataloader.statistics

/**
 * Collects the statistics of a [nidomiro.kdataloader.DataLoader].
 * Implementations must be coroutine-safe: a data loader calls them from concurrent coroutines.
 */
interface StatisticsCollector {

    suspend fun incLoadAsyncMethodCalled()
    suspend fun incLoadManyAsyncMethodCalled()
    suspend fun incDispatchMethodCalled()
    suspend fun incClearMethodCalled()
    suspend fun incClearAllMethodCalled()
    suspend fun incPrimeMethodCalled()

    /**
     * Increment by the number of requested objects
     */
    suspend fun incObjectsRequested(objectCount: Long = 1)

    suspend fun incBatchCallsExecuted()

    suspend fun incCacheHitCount()

    /**
     * Returns an immutable copy of the statistics at the point of calling this method
     */
    suspend fun createStatisticsSnapshot(): DataLoaderStatistics
}

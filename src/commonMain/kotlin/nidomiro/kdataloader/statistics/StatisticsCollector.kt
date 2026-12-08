package nidomiro.kdataloader.statistics

/**
 * Collects the statistics of a [nidomiro.kdataloader.DataLoader].
 * Implementations must be coroutine-safe: a data loader calls them from concurrent coroutines.
 */
public interface StatisticsCollector {

    public suspend fun incLoadAsyncMethodCalled()
    public suspend fun incLoadManyAsyncMethodCalled()
    public suspend fun incDispatchMethodCalled()
    public suspend fun incClearMethodCalled()
    public suspend fun incClearAllMethodCalled()
    public suspend fun incPrimeMethodCalled()

    /**
     * Increment by the number of requested objects
     */
    public suspend fun incObjectsRequested(objectCount: Long = 1)

    public suspend fun incBatchCallsExecuted()

    public suspend fun incCacheHitCount()

    /**
     * Returns an immutable copy of the statistics at the point of calling this method
     */
    public suspend fun createStatisticsSnapshot(): DataLoaderStatistics
}

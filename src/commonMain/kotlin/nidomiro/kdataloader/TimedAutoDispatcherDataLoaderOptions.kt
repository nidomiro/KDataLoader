package nidomiro.kdataloader

internal const val DEFAULT_WAIT_INTERVAL = 100L
internal const val DEFAULT_MAX_WAIT_INTERVAL = 1_000L

public class TimedAutoDispatcherDataLoaderOptions<K, R>(
    /**
     * Dispatches once no load arrived for this many milliseconds: a load of a new key starts or
     * restarts the wait, a cache hit restarts a running wait (the callers are still loading) but
     * starts none
     */
    public val waitInterval: Long = DEFAULT_WAIT_INTERVAL,
    cache: Cache<K, R>? = CoroutineMapCache(),
    cacheExceptions: Boolean = true,
    batchMode: BatchMode = BatchMode.LoadInBatch(),
    /**
     * Dispatches at the latest this many milliseconds after the first load queued since the last
     * dispatch, even if new loads or cache hits keep restarting [waitInterval]; `null` waits for
     * [waitInterval] only
     */
    public val maxWaitInterval: Long? = DEFAULT_MAX_WAIT_INTERVAL,
    /**
     * Dispatches immediately once this many loads are queued; `null` disables it. Unlike
     * [BatchMode.LoadInBatch.batchSize], which splits one dispatch into several batch loader calls,
     * this triggers the dispatch
     */
    public val maxBatchSize: Int? = null,
) : DataLoaderOptions<K, R>(cache, cacheExceptions, batchMode) {
    init {
        require(waitInterval >= 0) { "waitInterval must not be negative, was $waitInterval" }
        require(maxWaitInterval == null || maxWaitInterval >= 0) {
            "maxWaitInterval must not be negative or null, was $maxWaitInterval"
        }
        require(maxBatchSize == null || maxBatchSize > 0) {
            "maxBatchSize must be greater than 0 or null, was $maxBatchSize"
        }
    }
}

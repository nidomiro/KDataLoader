package nidomiro.kdataloader

public open class DataLoaderOptions<K, R>(
    /**
     * The cache implementation
     */
    public val cache: Cache<K, R>? = CoroutineMapCache(),

    /**
     * Cache Exceptional States?
     */
    public val cacheExceptions: Boolean = true,

    /**
     * The batch-mode
     */
    public val batchMode: BatchMode = BatchMode.LoadInBatch()
)

package nidomiro.kdataloader

import kotlinx.coroutines.*
import nidomiro.kdataloader.statistics.SimpleStatisticsCollector
import nidomiro.kdataloader.statistics.StatisticsCollector

open class SimpleDataLoaderImpl<K, R>(
    override val options: DataLoaderOptions<K, R>,
    private val statisticsCollector: StatisticsCollector,
    private val batchLoader: BatchLoader<K, R>
) : DataLoader<K, R> {
    constructor(options: DataLoaderOptions<K, R>, batchLoader: BatchLoader<K, R>) : this(
        options,
        SimpleStatisticsCollector(),
        batchLoader
    )

    constructor(batchLoader: BatchLoader<K, R>) : this(DataLoaderOptions(), batchLoader)

    private val dataLoaderScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    private val queue: LoaderQueue<K, R> = DefaultLoaderQueueImpl()

    @Suppress("DeferredResultUnused")
    override suspend fun loadAsync(key: K): Deferred<R> {
        statisticsCollector.incLoadAsyncMethodCalledAsync()
        statisticsCollector.incObjectsRequestedAsync()

        return internalLoadAsync(key)
    }

    @Suppress("DeferredResultUnused")
    private suspend fun internalLoadAsync(key: K): Deferred<R> {
        var created = false
        val block: suspend (key: K) -> CompletableDeferred<R> = {
            val newDeferred = CompletableDeferred<R>()
            queue.enqueue(key, newDeferred)
            created = true
            newDeferred
        }

        val deferred = if (options.cache != null) {
            options.cache!!.getOrCreate(key, block, { statisticsCollector.incCacheHitCountAsync() })
        } else {
            block(key)
        }

        // Dispatch outside of the cache lock: the batch loader may touch the cache (e.g. clear on failure).
        if (created && options.batchMode == BatchMode.LoadImmediately) {
            dispatch()
        }
        return deferred
    }

    @Suppress("DeferredResultUnused")
    override suspend fun loadManyAsync(vararg keys: K): Deferred<List<R>> {
        statisticsCollector.incLoadManyAsyncMethodCalledAsync()
        statisticsCollector.incObjectsRequestedAsync(keys.size.toLong())

        val deferreds = keys.map { internalLoadAsync(it) }

        return dataLoaderScope.async(Dispatchers.Default) {
            return@async deferreds.map { it.await() }
        }
    }

    @Suppress("DeferredResultUnused")
    override suspend fun dispatch() {
        statisticsCollector.incDispatchMethodCalledAsync()

        val allEntries = queue.getAllItemsAsList()
        val groups = if (options.cache != null) {
            allEntries
                .groupBy { it.key }
                .map { (key, entries) -> PendingLoad(key, entries.map { it.value }) }
        } else {
            allEntries.map { PendingLoad(it.key, listOf(it.value)) }
        }

        groups
            .batchIfNeeded(options.batchMode)
            .forEach {
                executeDispatchOnPendingLoads(it)
            }
    }

    private class PendingLoad<K, R>(val key: K, val deferreds: List<CompletableDeferred<R>>)

    private fun List<PendingLoad<K, R>>.batchIfNeeded(batchMode: BatchMode) =
        if (batchMode is BatchMode.LoadInBatch && batchMode.batchSize != null) {
            this.chunked(batchMode.batchSize)
        } else {
            listOf(this)
        }

    private suspend fun executeDispatchOnPendingLoads(pendingLoads: List<PendingLoad<K, R>>) {
        val keys = pendingLoads.map { it.key }
        if (keys.isNotEmpty()) {
            executeBatchLoader(keys, pendingLoads)
        }
    }

    @Suppress("DeferredResultUnused")
    private suspend fun executeBatchLoader(
        keys: List<K>,
        pendingLoads: List<PendingLoad<K, R>>
    ) {
        statisticsCollector.incBatchCallsExecutedAsync()
        try {
            val results = batchLoader(keys)
            check(results.size == keys.size) {
                "Batch loader returned ${results.size} results for ${keys.size} keys; the result count must match the key count"
            }
            results.forEachIndexed { i, result ->
                handleSingleBatchLoaderResult(result, pendingLoads[i])
            }
        } catch (e: CancellationException) {
            // The dispatching coroutine was cancelled: the entries cannot be resolved anymore,
            // so cancel them (and drop them from the cache) and propagate the cancellation.
            withContext(NonCancellable) { handleCompleteBatchLoaderFailure(pendingLoads, e) }
            throw e
        } catch (e: Throwable) {
            handleCompleteBatchLoaderFailure(pendingLoads, e)
        }
    }

    private suspend fun handleSingleBatchLoaderResult(
        result: ExecutionResult<R>,
        pendingLoad: PendingLoad<K, R>
    ) {
        when (result) {
            is ExecutionResult.Success -> pendingLoad.deferreds.forEach { it.complete(result.value) }
            is ExecutionResult.Failure -> {
                if (!options.cacheExceptions) {
                    removeFromCache(pendingLoad)
                }
                pendingLoad.deferreds.forEach { it.completeExceptionally(result.throwable) }
            }

        }
    }

    private suspend fun handleCompleteBatchLoaderFailure(
        pendingLoads: List<PendingLoad<K, R>>,
        e: Throwable
    ) {
        pendingLoads.forEach { load ->
            removeFromCache(load)
            load.deferreds.forEach { it.completeExceptionally(e) }
        }
    }

    /**
     * Removes the failed entries from the cache before they are completed, so no new load can receive them.
     * Only removes the entries that are still the failed deferreds: a newer entry (e.g. a prime) stays.
     */
    private suspend fun removeFromCache(pendingLoad: PendingLoad<K, R>) {
        val cache = options.cache ?: return
        pendingLoad.deferreds.forEach { cache.remove(pendingLoad.key, it) }
    }

    @Suppress("DeferredResultUnused")
    override suspend fun clear(key: K) {
        statisticsCollector.incClearMethodCalledAsync()
        options.cache?.clear(key)
    }

    @Suppress("DeferredResultUnused")
    override suspend fun clearAll() {
        statisticsCollector.incClearAllMethodCalledAsync()
        options.cache?.clear()
    }

    @Suppress("DeferredResultUnused")
    override suspend fun prime(key: K, value: R) {
        statisticsCollector.incPrimeMethodCalledAsync()
        options.cache?.getOrCreate(key) {
            CompletableDeferred(value)
        }
    }

    @Suppress("DeferredResultUnused")
    override suspend fun prime(key: K, value: Throwable) {
        statisticsCollector.incPrimeMethodCalledAsync()
        if (!options.cacheExceptions) return
        options.cache?.getOrCreate(key) {
            CompletableDeferred<R>().apply {
                completeExceptionally(value)
            }
        }
    }

    override suspend fun createStatisticsSnapshot() = statisticsCollector.createStatisticsSnapshot()

}

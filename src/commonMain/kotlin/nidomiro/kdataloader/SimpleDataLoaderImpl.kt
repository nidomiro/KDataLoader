package nidomiro.kdataloader

import kotlinx.coroutines.*
import nidomiro.kdataloader.statistics.DataLoaderStatistics
import nidomiro.kdataloader.statistics.SimpleStatisticsCollector
import nidomiro.kdataloader.statistics.StatisticsCollector

/**
 * The [DataLoader] behind `dataLoader` and `dataLoaderFactory`; `open` for
 * [TimedAutoDispatcherImpl].
 */
internal open class SimpleDataLoaderImpl<K, R>(
    override val options: DataLoaderOptions<K, R>,
    private val statisticsCollector: StatisticsCollector,
    private val batchLoader: BatchLoader<K, R>,
) : DataLoader<K, R> {
    constructor(
        options: DataLoaderOptions<K, R>,
        batchLoader: BatchLoader<K, R>,
    ) : this(
        options,
        SimpleStatisticsCollector(),
        batchLoader,
    )

    constructor(batchLoader: BatchLoader<K, R>) : this(DataLoaderOptions(), batchLoader)

    private val queue: LoaderQueue<K, R> = DefaultLoaderQueueImpl()

    override suspend fun loadAsync(key: K): Deferred<R> {
        statisticsCollector.incLoadAsyncMethodCalled()
        statisticsCollector.incObjectsRequested()

        val load = internalLoadAsync(key)
        return if (options.cache != null) load.toCallerDeferred() else load
    }

    /** Returns the load of [key]; with the cache enabled it is shared by every caller of [key]. */
    private suspend fun internalLoadAsync(key: K): Deferred<R> {
        var pendingLoads: Int? = null
        val block: suspend (key: K) -> CompletableDeferred<R> = {
            val newDeferred = CompletableDeferred<R>()
            pendingLoads = queue.enqueue(key, newDeferred)
            newDeferred
        }

        val deferred =
            if (options.cache != null) {
                options.cache!!.getOrCreate(key, block, { statisticsCollector.incCacheHitCount() })
            } else {
                block(key)
            }

        // Outside of the cache lock: the batch loader may touch the cache (e.g. clear on failure).
        val queued = pendingLoads
        if (queued != null) {
            onLoadQueued(queued)
            if (options.batchMode == BatchMode.LoadImmediately) {
                dispatch()
            }
        } else if (options.cache != null) {
            onCacheHit()
        }
        return deferred
    }

    /**
     * Called after a load was queued for the next dispatch (not for cache hits); [pendingLoads] is
     * the number of queued loads, including this one.
     */
    internal open fun onLoadQueued(pendingLoads: Int) {}

    /** Called after a load was answered from the cache, i.e. nothing was queued. */
    internal open fun onCacheHit() {}

    override suspend fun loadManyAsync(vararg keys: K): Deferred<List<R>> {
        statisticsCollector.incLoadManyAsyncMethodCalled()
        statisticsCollector.incObjectsRequested(keys.size.toLong())

        return keys.map { internalLoadAsync(it) }.combine()
    }

    override suspend fun dispatch() {
        statisticsCollector.incDispatchMethodCalled()

        val allEntries = queue.getAllItemsAsList()
        val groups =
            if (options.cache != null) {
                allEntries
                    .groupBy { it.key }
                    .map { (key, entries) -> PendingLoad(key, entries.map { it.value }) }
            } else {
                allEntries.map { PendingLoad(it.key, listOf(it.value)) }
            }

        groups.batchIfNeeded(options.batchMode).forEach {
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

    private suspend fun executeBatchLoader(
        keys: List<K>,
        pendingLoads: List<PendingLoad<K, R>>,
    ) {
        statisticsCollector.incBatchCallsExecuted()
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
        pendingLoad: PendingLoad<K, R>,
    ) {
        when (result) {
            is ExecutionResult.Success ->
                pendingLoad.deferreds.forEach { it.complete(result.value) }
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
        e: Throwable,
    ) {
        pendingLoads.forEach { load ->
            removeFromCache(load)
            load.deferreds.forEach { it.completeExceptionally(e) }
        }
    }

    /**
     * Removes the failed entries from the cache before they are completed, so no new load can
     * receive them. Only removes the entries that are still the failed deferreds: a newer entry
     * (e.g. a prime) stays.
     */
    private suspend fun removeFromCache(pendingLoad: PendingLoad<K, R>) {
        val cache = options.cache ?: return
        pendingLoad.deferreds.forEach { cache.remove(pendingLoad.key, it) }
    }

    override suspend fun clear(key: K) {
        statisticsCollector.incClearMethodCalled()
        options.cache?.clear(key)
    }

    override suspend fun clearAll() {
        statisticsCollector.incClearAllMethodCalled()
        options.cache?.clear()
    }

    override suspend fun prime(key: K, value: R) {
        statisticsCollector.incPrimeMethodCalled()
        options.cache?.getOrCreate(key) {
            CompletableDeferred(value)
        }
    }

    override suspend fun prime(key: K, value: Throwable) {
        statisticsCollector.incPrimeMethodCalled()
        if (!options.cacheExceptions) {
            return
        }
        options.cache?.getOrCreate(key) {
            CompletableDeferred<R>().apply {
                completeExceptionally(value)
            }
        }
    }

    override suspend fun createStatisticsSnapshot(): DataLoaderStatistics =
        statisticsCollector.createStatisticsSnapshot()
}

/**
 * Returns a [Deferred] that completes like this shared load, so a caller cancelling it does not
 * cancel the load for the other callers. A completed load cannot be cancelled anymore and is
 * returned as is.
 */
@OptIn(ExperimentalCoroutinesApi::class) // getCompleted
private fun <T> Deferred<T>.toCallerDeferred(): Deferred<T> {
    if (isCompleted) {
        return this
    }
    val callerDeferred = CompletableDeferred<T>()
    invokeOnCompletion { cause ->
        if (cause == null) {
            callerDeferred.complete(getCompleted())
        } else {
            callerDeferred.completeExceptionally(cause)
        }
    }
    return callerDeferred
}

/**
 * Combines the loads into one [Deferred] with their values in the same order, without a coroutine.
 * Like awaiting them one after another, it fails with the failure of the first failed load in that
 * order. Each load is checked once: a completion handler is only registered on the first load that
 * is not completed yet.
 */
@OptIn(ExperimentalCoroutinesApi::class) // getCompleted
private fun <T> List<Deferred<T>>.combine(): Deferred<List<T>> {
    val combined = CompletableDeferred<List<T>>()

    fun awaitFrom(start: Int) {
        for (i in start until size) {
            val load = this[i]
            // isCancelled is also true for a load that failed; the handler then runs immediately
            // with its cause
            if (!load.isCompleted || load.isCancelled) {
                load.invokeOnCompletion { cause ->
                    if (cause == null) {
                        awaitFrom(i + 1)
                    } else {
                        combined.completeExceptionally(cause)
                    }
                }
                return
            }
        }
        combined.complete(map { it.getCompleted() })
    }

    awaitFrom(0)
    return combined
}

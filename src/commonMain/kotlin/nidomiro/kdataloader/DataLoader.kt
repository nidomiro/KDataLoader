package nidomiro.kdataloader

import kotlinx.coroutines.Deferred
import kotlin.jvm.JvmName
import nidomiro.kdataloader.statistics.DataLoaderStatistics

public typealias BatchLoader<K, R> = suspend (ids: List<K>) -> List<ExecutionResult<R>>

public interface DataLoader<K, R> {

    public val options: DataLoaderOptions<K, R>

    /**
     * Loads the value for the given Key.
     * With [BatchMode.LoadInBatch] the returned [Deferred] completes when [dispatch] has loaded the key;
     * with [BatchMode.LoadImmediately] the BatchLoader is called right away.
     *
     * With the cache enabled, all callers of the same key share one load. Cancelling the returned [Deferred]
     * only affects this caller: the shared load and its cache entry stay intact.
     */
    public suspend fun loadAsync(key: K): Deferred<R>

    /**
     * The same as [loadAsync] but for multiple Keys at once.
     * The values are in the order of [keys]; it fails with the failure of the first failed key in that order.
     */
    public suspend fun loadManyAsync(vararg keys: K): Deferred<List<R>>

    /**
     * Executes all stored requests via the given batchLoader.
     * After this function finishes all [Deferred] created before are completed.
     */
    public suspend fun dispatch()

    /**
     * Removes the value of the given Key from the cache
     */
    public suspend fun clear(key: K)

    /**
     * Removes all values from the cache
     */
    public suspend fun clearAll()

    /**
     * Primes the cache with the given values.
     * After priming the [BatchLoader] will not be called with this key.
     */
    public suspend fun prime(key: K, value: R)

    /**
     * Primes the cache with the given [Throwable].
     * After priming the [BatchLoader] will not be called with this key, if [DataLoaderOptions.cacheExceptions] = true.
     * If [DataLoaderOptions.cacheExceptions] = false this is a no-op (apart from statistics), as exceptions are never cached.
     */
    public suspend fun prime(key: K, value: Throwable)


    /**
     * Returns a snapshot of the statistics at the point of calling
     */
    public suspend fun createStatisticsSnapshot(): DataLoaderStatistics

}

/**
 * @see DataLoader.prime(K, R)
 */
public suspend fun <K, R> DataLoader<K, R>.prime(cacheEntry: Pair<K, R>) {
    prime(cacheEntry.first, cacheEntry.second)
}

/**
 * @see DataLoader.prime(K, Throwable)
 */
@JvmName("primeFailure")
public suspend fun <K, R> DataLoader<K, R>.prime(cacheEntry: Pair<K, Throwable>) {
    prime(cacheEntry.first, cacheEntry.second)
}

internal suspend fun <K, R> DataLoader<K, R>.prime(key: K, value: ExecutionResult<R>) =
    when (value) {
        is ExecutionResult.Success -> prime(key, value.value)
        is ExecutionResult.Failure -> prime(key, value.throwable)
    }


package nidomiro.kdataloader

import kotlinx.coroutines.Deferred

/**
 * Coroutine-safe cache of the loads of a [DataLoader], keyed by the load key.
 * A value is the load shared by every caller of that key, pending or completed.
 */
interface Cache<K, V> {

    /**
     * Returns the entry for [key]; if there is none, stores and returns the result of [generator].
     * [callOnCacheHit] is called when an existing entry is returned.
     */
    suspend fun getOrCreate(
        key: K,
        generator: suspend (key: K) -> Deferred<V>,
        callOnCacheHit: suspend () -> Unit
    ): Deferred<V>

    /**
     * Removes the entry for [key].
     * @return the removed entry, or null if there was none
     */
    suspend fun clear(key: K): Deferred<V>?

    /**
     * Removes the entry for [key] only if it is still the exact [value] instance (compare-and-remove).
     * @return true if the entry was removed
     */
    suspend fun remove(key: K, value: Deferred<V>): Boolean

    /**
     * Removes all entries.
     */
    suspend fun clear()
}

suspend fun <K, V> Cache<K, V>.getOrCreate(
    key: K,
    generator: suspend (key: K) -> Deferred<V>
): Deferred<V> =
    getOrCreate(key, generator, {})

package nidomiro.kdataloader

import kotlinx.coroutines.Deferred

/**
 * Coroutine-safe cache of the loads of a [DataLoader], keyed by the load key. A value is the load
 * shared by every caller of that key, pending or completed.
 */
public interface Cache<K, V> {

    /**
     * Returns the entry for [key]; if there is none, stores and returns the result of [generator].
     * [callOnCacheHit] is called when an existing entry is returned.
     */
    public suspend fun getOrCreate(
        key: K,
        generator: suspend (key: K) -> Deferred<V>,
        callOnCacheHit: suspend () -> Unit,
    ): Deferred<V>

    /**
     * Removes the entry for [key].
     *
     * @return the removed entry, or null if there was none
     */
    public suspend fun clear(key: K): Deferred<V>?

    /**
     * Removes the entry for [key] only if it is still the exact [value] instance
     * (compare-and-remove).
     *
     * @return true if the entry was removed
     */
    public suspend fun remove(key: K, value: Deferred<V>): Boolean

    /** Removes all entries. */
    public suspend fun clear()
}

public suspend fun <K, V> Cache<K, V>.getOrCreate(
    key: K,
    generator: suspend (key: K) -> Deferred<V>,
): Deferred<V> = getOrCreate(key, generator, {})

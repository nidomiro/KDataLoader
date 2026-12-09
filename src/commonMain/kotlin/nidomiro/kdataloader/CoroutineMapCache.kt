package nidomiro.kdataloader

import kotlinx.atomicfu.locks.SynchronizedObject
import kotlinx.atomicfu.locks.synchronized
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/**
 * [Cache] backed by a map. Hits, `clear` and `remove` only take a short lock that never suspends,
 * so they never wait for a generator. Generators run one at a time, so a key is created only once.
 * `callOnCacheHit` runs after every lock is released, so it neither delays other loads nor
 * deadlocks when it uses this cache.
 */
public class CoroutineMapCache<K, V> : Cache<K, V> {
    // Guards every access to cacheMap; never held across a suspension point
    private val mapLock = SynchronizedObject()
    // Serializes the generators: they may suspend, so they cannot run under mapLock
    private val generatorMutex = Mutex()
    private val cacheMap = mutableMapOf<K, Deferred<V>>()

    override suspend fun getOrCreate(
        key: K,
        generator: suspend (key: K) -> Deferred<V>,
        callOnCacheHit: suspend () -> Unit,
    ): Deferred<V> {
        // Fast path: under contention, a suspending Mutex hands the lock over by redispatching the
        // waiting coroutine, which costs far more than the map lookup itself
        val cached = synchronized(mapLock) { cacheMap[key] }
        if (cached != null) {
            callOnCacheHit()
            return cached
        }

        var isHit = false
        val value = generatorMutex.withLock {
            // Another generator may have created the entry while this call waited for the Mutex
            synchronized(mapLock) { cacheMap[key] }?.also { isHit = true }
                ?: generator(key).also { synchronized(mapLock) { cacheMap[key] = it } }
        }
        if (isHit) {
            callOnCacheHit()
        }
        return value
    }

    override suspend fun clear(key: K): Deferred<V>? =
        synchronized(mapLock) { cacheMap.remove(key) }

    override suspend fun remove(key: K, value: Deferred<V>): Boolean =
        synchronized(mapLock) {
            if (cacheMap[key] === value) {
                cacheMap.remove(key)
                true
            } else {
                false
            }
        }

    override suspend fun clear() {
        synchronized(mapLock) { cacheMap.clear() }
    }
}

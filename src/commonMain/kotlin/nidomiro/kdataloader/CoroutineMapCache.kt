package nidomiro.kdataloader

import kotlinx.coroutines.Deferred
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/**
 * [Cache] backed by a map that is only accessed under a [Mutex].
 */
public class CoroutineMapCache<K, V> : Cache<K, V> {
    private val mutex = Mutex()
    private val cacheMap = mutableMapOf<K, Deferred<V>>()

    override suspend fun getOrCreate(
        key: K,
        generator: suspend (key: K) -> Deferred<V>,
        callOnCacheHit: suspend () -> Unit
    ): Deferred<V> =
        mutex.withLock {
            val currentVal = cacheMap[key]
            if (currentVal == null) {
                val generated = generator(key)
                cacheMap[key] = generated
                generated
            } else {
                callOnCacheHit()
                currentVal
            }
        }

    override suspend fun clear(key: K): Deferred<V>? =
        mutex.withLock {
            cacheMap.remove(key)
        }

    override suspend fun remove(key: K, value: Deferred<V>): Boolean =
        mutex.withLock {
            if (cacheMap[key] === value) {
                cacheMap.remove(key)
                true
            } else {
                false
            }
        }

    override suspend fun clear() {
        mutex.withLock {
            cacheMap.clear()
        }
    }
}

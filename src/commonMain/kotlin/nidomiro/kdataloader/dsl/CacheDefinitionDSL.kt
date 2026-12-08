package nidomiro.kdataloader.dsl

import nidomiro.kdataloader.Cache
import nidomiro.kdataloader.CoroutineMapCache

public class CacheDefinitionDSL<K, R> internal constructor() {
    private var cacheFactory: () -> Cache<K, R> = { CoroutineMapCache() }

    /**
     * Whether the loader caches loads; `false` disables the cache regardless of [implementation]
     */
    public var enabled: Boolean = true

    /**
     * Cache Exceptional States?
     */
    public var cacheExceptions: Boolean = true

    /**
     * The cache implementation (default: [CoroutineMapCache]).
     * [factory] is called once per loader, so loaders of one factory only share a cache if [factory] returns the same
     * instance every time.
     */
    public fun implementation(factory: () -> Cache<K, R>) {
        cacheFactory = factory
    }

    internal fun createCache(): Cache<K, R>? = if (enabled) cacheFactory() else null
}

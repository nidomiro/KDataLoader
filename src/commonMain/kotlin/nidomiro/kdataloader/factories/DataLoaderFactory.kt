package nidomiro.kdataloader.factories

import nidomiro.kdataloader.DataLoader
import nidomiro.kdataloader.ExecutionResult
import nidomiro.kdataloader.prime

/**
 * Base of the factories that create independent [DataLoader]s with the same configuration,
 * each primed with [cachePrimes].
 */
public abstract class DataLoaderFactory<K, R>(
    private val cachePrimes: Map<K, ExecutionResult<R>>,
) {

    protected suspend fun <L : DataLoader<K, R>> L.withPrimes(): L {
        cachePrimes.forEach { (key, value) -> prime(key, value) }
        return this
    }
}

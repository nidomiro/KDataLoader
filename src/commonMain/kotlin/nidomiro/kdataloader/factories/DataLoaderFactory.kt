package nidomiro.kdataloader.factories

import nidomiro.kdataloader.DataLoader
import nidomiro.kdataloader.ExecutionResult
import nidomiro.kdataloader.prime

/**
 * Creates independent [DataLoader]s with the same configuration, each primed with [cachePrimes].
 */
public abstract class DataLoaderFactory<K, R>(
    private val cachePrimes: Map<K, ExecutionResult<R>>,
) {

    public abstract suspend fun constructNew(): DataLoader<K, R>

    protected suspend fun <L : DataLoader<K, R>> L.withPrimes(): L {
        cachePrimes.forEach { (key, value) -> prime(key, value) }
        return this
    }
}

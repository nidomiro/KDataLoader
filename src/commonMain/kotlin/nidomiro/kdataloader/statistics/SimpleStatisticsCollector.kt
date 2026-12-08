package nidomiro.kdataloader.statistics

import kotlinx.atomicfu.atomic

/**
 * [StatisticsCollector] that keeps the counters in memory, each in an atomic, so counting never suspends and never
 * makes concurrent loads wait for each other.
 * The counters of a snapshot are read one after another: during concurrent loads they may be from slightly different
 * moments.
 */
public class SimpleStatisticsCollector : StatisticsCollector {

    private val loadAsyncMethodCalled = atomic(0L)
    private val loadManyAsyncMethodCalled = atomic(0L)
    private val dispatchMethodCalled = atomic(0L)
    private val clearMethodCalled = atomic(0L)
    private val clearAllMethodCalled = atomic(0L)
    private val primeMethodCalled = atomic(0L)
    private val objectsRequested = atomic(0L)
    private val batchCallsExecuted = atomic(0L)
    private val cacheHitCount = atomic(0L)

    override suspend fun incLoadAsyncMethodCalled() {
        loadAsyncMethodCalled.incrementAndGet()
    }

    override suspend fun incLoadManyAsyncMethodCalled() {
        loadManyAsyncMethodCalled.incrementAndGet()
    }

    override suspend fun incDispatchMethodCalled() {
        dispatchMethodCalled.incrementAndGet()
    }

    override suspend fun incClearMethodCalled() {
        clearMethodCalled.incrementAndGet()
    }

    override suspend fun incClearAllMethodCalled() {
        clearAllMethodCalled.incrementAndGet()
    }

    override suspend fun incPrimeMethodCalled() {
        primeMethodCalled.incrementAndGet()
    }

    override suspend fun incObjectsRequested(objectCount: Long) {
        objectsRequested.addAndGet(objectCount)
    }

    override suspend fun incBatchCallsExecuted() {
        batchCallsExecuted.incrementAndGet()
    }

    override suspend fun incCacheHitCount() {
        cacheHitCount.incrementAndGet()
    }

    override suspend fun createStatisticsSnapshot(): DataLoaderStatistics =
        DataLoaderStatistics(
            loadAsyncMethodCalled = loadAsyncMethodCalled.value,
            loadManyAsyncMethodCalled = loadManyAsyncMethodCalled.value,
            dispatchMethodCalled = dispatchMethodCalled.value,
            clearMethodCalled = clearMethodCalled.value,
            clearAllMethodCalled = clearAllMethodCalled.value,
            primeMethodCalled = primeMethodCalled.value,
            objectsRequested = objectsRequested.value,
            batchCallsExecuted = batchCallsExecuted.value,
            cacheHitCount = cacheHitCount.value
        )
}

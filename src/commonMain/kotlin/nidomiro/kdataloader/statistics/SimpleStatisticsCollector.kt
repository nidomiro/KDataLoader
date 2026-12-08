package nidomiro.kdataloader.statistics

import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/**
 * [StatisticsCollector] that keeps the counters in memory; every access holds a [Mutex].
 */
public class SimpleStatisticsCollector : StatisticsCollector {

    private val mutex = Mutex()

    private var loadAsyncMethodCalled: Long = 0
    private var loadManyAsyncMethodCalled: Long = 0
    private var dispatchMethodCalled: Long = 0
    private var clearMethodCalled: Long = 0
    private var clearAllMethodCalled: Long = 0
    private var primeMethodCalled: Long = 0
    private var objectsRequested: Long = 0
    private var batchCallsExecuted: Long = 0
    private var cacheHitCount: Long = 0

    override suspend fun incLoadAsyncMethodCalled() {
        mutex.withLock { loadAsyncMethodCalled++ }
    }

    override suspend fun incLoadManyAsyncMethodCalled() {
        mutex.withLock { loadManyAsyncMethodCalled++ }
    }

    override suspend fun incDispatchMethodCalled() {
        mutex.withLock { dispatchMethodCalled++ }
    }

    override suspend fun incClearMethodCalled() {
        mutex.withLock { clearMethodCalled++ }
    }

    override suspend fun incClearAllMethodCalled() {
        mutex.withLock { clearAllMethodCalled++ }
    }

    override suspend fun incPrimeMethodCalled() {
        mutex.withLock { primeMethodCalled++ }
    }

    override suspend fun incObjectsRequested(objectCount: Long) {
        mutex.withLock { objectsRequested += objectCount }
    }

    override suspend fun incBatchCallsExecuted() {
        mutex.withLock { batchCallsExecuted++ }
    }

    override suspend fun incCacheHitCount() {
        mutex.withLock { cacheHitCount++ }
    }

    override suspend fun createStatisticsSnapshot(): DataLoaderStatistics =
        mutex.withLock {
            DataLoaderStatistics(
                loadAsyncMethodCalled = loadAsyncMethodCalled,
                loadManyAsyncMethodCalled = loadManyAsyncMethodCalled,
                dispatchMethodCalled = dispatchMethodCalled,
                clearMethodCalled = clearMethodCalled,
                clearAllMethodCalled = clearAllMethodCalled,
                primeMethodCalled = primeMethodCalled,
                objectsRequested = objectsRequested,
                batchCallsExecuted = batchCallsExecuted,
                cacheHitCount = cacheHitCount
            )
        }
}

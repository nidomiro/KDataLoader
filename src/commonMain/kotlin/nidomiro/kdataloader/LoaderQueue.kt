package nidomiro.kdataloader

import kotlinx.coroutines.CompletableDeferred

internal interface LoaderQueue<K, V> {

    /**
     * Adds an entry and returns the number of entries in the queue afterwards
     * (Coroutine-Safe)
     */
    suspend fun enqueue(key: K, deferred: CompletableDeferred<V>): Int

    /**
     * returns all stored Items as List and clears the queue
     * (Coroutine-Safe)
     */
    suspend fun getAllItemsAsList(): List<LoaderQueueEntry<K, CompletableDeferred<V>>>

}


internal data class LoaderQueueEntry<K, V>(
    val key: K,
    val value: V
)

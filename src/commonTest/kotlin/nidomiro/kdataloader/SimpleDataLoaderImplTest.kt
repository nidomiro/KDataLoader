package nidomiro.kdataloader

import assertk.assertFailure
import assertk.assertThat
import assertk.assertions.*
import kotlin.test.Test
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * Tests for [SimpleDataLoaderImpl].
 *
 * The tests are inspired by the existing tests in the <a
 * href="https://github.com/facebook/dataloader">facebook/dataloader</a> project.
 *
 * @author Niclas Roßberger
 */
class SimpleDataLoaderImplTest {

    @Test
    fun load_One_to_test_basic_functionality() = runBlockingWithTimeout {
        val dataLoader = SimpleDataLoaderImpl(identityBatchLoader<Int>())

        val deferredOne = dataLoader.loadAsync(1)
        assertThat(deferredOne.isCompleted).isFalse()

        dataLoader.dispatch()
        assertThat(deferredOne.await()).isEqualTo(1)
    }

    @Test
    fun accepts_nullable_types_as_result_type() = runBlockingWithTimeout {
        val dataLoader = SimpleDataLoaderImpl(identityBatchLoaderThatReturnsNullOnOddNumber())

        val deferredOne = dataLoader.loadAsync(1)
        val deferredTwo = dataLoader.loadAsync(2)
        assertThat(listOf(deferredOne, deferredTwo).map { it.isCompleted })
            .isEqualTo(listOf(false, false))
        dataLoader.dispatch()

        assertThat(listOf(deferredOne.await(), deferredTwo.await())).isEqualTo(listOf(null, 2))
    }

    @Test
    fun load_many_in_one_call() = runBlockingWithTimeout {
        val dataLoader = SimpleDataLoaderImpl(identityBatchLoader<Int>())

        val items = listOf(1, 2, 3, 5, 4).toTypedArray()
        val deferredAll = dataLoader.loadManyAsync(*items)
        dataLoader.dispatch()
        assertThat(deferredAll.await()).isEqualTo(items.toList())
    }

    @Test
    fun load_many_with_empty_key_list() = runBlockingWithTimeout {
        val dataLoader = SimpleDataLoaderImpl(identityBatchLoader<Int>())

        val deferredAll = dataLoader.loadManyAsync(*listOf<Int>().toTypedArray())
        dataLoader.dispatch()
        assertThat(deferredAll.await().size).isEqualTo(0)
    }

    @Test
    fun completables_are_completed_in_batch_with_dispatch() = runBlockingWithTimeout {
        val dataLoader = SimpleDataLoaderImpl(identityBatchLoader<Int>())

        val deferredOne = dataLoader.loadAsync(1)
        val deferredTwo = dataLoader.loadAsync(2)
        val deferredThree = dataLoader.loadAsync(3)

        assertThat(listOf(deferredOne, deferredTwo, deferredThree).map { it.isCompleted })
            .isEqualTo(listOf(false, false, false))

        dataLoader.dispatch()
        assertThat(listOf(deferredOne.await(), deferredTwo.await(), deferredThree.await()))
            .isEqualTo(listOf(1, 2, 3))
    }

    @Test
    fun enqueue_of_same_id_loads_it_once() = runBlockingWithTimeout {
        val loadCalls = mutableListOf<List<Int>>()
        val dataLoader = SimpleDataLoaderImpl(identityBatchLoader(loadCalls))

        val deferredOne = dataLoader.loadAsync(1)
        val deferredTwo = dataLoader.loadAsync(2)
        val deferredOneDuplicate = dataLoader.loadAsync(1)

        assertThat(listOf(deferredOne, deferredTwo, deferredOneDuplicate).map { it.isCompleted })
            .isEqualTo(listOf(false, false, false))

        dataLoader.dispatch()
        assertThat(listOf(deferredOne.await(), deferredTwo.await(), deferredOneDuplicate.await()))
            .isEqualTo(listOf(1, 2, 1))
        assertThat(loadCalls).containsExactly(listOf(1, 2))
    }

    @Test
    fun cache_repeated_requests() = runBlockingWithTimeout {
        val loadCalls = mutableListOf<List<String>>()
        val dataLoader =
            SimpleDataLoaderImpl(
                identityBatchLoader(loadCalls),
            )

        val deferredA = dataLoader.loadAsync("A")
        val deferredB = dataLoader.loadAsync("B")

        assertThat(loadCalls).isEmpty()
        dataLoader.dispatch()

        assertThat(listOf(deferredA.await(), deferredB.await())).isEqualTo(listOf("A", "B"))

        assertThat(loadCalls).containsExactly(listOf("A", "B"))

        val deferredA1 = dataLoader.loadAsync("A")
        val deferredC = dataLoader.loadAsync("C")
        dataLoader.dispatch()

        assertThat(listOf(deferredA1.await(), deferredC.await())).isEqualTo(listOf("A", "C"))
        assertThat(loadCalls).containsExactly(listOf("A", "B"), listOf("C"))

        val deferredA2 = dataLoader.loadAsync("A")
        val deferredB1 = dataLoader.loadAsync("B")
        val deferredC1 = dataLoader.loadAsync("C")
        dataLoader.dispatch()

        assertThat(listOf(deferredA2.await(), deferredB1.await(), deferredC1.await()))
            .isEqualTo(listOf("A", "B", "C"))
        assertThat(loadCalls).containsExactly(listOf("A", "B"), listOf("C"))
    }

    @Test
    fun should_not_redispatch_previous_load() = runBlockingWithTimeout {
        val loadCalls = mutableListOf<List<String>>()
        val dataLoader =
            SimpleDataLoaderImpl(
                identityBatchLoader(loadCalls),
            )

        val deferredA = dataLoader.loadAsync("A")
        dataLoader.dispatch()
        assertThat(deferredA.await()).isEqualTo("A")

        val deferredB = dataLoader.loadAsync("B")
        dataLoader.dispatch()
        assertThat(deferredB.await()).isEqualTo("B")
        assertThat(loadCalls).containsExactly(listOf("A"), listOf("B"))
    }

    @Test
    fun should_cache_dispatch() = runBlockingWithTimeout {
        val loadCalls = mutableListOf<List<String>>()
        val dataLoader =
            SimpleDataLoaderImpl(
                identityBatchLoader(loadCalls),
            )

        val deferredA = dataLoader.loadAsync("A")
        dataLoader.dispatch()

        assertThat(deferredA.await()).isEqualTo("A")

        val deferredAB = dataLoader.loadManyAsync("A", "B")
        dataLoader.dispatch()
        assertThat(deferredAB.await()).containsExactly("A", "B")

        assertThat(loadCalls).containsExactly(listOf("A"), listOf("B"))
    }

    @Test
    fun cleared_keys_are_refetched() = runBlockingWithTimeout {
        val loadCalls = mutableListOf<List<String>>()
        val dataLoader =
            SimpleDataLoaderImpl(
                identityBatchLoader(loadCalls),
            )

        val deferredA = dataLoader.loadAsync("A")
        val deferredB = dataLoader.loadAsync("B")
        dataLoader.dispatch()

        assertThat(listOf(deferredA.await(), deferredB.await())).isEqualTo(listOf("A", "B"))
        assertThat(loadCalls).containsExactly(listOf("A", "B"))

        dataLoader.clear("A")

        val deferredA1 = dataLoader.loadAsync("A")
        val deferredB1 = dataLoader.loadAsync("B")
        dataLoader.dispatch()

        assertThat(listOf(deferredA1.await(), deferredB1.await())).isEqualTo(listOf("A", "B"))
        assertThat(loadCalls).containsExactly(listOf("A", "B"), listOf("A"))
    }

    @Test
    fun load_after_clear_while_first_load_is_pending_completes() = runBlockingWithTimeout {
        val loadCalls = mutableListOf<List<String>>()
        val dataLoader =
            SimpleDataLoaderImpl(
                identityBatchLoader(loadCalls),
            )

        val first = dataLoader.loadAsync("A")
        dataLoader.clear("A")
        val second = dataLoader.loadAsync("A")
        dataLoader.dispatch()

        assertThat(listOf(first.await(), second.await())).isEqualTo(listOf("A", "A"))
        assertThat(loadCalls).containsExactly(listOf("A"))
    }

    @Test
    fun clear_all_causes_complete_refetch() = runBlockingWithTimeout {
        val loadCalls = mutableListOf<List<String>>()
        val dataLoader =
            SimpleDataLoaderImpl(
                identityBatchLoader(loadCalls),
            )

        val deferredA = dataLoader.loadAsync("A")
        val deferredB = dataLoader.loadAsync("B")
        dataLoader.dispatch()

        assertThat(listOf(deferredA.await(), deferredB.await())).isEqualTo(listOf("A", "B"))
        assertThat(loadCalls).containsExactly(listOf("A", "B"))

        dataLoader.clearAll()

        val deferredA1 = dataLoader.loadAsync("A")
        val deferredB1 = dataLoader.loadAsync("B")
        dataLoader.dispatch()

        assertThat(listOf(deferredA1.await(), deferredB1.await())).isEqualTo(listOf("A", "B"))
        assertThat(loadCalls).containsExactly(listOf("A", "B"), listOf("A", "B"))
    }

    @Test
    fun accepts_any_object_as_key() = runBlockingWithTimeout {
        val loadCalls = mutableListOf<List<Any>>()
        val dataLoader =
            SimpleDataLoaderImpl(
                identityBatchLoader(loadCalls),
            )

        val keyA = Any()
        val keyB = Any()

        val deferredA = dataLoader.loadAsync(keyA)
        val deferredB = dataLoader.loadAsync(keyB)
        dataLoader.dispatch()

        assertThat(listOf(deferredA.await(), deferredB.await())).isEqualTo(listOf(keyA, keyB))
        assertThat(loadCalls).containsExactly(listOf(keyA, keyB))
    }

    // Prime tests

    @Test
    fun prime_cache_is_working() = runBlockingWithTimeout {
        val loadCalls = mutableListOf<List<String>>()
        val dataLoader =
            SimpleDataLoaderImpl(
                identityBatchLoader(loadCalls),
            )

        dataLoader.prime("A" to "A")

        val deferredA = dataLoader.loadAsync("A")
        val deferredB = dataLoader.loadAsync("B")
        dataLoader.dispatch()

        assertThat(listOf(deferredA.await(), deferredB.await())).isEqualTo(listOf("A", "B"))
        assertThat(loadCalls).containsExactly(listOf("B"))
    }

    @Test
    fun prime_cache_does_not_override() = runBlockingWithTimeout {
        val loadCalls = mutableListOf<List<String>>()
        val dataLoader =
            SimpleDataLoaderImpl(
                identityBatchLoader(loadCalls),
            )

        dataLoader.prime("A" to "A")

        val deferredA = dataLoader.loadAsync("A")
        val deferredB = dataLoader.loadAsync("B")
        dataLoader.dispatch()

        assertThat(listOf(deferredA.await(), deferredB.await())).isEqualTo(listOf("A", "B"))
        assertThat(loadCalls).containsExactly(listOf("B"))

        dataLoader.prime("A" to "X")
        dataLoader.prime("B" to "X")

        val deferredA1 = dataLoader.loadAsync("A")
        val deferredB1 = dataLoader.loadAsync("B")
        dataLoader.dispatch()

        assertThat(listOf(deferredA1.await(), deferredB1.await())).isEqualTo(listOf("A", "B"))
        assertThat(loadCalls).containsExactly(listOf("B"))
    }

    @Test
    fun force_prime_cache_does_override() = runBlockingWithTimeout {
        val loadCalls = mutableListOf<List<String>>()
        val dataLoader =
            SimpleDataLoaderImpl(
                identityBatchLoader(loadCalls),
            )

        dataLoader.prime("A" to "A")

        val deferredA = dataLoader.loadAsync("A")
        val deferredB = dataLoader.loadAsync("B")
        dataLoader.dispatch()

        assertThat(listOf(deferredA.await(), deferredB.await())).isEqualTo(listOf("A", "B"))
        assertThat(loadCalls).containsExactly(listOf("B"))

        dataLoader.clear("A")
        dataLoader.prime("A" to "X")
        dataLoader.clear("B")
        dataLoader.prime("B" to "X")

        val deferredA1 = dataLoader.loadAsync("A")
        val deferredB1 = dataLoader.loadAsync("B")

        assertThat(listOf(deferredA1.await(), deferredB1.await())).isEqualTo(listOf("X", "X"))
        assertThat(loadCalls).containsExactly(listOf("B"))
    }

    @Test
    fun prime_cache_with_error() = runBlockingWithTimeout {
        val loadCalls = mutableListOf<List<Int>>()
        val dataLoader =
            SimpleDataLoaderImpl(
                identityBatchLoader(loadCalls),
            )

        dataLoader.prime(1 to IllegalStateException("Prime"))

        val deferred1 = dataLoader.loadAsync(1)
        dataLoader.dispatch()

        assertFailure { deferred1.await() }.hasClass(IllegalStateException::class)

        assertThat(loadCalls).isEqualTo(listOf<List<Int>>())
    }

    @Test
    fun prime_cache_with_error_is_ignored_if_exceptions_are_not_cached() = runBlockingWithTimeout {
        val loadCalls = mutableListOf<List<Int>>()
        val dataLoader =
            SimpleDataLoaderImpl(
                DataLoaderOptions(cacheExceptions = false),
                identityBatchLoader(loadCalls),
            )

        dataLoader.prime(1, IllegalStateException("Prime"))

        val deferred1 = dataLoader.loadAsync(1)
        dataLoader.dispatch()

        assertThat(deferred1.await()).isEqualTo(1)
        assertThat(loadCalls).isEqualTo(listOf(listOf(1)))
    }

    // Error Handling

    @Test
    fun failed_requests_are_not_cached_on_complete_failure() = runBlockingWithTimeout {
        val loadCalls = mutableListOf<List<String>>()
        val dataLoader =
            SimpleDataLoaderImpl(
                identityBatchLoaderThatFailsCompletely(loadCalls),
            )

        val deferredA = dataLoader.loadAsync("A")
        dataLoader.dispatch()

        assertFailure { deferredA.await() }.hasClass(IllegalStateException::class)

        val deferredA1 = dataLoader.loadAsync("A")
        dataLoader.dispatch()

        assertFailure { deferredA1.await() }.hasClass(IllegalStateException::class)

        assertThat(loadCalls).containsExactly(listOf("A"), listOf("A"))
    }

    @Test
    fun failed_requests_are_not_permanent_if_complete_failure() = runBlockingWithTimeout {
        val loadCalls = mutableListOf<List<Int>>()
        val dataLoader =
            SimpleDataLoaderImpl(
                identityBatchLoaderThatThrowsOnOddNumber(loadCalls),
            )

        val deferred1 = dataLoader.loadAsync(1)
        dataLoader.dispatch()

        assertFailure { deferred1.await() }.hasClass(IllegalStateException::class)

        val deferred2 = dataLoader.loadAsync(2)
        dataLoader.dispatch()

        assertThat(deferred2.await()).isEqualTo(2)

        assertThat(loadCalls).containsExactly(listOf(1), listOf(2))
    }

    @Test
    fun failed_and_successful_requests_are_returned() = runBlockingWithTimeout {
        val loadCalls = mutableListOf<List<Int>>()
        val dataLoader =
            SimpleDataLoaderImpl(
                identityBatchLoaderThatThrowsOnOddNumber(loadCalls),
            )

        val deferreds = (1..4).map { dataLoader.loadAsync(it) }
        dataLoader.dispatch()

        assertThat(
                deferreds.map { deferred ->
                    runCatching { deferred.await() }.getOrElse { e -> e::class }
                },
            )
            .isEqualTo(listOf(IllegalStateException::class, 2, IllegalStateException::class, 4))

        assertThat(loadCalls).containsExactly(listOf(1, 2, 3, 4))
    }

    @Test
    fun failed_requests_are_cached() = runBlockingWithTimeout {
        val loadCalls = mutableListOf<List<Int>>()
        val dataLoader =
            SimpleDataLoaderImpl(
                identityBatchLoaderThatThrowsOnOddNumber(loadCalls),
            )

        val deferred1 = dataLoader.loadAsync(1)
        dataLoader.dispatch()

        assertFailure { deferred1.await() }.hasClass(IllegalStateException::class)

        val deferred1a = dataLoader.loadAsync(1)
        dataLoader.dispatch()

        assertFailure { deferred1a.await() }.hasClass(IllegalStateException::class)

        assertThat(loadCalls).containsExactly(listOf(1))
    }

    @Test
    fun failed_requests_are_not_cached_if_told_not_to() = runBlockingWithTimeout {
        val loadCalls = mutableListOf<List<Int>>()
        val dataLoader =
            SimpleDataLoaderImpl(
                DataLoaderOptions(cacheExceptions = false),
                identityBatchLoaderThatThrowsOnOddNumber(loadCalls),
            )

        val deferred1 = dataLoader.loadAsync(1)
        dataLoader.dispatch()

        assertFailure { deferred1.await() }.hasClass(IllegalStateException::class)

        val deferred1a = dataLoader.loadAsync(1)
        dataLoader.dispatch()

        assertFailure { deferred1a.await() }.hasClass(IllegalStateException::class)

        assertThat(loadCalls).containsExactly(listOf(1), listOf(1))
    }

    @Test
    fun complete_failures_are_propagated_to_every_load() = runBlockingWithTimeout {
        val loadCalls = mutableListOf<List<String>>()
        val dataLoader =
            SimpleDataLoaderImpl(
                identityBatchLoaderThatFailsCompletely(loadCalls),
            )

        val deferredA = dataLoader.loadAsync("A")
        val deferredB = dataLoader.loadAsync("B")
        dataLoader.dispatch()

        assertFailure { deferredA.await() }.hasClass(IllegalStateException::class)

        assertFailure { deferredB.await() }.hasClass(IllegalStateException::class)

        assertThat(loadCalls).containsExactly(listOf("A", "B"))
    }

    // CacheEnableFlag Test

    @Test
    fun caching_is_disableable_with_load() = runBlockingWithTimeout {
        val loadCalls = mutableListOf<List<String>>()
        val dataLoader =
            SimpleDataLoaderImpl(
                DataLoaderOptions(cache = null),
                identityBatchLoader(loadCalls),
            )

        val deferredA = dataLoader.loadAsync("A")
        val deferredB = dataLoader.loadAsync("B")
        dataLoader.dispatch()

        assertThat(listOf(deferredA.await(), deferredB.await())).isEqualTo(listOf("A", "B"))
        assertThat(loadCalls).containsExactly(listOf("A", "B"))

        val deferredA1 = dataLoader.loadAsync("A")
        val deferredC = dataLoader.loadAsync("C")
        dataLoader.dispatch()

        assertThat(listOf(deferredA1.await(), deferredC.await())).isEqualTo(listOf("A", "C"))
        assertThat(loadCalls).containsExactly(listOf("A", "B"), listOf("A", "C"))

        val deferredA2 = dataLoader.loadAsync("A")
        val deferredB1 = dataLoader.loadAsync("B")
        val deferredC1 = dataLoader.loadAsync("C")
        dataLoader.dispatch()

        assertThat(listOf(deferredA2.await(), deferredB1.await(), deferredC1.await()))
            .isEqualTo(listOf("A", "B", "C"))
        assertThat(loadCalls)
            .containsExactly(listOf("A", "B"), listOf("A", "C"), listOf("A", "B", "C"))
    }

    @Test
    fun caching_is_disableable_with_loadMany() = runBlockingWithTimeout {
        val loadCalls = mutableListOf<List<String>>()
        val dataLoader =
            SimpleDataLoaderImpl(
                DataLoaderOptions(cache = null),
                identityBatchLoader(loadCalls),
            )

        val deferreds1 = dataLoader.loadManyAsync("A", "B")
        dataLoader.dispatch()

        assertThat(deferreds1.await()).containsExactly("A", "B")
        assertThat(loadCalls).containsExactly(listOf("A", "B"))

        val deferreds2 = dataLoader.loadManyAsync("A", "C")
        dataLoader.dispatch()

        assertThat(deferreds2.await()).containsExactly("A", "C")
        assertThat(loadCalls).containsExactly(listOf("A", "B"), listOf("A", "C"))

        val deferreds3 = dataLoader.loadManyAsync("A", "B", "C")
        dataLoader.dispatch()

        assertThat(deferreds3.await()).containsExactly("A", "B", "C")
        assertThat(loadCalls)
            .containsExactly(listOf("A", "B"), listOf("A", "C"), listOf("A", "B", "C"))
    }

    @Test
    fun caching_is_disableable_with_load_and_duplicates() = runBlockingWithTimeout {
        val loadCalls = mutableListOf<List<String>>()
        val dataLoader =
            SimpleDataLoaderImpl(
                DataLoaderOptions(cache = null),
                identityBatchLoader(loadCalls),
            )

        val deferredA = dataLoader.loadAsync("A")
        val deferredB = dataLoader.loadAsync("B")
        val deferredA1 = dataLoader.loadAsync("A")
        dataLoader.dispatch()

        assertThat(listOf(deferredA.await(), deferredB.await(), deferredA1.await()))
            .isEqualTo(listOf("A", "B", "A"))
        assertThat(loadCalls).containsExactly(listOf("A", "B", "A"))
    }

    @Test
    fun caching_is_enableable_with_load_and_duplicates() = runBlockingWithTimeout {
        val loadCalls = mutableListOf<List<String>>()
        val dataLoader =
            SimpleDataLoaderImpl(
                DataLoaderOptions(cache = CoroutineMapCache()),
                identityBatchLoader(loadCalls),
            )

        val deferredA = dataLoader.loadAsync("A")
        val deferredB = dataLoader.loadAsync("B")
        val deferredA1 = dataLoader.loadAsync("A")
        dataLoader.dispatch()

        assertThat(listOf(deferredA.await(), deferredB.await(), deferredA1.await()))
            .isEqualTo(listOf("A", "B", "A"))
        assertThat(loadCalls).containsExactly(listOf("A", "B"))
    }

    @Test
    fun batching_can_be_disabled() = runBlockingWithTimeout {
        val loadCalls = mutableListOf<List<String>>()
        val dataLoader =
            SimpleDataLoaderImpl(
                DataLoaderOptions(batchMode = BatchMode.LoadImmediately),
                identityBatchLoader(loadCalls),
            )

        val deferredA = dataLoader.loadAsync("A")
        val deferredB = dataLoader.loadAsync("B")
        val deferredC = dataLoader.loadAsync("C")

        assertThat(listOf(deferredA.await(), deferredB.await(), deferredC.await()))
            .isEqualTo(listOf("A", "B", "C"))
        assertThat(loadCalls).containsExactly(listOf("A"), listOf("B"), listOf("C"))
    }

    @Test
    fun batching_and_caching_can_be_disabled_together() = runBlockingWithTimeout {
        val loadCalls = mutableListOf<List<String>>()
        val dataLoader =
            SimpleDataLoaderImpl(
                DataLoaderOptions(
                    batchMode = BatchMode.LoadImmediately,
                    cache = null,
                ),
                identityBatchLoader(loadCalls),
            )

        val deferredA = dataLoader.loadAsync("A")
        val deferredB = dataLoader.loadAsync("B")
        val deferredA1 = dataLoader.loadAsync("A")

        assertThat(listOf(deferredA.await(), deferredB.await(), deferredA1.await()))
            .isEqualTo(listOf("A", "B", "A"))
        assertThat(loadCalls).containsExactly(listOf("A"), listOf("B"), listOf("A"))
    }

    @Test
    fun batching_is_honoring_batchsize() = runBlockingWithTimeout {
        val loadCalls = mutableListOf<List<String>>()
        val dataLoader =
            SimpleDataLoaderImpl(
                DataLoaderOptions(batchMode = BatchMode.LoadInBatch(2)),
                identityBatchLoader(loadCalls),
            )

        val deferredA = dataLoader.loadAsync("A")
        val deferredB = dataLoader.loadAsync("B")
        val deferredC = dataLoader.loadAsync("C")
        dataLoader.dispatch()

        assertThat(listOf(deferredA.await(), deferredB.await(), deferredC.await()))
            .isEqualTo(listOf("A", "B", "C"))

        assertThat(loadCalls).containsExactly(listOf("A", "B"), listOf("C"))
    }

    @Test
    fun batching_is_occurring_in_async() = runBlockingWithTimeout {
        val loadCalls = mutableListOf<List<String>>()
        val dataLoader =
            SimpleDataLoaderImpl(
                identityBatchLoader(loadCalls),
            )

        @Suppress("RedundantAsync", "DeferredResultUnused")
        async(Dispatchers.Default) {
                async { dataLoader.loadAsync("A") }.await()
                async { dataLoader.loadAsync("B") }.await()
                async { dataLoader.loadAsync("C") }.await()
            }
            .await()
        dataLoader.dispatch()

        assertThat(loadCalls).containsExactly(listOf("A", "B", "C"))
    }

    @Test
    fun parallel_batching_is_possible() = runBlockingWithTimeout {
        val loadCalls = mutableListOf<List<Int>>()
        val dataLoader =
            SimpleDataLoaderImpl(
                identityBatchLoader(loadCalls),
            )

        val deferredList =
            (0..50)
                .map {
                    it to async(Dispatchers.Default) { dataLoader.loadAsync(it) }
                }
                .map { it.first to it.second.await() }
        dataLoader.dispatch()

        assertThat(deferredList.map { (index, deferred) -> index to deferred.await() })
            .isEqualTo((0..50).map { it to it })
        // loads are enqueued concurrently on Dispatchers.Default, so the order within the batch is
        // not deterministic
        assertThat(loadCalls.map { it.sorted() }).isEqualTo(listOf((0..50).toList()))
    }

    @Test
    fun dispatch_propagates_cancellation_of_the_calling_coroutine() = runBlockingWithTimeout {
        val batchLoaderStarted = CompletableDeferred<Unit>()
        val dataLoader =
            SimpleDataLoaderImpl<Int, Int> { ids ->
                batchLoaderStarted.complete(Unit)
                delay(10_000)
                ids.map { ExecutionResult.Success(it) }
            }

        val deferred = dataLoader.loadAsync(1)
        var dispatchReturnedNormally = false
        val dispatchJob = launch {
            dataLoader.dispatch()
            dispatchReturnedNormally = true
        }
        batchLoaderStarted.await()
        dispatchJob.cancel()
        dispatchJob.join()

        assertThat(dispatchReturnedNormally to deferred.isCancelled).isEqualTo(false to true)
    }

    @Test
    fun load_immediately_with_cache_does_not_deadlock_when_batch_loader_throws() =
        runBlockingWithTimeout {
            val dataLoader =
                SimpleDataLoaderImpl(
                    DataLoaderOptions(batchMode = BatchMode.LoadImmediately),
                    identityBatchLoaderThatFailsCompletely<String>(),
                )

            assertFailure { dataLoader.loadAsync("A").await() }
                .hasClass(IllegalStateException::class)
        }

    @Test
    fun load_immediately_with_cache_can_load_again_after_failure_without_cached_exceptions() =
        runBlockingWithTimeout {
            val loadCalls = mutableListOf<List<String>>()
            val dataLoader =
                SimpleDataLoaderImpl(
                    DataLoaderOptions(
                        batchMode = BatchMode.LoadImmediately,
                        cacheExceptions = false,
                    ),
                    identityBatchLoaderThatFailsCompletely<String>(loadCalls),
                )

            assertFailure { dataLoader.loadAsync("A").await() }
                .hasClass(IllegalStateException::class)
            assertFailure { dataLoader.loadAsync("A").await() }
                .hasClass(IllegalStateException::class)
            assertThat(loadCalls).containsExactly(listOf("A"), listOf("A"))
        }

    @Test
    fun loadMany_works_after_a_failed_loadMany() = runBlockingWithTimeout {
        val dataLoader = SimpleDataLoaderImpl(identityBatchLoaderThatThrowsOnOddNumber())

        val failing = dataLoader.loadManyAsync(1)
        dataLoader.dispatch()
        assertFailure { failing.await() }.hasClass(IllegalStateException::class)

        val succeeding = dataLoader.loadManyAsync(2)
        dataLoader.dispatch()
        assertThat(succeeding.await()).isEqualTo(listOf(2))
    }

    @Test
    fun fails_all_loads_when_batch_loader_returns_fewer_results_than_keys() =
        runBlockingWithTimeout {
            val dataLoader =
                SimpleDataLoaderImpl<String, String> { ids ->
                    ids.dropLast(1).map { ExecutionResult.Success(it) }
                }

            val a = dataLoader.loadAsync("A")
            val b = dataLoader.loadAsync("B")
            dataLoader.dispatch()

            assertFailure { a.await() }.hasClass(IllegalStateException::class)
            assertFailure { b.await() }.hasClass(IllegalStateException::class)
        }

    @Test
    fun fails_all_loads_and_keeps_cache_consistent_when_batch_loader_returns_more_results_than_keys() =
        runBlockingWithTimeout {
            var calls = 0
            val dataLoader =
                SimpleDataLoaderImpl<String, String> { ids ->
                    calls++
                    if (calls == 1) {
                        (ids + "extra").map { ExecutionResult.Success(it) }
                    } else {
                        ids.map { ExecutionResult.Success(it) }
                    }
                }

            val a = dataLoader.loadAsync("A")
            val b = dataLoader.loadAsync("B")
            dataLoader.dispatch()

            assertFailure { a.await() }.hasClass(IllegalStateException::class)
            assertFailure { b.await() }.hasClass(IllegalStateException::class)

            val retry = dataLoader.loadAsync("A")
            dataLoader.dispatch()
            assertThat(retry.await()).isEqualTo("A")
        }

    @Test
    fun failure_of_single_result_does_not_remove_entry_primed_while_batch_was_running() =
        runBlockingWithTimeout {
            val batchStarted = CompletableDeferred<Unit>()
            val releaseBatch = CompletableDeferred<Unit>()
            val dataLoader =
                SimpleDataLoaderImpl<String, String>(
                    DataLoaderOptions(cacheExceptions = false),
                ) { ids ->
                    batchStarted.complete(Unit)
                    releaseBatch.await()
                    ids.map { ExecutionResult.Failure(IllegalStateException("Test")) }
                }

            val failing = dataLoader.loadAsync("A")
            val dispatchJob = launch { dataLoader.dispatch() }
            batchStarted.await()

            dataLoader.clear("A")
            dataLoader.prime("A", "primed")
            releaseBatch.complete(Unit)
            dispatchJob.join()

            assertFailure { failing.await() }.hasClass(IllegalStateException::class)
            val reloaded = dataLoader.loadAsync("A")
            dataLoader.dispatch()
            assertThat(reloaded.await()).isEqualTo("primed")
        }

    @Test
    fun complete_batch_failure_does_not_remove_entry_primed_while_batch_was_running() =
        runBlockingWithTimeout {
            val batchStarted = CompletableDeferred<Unit>()
            val releaseBatch = CompletableDeferred<Unit>()
            val dataLoader =
                SimpleDataLoaderImpl<String, String> { _ ->
                    batchStarted.complete(Unit)
                    releaseBatch.await()
                    throw IllegalStateException("Test")
                }

            val failing = dataLoader.loadAsync("A")
            val dispatchJob = launch { dataLoader.dispatch() }
            batchStarted.await()

            dataLoader.clear("A")
            dataLoader.prime("A", "primed")
            releaseBatch.complete(Unit)
            dispatchJob.join()

            assertFailure { failing.await() }.hasClass(IllegalStateException::class)
            val reloaded = dataLoader.loadAsync("A")
            dataLoader.dispatch()
            assertThat(reloaded.await()).isEqualTo("primed")
        }

    @Test
    fun failure_handling_does_not_count_as_clear_call() = runBlockingWithTimeout {
        val dataLoader =
            SimpleDataLoaderImpl<String, String>(
                DataLoaderOptions(cacheExceptions = false),
            ) { ids ->
                ids.map { ExecutionResult.Failure(IllegalStateException("Test")) }
            }

        val failing = dataLoader.loadAsync("A")
        dataLoader.dispatch()

        assertFailure { failing.await() }.hasClass(IllegalStateException::class)
        assertThat(dataLoader.createStatisticsSnapshot().clearMethodCalled).isEqualTo(0L)
    }

    // Per-caller Deferreds

    @Test
    fun cancelling_a_returned_deferred_does_not_affect_other_callers_of_the_key() =
        runBlockingWithTimeout {
            val loadCalls = mutableListOf<List<String>>()
            val dataLoader = SimpleDataLoaderImpl(identityBatchLoader(loadCalls))

            val cancelled = dataLoader.loadAsync("A")
            val other = dataLoader.loadAsync("A")
            cancelled.cancel()
            dataLoader.dispatch()
            val afterDispatch = dataLoader.loadAsync("A")

            assertThat(cancelled.isCancelled).isTrue()
            assertThat(listOf(other.await(), afterDispatch.await())).isEqualTo(listOf("A", "A"))
            assertThat(loadCalls).containsExactly(listOf("A"))
        }

    @Test
    fun cancelling_a_loadMany_result_does_not_affect_other_callers_of_its_keys() =
        runBlockingWithTimeout {
            val loadCalls = mutableListOf<List<String>>()
            val dataLoader = SimpleDataLoaderImpl(identityBatchLoader(loadCalls))

            val cancelled = dataLoader.loadManyAsync("A", "B")
            val other = dataLoader.loadAsync("A")
            cancelled.cancel()
            dataLoader.dispatch()

            assertThat(cancelled.isCancelled).isTrue()
            assertThat(other.await()).isEqualTo("A")
            assertThat(loadCalls).containsExactly(listOf("A", "B"))
        }

    // loadMany

    @Test
    fun loadMany_fails_with_the_first_failed_key_and_keeps_the_other_values_loadable() =
        runBlockingWithTimeout {
            val loadCalls = mutableListOf<List<Int>>()
            val dataLoader =
                SimpleDataLoaderImpl(identityBatchLoaderThatThrowsOnOddNumber(loadCalls))

            val many = dataLoader.loadManyAsync(2, 1, 4)
            dataLoader.dispatch()

            assertFailure { many.await() }.hasClass(IllegalStateException::class)
            val values = listOf(dataLoader.loadAsync(2).await(), dataLoader.loadAsync(4).await())
            assertThat(values).isEqualTo(listOf(2, 4))
            assertThat(loadCalls).containsExactly(listOf(2, 1, 4))
        }

    @Test
    fun loadMany_with_duplicate_keys_loads_each_key_once() = runBlockingWithTimeout {
        val loadCalls = mutableListOf<List<String>>()
        val dataLoader = SimpleDataLoaderImpl(identityBatchLoader(loadCalls))

        val many = dataLoader.loadManyAsync("A", "B", "A")
        dataLoader.dispatch()

        assertThat(many.await()).isEqualTo(listOf("A", "B", "A"))
        assertThat(loadCalls).containsExactly(listOf("A", "B"))
    }

    @Test
    fun loadMany_keeps_the_key_order_across_batches() = runBlockingWithTimeout {
        val loadCalls = mutableListOf<List<String>>()
        val dataLoader =
            SimpleDataLoaderImpl(
                DataLoaderOptions(batchMode = BatchMode.LoadInBatch(2)),
                identityBatchLoader(loadCalls),
            )

        val many = dataLoader.loadManyAsync("C", "A", "B")
        dataLoader.dispatch()

        assertThat(many.await()).isEqualTo(listOf("C", "A", "B"))
        assertThat(loadCalls).containsExactly(listOf("C", "A"), listOf("B"))
    }

    @Test
    fun loadMany_of_cached_keys_is_completed_without_dispatch() = runBlockingWithTimeout {
        val dataLoader = SimpleDataLoaderImpl(identityBatchLoader<String>())
        dataLoader.loadManyAsync("A", "B")
        dataLoader.dispatch()

        val cached = dataLoader.loadManyAsync("B", "A")

        assertThat(cached.isCompleted to cached.await()).isEqualTo(true to listOf("B", "A"))
    }

    // Disabled cache

    @Test
    fun prime_is_ignored_when_the_cache_is_disabled() = runBlockingWithTimeout {
        val loadCalls = mutableListOf<List<String>>()
        val dataLoader =
            SimpleDataLoaderImpl(
                DataLoaderOptions(cache = null),
                identityBatchLoader(loadCalls),
            )

        dataLoader.prime("A", "primed")
        dataLoader.prime("B", IllegalStateException("primed"))
        val deferreds = listOf(dataLoader.loadAsync("A"), dataLoader.loadAsync("B"))
        dataLoader.dispatch()

        assertThat(deferreds.map { it.await() }).isEqualTo(listOf("A", "B"))
        assertThat(loadCalls).containsExactly(listOf("A", "B"))
    }

    @Test
    fun failed_requests_are_loaded_again_when_cache_is_disabled_and_exceptions_are_not_cached() =
        runBlockingWithTimeout {
            val loadCalls = mutableListOf<List<Int>>()
            val dataLoader =
                SimpleDataLoaderImpl(
                    DataLoaderOptions(cache = null, cacheExceptions = false),
                    identityBatchLoaderThatThrowsOnOddNumber(loadCalls),
                )

            val first = dataLoader.loadAsync(1)
            dataLoader.dispatch()
            val second = dataLoader.loadAsync(1)
            dataLoader.dispatch()

            assertFailure { first.await() }.hasClass(IllegalStateException::class)
            assertFailure { second.await() }.hasClass(IllegalStateException::class)
            assertThat(loadCalls).containsExactly(listOf(1), listOf(1))
        }
}

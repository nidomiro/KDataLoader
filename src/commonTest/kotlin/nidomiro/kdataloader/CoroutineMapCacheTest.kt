package nidomiro.kdataloader

import assertk.assertThat
import assertk.assertions.isEqualTo
import assertk.assertions.isSameInstanceAs
import kotlin.test.Test
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.async
import kotlinx.coroutines.launch
import kotlinx.coroutines.yield

class CoroutineMapCacheTest {

    @Test
    fun getOrCreate_creates_the_entry_once_and_reports_later_calls_as_hits() =
        runBlockingWithTimeout {
            val cache = CoroutineMapCache<String, Int>()
            val generatedFor = mutableListOf<String>()
            var hits = 0
            val generator: suspend (String) -> CompletableDeferred<Int> = { key ->
                generatedFor.add(key)
                CompletableDeferred(key.length)
            }

            val first = cache.getOrCreate("A", generator, { hits++ })
            val second = cache.getOrCreate("A", generator, { hits++ })
            val other = cache.getOrCreate("BB", generator, { hits++ })

            assertThat(second).isSameInstanceAs(first)
            assertThat(Triple(generatedFor, hits, listOf(first.await(), other.await())))
                .isEqualTo(Triple(listOf("A", "BB"), 1, listOf(1, 2)))
        }

    @Test
    fun callOnCacheHit_runs_after_the_lock_is_released_and_may_use_the_cache() =
        runBlockingWithTimeout {
            val cache = CoroutineMapCache<String, Int>()
            cache.getOrCreate("A") { CompletableDeferred(1) }

            // a hit callback that takes the cache's lock itself would wait forever inside the lock
            val hit = cache.getOrCreate("A", { CompletableDeferred(-1) }, { cache.clear("A") })
            val afterClear = cache.getOrCreate("A") { CompletableDeferred(2) }

            assertThat(hit.await() to afterClear.await()).isEqualTo(1 to 2)
        }

    @Test
    fun clear_key_removes_and_returns_only_that_entry() = runBlockingWithTimeout {
        val cache = CoroutineMapCache<String, Int>()
        val a = CompletableDeferred(1)
        val b = CompletableDeferred(2)
        cache.getOrCreate("A") { a }
        cache.getOrCreate("B") { b }

        val removed = cache.clear("A")
        val removedAgain = cache.clear("A")

        assertThat(removed to removedAgain).isEqualTo(a to null)
        assertThat(cache.getOrCreate("B") { CompletableDeferred(-1) }).isSameInstanceAs(b)
        assertThat(cache.getOrCreate("A") { CompletableDeferred(3) }.await()).isEqualTo(3)
    }

    @Test
    fun remove_only_removes_the_given_instance() = runBlockingWithTimeout {
        val cache = CoroutineMapCache<String, Int>()
        val stored = CompletableDeferred(1)
        cache.getOrCreate("A") { stored }

        val removedOther = cache.remove("A", CompletableDeferred(1))
        val stillStored = cache.getOrCreate("A") { CompletableDeferred(-1) }
        val removedStored = cache.remove("A", stored)

        assertThat(removedOther to removedStored).isEqualTo(false to true)
        assertThat(stillStored).isSameInstanceAs(stored)
        assertThat(cache.getOrCreate("A") { CompletableDeferred(2) }.await()).isEqualTo(2)
    }

    @Test
    fun clear_removes_all_entries() = runBlockingWithTimeout {
        val cache = CoroutineMapCache<String, Int>()
        cache.getOrCreate("A") { CompletableDeferred(1) }
        cache.getOrCreate("B") { CompletableDeferred(2) }

        cache.clear()

        assertThat(listOf(cache.clear("A"), cache.clear("B"))).isEqualTo(listOf(null, null))
    }

    @Test
    fun a_hit_does_not_wait_for_a_running_generator_of_another_key() = runBlockingWithTimeout {
        val cache = CoroutineMapCache<String, Int>()
        cache.getOrCreate("A") { CompletableDeferred(1) }
        val generatorStarted = CompletableDeferred<Unit>()
        val releaseGenerator = CompletableDeferred<Unit>()
        val creatingB = launch {
            cache.getOrCreate("B") {
                generatorStarted.complete(Unit)
                releaseGenerator.await()
                CompletableDeferred(2)
            }
        }
        generatorStarted.await()

        // with the generator of "B" suspended, a hit of "A" must not wait for it
        val hit = cache.getOrCreate("A") { CompletableDeferred(-1) }
        releaseGenerator.complete(Unit)
        creatingB.join()

        assertThat(hit.await()).isEqualTo(1)
    }

    @Test
    fun concurrent_misses_of_one_key_call_the_generator_once() = runBlockingWithTimeout {
        val cache = CoroutineMapCache<String, Int>()
        val releaseGenerator = CompletableDeferred<Unit>()
        var generatorCalls = 0
        var hits = 0
        val generator: suspend (String) -> CompletableDeferred<Int> = {
            generatorCalls++
            releaseGenerator.await()
            CompletableDeferred(generatorCalls)
        }

        val first = async { cache.getOrCreate("A", generator, { hits++ }) }
        val second = async { cache.getOrCreate("A", generator, { hits++ }) }
        yield() // both reach the cache while the generator is suspended
        releaseGenerator.complete(Unit)

        assertThat(second.await()).isSameInstanceAs(first.await())
        assertThat(Triple(generatorCalls, hits, first.await().await())).isEqualTo(Triple(1, 1, 1))
    }

    @Test
    fun clear_does_not_wait_for_a_running_generator_of_its_key() = runBlockingWithTimeout {
        val cache = CoroutineMapCache<String, Int>()
        val generatorStarted = CompletableDeferred<Unit>()
        val releaseGenerator = CompletableDeferred<Unit>()
        val created = async {
            cache.getOrCreate("A") {
                generatorStarted.complete(Unit)
                releaseGenerator.await()
                CompletableDeferred(1)
            }
        }
        generatorStarted.await()

        // the clear happens before the entry exists, so it removes nothing and the new entry stays
        val removed = cache.clear("A")
        releaseGenerator.complete(Unit)

        assertThat(removed).isEqualTo(null)
        assertThat(cache.getOrCreate("A") { CompletableDeferred(-1) })
            .isSameInstanceAs(created.await())
    }
}

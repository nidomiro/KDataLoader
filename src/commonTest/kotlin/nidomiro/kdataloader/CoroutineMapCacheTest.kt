package nidomiro.kdataloader

import assertk.assertThat
import assertk.assertions.isEqualTo
import assertk.assertions.isSameInstanceAs
import kotlin.test.Test
import kotlinx.coroutines.CompletableDeferred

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
}

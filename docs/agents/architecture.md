# Architecture

All code is in `src/commonMain/kotlin/nidomiro/kdataloader/`.

## Types

| Type | Role |
|---|---|
| `DataLoader<K, R>` | Public interface: `loadAsync`, `loadManyAsync`, `dispatch`, `clear`, `clearAll`, `prime`, `createStatisticsSnapshot`. |
| `TimedDataLoader<K, R>` | Public interface of the timed loader: `DataLoader` plus `cancel()` and the timed `options`. |
| `BatchLoader<K, R>` | `suspend (List<K>) -> List<ExecutionResult<R>>`, supplied by the user. Must return one result per key, in key order. |
| `ExecutionResult` | `Success(value)` or `Failure(throwable)`, per key. |
| `SimpleDataLoaderImpl` | `internal` core implementation. Loads are queued until `dispatch()`. `open` so the timed loader can hook in. |
| `TimedAutoDispatcherImpl` | `internal` subclass implementing `TimedDataLoader`: dispatches on its own, driven by timers in a caller-provided `CoroutineScope`. |
| `LoaderQueue` / `DefaultLoaderQueueImpl` | Mutex-guarded queue of `(key, CompletableDeferred)` waiting for the next dispatch. |
| `Cache` / `CoroutineMapCache` | Coroutine-safe map from key to the shared load `Deferred`. Pluggable via the DSL. `CoroutineMapCache`: hits, `clear` and `remove` take a short atomicfu lock that never suspends; generators (which may suspend) run one at a time under a `Mutex`. |
| `DataLoaderOptions` / `TimedAutoDispatcherDataLoaderOptions` | Cache, `cacheExceptions`, `BatchMode`; timed adds `waitInterval`, `maxWaitInterval`, `maxBatchSize`. |
| `BatchMode` | `LoadInBatch(batchSize)` (chunks a dispatch) or `LoadImmediately` (dispatch on every queued load). |
| `StatisticsCollector` / `SimpleStatisticsCollector` | Counters (atomicfu atomics), snapshot as `DataLoaderStatistics`. |
| `dsl/` | Builders `dataLoader`, `dataLoaderFactory`, `timedDataLoader`, `timedDataLoaderFactory`. `configure { }` blocks apply in order. |
| `factories/` | `constructNew()` creates an independent loader (own cache and statistics) per call, e.g. per request. |

## Load lifecycle (`SimpleDataLoaderImpl`)

1. `loadAsync(key)` → `internalLoadAsync`:
   - Cache on: `cache.getOrCreate(key, …)`. A miss enqueues a new `CompletableDeferred`; a hit returns the existing shared load.
   - Cache off: every call enqueues its own deferred.
   - Hooks `onLoadQueued(pendingLoads)` / `onCacheHit()` run **outside** the cache lock, because the batch loader may touch the cache.
   - `LoadImmediately` dispatches right after queueing.
2. With the cache on, `loadAsync` returns `toCallerDeferred()`: a per-caller wrapper. Cancelling it affects only that caller; the shared load and its cache entry stay intact.
3. `loadManyAsync` combines the loads with `combine()` (no coroutine): values in key order, fails with the first failed key in that order.
4. `dispatch()` drains the queue, groups entries by key (cache on), chunks by `batchSize`, then calls the batch loader per chunk.
5. Results:
   - `Success` completes all deferreds of that key.
   - `Failure` completes them exceptionally; with `cacheExceptions = false` the entry is removed from the cache first.
   - Batch loader throws, or returns the wrong number of results: every key of the chunk fails and is removed from the cache.
   - Cancellation of the dispatching coroutine: entries are failed under `NonCancellable`, then the cancellation is rethrown.

## Invariants

- Failed entries are removed from the cache **before** their deferreds complete, so no new load can pick up a failure that is about to be dropped.
- Removal is compare-and-remove (`Cache.remove(key, value)`): a newer entry for the same key (e.g. a `prime` during the load) must survive.
- `prime` never overwrites an existing entry (`getOrCreate`). `prime(key, Throwable)` is a no-op with `cacheExceptions = false`.
- Callers never get the shared cached `Deferred` itself, only a per-caller wrapper.

## Timed loader (`TimedAutoDispatcherImpl`)

- One coroutine owns all timer state and reads `Signal`s from an unlimited `Channel`. Producers use `trySend`, so signalling never suspends or throws, even after cancellation.
- Signals:
  - `LoadQueued` restarts the `waitInterval` timer and starts the `maxWaitInterval` timer if none runs.
  - `CacheHit` restarts a running wait timer, but never starts one and never touches the max timer, so hits cannot postpone a dispatch forever.
  - `BatchFull` (queue size `== maxBatchSize`) dispatches immediately. `==`, not `>=`, so it fires exactly once per dispatch.
  - `Elapsed(generation)` dispatches only if it belongs to the current generation. Each dispatch bumps the generation, so stale timers are ignored.
- The dispatch is launched as a separate coroutine, so a running dispatch is never interrupted by the signal loop.
- The loader's `Job` is a child of the given scope's job: cancelling the scope cancels the loader; `cancel()` stops only the loader, dispatches what is queued, and makes further loads fail.

## Testing notes

- Timed tests: `runTest` + `backgroundScope` (virtual time). Real-time concurrency lives in `jvmTest/TimedAutoDispatcherConcurrencyTest.kt`.
- Many tests are modelled after [graphql/dataloader](https://github.com/graphql/dataloader)'s test suite; keep behavior aligned with it unless there is a documented reason.

[ ![Download](https://img.shields.io/badge/License-MIT-yellow.svg) ](https://opensource.org/licenses/MIT)
[![Maven Central](https://maven-badges.herokuapp.com/maven-central/de.nidomiro/KDataLoader/badge.svg)](https://maven-badges.herokuapp.com/maven-central/de.nidomiro/KDataLoader)


# KDataLoader

A pure, multiplatform Kotlin implementation of [DataLoader](https://github.com/graphql/dataloader).
This library is using [Kotlin Coroutines](https://kotlinlang.org/docs/reference/coroutines-overview.html).


## What is a DataLoader?

A DataLoader is a mechanism to optimize data-fetching.
Instead of issuing multiple calls one after the other, the DataLoader will collect all calls and execute them together as one.
This alone has the huge benefit of fewer calls to your db/api, therefore reducing load.
The second optimization is to eliminate duplicate calls.

### Example

Assumption: You want to fetch a list of Projects with their members.
The relation between Project and Person is m:n, therefore a Person can work in multiple projects.

The data:
```json
{
   "projects":[
      {
         "name":"Project A",
         "members":[
            {
               "id":1,
               "name":"John"
            },
            {
               "id":2,
               "name":"Anne"
            }
         ]
      },
      {
         "name":"Project B",
         "members":[
            {
               "id":2,
               "name":"Anne"
            }
         ]
      },
      {
         "name":"Project C",
         "members":[
            {
               "id":1,
               "name":"John"
            },
            {
               "id":3,
               "name":"Peter"
            }
         ]
      }
   ]
}
```

In a **naive** approach you will need **6 requests** to get all your data:

1. fetch all Projects
2. fetch John
3. fetch Anne
4. fetch Anne
5. fetch John
6. fetch Peter

The same scenario can be optimized to **2 requests** with a **DataLoader**:

1. fetch all Projects
2. fetch John, Anne and Peter in batch


How does it work?

If you want to load the Person with id 1, you simply call `dataLoader.loadAsync(1)`.
You won't get the result immediately, but you'll get a `Deferred`, which is an equivalent of a `Future` or `Promise` in other languages.

In the example above the calls will be:

1. `dataLoader.loadAsync(1)`
2. `dataLoader.loadAsync(2)`
3. `dataLoader.loadAsync(2)`
4. `dataLoader.loadAsync(1)`
5. `dataLoader.loadAsync(3)`

By now no call to actually fetch the data has been made.
The actual fetch happens when you call `dataLoader.dispatch()`.
In this case the ids 1,2 and 3 will be fetched in one call.
Since all calls of `dataLoader.loadAsync()` with the same id share one load, no id is fetched more than once.



## Install

### Supported platforms

| Platform | Targets |
|---|---|
| JVM | `jvm` |
| JavaScript | `js` (browser and Node.js) |
| WebAssembly | `wasmJs` |
| Linux | `linuxX64` |
| macOS | `macosArm64` |
| iOS | `iosArm64`, `iosX64`, `iosSimulatorArm64` |
| tvOS | `tvosArm64`, `tvosSimulatorArm64` |
| watchOS | `watchosArm64`, `watchosSimulatorArm64` |

### Gradle

<!-- gregor:start -->
```kotlin
repositories {
    mavenCentral()
}

kotlin {
    sourceSets {
        commonMain.dependencies {
            implementation("de.nidomiro:KDataLoader:0.6.0")
        }
    }
}
```
<!-- gregor:end -->

Gradle picks the matching platform artifact on its own, also in single-platform projects: a JVM-only project uses `de.nidomiro:KDataLoader` as well (in its `dependencies { }` block).
Build tools without Gradle module metadata, like Maven, need the platform artifact, e.g. `de.nidomiro:KDataLoader-jvm`.

### Maven
 
<!-- gregor:start -->
```xml
<dependency>
    <groupId>de.nidomiro</groupId>
    <artifactId>KDataLoader-jvm</artifactId>
    <version>0.6.0</version>
</dependency>
```
<!-- gregor:end -->

## Usage

Since this library uses [Kotlin Coroutines](https://kotlinlang.org/docs/reference/coroutines-overview.html) every example assumes you are in a coroutine.

```kotlin
val batchLoader: BatchLoader<Int, Int> =
    { keys -> keys.map { ExecutionResult.Success(it) } }

val dataLoader = dataLoader(batchLoader) {

    configure {
        // all default-values
        cache {
            enabled = true
            cacheExceptions = true
            implementation { CoroutineMapCache() } // called once per DataLoader
        }
        batchMode = BatchMode.LoadInBatch(batchSize = null) // or BatchMode.LoadImmediately
    }

    statisticsCollector { SimpleStatisticsCollector() } // called once per DataLoader

    prime(1 to 1) // prime the cache
}

val value1 = dataLoader.loadAsync(1)
val value2 = dataLoader.loadAsync(2)
dataLoader.dispatch() // actually fetch the data

println("1 -> ${value1.await()}") // from cache
println("2 -> ${value2.await()}") // loaded via BatchLoader
```

`configure` can be called multiple times; the blocks are applied in order.

### Factories

`dataLoaderFactory(batchLoader) { … }` takes the same block and creates independent `DataLoader`s via `constructNew()`, e.g. one per request.
Each `DataLoader` gets its own cache, unless `implementation { … }` returns the same instance every time.

```kotlin
// once, e.g. at application start
val loaderFactory = dataLoaderFactory(batchLoader) {
    configure {
        batchMode = BatchMode.LoadInBatch(batchSize = 100)
    }
    prime(1 to 1) // every DataLoader starts with this entry
}

// per request: a fresh DataLoader, so cached values never leak into other requests
suspend fun handleRequest(ids: List<Int>): List<Int> {
    val dataLoader = loaderFactory.constructNew()
    val values = dataLoader.loadManyAsync(*ids.toTypedArray())
    dataLoader.dispatch()
    return values.await()
}
```

### Dispatching automatically

`timedDataLoader` creates a `DataLoader` that dispatches on its own.
Its timers and dispatches run in the given `CoroutineScope` (its job and dispatcher):

```kotlin
coroutineScope {
    val dataLoader = timedDataLoader(batchLoader, scope = this) {
        configure {
            // all default-values
            waitInterval = 100 // dispatch once no load (new key or cache hit) arrived for 100 ms
            maxWaitInterval = 1_000 // but at the latest 1 s after the first queued load; null = no limit
            maxBatchSize = null // dispatch immediately once this many loads are queued; null = no limit
        }
    }

    val value = dataLoader.loadAsync(1).await() // no dispatch() needed
    dataLoader.cancel() // required: coroutineScope only returns once its children, including the loader, are done
}
```

`timedDataLoaderFactory(batchLoader) { … }` is the matching factory; `constructNew(scope)` creates a `DataLoader` that runs in `scope`, e.g. the scope of one request:

```kotlin
// once, e.g. at application start
val timedLoaderFactory = timedDataLoaderFactory(batchLoader) {
    configure { waitInterval = 10 }
}

// per request: the loader runs in the request's scope and is cancelled with it
suspend fun handleRequest(id: Int): Int = coroutineScope {
    val dataLoader = timedLoaderFactory.constructNew(this)
    try {
        dataLoader.loadAsync(id).await() // no dispatch() needed
    } finally {
        dataLoader.cancel() // required: coroutineScope only returns once the loader is done
    }
}
```

In tests, pass `backgroundScope` of `runTest`: the loader then runs on virtual time and is cancelled when the test ends.

```kotlin
@Test
fun loads_a_value() = runTest {
    val dataLoader = timedDataLoader(batchLoader, backgroundScope)

    assertEquals(1, dataLoader.loadAsync(1).await()) // waits 100 ms of virtual time
}
```


## Versioning

This Library uses [Semantic Versioning](https://semver.org/).
Before 1.0, a minor version may contain breaking changes; [docs/migrations](docs/migrations) describes how to migrate, e.g. [from 0.6 to 0.7](docs/migrations/0.6-to-0.7.md).

## License

This Library is Licensed under the [MIT License](https://opensource.org/licenses/MIT).


# KDataLoader

Kotlin Multiplatform implementation of [DataLoader](https://github.com/graphql/dataloader) on coroutines, published as `de.nidomiro:KDataLoader` to Maven Central. Single Gradle module, no app.

- Architecture, load lifecycle and invariants: [docs/agents/architecture.md](docs/agents/architecture.md). Read it before changing `SimpleDataLoaderImpl`, `TimedAutoDispatcherImpl` or the cache.
- Build, release and CI details: [docs/agents/build-and-release.md](docs/agents/build-and-release.md).
- User-facing API docs live in `README.md`; update its examples when the public API changes.

# Layout

- `src/commonMain/kotlin/nidomiro/kdataloader/`: all library code (no platform-specific main code).
  - `dsl/`: `dataLoader { }`, `timedDataLoader { }` and factory builders.
  - `factories/`: `DataLoaderFactory` implementations (`constructNew()` per request).
  - `statistics/`: `StatisticsCollector` and snapshots.
- `src/commonTest/`: almost all tests. Platform test dirs only hold `expect`/`actual` helpers (`TestUtils-*.kt`) plus `jvmTest/TimedAutoDispatcherConcurrencyTest.kt` (real threads).
- `buildSrc/src/main/kotlin/Constants.kt`: POM metadata (license, developers, SCM).
- `gradle/libs.versions.toml`: all dependency and plugin versions.
- `api/`: ABI dumps, checked by `check`.
- `docs/modernization-plan.md`: maintainer task list, not user docs.
- `docs/migrations/`: user-facing migration guides, one per minor version with breaking changes (`0.6-to-0.7.md`).

# Tooling

- Java comes from `mise.toml` (temurin-25); CI uses the same via `jdx/mise-action`. The JVM bytecode targets Java 17.
- Always use `./gradlew`. Configuration cache and build cache are on (`gradle.properties`).

# Commands

| Purpose | Command |
|---|---|
| Format | `./gradlew spotlessApply` |
| Verify formatting | `./gradlew spotlessCheck` |
| Fast test loop | `./gradlew jvmTest` |
| JVM tests on Java 17 runtime | `./gradlew jvmJava17Test` |
| JS / Wasm tests | `./gradlew jsTest` / `./gradlew wasmJsTest` |
| Native tests (Linux) | `./gradlew linuxX64Test` |
| Everything CI runs | `./gradlew check assemble` |
| Update ABI dump after an intended public API change | `./gradlew updateKotlinAbi` |

- `check` covers all tests, `spotlessCheck` and `checkKotlinAbi`. It is slow (Kotlin/Native); prefer `jvmTest` while iterating, then the target tests relevant to the change.
- Apple targets only build on macOS. On Linux they are skipped with a warning; that warning is expected.

# Formatting

- The repo uses Spotless with ktfmt (`kotlinlangStyle()`), configured in `build.gradle.kts`.
- Format with `./gradlew spotlessApply`, verify with `./gradlew spotlessCheck` (also part of `./gradlew check` and CI).
- Never run a standalone ktfmt/ktlint/prettier; it ignores the Spotless config.

# Code style

- Always use braces on `if` statements, including one-liners. Single-line `if`/`else` used as an expression (ternary-like) may stay without braces. ktfmt does not enforce this, so it is a convention only.
- Trailing commas: managed by ktfmt, never add or remove them by hand.
- Explicit API mode is on: every public declaration needs an explicit visibility modifier and return type. Keep implementation details `internal` or `private`.
- Comments explain why (concurrency reasoning, ordering constraints), not what. Keep existing ones accurate when changing the code next to them.

# Public API and compatibility

- The public API is tracked in `api/KDataLoader.api` (JVM) and `api/KDataLoader.klib.api` (other targets). `checkKotlinAbi` fails on any change.
- Change the dumps only for intended API changes: run `./gradlew updateKotlinAbi` and commit the dumps with the change.
- Breaking changes need `!` in the commit type (e.g. `feat!:`) and should be called out; the version is pre-1.0, so breaking changes bump the minor version. Describe each one, with code before and after, in the migration guide of the upcoming version in `docs/migrations/`.
- `kotlinx-coroutines-core` is an `api` dependency because `Deferred` and `CoroutineScope` are part of the public API.

# Tests

- Framework: `kotlin.test` with [assertk](https://github.com/assertk-org/assertk) assertions. Test names use `snake_case` function names.
- Wrap suspending tests in `runBlockingWithTimeout { }` (`TestUtils.kt`) so a hang fails instead of blocking.
- Timed-loader tests use `runTest` with `backgroundScope`, so timers run on virtual time.
- Reusable batch loaders are in `TestBatchLoader.kt` (`identityBatchLoader`, failing variants). They record each batch in `loadCalls` to assert batching.
- Behavior changes need a test in `commonTest`, so it runs on every platform. Use `jvmTest` only for real-thread concurrency.

# Commits and releases

- Conventional Commits; gregor derives the version bump and the release notes (GitHub releases) from them. `test` and `ci` are hidden in the release notes, so use them only for changes users don't see. A `!` in the PR title marks a breaking change; with squash merges the PR description becomes the commit body.
- Hand-written release notes: an empty commit (or squash-merged PR) titled `release-note: <title>` with the note as body.
- Never edit `CHANGELOG.md` or the version markers (`// gregor:version` in `build.gradle.kts`, `gregor:start`/`gregor:end` blocks in `README.md`) by hand.

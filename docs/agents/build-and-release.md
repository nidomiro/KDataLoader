# Build and release

## Build (`build.gradle.kts`)

- Kotlin Multiplatform with targets: `jvm`, `js` (Node.js and browser), `wasmJs` (Node.js only, because browser tests need a recent Chrome), `linuxX64`, `macosArm64`, iOS, tvOS and watchOS. The list and the reasons for missing targets (`mingwX64`, `linuxArm64`, …) are in `nativeTargets`.
- JVM: toolchain 25, bytecode `jvmTarget` 17. The extra test run `java17` (`jvmJava17Test`) runs the JVM tests on a Java 17 runtime, so the bytecode level cannot rise unnoticed.
- `explicitApi()` and `abiValidation()` are on; see the public API section in `AGENTS.md`.
- Plugins (versions in `gradle/libs.versions.toml`): Kotlin Multiplatform, `com.vanniktech.maven.publish`, atomicfu (lock-free counters in common code), Spotless.
- New dependencies and plugins go into `gradle/libs.versions.toml` and are referenced via `libs.…`. Dependabot updates them weekly.

## CI (`.github/workflows/ci.yml`)

1. Job `changes` decides whether lib files changed. Docs, Markdown, `LICENSE`, release config and some `.github` files do not count; any unknown file does.
2. Job `test-application` runs only on lib changes (it is skipped, not removed, so the required check still passes): mise, Gradle cache, Kotlin/Native toolchain cache (`~/.konan`), `spotlessCheck`, then `./gradlew check assemble` on Linux.
- New non-code files that should not trigger the build must be added to the filter list in `ci.yml`.
- Actions are pinned to commit SHAs with the version in a comment; keep that format.

## Release (`.github/workflows/release.yml`)

- release-please (CLI from `mise.toml`) with `release-please-config.json`:
  1. A manual `workflow_dispatch` run opens or updates the release PR (version bump and `CHANGELOG.md`).
  2. Merging that PR publishes the merge commit to Maven Central from one macOS job (`check publishToMavenCentral`), then tags `vX.Y.Z` and creates the GitHub release.
- release-please updates the version in `build.gradle.kts` and `README.md` via the `x-release-please-*` markers.
- Signing and Central credentials come from Gradle properties / `ORG_GRADLE_PROJECT_*` env vars. Without a signing key nothing is signed, which is fine for `publishToMavenLocal`.

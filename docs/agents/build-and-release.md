# Build and release

## Build (`build.gradle.kts`)

- Kotlin Multiplatform with targets: `jvm`, `js` (Node.js and browser), `wasmJs` (Node.js only, because browser tests need a recent Chrome), `linuxX64`, `macosArm64`, iOS, tvOS and watchOS. The list and the reasons for missing targets (`mingwX64`, `linuxArm64`, …) are in `nativeTargets`.
- JVM: toolchain 25, bytecode `jvmTarget` 17. The extra test run `java17` (`jvmJava17Test`) runs the JVM tests on a Java 17 runtime, so the bytecode level cannot rise unnoticed.
- `explicitApi()` and `abiValidation()` are on; see the public API section in `AGENTS.md`.
- Plugins (versions in `gradle/libs.versions.toml`): Kotlin Multiplatform, `com.vanniktech.maven.publish`, atomicfu (lock-free counters and the cache's short lock in common code), Spotless.
- New dependencies and plugins go into `gradle/libs.versions.toml` and are referenced via `libs.…`. Renovate (`renovate.json`) updates them, the Gradle wrapper, the actions and the `mise.toml` tools daily, once a release is at least 2 days old.

## CI (`.github/workflows/ci.yml`)

1. Job `changes` decides whether lib files changed. Docs, Markdown, `LICENSE`, release config and some `.github` files do not count; any unknown file does.
2. Job `test-application` runs only on lib changes (it is skipped, not removed, so the required check still passes): mise, Gradle cache, Kotlin/Native toolchain cache (`~/.konan`), `spotlessCheck`, then `./gradlew check assemble` on Linux.
- New non-code files that should not trigger the build must be added to the filter list in `ci.yml`.
- Actions are pinned to commit SHAs with the version in a comment; keep that format.

## Release (`.github/workflows/release.yml`)

- [gregor](https://github.com/nidomiro/gregor) with `gregor.toml`, run manually (`workflow_dispatch`, inputs `channel`: stable/rc/beta/alpha and optional `release-as`: an exact `major.minor.patch`, e.g. `1.0.0`) on `main` or a `hotfix/*` branch:
  1. `plan` computes the version and release notes from Conventional Commits and shows them with the file diffs in the job summary.
  2. `release` waits for approval (environment `release`), commits the version bump, tags `vX.Y.Z`, pushes both atomically with the deploy key (`RELEASE_DEPLOY_KEY`) and creates the GitHub release. Re-running a failed run finishes an interrupted release.
  3. `publish` checks the tag and publishes it to Maven Central from one macOS job (`check publishToMavenCentral`). If it fails, re-run the failed job: the tag and release already exist.
- Release notes live in the GitHub releases (`CHANGELOG.md` is frozen at 0.6.0); `gregor changelog --all` renders the whole history. Pre-release notes are folded into the stable release.
- gregor updates the version in `build.gradle.kts` (`// gregor:version`) and, for stable releases only, the `<!-- gregor:start -->`/`<!-- gregor:end -->` blocks in `README.md`.
- Hotfix of an older version: branch `hotfix/X.Y` off the release tag, commit the fix, release from that branch (patch bumps only), cherry-pick the fix to `main` (never the release commit).
- Signing and Central credentials come from Gradle properties / `ORG_GRADLE_PROJECT_*` env vars. Without a signing key nothing is signed, which is fine for `publishToMavenLocal`.

# Modernization plan

Follow-ups after the upgrade to Java 25, Kotlin 2.4.21 and Gradle 9.9.2.

## Tasks

- [x] 1. **Fix publishing.** `build.gradle.kts` deployed to `s01.oss.sonatype.org`, which Sonatype shut down (OSSRH sunset, mid-2025). Migrated to the Central Portal with the `com.vanniktech.maven.publish` plugin (`publishToMavenCentral`, in-memory signing). `publish-lib.yml` now tests on Linux and publishes everything from one macOS job. **Manual step:** replace the repository secrets `OSSRH_USERNAME`/`OSSRH_PASSWORD` with Central Portal user-token secrets `MAVEN_CENTRAL_USERNAME`/`MAVEN_CENTRAL_PASSWORD`; `SIGNING_SECRET_KEY` must be the ASCII-armored private key, `SIGNING_KEY_ID` and `SIGNING_PASSWORD` stay. The namespace `de.nidomiro` must be registered on the Central Portal. After the upload the deployment is released manually in the Portal UI (use `publishAndReleaseToMavenCentral` to automate it).
- [ ] 2. **Verify native targets.** Compile and test them on a macOS runner. Intel Apple targets (`macosX64`, `iosX64`, `tvosX64`, `watchosX64`) and possibly `watchosArm32` are deprecated or demoted in recent Kotlin; drop what no longer builds.
- [x] 3. **Upgrade JUnit.** Move from 5.14.0 to the latest stable (6.1.3; requires Java 17+).
- [x] 4. **Address Gradle deprecations.** The build reports "incompatible with Gradle 10"; find the source with `--warning-mode all`. Evaluate enabling the configuration cache.
- [x] 5. **Centralize dependency management.** Add `gradle/libs.versions.toml` (versions are currently spread over `build.gradle.kts` and `buildSrc`). Add Dependabot (`.github/dependabot.yml`: gradle and github-actions, weekly).
- [x] 6. **Review `kotlin("reflect")` in `commonMain`.** Remove it if unused.
- [x] 7. **Use mise in CI.** Replaced `actions/setup-java` in `ci.yml` and `publish-lib.yml` with `jdx/mise-action`, so `mise.toml` is the single source of the Java version.
- [x] 8. **Optional:** add a `wasmJs` target; convert `settings.gradle` to Kotlin DSL; replace `GlobalScope` in tests (delicate-API warnings).
- [x] 9. **Automate releases.** `release.yml` (release-please CLI installed via mise). A manual `workflow_dispatch` run (inputs `bump` auto/patch/minor/major, `prerelease` none/alpha/beta/rc) opens/updates a release PR with version bump and `CHANGELOG.md` from Conventional Commits. Merging that PR triggers the push to `main`, which checks and publishes that commit to Maven Central (one macOS job), then tags `vX.Y.Z` and creates the GitHub release. A merged but unpublished release (label `autorelease: pending`) is published by re-running the failed run or by the next manual run, before it opens the next release PR. With `bump=auto`, a pre-release version is continued or finalized (`0.6.0-alpha.1` → `0.6.0-alpha.2` / `0.6.0`). Requires the repo setting "Allow GitHub Actions to create and approve pull requests".

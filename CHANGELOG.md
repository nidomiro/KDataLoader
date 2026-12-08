# Changelog

Releases after 0.6.0 are documented in the [GitHub releases](https://github.com/nidomiro/KDataLoader/releases).

## [0.6.0](https://github.com/nidomiro/KDataLoader/compare/v0.6.0-alpha.2...v0.6.0) (2026-12-07)


### Bug Fixes

* **batch:** validate LoadInBatch batchSize ([#44](https://github.com/nidomiro/KDataLoader/issues/44)) ([c026442](https://github.com/nidomiro/KDataLoader/commit/c0264429d6f8dc86f8f0c92ca968087938ab1b82)), refs [#35](https://github.com/nidomiro/KDataLoader/issues/35)
* **ci:** finalize pre-release when running release with default inputs ([#48](https://github.com/nidomiro/KDataLoader/issues/48)) ([6d68ea6](https://github.com/nidomiro/KDataLoader/commit/6d68ea64af9a6c508a43a3152f44b9809a775fd1))
* **core:** avoid deadlock with LoadImmediately and cache on load failure ([#37](https://github.com/nidomiro/KDataLoader/issues/37)) ([85f2b9c](https://github.com/nidomiro/KDataLoader/commit/85f2b9c90518ec4a5cac87e14365d8280f4ecaf4)), refs [#28](https://github.com/nidomiro/KDataLoader/issues/28)
* **core:** complete all deferreds of a key when dispatching with cache ([#36](https://github.com/nidomiro/KDataLoader/issues/36)) ([2cec552](https://github.com/nidomiro/KDataLoader/commit/2cec5528ddc6620d1ef4a51ce6ae233f4ebd875b)), refs [#27](https://github.com/nidomiro/KDataLoader/issues/27)
* **core:** ignore prime(key, Throwable) when cacheExceptions is false ([#42](https://github.com/nidomiro/KDataLoader/issues/42)) ([19b0b67](https://github.com/nidomiro/KDataLoader/commit/19b0b67e221a78c5e08926ea012b3b5ec9b9ebea)), refs [#33](https://github.com/nidomiro/KDataLoader/issues/33)
* **core:** validate batch loader result count against key count ([#38](https://github.com/nidomiro/KDataLoader/issues/38)) ([8ddc7f9](https://github.com/nidomiro/KDataLoader/commit/8ddc7f938cce24afc5e3eb837e81c1b899a1f0fb))
* **dataloader:** compare-and-remove failed entries from cache ([#34](https://github.com/nidomiro/KDataLoader/issues/34)) ([#43](https://github.com/nidomiro/KDataLoader/issues/43)) ([59074a9](https://github.com/nidomiro/KDataLoader/commit/59074a98d4fccd6ac08f07b8716871050f05b4df))
* **dataloader:** propagate CancellationException from dispatch() ([#39](https://github.com/nidomiro/KDataLoader/issues/39)) ([4ab3404](https://github.com/nidomiro/KDataLoader/commit/4ab3404f6c918865bb58e179c1a3edfc5a7c3a9a)), refs [#30](https://github.com/nidomiro/KDataLoader/issues/30)
* isolate dataloader scope failures with SupervisorJob ([#26](https://github.com/nidomiro/KDataLoader/issues/26)) ([42f68f0](https://github.com/nidomiro/KDataLoader/commit/42f68f02d913a2566cd42830be49c3ef7e654140))
* **timed-dispatcher:** do not cancel an in-flight batch on new loads ([#40](https://github.com/nidomiro/KDataLoader/issues/40)) ([928c634](https://github.com/nidomiro/KDataLoader/commit/928c6346cd75e7e65bd736a678b6c379ba45b030)), refs [#31](https://github.com/nidomiro/KDataLoader/issues/31)
* **timed-dispatcher:** handle cancellation and failures without hanging or throwing ([#41](https://github.com/nidomiro/KDataLoader/issues/41)) ([3c17f76](https://github.com/nidomiro/KDataLoader/commit/3c17f7606bec8bf2d7cc1766ce276573d32bb490)), refs [#32](https://github.com/nidomiro/KDataLoader/issues/32)

## [0.6.0-alpha.2](https://github.com/nidomiro/KDataLoader/compare/v0.6.0-alpha.1...v0.6.0-alpha.2) (2026-12-07)


### Miscellaneous Chores

* empty-test-commit ([d530ab9](https://github.com/nidomiro/KDataLoader/commit/d530ab9568cc457b31503ce4e32f98812e285f67))
* use virtual time for TimedAutoDispatcher tests ([#23](https://github.com/nidomiro/KDataLoader/issues/23)) ([b08ef98](https://github.com/nidomiro/KDataLoader/commit/b08ef98baa9ba7fcef9d061545cec564c7dbf787))

## [0.6.0-alpha.1](https://github.com/nidomiro/KDataLoader/compare/v0.5.2...v0.6.0-alpha.1) (2026-12-07)


### Build System

* **deps:** bump gradle-wrapper from 9.9.2 to 9.9.3 ([#19](https://github.com/nidomiro/KDataLoader/issues/19)) ([c945eff](https://github.com/nidomiro/KDataLoader/commit/c945effe55960dd92d7659e874c1c377a156a845))
* **deps:** bump org.jetbrains.kotlin.multiplatform from 2.4.21 to 2.5.0 ([#20](https://github.com/nidomiro/KDataLoader/issues/20)) ([9dcc1f2](https://github.com/nidomiro/KDataLoader/commit/9dcc1f22c30d55e38474d83de6f6b8cfeb89217c))
* modernize to Java 25, Kotlin 2.4, Gradle 9 and automate releases ([#17](https://github.com/nidomiro/KDataLoader/issues/17)) ([3bee7d1](https://github.com/nidomiro/KDataLoader/commit/3bee7d1477f59ee93c400681bc96a94b2e4d4897))
* pin Java 11 via mise ([6de812a](https://github.com/nidomiro/KDataLoader/commit/6de812a5f81bac5c9a9241c19d2d219c6bfec118))

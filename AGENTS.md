# Formatting

- The repo uses Spotless with ktfmt (`kotlinlangStyle()`), configured in `build.gradle.kts`.
- Format with `./gradlew spotlessApply`, verify with `./gradlew spotlessCheck` (also part of `./gradlew check` and CI).
- Never run a standalone ktfmt/ktlint/prettier; it ignores the Spotless config.

# Code style

- Always use braces on `if` statements, including one-liners. ktfmt does not enforce this, so it is a convention only.
- Trailing commas: managed by ktfmt, never add or remove them by hand.

plugins {
    alias(libs.plugins.kotlin.multiplatform)
    alias(libs.plugins.maven.publish)
    // Lock-free counters in common code; on JVM and JS the atomics compile to the platform's own
    alias(libs.plugins.atomicfu)
    // Formatting: `./gradlew spotlessApply` formats, `spotlessCheck` (part of `check`) verifies
    alias(libs.plugins.spotless)
}

group = "de.nidomiro"

version = "0.6.0" // x-release-please-version

repositories {
    mavenCentral()
}

spotless {
    kotlin {
        target("src/**/*.kt", "buildSrc/src/**/*.kt")
        // JetBrains' official Kotlin coding conventions
        ktfmt().kotlinlangStyle()
    }
    kotlinGradle {
        target("*.kts", "buildSrc/*.kts")
        ktfmt().kotlinlangStyle()
    }
}

kotlin {
    // Every public declaration needs an explicit visibility and return type, so nothing becomes API
    // by accident
    explicitApi()
    // Dumps the public ABI to api/; `check` fails when it changes, `./gradlew updateKotlinAbi`
    // updates the dump
    @OptIn(org.jetbrains.kotlin.gradle.dsl.abi.ExperimentalAbiValidation::class) abiValidation()

    // Targets
    jvmToolchain(25)

    jvm {
        // Built with JDK 25, but consumable from Java 17 (the oldest LTS that is still widely used)
        compilerOptions {
            jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17)
        }
        testRuns["test"].executionTask.configure {
            useJUnitPlatform()
        }
        // The same tests on the oldest runtime the bytecode supports (jvmTarget), so it cannot rise
        // unnoticed;
        // part of `check` via `allTests`
        testRuns.create("java17") {
            executionTask.configure {
                useJUnitPlatform()
                javaLauncher.set(
                    javaToolchains.launcherFor { languageVersion.set(JavaLanguageVersion.of(17)) },
                )
            }
        }
    }

    js {
        nodejs {}
        browser {}

        compilerOptions {
            sourceMap.set(true)
            moduleKind.set(org.jetbrains.kotlin.gradle.dsl.JsModuleKind.MODULE_UMD)
        }
    }

    @OptIn(org.jetbrains.kotlin.gradle.ExperimentalWasmDsl::class)
    wasmJs {
        nodejs {}
        // No browser { }: Karma tests need a Chrome with Wasm GC and exnref support (recent
        // versions only)
    }

    val nativeTargets =
        arrayOf(
            "linuxX64",
            "macosArm64",
            "iosArm64",
            "iosX64",
            "iosSimulatorArm64",
            "tvosArm64",
            "tvosSimulatorArm64",
            "watchosArm64",
            "watchosSimulatorArm64",

            // Not supported by assertk
            // "mingwX64",

            // Not supported by coroutines
            // "wasm32", "linuxArm64", "linuxMips32", "linuxMipsel32",
        )

    for (target in nativeTargets) {
        when (target) {
            "linuxX64" -> linuxX64()
            "macosArm64" -> macosArm64()
            "iosArm64" -> iosArm64()
            "iosX64" -> iosX64()
            "iosSimulatorArm64" -> iosSimulatorArm64()
            "tvosArm64" -> tvosArm64()
            "tvosSimulatorArm64" -> tvosSimulatorArm64()
            "watchosArm64" -> watchosArm64()
            "watchosSimulatorArm64" -> watchosSimulatorArm64()
        }
    }

    sourceSets {
        commonMain {
            dependencies {
                // api: Deferred and CoroutineScope are part of the public API
                api(libs.kotlinx.coroutines.core)
            }
        }
        commonTest {
            dependencies {
                implementation(kotlin("test"))
                implementation(libs.kotlinx.coroutines.test)

                implementation(libs.assertk)
            }
        }

        jvmTest {
            dependencies {
                implementation(kotlin("test-junit5"))
                implementation(libs.junit.jupiter)
            }
        }

        jsTest {
            dependencies {
                implementation(kotlin("test-js"))
            }
        }
    }
}

mavenPublishing {
    // Credentials (mavenCentralUsername/-Password) and signing key (signingInMemoryKey*) are read
    // from Gradle properties,
    // e.g. ~/.gradle/gradle.properties or ORG_GRADLE_PROJECT_* environment variables
    publishToMavenCentral()
    // Without a key (local builds, publishToMavenLocal) nothing is signed; Central rejects unsigned
    // uploads
    if (providers.gradleProperty("signingInMemoryKey").isPresent) {
        signAllPublications()
    }

    pom {
        name.set("KDataLoader")
        description.set("A Kotlin implementation of dataloader")
        url.set(Constants.ProjectInfo.websiteUrl)

        licenses {
            license {
                name.set(Constants.ProjectInfo.License.name)
                url.set(Constants.ProjectInfo.License.url)
                distribution.set(Constants.ProjectInfo.License.distribution)
            }
        }
        developers {
            for (dev in Constants.ProjectInfo.developer) {
                developer {
                    id.set(dev.id)
                    name.set(dev.name)
                    email.set(dev.email)
                }
            }
        }
        scm {
            url.set(Constants.ProjectInfo.vcsUrl)
            connection.set(Constants.ProjectInfo.vcsConnection)
        }
    }
}

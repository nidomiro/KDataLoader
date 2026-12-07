plugins {
    alias(libs.plugins.kotlin.multiplatform)
    alias(libs.plugins.maven.publish)
}

group = "de.nidomiro"
version = "0.5.2" // x-release-please-version

repositories {
    mavenCentral()
}

@Suppress("UNUSED_VARIABLE")
kotlin {
    //Targets
    jvmToolchain(25)

    jvm {
        testRuns["test"].executionTask.configure {
            useJUnitPlatform()
        }
    }

    js {
        // binaries.executable()
        nodejs { }
        browser { }

        compilerOptions {
            sourceMap.set(true)
            moduleKind.set(org.jetbrains.kotlin.gradle.dsl.JsModuleKind.MODULE_UMD)
        }
    }

    @OptIn(org.jetbrains.kotlin.gradle.ExperimentalWasmDsl::class)
    wasmJs {
        nodejs { }
        // No browser { }: Karma tests need a Chrome with Wasm GC and exnref support (recent versions only)
    }

    val nativeTargets = arrayOf(
        "linuxX64",
        "macosX64", "macosArm64",
        "iosArm64", "iosX64", "iosSimulatorArm64",
        "tvosArm64", "tvosX64", "tvosSimulatorArm64",
        "watchosArm32", "watchosArm64", "watchosX64", "watchosSimulatorArm64",

        // Not supported by assertk
        // "mingwX64",

        // Not supported by coroutines
        // "wasm32", "linuxArm64", "linuxMips32", "linuxMipsel32",
    )

    for (target in nativeTargets) {
        when (target) {
            "linuxX64" -> linuxX64()
            "macosX64" -> macosX64()
            "macosArm64" -> macosArm64()
            "iosArm64" -> iosArm64()
            "iosX64" -> iosX64()
            "iosSimulatorArm64" -> iosSimulatorArm64()
            "tvosArm64" -> tvosArm64()
            "tvosX64" -> tvosX64()
            "tvosSimulatorArm64" -> tvosSimulatorArm64()
            "watchosArm32" -> watchosArm32()
            "watchosArm64" -> watchosArm64()
            "watchosX64" -> watchosX64()
            "watchosSimulatorArm64" -> watchosSimulatorArm64()
        }
    }




    sourceSets {

        commonMain {
            dependencies {
                implementation(libs.kotlinx.coroutines.core)
                //implementation("org.jetbrains.kotlin:atomicfu:1.6.4") // Workaround for https://github.com/Kotlin/kotlinx.coroutines/issues/3305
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
    // Credentials (mavenCentralUsername/-Password) and signing key (signingInMemoryKey*) are read from Gradle properties,
    // e.g. ~/.gradle/gradle.properties or ORG_GRADLE_PROJECT_* environment variables
    publishToMavenCentral()
    // Without a key (local builds, publishToMavenLocal) nothing is signed; Central rejects unsigned uploads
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
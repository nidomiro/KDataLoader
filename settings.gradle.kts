plugins {
    // Downloads the JDK of a toolchain that is not installed, e.g. Java 17 for the jvmJava17Test
    // task
    id("org.gradle.toolchains.foojay-resolver-convention") version "1.0.0"
}

rootProject.name = "KDataLoader"

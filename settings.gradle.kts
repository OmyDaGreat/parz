pluginManagement {
    includeBuild("build-logic")

    repositories {
        google()
        mavenCentral()
        gradlePluginPortal()
    }
}

plugins {
    id("org.gradle.toolchains.foojay-resolver-convention") version "1.0.0"
}

dependencyResolutionManagement {
    repositories {
        google()
        mavenCentral()
    }
}

rootProject.name = "parz"
include(":bom")
include(":idl:model")
include(":idl:syntax")
include(":idl:encoding")
include(":tooling:cli")
include(":core")
include(":ir")

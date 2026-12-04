plugins {
    id("org.jetbrains.kotlin.multiplatform")
    id("com.android.kotlin.multiplatform.library")
    id("org.jmailen.kotlinter")
    id("parz.docs")
}

val libs = the<VersionCatalogsExtension>().named("libs")

kotlin {
    jvmToolchain(25)

    jvm {
        testRuns["test"].executionTask.configure {
            useJUnitPlatform()
        }
    }

    android {
        namespace = "${project.group}${project.path.replace(':', '.')}"
        compileSdk =
            libs
                .findVersion("android-compileSdk")
                .get()
                .requiredVersion
                .toInt()
        minSdk =
            libs
                .findVersion("android-minSdk")
                .get()
                .requiredVersion
                .toInt()

        withJava()
        withHostTest {}
        withDeviceTest {}
    }

    iosX64()
    iosArm64()
    iosSimulatorArm64()

    js {
        nodejs()
    }

    applyDefaultHierarchyTemplate()

    sourceSets {
        commonTest.dependencies {
            implementation(libs.findLibrary("kotlin-test").get())
        }
    }

    compilerOptions {
        freeCompilerArgs.add("-Xreturn-value-checker=full")
        optIn.add("kotlin.text.unicode.ExperimentalUnicodeApi")
    }
}

tasks.withType<org.jmailen.gradle.kotlinter.tasks.LintTask>().configureEach { exclude(ktlintUnparseable) }
tasks.withType<org.jmailen.gradle.kotlinter.tasks.FormatTask>().configureEach { exclude(ktlintUnparseable) }

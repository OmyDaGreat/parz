plugins {
    id("org.jetbrains.kotlin.jvm")
    id("org.jmailen.kotlinter")
    id("parz.docs")
}

val libs = the<VersionCatalogsExtension>().named("libs")

kotlin {
    jvmToolchain(25)

    compilerOptions {
        freeCompilerArgs.add("-Xreturn-value-checker=full")
        optIn.add("kotlin.text.unicode.ExperimentalUnicodeApi")
    }
}

dependencies {
    testImplementation(libs.findLibrary("kotlin-test").get())
}

tasks.test {
    useJUnitPlatform()
}

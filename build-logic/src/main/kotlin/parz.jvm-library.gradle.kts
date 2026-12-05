plugins {
    id("org.jetbrains.kotlin.jvm")
    id("parz.ktlint")
    id("parz.docs")
}

val libs = the<VersionCatalogsExtension>().named("libs")

kotlin {
    jvmToolchain(25)

    compilerOptions {
        freeCompilerArgs.addAll(
            "-Xreturn-value-checker=full",
            "-Xstrict-equality-for-structural-classes",
            "-Xcompanion-blocks-and-extensions",
            "-Xname-based-destructuring=name-mismatch",
        )
        optIn.add("kotlin.text.unicode.ExperimentalUnicodeApi")
    }
}

dependencies {
    testImplementation(libs.findLibrary("kotlin-test").get())
}

tasks.test {
    useJUnitPlatform()
}

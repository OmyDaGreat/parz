val libs = the<VersionCatalogsExtension>().named("libs")

val ktlint = configurations.create("ktlint") {
    isCanBeConsumed = false
    isCanBeDeclared = true
    isCanBeResolved = true
    attributes {
        attribute(Usage.USAGE_ATTRIBUTE, objects.named(Usage.JAVA_RUNTIME))
        attribute(Bundling.BUNDLING_ATTRIBUTE, objects.named(Bundling.SHADOWED))
    }
}

dependencies {
    add("ktlint", libs.findLibrary("ktlint").get())
}

val ktlintSources = fileTree("src") { include("**/*.kt", "**/*.kts") }
val ktlintPatterns = listOf("src/**/*.kt", "src/**/*.kts")

val lintKotlin = tasks.register<JavaExec>("lintKotlin") {
    group = LifecycleBasePlugin.VERIFICATION_GROUP
    description = "Checks Kotlin code style with ktlint."
    val report = layout.buildDirectory.file("reports/ktlint/lint.txt")
    inputs.files(ktlintSources).withPathSensitivity(PathSensitivity.RELATIVE)
    inputs.file(rootProject.file(".editorconfig")).withPathSensitivity(PathSensitivity.RELATIVE)
    outputs.file(report)
    classpath = ktlint
    mainClass.set("io.github.ktlint.core.Main")
    workingDir = projectDir
    args(listOf("--relative", "--reporter=plain", "--reporter=plain,output=${report.get().asFile}") + ktlintPatterns)
}

tasks.register<JavaExec>("formatKotlin") {
    group = "formatting"
    description = "Formats Kotlin code with ktlint."
    classpath = ktlint
    mainClass.set("io.github.ktlint.core.Main")
    workingDir = projectDir
    jvmArgs("--add-opens=java.base/java.lang=ALL-UNNAMED")
    args(listOf("--relative", "--format") + ktlintPatterns)
}

tasks.named("check") { dependsOn(lintKotlin) }

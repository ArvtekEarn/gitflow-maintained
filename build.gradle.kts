import org.jetbrains.intellij.platform.gradle.TestFrameworkType
import org.jetbrains.intellij.platform.gradle.tasks.VerifyPluginTask

// Maintained fork of OpherV/gitflow4idea (Apache-2.0), rebuilt for IntelliJ Platform 2025.3+.
plugins {
    id("java")
    id("org.jetbrains.intellij.platform") version "2.10.5"
}

group = "dev.arvtek"
version = providers.gradleProperty("pluginVersion").get()

repositories {
    mavenCentral()
    intellijPlatform { defaultRepositories() }
}

dependencies {
    intellijPlatform {
        intellijIdea("2025.3")
        bundledPlugin("Git4Idea")
        bundledPlugin("com.intellij.tasks")
        pluginVerifier()
        testFramework(TestFrameworkType.Platform)
    }
    testImplementation("junit:junit:4.13.2")
    testImplementation("org.opentest4j:opentest4j:1.3.0")
}

java { toolchain { languageVersion = JavaLanguageVersion.of(21) } }
tasks.withType<JavaCompile> { options.compilerArgs.add("-Xlint:deprecation") }

intellijPlatform {
    buildSearchableOptions = false
    pluginConfiguration {
        id = "dev.arvtek.gitflow"
        name = "Git Flow Integration (Maintained)"
        version = project.version.toString()
        ideaVersion { sinceBuild = "253"; untilBuild = provider { null } }
    }
    pluginVerification {
        ides {
            providers.gradleProperty("verifyIdes").orNull?.split(',')?.forEach { create("IU", it.trim()) }
                ?: create("IU", "2025.3.1")
        }
        failureLevel = listOf(
            VerifyPluginTask.FailureLevel.COMPATIBILITY_PROBLEMS,
            VerifyPluginTask.FailureLevel.INVALID_PLUGIN,
            VerifyPluginTask.FailureLevel.MISSING_DEPENDENCIES,
        )
    }
}

tasks {
    // keeps the test JVM small (CI boxes with 2 GB)
    verifyPlugin { maxHeapSize = providers.gradleProperty("verifierHeap").getOrElse("1300m") }
    test {
        maxHeapSize = "1100m"
        // put git-flow (AVH) on PATH for the end-to-end test: -PgitflowBin=/path/to/dir
        providers.gradleProperty("gitflowBin").orNull?.let { environment("PATH", it + ":" + System.getenv("PATH")) }
        testLogging { events("passed", "failed", "skipped"); exceptionFormat = org.gradle.api.tasks.testing.logging.TestExceptionFormat.FULL }
    }
}

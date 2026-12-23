import org.gradle.api.artifacts.Configuration

plugins {
    id("com.android.application") version "9.3.1"
    id("org.jetbrains.kotlin.plugin.compose") version "2.4.21"
    id("com.diffplug.spotless") version "8.12.0"
}

spotless {
    kotlin {
        target("src/**/*.kt")
        ktlint("1.8.0")
    }
    kotlinGradle {
        target("build.gradle.kts", "../settings.gradle.kts")
        ktlint("1.8.0")
    }
}

configurations.configureEach {
    when {
        name == "androidLintTool" -> {
            resolutionStrategy.force(
                "com.google.guava:guava:33.8.0-jre",
                "org.bouncycastle:bcprov-jdk18on:1.87",
                "org.bouncycastle:bcpkix-jdk18on:1.87",
                "org.bouncycastle:bcutil-jdk18on:1.87",
                "org.apache.commons:commons-lang3:3.22.0",
                "org.apache.httpcomponents:httpclient:4.5.14",
            )
        }

        name.startsWith("unified-test-platform-") -> {
            resolutionStrategy.force("com.google.guava:guava:33.8.0-jre")
        }

        // The Android project also exposes auxiliary configurations used by dependency reporting.
        // A force applies only when Guava is present; it does not add a dependency to the APK.
        else -> {
            resolutionStrategy.force("com.google.guava:guava:33.8.0-android")
        }
    }
}

tasks.register("verifyToolingGuava") {
    doLast {
        val host = buildscript.configurations.getByName("classpath")
        val lintTool = configurations.getByName("androidLintTool")
        val testCore = configurations.getByName("unified-test-platform-core")
        val testCompile = configurations.getByName("debugAndroidTestCompileClasspath")
        val testRuntime = configurations.getByName("debugAndroidTestRuntimeClasspath")
        val releaseRuntime = configurations.getByName("releaseRuntimeClasspath")
        val guava = { config: Configuration ->
            config.incoming.resolutionResult.allComponents
                .mapNotNull { it.moduleVersion }
                .filter { it.group == "com.google.guava" && it.name == "guava" }
                .map { it.version }
                .toSet()
        }
        check(guava(host) == setOf("33.8.0-jre")) { "Unexpected build classpath Guava version" }
        check(guava(lintTool) == setOf("33.8.0-jre")) { "Unexpected Android lint tool Guava version" }
        val versions = lintTool.incoming.resolutionResult.allComponents.mapNotNull { it.moduleVersion }
        val expected = mapOf(
            "org.bouncycastle:bcprov-jdk18on" to "1.87",
            "org.bouncycastle:bcpkix-jdk18on" to "1.87",
            "org.bouncycastle:bcutil-jdk18on" to "1.87",
            "org.apache.commons:commons-lang3" to "3.22.0",
            "org.apache.httpcomponents:httpclient" to "4.5.14",
        )
        val selected = versions.filter { "${it.group}:${it.name}" in expected }.associate { "${it.group}:${it.name}" to it.version }
        check(selected == expected) { "Unexpected host lint dependency versions: $selected" }

        check(guava(testCore) == setOf("33.8.0-jre")) { "Unexpected host test Guava version" }
        for (configuration in listOf(testCompile, testRuntime)) {
            val selected = guava(configuration)
            check(selected.all { it == "33.8.0-android" }) {
                "Unexpected Android test Guava versions for ${configuration.name}: $selected"
            }
        }
        check(guava(releaseRuntime).isEmpty()) { "Guava must not be added to the release APK" }
    }
}

val isolatedQa = providers.gradleProperty("signalMapIsolatedQa").map(String::toBooleanStrict).orElse(false)

android {
    namespace = "dev.sudopy.signalmap"
    compileSdk {
        version = release(37) {
            minorApiLevel = 1
        }
    }
    defaultConfig {
        applicationId = "dev.sudopy.signalmap"
        minSdk = 26
        targetSdk = 36
        versionCode = 8
        versionName = "0.2.3"
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }
    val shrinkRelease = providers.gradleProperty("signalMapShrinkRelease").map(String::toBoolean).orElse(true)
    buildTypes {
        debug {
            if (isolatedQa.get()) applicationIdSuffix = ".glassqa"
        }
        release {
            isMinifyEnabled = shrinkRelease.get()
            isShrinkResources = shrinkRelease.get()
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
        }
    }
    buildFeatures {
        compose = true
        buildConfig = true
    }
    bundle {
        // The in-app picker must work offline even for languages outside the device locale list.
        language { enableSplit = false }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    lint { warningsAsErrors = false }
}

// These host-only configurations are registered by AGP's Unified Test Platform.
val testToolConfigurations = listOf(
    "unified-test-platform-core",
    "unified-test-platform-android-test-plugin-host-emulator-control",
)
val testToolNettyVersion = "4.1.137.Final"
configurations.configureEach {
    if (name in testToolConfigurations) {
        withDependencies {
            add(project.dependencies.enforcedPlatform("io.netty:netty-bom:$testToolNettyVersion"))
        }
    }
}

tasks.register("verifyTestToolNetty") {
    doLast {
        testToolConfigurations.forEach { configurationName ->
            val modules = configurations.getByName(configurationName).incoming.resolutionResult.allComponents
                .mapNotNull { it.moduleVersion }
                .filter { it.group == "io.netty" && it.name != "netty-bom" }
            check(modules.any { it.name == "netty-handler" } && modules.all { it.version == testToolNettyVersion }) {
                "$configurationName did not resolve the expected Netty runtime: $modules"
            }
            logger.lifecycle("$configurationName uses Netty $testToolNettyVersion")
        }
    }
}

dependencies {
    implementation(platform("androidx.compose:compose-bom:2026.12.00"))
    implementation("androidx.activity:activity-compose:1.13.1")
    implementation("androidx.fragment:fragment:1.9.2")
    implementation("androidx.appcompat:appcompat:1.8.0")
    implementation("androidx.compose.foundation:foundation")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.material:material-icons-extended")
    implementation("androidx.compose.ui:ui")
    implementation("androidx.core:core-ktx:1.20.0")
    implementation("androidx.lifecycle:lifecycle-runtime-ktx:2.11.1")
    implementation("org.maplibre.gl:android-sdk:13.8.0")
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.11.1")
    testImplementation("junit:junit:4.13.2")
    androidTestImplementation(platform("androidx.compose:compose-bom:2026.12.00"))
    androidTestImplementation("androidx.compose.ui:ui-test-junit4")
    androidTestImplementation("androidx.test.ext:junit:1.3.0")
    androidTestImplementation("androidx.test:runner:1.7.0")
    androidTestImplementation("androidx.test.espresso:espresso-core:3.7.0")
    debugImplementation("androidx.compose.ui:ui-test-manifest")
}

tasks.register("verifyKotlinBuildPlugin") {
    doLast {
        val kotlin = buildscript.configurations.getByName("classpath").incoming.resolutionResult.allComponents
            .mapNotNull { it.moduleVersion }
            .filter { it.group == "org.jetbrains.kotlin" && it.name == "kotlin-gradle-plugin" }
            .map { it.version }
            .toSet()
        check(kotlin == setOf("2.4.21")) { "Unexpected Kotlin Gradle plugin versions: $kotlin" }
        val home = System.getenv("ANDROID_HOME") ?: "unset"
        val platforms = java.io.File(home, "platforms").list()?.sorted()?.joinToString(",") ?: "none"
        println("::warning title=DIAG SDK::home=$home platforms=$platforms")
        listOf("debugCompileClasspath", "debugRuntimeClasspath", "debugAndroidTestCompileClasspath").forEach { name ->
            try {
                val comps = configurations.getByName(name).incoming.resolutionResult.allComponents
                    .mapNotNull { it.moduleVersion }
                    .map { "${it.group}:${it.name}:${it.version}" }
                    .sorted()
                println("::warning title=DIAG $name::" + comps.joinToString(" ").take(3000))
            } catch (e: Exception) {
                println("::warning title=DIAG $name FAIL::" + (e.message ?: e.toString()).replace("\n", " | ").take(1500))
            }
        }
    }
}

// The host-side test result listener also uses the AGP SDK helper dependency tree.
configurations.configureEach {
    if (name == "unified-test-platform-android-test-plugin-result-listener-gradle") {
        resolutionStrategy.force(
            "org.bouncycastle:bcprov-jdk18on:1.87",
            "org.bouncycastle:bcpkix-jdk18on:1.87",
            "org.bouncycastle:bcutil-jdk18on:1.87",
            "org.apache.commons:commons-lang3:3.22.0",
            "org.apache.httpcomponents:httpclient:4.5.14",
        )
    }
}

tasks.register("verifyAndroidBuildHelpers") {
    doLast {
        val host = buildscript.configurations.getByName("classpath")
        val listener = configurations.getByName("unified-test-platform-android-test-plugin-result-listener-gradle")
        val shared = mapOf("commons-lang3" to "3.22.0", "httpclient" to "4.5.14")
        val listenerCrypto = setOf("bcprov-jdk18on", "bcpkix-jdk18on", "bcutil-jdk18on")
            .associateWith { "1.87" }
        val scoped = mapOf(host to shared + mapOf("jose4j" to "0.9.7", "jdom2" to "2.0.6.1"), listener to shared + listenerCrypto)
        scoped.forEach { (configuration, expected) ->
            val selected = configuration.incoming.resolutionResult.allComponents
                .mapNotNull { it.moduleVersion }
                .filter { it.name in expected }
                .associate { it.name to it.version }
            check(selected == expected) { "Unexpected Android tooling dependency versions for ${configuration.name}: $selected" }
            logger.lifecycle("${configuration.name} build helper versions verified")
        }
    }
}


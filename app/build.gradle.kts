import org.gradle.api.artifacts.Configuration

plugins {
    alias(libs.plugins.android)
    alias(libs.plugins.compose)
    alias(libs.plugins.spotless)
}

spotless {
    kotlin {
        target("src/**/*.kt")
        ktlint(libs.versions.ktlint.get())
    }
    kotlinGradle {
        target("build.gradle.kts", "../settings.gradle.kts")
        ktlint(libs.versions.ktlint.get())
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
    compileSdk = 36
    defaultConfig {
        applicationId = "dev.sudopy.signalmap"
        minSdk = 26
        targetSdk = 36
        versionCode = 10
        versionName = "0.3.1"
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }
    val shrinkRelease = providers.gradleProperty("signalMapShrinkRelease").map(String::toBoolean).orElse(true)
    signingConfigs {
        // This key is worth nothing. It only lets test builds update each other.
        create("preview") {
            storeFile = rootProject.file("test.p12")
            storePassword = "testtest"
            keyAlias = "test"
            keyPassword = "testtest"
        }
    }
    buildTypes {
        debug {
            if (isolatedQa.get()) applicationIdSuffix = ".glassqa"
        }
        release {
            isMinifyEnabled = shrinkRelease.get()
            // Phones have ARM processors. The Intel map engines would make the download about 10 MB larger.
            // Many Intel Chromebooks can translate ARM apps.
            //noinspection ChromeOsAbiSupport
            ndk { abiFilters += listOf("arm64-v8a", "armeabi-v7a") }
            isShrinkResources = shrinkRelease.get()
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
        }
        // Built like the release, with its own id, so it sits next to the real app.
        create("preview") {
            initWith(getByName("release"))
            applicationIdSuffix = ".test"
            versionNameSuffix = "-test"
            signingConfig = signingConfigs.getByName("preview")
            matchingFallbacks += "release"
        }
    }
    // Packed, the map engine makes the download half as large. It takes about the same space once installed.
    packaging { jniLibs { useLegacyPackaging = true } }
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
    lint { warningsAsErrors = true }
    // Tests that need no real map run on the computer and on a device.
    sourceSets {
        getByName("test").kotlin.directories.add("src/sharedTest/java")
        getByName("androidTest").kotlin.directories.add("src/sharedTest/java")
    }
    testOptions.unitTests {
        isIncludeAndroidResources = true
        all {
            it.maxParallelForks = 3
            it.maxHeapSize = "2g"
            it.systemProperty("pictures", rootProject.file("build/pictures").path)
            it.systemProperty("looks", providers.gradleProperty("looks").getOrElse(""))
            if (providers.environmentVariable("GITHUB_ACTIONS").orNull == "true") {
                it.systemProperty("robolectric.dependency.repo.url", "https://maven-central.storage-download.googleapis.com/maven2")
                it.systemProperty("robolectric.dependency.repo.id", "mirror")
            }
        }
    }
}

// These host-only configurations are registered by AGP's Unified Test Platform.
val testToolConfigurations = listOf(
    "unified-test-platform-core",
    "unified-test-platform-android-test-plugin-host-emulator-control",
)
val testToolNettyVersion = "4.2.22.Final"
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
    implementation(platform(libs.compose.bom))
    implementation(libs.activity.compose)
    implementation(libs.fragment)
    implementation(libs.appcompat)
    implementation(libs.compose.foundation)
    implementation(libs.compose.material3)
    implementation(libs.compose.icons)
    implementation(libs.compose.ui)
    implementation(libs.core)
    implementation(libs.lifecycle.runtime)
    implementation(libs.maplibre)
    implementation(libs.lifecycle.compose)
    implementation(libs.lifecycle.viewmodel)
    testImplementation(libs.junit)
    testImplementation(platform(libs.compose.bom))
    testImplementation(libs.compose.test)
    testImplementation(libs.test.junit)
    testImplementation(libs.test.espresso)
    testImplementation(libs.robolectric)
    androidTestImplementation(platform(libs.compose.bom))
    androidTestImplementation(libs.compose.test)
    androidTestImplementation(libs.test.junit)
    androidTestImplementation(libs.test.runner)
    androidTestImplementation(libs.test.espresso)
    debugImplementation(libs.compose.test.manifest)
}

tasks.register("verifyKotlinBuildPlugin") {
    doLast {
        val kotlin = buildscript.configurations.getByName("classpath").incoming.resolutionResult.allComponents
            .mapNotNull { it.moduleVersion }
            .filter { it.group == "org.jetbrains.kotlin" && it.name == "kotlin-gradle-plugin" }
            .map { it.version }
            .toSet()
        check(kotlin == setOf(libs.versions.kotlin.get())) { "Unexpected Kotlin Gradle plugin versions: $kotlin" }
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

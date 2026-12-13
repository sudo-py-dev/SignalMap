import java.util.Properties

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

val local = Properties().apply {
    rootProject.file("local.properties").takeIf { it.isFile }?.inputStream()?.use { load(it) }
}
val mapsKey = (providers.environmentVariable("MAPS_API_KEY").orNull ?: local.getProperty("MAPS_API_KEY"))
    .orEmpty().trim()
require(mapsKey.isEmpty() || mapsKey.matches(Regex("[A-Za-z0-9_-]+"))) { "Invalid Maps key format" }
val requireMapsKey = providers.gradleProperty("signalMapRequireMapsKey").map(String::toBooleanStrict).orElse(false)
require(!requireMapsKey.get() || mapsKey.isNotEmpty()) {
    "This build requires MAPS_API_KEY. Configure it in local.properties or the build environment. See the Maps setup in README.md."
}
val isolatedQa = providers.gradleProperty("signalMapIsolatedQa").map(String::toBooleanStrict).orElse(false)

android {
    namespace = "dev.sudopy.signalmap"
    compileSdk = 35
    defaultConfig {
        applicationId = "dev.sudopy.signalmap"
        minSdk = 26
        targetSdk = 35
        versionCode = 1
        versionName = "0.1.0"
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
        manifestPlaceholders["mapsApiKey"] = mapsKey
        buildConfigField("boolean", "HAS_MAPS_KEY", mapsKey.isNotBlank().toString())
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
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    lint { warningsAsErrors = false }
}

dependencies {
    implementation(platform("androidx.compose:compose-bom:2024.06.00"))
    implementation("androidx.activity:activity-compose:1.9.0")
    implementation("androidx.fragment:fragment:1.9.1")
    implementation("androidx.appcompat:appcompat:1.8.0")
    implementation("androidx.compose.foundation:foundation")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.material:material-icons-extended")
    implementation("androidx.compose.ui:ui")
    implementation("androidx.core:core-ktx:1.13.1")
    implementation("androidx.lifecycle:lifecycle-runtime-ktx:2.8.2")
    implementation("com.google.maps.android:maps-compose:4.4.1")
    testImplementation("junit:junit:4.13.2")
    androidTestImplementation(platform("androidx.compose:compose-bom:2024.06.00"))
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
    }
}

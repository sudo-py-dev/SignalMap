pluginManagement {
    repositories {
        google()
        if (providers.environmentVariable("GITHUB_ACTIONS").orNull == "true") {
            maven(url = "https://maven-central.storage-download.googleapis.com/maven2")
        }
        mavenCentral()
        gradlePluginPortal()
    }
}
// Keep AGP's host-side cryptography libraries aligned without changing app dependencies.
gradle.beforeProject {
    buildscript.configurations.named("classpath") {
        resolutionStrategy.force(
            "org.bouncycastle:bcprov-jdk18on:1.85",
            "org.bouncycastle:bcpkix-jdk18on:1.85",
            "org.bouncycastle:bcutil-jdk18on:1.85",
        )
    }
}

dependencyResolutionManagement {
    repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
    repositories {
        google()
        if (providers.environmentVariable("GITHUB_ACTIONS").orNull == "true") {
            maven(url = "https://maven-central.storage-download.googleapis.com/maven2")
        }
        mavenCentral()
    }
}
// The Android Gradle Plugin runs on the host JVM and needs the JRE variant.
gradle.beforeProject {
    buildscript.configurations.named("classpath") {
        resolutionStrategy.force("com.google.guava:guava:33.8.0-android")
    }
}
rootProject.name = "SignalMap"
include(":app")

// Fix host-only dependencies used by Android build tooling, not the on-device runtime.
gradle.beforeProject {
    buildscript.configurations.named("classpath") {
        resolutionStrategy.force(
            "org.apache.commons:commons-lang3:3.18.0",
            "org.apache.httpcomponents:httpclient:4.5.14",
            "org.bitbucket.b_c:jose4j:0.9.6",
            "org.jdom:jdom2:2.0.6.1",
        )
    }
}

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
rootProject.name = "SignalMap"
include(":app")

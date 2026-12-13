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

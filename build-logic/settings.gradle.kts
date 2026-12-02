pluginManagement {
    repositories {
        // What the plugins bring (Kotlin's libraries and more) from Google's mirror of Maven Central first: the plugin
        // portal only redirects those to Maven Central, which rate-limits shared hosts (HTTP 429) and so failed CI.
        // The portal for what only it has, the plugins themselves; Maven Central last.
        maven("https://maven-central.storage-download.googleapis.com/maven2/") { name = "MavenCentralMirror" }
        gradlePluginPortal()
        mavenCentral()
    }
}

dependencyResolutionManagement {
    repositories {
        google()
        // Google's mirror of Maven Central first: Maven Central rate-limits shared hosts (HTTP 429), which kept
        // dependencies from cloud sessions. Maven Central itself stays behind it for anything the mirror lacks.
        maven("https://maven-central.storage-download.googleapis.com/maven2/") { name = "MavenCentralMirror" }
        mavenCentral()
    }
    versionCatalogs {
        create("libs") {
            from(files("../gradle/libs.versions.toml"))
        }
    }
}

rootProject.name = "build-logic"

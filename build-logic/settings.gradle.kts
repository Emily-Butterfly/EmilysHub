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

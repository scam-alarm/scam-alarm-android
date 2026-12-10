pluginManagement {
    repositories {
        google()
        mavenCentral()
        gradlePluginPortal()
    }
}

dependencyResolutionManagement {
    repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
    repositories {
        google()
        // Google's official copy of Maven Central first (Jon, 10 Dec 2026): Central limits
        // downloads of the large Robolectric jars per address.
        maven("https://maven-central.storage-download.googleapis.com/maven2")
        mavenCentral()
    }
}

rootProject.name = "scam-alarm-android"

include(":core")
include(":rules-cli")

// The app module needs the Android SDK. Machines without it (CI for the core,
// cloud sessions) still build and test :core. Android Studio always has an SDK.
val localProps = java.util.Properties().apply {
    val f = file("local.properties")
    if (f.exists()) f.inputStream().use { load(it) }
}
// Blank counts as unset, so CI can skip the app with ANDROID_HOME="".
val hasAndroidSdk = !localProps.getProperty("sdk.dir").isNullOrBlank() ||
    !System.getenv("ANDROID_HOME").isNullOrBlank() || !System.getenv("ANDROID_SDK_ROOT").isNullOrBlank()
gradle.extensions.extraProperties["withAndroidApp"] = hasAndroidSdk
if (hasAndroidSdk) {
    include(":app")
} else {
    logger.lifecycle("No Android SDK found: building :core only (set sdk.dir in local.properties or ANDROID_HOME to include :app).")
}

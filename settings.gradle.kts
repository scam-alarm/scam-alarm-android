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
        mavenCentral()
    }
}

rootProject.name = "scam-alarm-android"

include(":core")

// The app module needs the Android SDK. Machines without it (CI for the core,
// cloud sessions) still build and test :core. Android Studio always has an SDK.
val localProps = java.util.Properties().apply {
    val f = file("local.properties")
    if (f.exists()) f.inputStream().use { load(it) }
}
val hasAndroidSdk = localProps.getProperty("sdk.dir") != null ||
    System.getenv("ANDROID_HOME") != null || System.getenv("ANDROID_SDK_ROOT") != null
gradle.extensions.extraProperties["withAndroidApp"] = hasAndroidSdk
if (hasAndroidSdk) {
    include(":app")
} else {
    logger.lifecycle("No Android SDK found: building :core only (set sdk.dir in local.properties or ANDROID_HOME to include :app).")
}

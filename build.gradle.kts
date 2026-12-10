// Plugins go on the root build classpath so the Kotlin and Android plugins share
// one classloader. The Android Gradle Plugin is only added when an Android SDK is
// present (see settings.gradle.kts), so :core builds anywhere with just a JDK.
buildscript {
    val libs = project.extensions.getByType<VersionCatalogsExtension>().named("libs")
    val withAndroidApp = gradle.extensions.extraProperties["withAndroidApp"] as Boolean
    repositories {
        google()
        mavenCentral()
        gradlePluginPortal()
    }
    dependencies {
        classpath("org.jetbrains.kotlin:kotlin-gradle-plugin:${libs.findVersion("kotlin").get()}")
        if (withAndroidApp) {
            classpath("com.android.tools.build:gradle:${libs.findVersion("agp").get()}")
            classpath("org.jetbrains.kotlin:compose-compiler-gradle-plugin:${libs.findVersion("kotlin").get()}")
            classpath("com.google.devtools.ksp:symbol-processing-gradle-plugin:${libs.findVersion("ksp").get()}")
        }
    }
}

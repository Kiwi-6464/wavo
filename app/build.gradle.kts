plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.ksp)
}

android {
    namespace = "app.geluidsbibliotheek"
    compileSdk = 35

    defaultConfig {
        applicationId = "app.geluidsbibliotheek"
        minSdk = 26
        targetSdk = 35
        versionCode = 2
        versionName = "0.2.0"
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
        // yt-dlp ships Python per ABI (about 20 MB each): phones only, so the APK stays small.
        ndk { abiFilters += listOf("arm64-v8a", "armeabi-v7a") }
        // Client ID of the Spotify app made for Wavo on developer.spotify.com. Set wavo.spotifyClientId in
        // gradle.properties so people only tap "Connect"; empty means it is typed in Settings instead.
        buildConfigField("String", "SPOTIFY_CLIENT_ID", "\"${project.findProperty("wavo.spotifyClientId") ?: ""}\"")
    }

    // yt-dlp runs Python from the extracted native library folder.
    packaging { jniLibs { useLegacyPackaging = true } }

    buildTypes {
        release {
            // R8 shrinks and optimises the code: a much faster app than the debug build.
            isMinifyEnabled = true
            isShrinkResources = true
            // Signed with the debug key, so it installs over the debug build and keeps the library.
            signingConfig = signingConfigs.getByName("debug")
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
        }
    }

    // Matches the JDK 21 Gradle runs on, so KSP (Room code generation) and Kotlin agree on the JVM target.
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_21
        targetCompatibility = JavaVersion.VERSION_21
    }

    buildFeatures {
        compose = true
        buildConfig = true
    }

    sourceSets {
        getByName("androidTest") {
            // Exported Room schemas are used by the migration test.
            assets.srcDirs(files("$projectDir/schemas"))
        }
    }
}

ksp {
    arg("room.schemaLocation", "$projectDir/schemas")
}

dependencies {
    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.foundation)
    implementation(libs.androidx.compose.material3)
    implementation(libs.androidx.compose.material.icons)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.androidx.navigation.compose)
    implementation(libs.androidx.datastore.preferences)
    implementation(libs.androidx.room.runtime)
    implementation(libs.androidx.room.ktx)
    ksp(libs.androidx.room.compiler)
    implementation(libs.androidx.media3.exoplayer)
    implementation(libs.androidx.media3.session)
    implementation(libs.kotlinx.coroutines.android)
    implementation(libs.youtubedl.android)
    implementation(libs.androidx.browser)
    implementation(libs.spotify.auth)

    testImplementation(libs.junit)
    testImplementation(libs.org.json) // Android's org.json is a stub in plain unit tests

    androidTestImplementation(libs.androidx.test.ext.junit)
    androidTestImplementation(libs.androidx.test.runner)
    androidTestImplementation(libs.androidx.room.testing)
}

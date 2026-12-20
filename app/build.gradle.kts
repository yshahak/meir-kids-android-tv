import java.util.Properties

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}

// Release signing is optional: point KEYSTORE_PROPERTIES at a properties file
// (storeFile, storePassword, keyAlias, keyPassword) or drop keystore.properties in the repo root (git-ignored).
// Without it, assembleRelease is signed with the local debug key so anyone can build from source.
val keystoreProps = Properties().apply {
    val path = System.getenv("KEYSTORE_PROPERTIES") ?: rootProject.file("keystore.properties").path
    val f = file(path)
    if (f.exists()) f.reader().use { load(it) }
}
val catalogUrl = (project.findProperty("catalogUrl") as String?)
    ?: "https://raw.githubusercontent.com/yshahak/meir-kids-android-tv/main/catalog/catalog.tsv"

android {
    namespace = "com.meirkids.tv"
    compileSdk = 34
    defaultConfig {
        applicationId = "com.meirkids.tv"
        minSdk = 26
        targetSdk = 34
        versionCode = 7
        versionName = "1.2"
        buildConfigField("String", "CATALOG_URL", "\"" + catalogUrl + "\"")
    }
    signingConfigs {
        create("release") {
            if (keystoreProps.getProperty("storeFile") != null) {
                storeFile = file(keystoreProps.getProperty("storeFile"))
                storePassword = keystoreProps.getProperty("storePassword")
                keyAlias = keystoreProps.getProperty("keyAlias")
                keyPassword = keystoreProps.getProperty("keyPassword")
            }
        }
    }
    buildFeatures { buildConfig = true }
    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            signingConfig = if (keystoreProps.getProperty("storeFile") != null) signingConfigs.getByName("release")
                            else signingConfigs.getByName("debug")
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions { jvmTarget = "17" }
}

dependencies {
    implementation("androidx.appcompat:appcompat:1.7.0")
    implementation("androidx.recyclerview:recyclerview:1.3.2")
    implementation("androidx.lifecycle:lifecycle-runtime-ktx:2.6.2")
    implementation("androidx.media3:media3-exoplayer:1.4.1")
    implementation("androidx.media3:media3-exoplayer-hls:1.4.1")
    implementation("androidx.media3:media3-ui:1.4.1")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.8.1")
    implementation("io.coil-kt:coil:2.6.0")
    implementation("com.google.zxing:core:3.5.3")
    testImplementation("junit:junit:4.13.2")
}

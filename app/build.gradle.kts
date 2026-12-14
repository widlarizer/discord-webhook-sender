plugins {
    id("com.android.application")
}

android {
    namespace = "com.yourname.webhooksender"
    compileSdk = 36

    defaultConfig {
        applicationId = "com.yourname.webhooksender"
        minSdk = 26
        targetSdk = 36
        versionCode = 1
        versionName = "1.0"
    }

    // Release signing is read from Gradle properties (e.g. ~/.gradle/gradle.properties),
    // so no passwords ever live in this project. See README.md.
    val keystorePath = providers.gradleProperty("RELEASE_STORE_FILE").orNull
    signingConfigs {
        if (keystorePath != null) create("release") {
            storeFile = file(keystorePath)
            storePassword = providers.gradleProperty("RELEASE_STORE_PASSWORD").get()
            keyAlias = providers.gradleProperty("RELEASE_KEY_ALIAS").get()
            keyPassword = providers.gradleProperty("RELEASE_KEY_PASSWORD").get()
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"))
            signingConfigs.findByName("release")?.let { signingConfig = it }
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
}

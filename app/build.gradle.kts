plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.plugin.compose")
}

android {
    namespace = "com.fishbot"
    compileSdk {
        version = release(37) {
            minorApiLevel = 2
        }
    }
    buildToolsVersion = "37.0.0"

    defaultConfig {
        applicationId = "com.fishbot"
        minSdk = 29
        targetSdk = 34
        versionCode = 41
        versionName = "1.20.0"
    }

    signingConfigs {
        create("releaseEnv") {
            val storePath = System.getenv("FISHBOT_KEYSTORE")
            if (storePath != null) {
                storeFile = file(storePath)
                storePassword = System.getenv("FISHBOT_KEYSTORE_PASSWORD")
                keyAlias = System.getenv("FISHBOT_KEY_ALIAS")
                keyPassword = System.getenv("FISHBOT_KEY_PASSWORD")
            }
        }
    }

    buildTypes {
        debug {
            isMinifyEnabled = false
            isShrinkResources = false
            isDebuggable = true
        }
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            isDebuggable = false
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro",
            )
            // ponytail: no release keystore in CI -> sign with the debug key so
            // the artifact is installable. Set FISHBOT_KEYSTORE (+ password,
            // alias, key password) for a real release signature.
            signingConfig = if (System.getenv("FISHBOT_KEYSTORE") != null) {
                signingConfigs.getByName("releaseEnv")
            } else {
                signingConfigs.getByName("debug")
            }
        }
    }

    dependenciesInfo {
        includeInApk = false
        includeInBundle = false
    }

    buildFeatures {
        compose = true
        buildConfig = true
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    packaging {
        resources.excludes += "/META-INF/{AL2.0,LGPL2.1}"
        resources.excludes += "/META-INF/*.version"
        resources.excludes += "/META-INF/DEPENDENCIES"
        resources.excludes += "/META-INF/LICENSE*"
        resources.excludes += "/META-INF/NOTICE*"
    }

    testOptions {
        unitTests.isReturnDefaultValues = true
    }
}

dependencies {
    implementation(platform("androidx.compose:compose-bom:2026.12.00"))
    implementation("androidx.core:core-ktx:1.20.0")
    implementation("androidx.activity:activity-compose:1.13.1")
    implementation("androidx.lifecycle:lifecycle-runtime-ktx:2.11.1")
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.ui:ui-tooling-preview")
    implementation("androidx.compose.material3:material3")
    implementation("io.github.kyant0:backdrop:2.0.1")
    implementation("io.github.kyant0:shapes:1.2.1")
    debugImplementation("androidx.compose.ui:ui-tooling")

    implementation("dev.rikka.shizuku:api:13.1.5")
    implementation("dev.rikka.shizuku:provider:13.1.5")
    implementation("org.lsposed.hiddenapibypass:hiddenapibypass:6.1")
    implementation("com.github.topjohnwu.libsu:core:6.0.0")
    implementation("androidx.datastore:datastore-preferences:1.1.1")
    implementation("androidx.dynamicanimation:dynamicanimation:1.0.0")

    implementation("androidx.navigation:navigation-compose:2.10.2")

    // Pairing + koneksi ADB lokal (dual license GPL-3.0-or-later OR Apache-2.0).
    implementation("com.github.MuntashirAkon:libadb-android:3.1.1")
    // Pembuat X509Certificate untuk kunci ADB (GPL-2.0 with classpath exception).
    implementation("com.github.MuntashirAkon:sun-security-android:1.1")

    testImplementation("junit:junit:4.13.2")
}

plugins {
    id("com.android.application") version "8.2.2"
    id("org.jetbrains.kotlin.android") version "1.9.22"
}

android {
    namespace = "com.example.minishizuku"
    compileSdk = 34

    defaultConfig {
        applicationId = "com.example.minishizuku"
        minSdk = 28
        targetSdk = 34
        versionCode = 1
        versionName = "1.0"
    }

    buildTypes {
        release {
            isMinifyEnabled = false
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
        }
    }

    buildFeatures {
        aidl = true
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    kotlinOptions {
        jvmTarget = "17"
    }

    packaging {
        resources {
            excludes += "/META-INF/{AL2.0,LGPL2.1}"
            excludes += "/META-INF/INDEX.LIST"
            excludes += "/META-INF/io.netty.versions.properties"
            excludes += "/META-INF/versions/**"
            excludes += "/META-INF/DEPENDENCIES"
        }
    }
}

dependencies {
    implementation("androidx.core:core-ktx:1.12.0")
    implementation("androidx.appcompat:appcompat:1.6.1")
    implementation("com.google.android.material:material:1.11.0")

    // Real Wireless Debugging ADB + TLS pairing library (JitPack)
    implementation("com.github.MuntashirAkon:libadb-android:3.1.0")

    // Needed to generate the self-signed X.509 cert for ADB authentication
    implementation("org.bouncycastle:bcpkix-jdk15to18:1.81")

    // Unlocks hidden Android APIs (Conscrypt.exportKeyingMaterial) for TLS pairing
    implementation("org.lsposed.hiddenapibypass:hiddenapibypass:4.3")
}

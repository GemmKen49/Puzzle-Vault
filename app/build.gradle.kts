plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.kotlin.serialization)
    alias(libs.plugins.ksp)
}

android {
    namespace = "com.dazzle.puzzlev"
    compileSdk = 34

    defaultConfig {
        applicationId = "com.dazzle.puzzlev"
        minSdk = 26
        targetSdk = 34
        versionCode = 4
        versionName = "0.4.0-m4"
    }

    // Private repo: fixed keystore committed so every build is signed with the same key
    // and APKs install over each other. Do NOT reuse this key for anything public.
    signingConfigs {
        create("vault") {
            storeFile = rootProject.file("keystore/puzzlev.jks")
            storePassword = "puzzlev-private"
            keyAlias = "puzzlev"
            keyPassword = "puzzlev-private"
        }
    }

    buildTypes {
        debug {
            signingConfig = signingConfigs.getByName("vault")
        }
        release {
            isMinifyEnabled = false
            signingConfig = signingConfigs.getByName("vault")
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions {
        jvmTarget = "17"
    }
    buildFeatures {
        compose = true
    }
    composeOptions {
        kotlinCompilerExtensionVersion = libs.versions.composeCompiler.get()
    }
    packaging {
        resources.excludes += "/META-INF/{AL2.0,LGPL2.1}"
    }
}

ksp {
    arg("room.schemaLocation", "$projectDir/schemas")
}

dependencies {
    implementation(platform(libs.compose.bom))
    implementation(libs.compose.ui)
    implementation(libs.compose.foundation)
    implementation(libs.compose.material3)
    implementation(libs.compose.ui.tooling.preview)
    implementation(libs.activity.compose)
    implementation(libs.navigation.compose)
    implementation(libs.lifecycle.runtime.ktx)
    implementation(libs.lifecycle.runtime.compose)
    implementation(libs.lifecycle.viewmodel.compose)
    implementation(libs.room.runtime)
    implementation(libs.room.ktx)
    ksp(libs.room.compiler)
    implementation(libs.kotlinx.serialization.json)
    implementation(libs.kotlinx.coroutines.android)

    testImplementation(libs.junit)
}

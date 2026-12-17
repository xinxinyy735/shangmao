plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}

android {
    signingConfigs {
        create("tgu") {
            storeFile = rootProject.file("signing/tgu-debug.jks")
            storePassword = System.getenv("TGU_STORE_PASS") ?: "android"
            keyAlias = System.getenv("TGU_KEY_ALIAS") ?: "tgu"
            keyPassword = System.getenv("TGU_KEY_PASS") ?: "android"
        }
    }

    buildTypes {
        debug {
            signingConfig = signingConfigs.getByName("tgu")
        }
    }

    namespace = "cn.tgu.shangmao"
    compileSdk = 34

    defaultConfig {
        applicationId = "cn.tgu.schedule.Yxin"
        minSdk = 23
        targetSdk = 34
        versionCode = 192
        versionName = "2.11.0"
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
        kotlinCompilerExtensionVersion = "1.5.14"
    }
}

dependencies {
    implementation("androidx.core:core-ktx:1.13.1")
    implementation("androidx.activity:activity-compose:1.9.0")
    implementation(platform("androidx.compose:compose-bom:2024.06.00"))
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.ui:ui-graphics")
    implementation("androidx.compose.material3:material3")
}

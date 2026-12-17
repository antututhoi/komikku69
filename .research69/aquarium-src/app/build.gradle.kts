plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}

android {
    namespace = "com.gor69.aquarium"
    compileSdk = 35

    defaultConfig {
        applicationId = "com.gor69.aquarium"
        minSdk = 26
        targetSdk = 35
        versionCode = (System.getenv("GITHUB_RUN_NUMBER") ?: "1").toInt()
        versionName = "0.1." + (System.getenv("GITHUB_RUN_NUMBER") ?: "0")
    }

    signingConfigs {
        // fixed key kept in the repo so updates install over each other (personal app)
        create("mod69") {
            storeFile = file("69-aquarium.jks")
            storePassword = "aquarium69"
            keyAlias = "aquarium69"
            keyPassword = "aquarium69"
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = true
            isDebuggable = true // research copy only: lets the test phone set prefs with run-as
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            signingConfig = signingConfigs.getByName("mod69")
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions {
        jvmTarget = "17"
    }

    splits {
        abi { isEnable = false }
    }
}

dependencies {
    // exact touches over other apps (optional, only used when Shizuku is running)
    implementation("dev.rikka.shizuku:api:13.1.5")
    implementation("dev.rikka.shizuku:provider:13.1.5")
}

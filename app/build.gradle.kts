plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
}

android {
    namespace = "com.wippix.launcher"
    compileSdk = 35

    defaultConfig {
        applicationId = "com.wippix.launcher"
        minSdk = 26
        targetSdk = 35
        versionCode = (System.getenv("WIPPIX_VERSION_CODE")?.toIntOrNull() ?: 1030)
        versionName = "0.9.19"
    }

    signingConfigs {
        create("ciDebug") {
            storeFile = file("wippix-ci.jks")
            storePassword = System.getenv("WIPPIX_KEYSTORE_PASSWORD") ?: ""
            keyAlias = System.getenv("WIPPIX_KEY_ALIAS") ?: "wippix"
            keyPassword = System.getenv("WIPPIX_KEY_PASSWORD") ?: ""
        }
    }

    buildTypes {
        getByName("debug") {
            if (file("wippix-ci.jks").exists()) {
                signingConfig = signingConfigs.getByName("ciDebug")
            }
        }
        getByName("release") {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
            // Same CI key as debug so in-app updates keep the same signature.
            signingConfig = if (file("wippix-ci.jks").exists()) {
                signingConfigs.getByName("ciDebug")
            } else {
                signingConfigs.getByName("debug")
            }
        }
    }

    buildFeatures {
        compose = true
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions {
        jvmTarget = "17"
    }
}

val installWippixLauncherIcon by tasks.registering(Copy::class) {
    from(rootProject.file("Icon (1).png")) { rename { "ic_launcher.png" } }
    from(rootProject.file("Icon (1)-Photoroom.png")) { rename { "wippix_logo.png" } }
    into(layout.projectDirectory.dir("src/main/res/drawable-nodpi"))
}

tasks.named("preBuild") {
    dependsOn(installWippixLauncherIcon)
}

dependencies {
    val composeBom = platform("androidx.compose:compose-bom:2025.02.00")
    implementation(composeBom)
    androidTestImplementation(composeBom)
    implementation("androidx.activity:activity-compose:1.10.1")
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.ui:ui-graphics")
    implementation("androidx.compose.ui:ui-tooling-preview")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.material:material-icons-extended")
    implementation("androidx.lifecycle:lifecycle-runtime-ktx:2.8.7")
    implementation("androidx.core:core-ktx:1.15.0")
    implementation("androidx.profileinstaller:profileinstaller:1.4.1")
    debugImplementation("androidx.compose.ui:ui-tooling")
}

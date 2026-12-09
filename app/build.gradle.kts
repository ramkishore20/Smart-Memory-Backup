plugins {
    alias(libs.plugins.android.application)
}

android {
    namespace = "com.thiru.smartbackup"
    compileSdk {
        version = release(36) {
            minorApiLevel = 1
        }
    }

    defaultConfig {
        applicationId = "com.thiru.smartbackup"
        minSdk = 24
        targetSdk = 36
        versionCode = 1
        versionName = "1.0"

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }

    buildTypes {
        release {
            isMinifyEnabled = false
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
            signingConfig = signingConfigs.getByName("debug")
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_11
        targetCompatibility = JavaVersion.VERSION_11
    }
    packaging {
        resources {
            excludes += "META-INF/DEPENDENCIES"
        }
    }
}

dependencies {
    // Core Android Libraries
    implementation("androidx.appcompat:appcompat:1.6.1")
    implementation("com.google.android.material:material:1.11.0")
    implementation("androidx.constraintlayout:constraintlayout:2.1.4")

    // Google Play Services & Auth
    implementation("com.google.android.gms:play-services-auth:21.0.0")

    // Google API Client
    implementation("com.google.api-client:google-api-client-android:2.2.0")

    // Google Drive API
    implementation("com.google.apis:google-api-services-drive:v3-rev20240123-2.0.0")

    // HTTP Client (FIXED VERSION)
    implementation("com.google.http-client:google-http-client-gson:1.44.1")
    implementation("com.google.http-client:google-http-client-android:1.44.1")

    // ML Kit Face Detection
    implementation("com.google.mlkit:face-detection:16.1.5")

    // ✅ TensorFlow Lite (NO CONFLICT - Removed GPU)
    implementation("org.tensorflow:tensorflow-lite:2.12.0")
    implementation("org.tensorflow:tensorflow-lite-support:0.4.3")

    // ✅ ADD THESE - Room Database
    implementation("androidx.room:room-runtime:2.6.1")
    implementation(libs.activity)
    annotationProcessor("androidx.room:room-compiler:2.6.1")

    // For Kotlin users (if needed later)
    implementation("androidx.room:room-ktx:2.6.1")
    implementation("androidx.work:work-runtime:2.9.0")


    // Testing
    testImplementation("junit:junit:4.13.2")
    androidTestImplementation("androidx.test.ext:junit:1.1.5")
    androidTestImplementation("androidx.test.espresso:espresso-core:3.5.1")

    implementation("androidx.recyclerview:recyclerview:1.3.2")
}
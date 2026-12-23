plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.plugin.compose")
    id("org.jetbrains.kotlin.plugin.serialization")
}

android {
    namespace = "de.einkaufszettel.app"
    // Compose 1.13 und androidx.core 1.20 verlangen mindestens API 37.1
    compileSdk {
        version = release(37) { minorApiLevel = 1 }
    }

    defaultConfig {
        // Name der App auf dem Gerät und in Firebase. Der Code selbst bleibt im namespace oben.
        applicationId = "net.eaglechlapf.einkaufszettel"
        minSdk = 26
        targetSdk = 37
        versionCode = 10
        versionName = "1.4.1"
    }

    signingConfigs {
        // Optional: eigenes Release-Keystore über Umgebungsvariablen (siehe README)
        val ksFile = System.getenv("EZ_KEYSTORE_FILE")
        if (ksFile != null) {
            create("release") {
                storeFile = file(ksFile)
                storePassword = System.getenv("EZ_KEYSTORE_PASSWORD")
                keyAlias = System.getenv("EZ_KEY_ALIAS")
                keyPassword = System.getenv("EZ_KEY_PASSWORD")
            }
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            signingConfig = signingConfigs.findByName("release") ?: signingConfigs.getByName("debug")
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    buildFeatures {
        compose = true
        buildConfig = true
    }
}

dependencies {
    val composeBom = platform("androidx.compose:compose-bom:2026.12.00")
    implementation(composeBom)
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.ui:ui-tooling-preview")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.material:material-icons-extended")
    implementation("androidx.activity:activity-compose:1.10.1")
    implementation("androidx.core:core-ktx:1.20.0")
    implementation("androidx.lifecycle:lifecycle-viewmodel-compose:2.9.1")
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.9.1")
    implementation("androidx.datastore:datastore-preferences:1.1.7")
    implementation("androidx.glance:glance-appwidget:1.1.1")
    implementation("androidx.glance:glance-material3:1.1.1")
    // Glance zieht WorkManager 2.7.1 mit Room 2.2.5 nach. Deren R8-Regeln behalten die
    // Konstruktoren nicht, die per Reflection aufgerufen werden: mit AGP 9 stürzt die App
    // dann beim Start ab. Neuere Versionen bringen korrekte Regeln mit.
    implementation("androidx.work:work-runtime:2.12.0")
    // Nur der Empfang von Push-Signalen, ohne Analytics. Zugangsdaten kommen vom Server (PushSetup).
    implementation("com.google.firebase:firebase-messaging:25.1.3")
    implementation("com.squareup.okhttp3:okhttp:5.5.1")
    implementation("org.jetbrains.kotlinx:kotlinx-serialization-json:1.13.0")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.11.0")
    debugImplementation("androidx.compose.ui:ui-tooling")
}

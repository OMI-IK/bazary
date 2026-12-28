import java.util.Properties

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.plugin.compose")
    id("com.google.devtools.ksp")
    id("com.google.gms.google-services")
}

// L'APK ne contient aucune clé Groq : les appels passent par un proxy Cloudflare
// Worker dont l'URL est fournie au build (local.properties, -PgroqProxyUrl ou
// variable d'environnement GROQ_PROXY_URL). La clé reste côté serveur.
val localProperties = Properties().apply {
    val file = rootProject.file("local.properties")
    if (file.exists()) {
        file.inputStream().use { load(it) }
    }
}
val groqProxyUrl: String = (project.findProperty("groqProxyUrl") as String?)
    ?.takeIf { it.isNotBlank() }
    ?: localProperties.getProperty("groq.proxy.url")
    ?: System.getenv("GROQ_PROXY_URL")
    ?: ""

// Signature release : lue depuis keystore.properties (hors contrôle de version,
// créé par tools/make_keystore.ps1). Si le fichier est absent, la build release
// retombe sur la clé debug : pratique pour tester, à éviter pour diffuser.
val keystorePropertiesFile = rootProject.file("keystore.properties")
val keystoreProperties = Properties().apply {
    if (keystorePropertiesFile.exists()) {
        keystorePropertiesFile.inputStream().use { load(it) }
    }
}
val hasReleaseKeystore = keystoreProperties.getProperty("storeFile") != null

// Permet à la CI de dériver la version du tag de release (ex. v0.3.2).
val versionNameOverride: String? = (project.findProperty("versionNameOverride") as String?)
    ?.takeIf { it.isNotBlank() }
val versionCodeOverride: Int? = (project.findProperty("versionCodeOverride") as String?)
    ?.toIntOrNull()

android {
    namespace = "mg.bazary.budget"
    compileSdk = 37

    defaultConfig {
        applicationId = "mg.bazary.budget"
        minSdk = 26
        targetSdk = 37
        versionCode = versionCodeOverride ?: 313
        versionName = versionNameOverride ?: "0.3.13"

        buildConfigField("String", "GROQ_PROXY_URL", "\"$groqProxyUrl\"")

        vectorDrawables {
            useSupportLibrary = true
        }
    }

    signingConfigs {
        if (hasReleaseKeystore) {
            create("release") {
                storeFile = rootProject.file(keystoreProperties.getProperty("storeFile"))
                storePassword = keystoreProperties.getProperty("storePassword")
                keyAlias = keystoreProperties.getProperty("keyAlias")
                keyPassword = keystoreProperties.getProperty("keyPassword")
            }
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = false
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro",
            )
            signingConfig = if (hasReleaseKeystore) {
                signingConfigs.getByName("release")
            } else {
                signingConfigs.getByName("debug")
            }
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

    packaging {
        resources {
            excludes += "/META-INF/{AL2.0,LGPL2.1}"
        }
    }

    testOptions {
        unitTests {
            // Robolectric a besoin des ressources fusionnées (manifest, valeurs).
            isIncludeAndroidResources = true
        }
    }
}

kotlin {
    compilerOptions {
        // Firebase Auth / googleid sont compilés avec un Kotlin plus récent
        // que celui embarqué dans AGP 9.5 (2.2.10) ; la surface d'API utilisée
        // reste compatible.
        freeCompilerArgs.add("-Xskip-metadata-version-check")
    }
}

dependencies {
    val composeBom = platform("androidx.compose:compose-bom:2026.02.01")
    implementation(composeBom)
    androidTestImplementation(composeBom)

    implementation("androidx.core:core-ktx:1.19.1")
    implementation("androidx.activity:activity-compose:1.13.0")

    implementation("androidx.lifecycle:lifecycle-runtime-ktx:2.9.4")
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.9.4")
    implementation("androidx.lifecycle:lifecycle-viewmodel-compose:2.9.4")

    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.ui:ui-graphics")
    implementation("androidx.compose.ui:ui-tooling-preview")
    implementation("androidx.compose.foundation:foundation")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.material:material-icons-core")
    implementation("androidx.compose.material:material-icons-extended:1.7.8")
    debugImplementation("androidx.compose.ui:ui-tooling")

    implementation("androidx.navigation:navigation-compose:2.9.0")

    implementation("androidx.room:room-runtime:2.7.2")
    implementation("androidx.room:room-ktx:2.7.2")
    ksp("androidx.room:room-compiler:2.7.2")

    implementation("androidx.datastore:datastore-preferences:1.1.7")

    implementation("androidx.work:work-runtime-ktx:2.10.0")

    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.10.2")

    implementation("com.squareup.okhttp3:okhttp:4.12.0")
    implementation("io.coil-kt:coil-compose:2.7.0")
    implementation("com.tom-roush:pdfbox-android:2.0.27.0")
    implementation("com.google.mlkit:text-recognition:16.0.1")

    implementation("androidx.media3:media3-exoplayer:1.5.1")
    implementation("androidx.media3:media3-ui:1.5.1")

    // Firebase : authentification Google et synchronisation Firestore.
    // Les bibliothèques récentes sont compilées avec une version de Kotlin
    // plus récente que celle intégrée à AGP : on autorise la lecture des
    // métadonnées (voir kotlin.compilerOptions plus bas).
    implementation(platform("com.google.firebase:firebase-bom:35.3.0"))
    implementation("com.google.firebase:firebase-auth")
    implementation("com.google.firebase:firebase-firestore")
    implementation("androidx.credentials:credentials:1.6.0")
    implementation("androidx.credentials:credentials-play-services-auth:1.6.0")
    implementation("com.google.android.libraries.identity.googleid:googleid:1.2.1")

    // Tests JVM : Robolectric monte les écrans Compose sans appareil ni émulateur.
    testImplementation("junit:junit:4.13.2")
    testImplementation("org.robolectric:robolectric:4.18.1")
    testImplementation("androidx.test:core-ktx:1.7.0")
    testImplementation(composeBom)
    testImplementation("androidx.compose.ui:ui-test-junit4")
    debugImplementation("androidx.compose.ui:ui-test-manifest")
}

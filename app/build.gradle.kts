plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
}

android {
    namespace = "io.github.techtsantana.kiaconnect"
    // 37.1: Compose 1.13.1 (BOM 2026.12.00) exige compilar contra 37.1 o superior;
    // core-ktx 1.20.0 pide al menos 37. targetSdk sigue en 36.
    compileSdk {
        version = release(37) { minorApiLevel = 1 }
    }

    defaultConfig {
        applicationId = "io.github.techtsantana.kiaconnect"
        minSdk = 26
        targetSdk = 36
        // versionCode = MAYOR × 10000 + MENOR × 100 + PARCHE, con MENOR y PARCHE de 0 a 99 (ADR-0011, AppVersionTest).
        // Súbelos a la vez en el PR de cada versión.
        versionCode = 100
        versionName = "0.1.0"
        // Solo 64 bits (#27, P4): las nativas de Filament y las demás, únicamente en arm64-v8a.
        ndk {
            abiFilters += listOf("arm64-v8a")
        }
    }

    // Nativas comprimidas dentro del APK (#27): menos tamaño a cambio de extraerlas al instalar.
    packaging {
        jniLibs {
            useLegacyPackaging = true
        }
    }

    buildTypes {
        release {
            // No depurable: con la cuenta real solo se usa este APK (P9 = a, #5).
            // Sale sin firmar: lo firma CI con apksigner, fuera de Gradle (ADR-0004).
            isDebuggable = false
            // Sin R8 hasta tener una prueba en dispositivo (ADR-0004).
            isMinifyEnabled = false
            isShrinkResources = false
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro",
            )
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    buildFeatures {
        compose = true
        buildConfig = false
    }

    lint {
        abortOnError = true
        warningsAsErrors = false
        checkReleaseBuilds = false
    }

    // Los tests JVM encuentran las fixtures por una ruta explícita, sin depender del classpath.
    testOptions {
        unitTests.all {
            it.systemProperty(
                "kia.fixturesDir",
                layout.projectDirectory.dir("src/test/resources/fixtures").asFile.absolutePath,
            )
            // Fuentes de src/main para NoLoggingInMainSourcesTest y BackupRulesTest.
            it.systemProperty(
                "kia.mainDir",
                layout.projectDirectory.dir("src/main").asFile.absolutePath,
            )
        }
    }
}

dependencies {
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.lifecycle.runtime.ktx)
    implementation(libs.androidx.activity.compose)
    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.ui.tooling.preview)
    implementation(libs.androidx.compose.material3)
    implementation(libs.kotlinx.serialization.json)
    implementation(libs.androidx.datastore.preferences)
    implementation(libs.okhttp)
    implementation(libs.kotlinx.coroutines.core)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.androidx.lifecycle.runtime.compose)
    // Motor 3D de Inicio (#27, ADR-0009): solo estas dos, fijadas y con huella comprobada en CI.
    implementation(libs.filament.android)
    implementation(libs.filament.gltfio)
    debugImplementation(libs.androidx.compose.ui.tooling)

    testImplementation(libs.junit)
    testImplementation(libs.okhttp.mockwebserver3)
    testImplementation(libs.kotlinx.coroutines.test)
}

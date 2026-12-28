import java.util.Properties
import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.ksp)
    alias(libs.plugins.hilt)
    // Déclaré ici, avant les tâches de test : sinon le réglage JaCoCo plus bas n'a aucun effet.
    jacoco
}

// Firebase Crashlytics : activé seulement si app/google-services.json est présent
// (fichier téléchargé depuis la console Firebase, jamais commité ; en CI il vient du secret GOOGLE_SERVICES_JSON).
val hasFirebase = file("google-services.json").exists()
if (hasFirebase) {
    apply(plugin = libs.plugins.google.services.get().pluginId)
    apply(plugin = libs.plugins.firebase.crashlytics.get().pluginId)
}

// Clé de signature : jamais dans le dépôt (public). Lue depuis les variables d'environnement (CI, secrets GitHub)
// ou depuis local.properties en local. Sans clé : clé debug d'Android Studio.
val localProps = Properties().apply {
    val f = rootProject.file("local.properties")
    if (f.exists()) f.inputStream().use { load(it) }
}
fun secret(env: String, prop: String): String? = System.getenv(env) ?: localProps.getProperty(prop)

val keystorePath = secret("LUMEN_KEYSTORE", "lumen.keystore")
val hasReleaseKey = keystorePath != null && file(keystorePath).exists()

android {
    namespace = "be.lumen.tv"
    // Compose 1.13 demande Android 37.1 ou plus pour compiler (sans effet sur les appareils visés).
    compileSdk {
        version = release(37) {
            minorApiLevel = 1
        }
    }

    defaultConfig {
        applicationId = "be.lumen.tv"
        minSdk = 26          // Android 8.0 — les Bravia 2019 (AG9) sont sous Android 8/9/10
        targetSdk = 36       // exigence Google Play 2026
        versionCode = 12
        versionName = "0.9.0"
        testInstrumentationRunner = "be.lumen.tv.HiltTestRunner"
    }

    signingConfigs {
        if (hasReleaseKey) {
            create("lumen") {
                storeFile = file(keystorePath!!)
                storeType = "pkcs12"
                storePassword = secret("LUMEN_KEYSTORE_PASSWORD", "lumen.keystore.password")
                keyAlias = secret("LUMEN_KEY_ALIAS", "lumen.key.alias") ?: "lumentv"
                keyPassword = secret("LUMEN_KEY_PASSWORD", "lumen.key.password")
                    ?: secret("LUMEN_KEYSTORE_PASSWORD", "lumen.keystore.password")
            }
        }
    }

    buildTypes {
        debug {
            // Même clé que la release quand elle est fournie : chaque APK s'installe par-dessus le précédent.
            if (hasReleaseKey) signingConfig = signingConfigs.getByName("lumen")
            enableUnitTestCoverage = true
        }
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            signingConfig = if (hasReleaseKey) signingConfigs.getByName("lumen") else signingConfigs.getByName("debug")
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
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

    androidResources {
        // Langues proposées dans les réglages Android (Android 13+) : déduites des dossiers values-xx.
        generateLocaleConfig = true
    }

    packaging {
        resources.excludes += "/META-INF/{AL2.0,LGPL2.1}"
    }

    lint {
        abortOnError = true
        warningsAsErrors = false
    }

    testOptions {
        unitTests.isReturnDefaultValues = true
        unitTests.isIncludeAndroidResources = true
    }
}

kotlin {
    compilerOptions {
        jvmTarget.set(JvmTarget.JVM_17)
    }
}

tasks.withType<Test>().configureEach {
    // Les écrans Compose rendus par Robolectric demandent plus que les 512 Mo par défaut.
    maxHeapSize = "3g"
    // Pile des threads d'un test bloqué (support/HangDump), affichée par la CI.
    systemProperty("lumen.hangDump", layout.buildDirectory.file("hang-dump.txt").get().asFile.absolutePath)
    // Les classes chargées par Robolectric n'ont pas d'emplacement connu de JaCoCo : sans ce réglage,
    // tout ce que les tests Robolectric exécutent (écrans, ViewModel, dépôts) n'est pas compté.
    extensions.configure<JacocoTaskExtension> {
        isIncludeNoLocationClasses = true
        excludes = listOf("jdk.internal.*")
    }
    testLogging {
        events("skipped", "failed")
        exceptionFormat = org.gradle.api.tasks.testing.logging.TestExceptionFormat.FULL
    }
}

dependencies {
    val composeBom = platform(libs.compose.bom)
    implementation(composeBom)
    androidTestImplementation(composeBom)

    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.lifecycle.viewmodel.compose)

    implementation(libs.compose.ui)
    implementation(libs.compose.ui.tooling.preview)
    implementation(libs.compose.foundation)
    implementation(libs.compose.material.icons.core)
    implementation(libs.tv.material)

    // MVVM + Hilt
    implementation(libs.hilt.android)
    ksp(libs.hilt.compiler)
    implementation(libs.androidx.hilt.viewmodel.compose)

    implementation(libs.androidx.datastore.preferences)
    implementation(libs.coil)
    implementation(libs.coil.compose)
    implementation(libs.androidx.palette)
    implementation(libs.kotlinx.coroutines.android)

    // Envoi de photos depuis le téléphone : petit serveur HTTP local + QR code à l'écran
    implementation(libs.nanohttpd)
    implementation(libs.okhttp)
    implementation(libs.media3.exoplayer)
    constraints {
        // Media3 tire Guava 33.3.1-android : désérialisation qui alloue sans limite (GHSA-xxph-c9ww-hj94), corrigée en 33.7.2.
        implementation(libs.guava) { because("GHSA-xxph-c9ww-hj94") }
    }
    implementation(libs.zxing.core)

    // Suivi des crashs (actif seulement avec google-services.json)
    implementation(platform(libs.firebase.bom))
    implementation(libs.firebase.crashlytics)

    debugImplementation(libs.compose.ui.tooling)
    debugImplementation(libs.compose.ui.test.manifest)

    // Tests unitaires et de spécification (JVM)
    testImplementation(libs.junit)
    testImplementation(libs.org.json) // vraie implémentation d'org.json (celle d'android.jar est un stub)
    testImplementation(libs.kotlinx.coroutines.test)
    testImplementation(libs.turbine)
    // Tests d'intégration sur la JVM (DataStore, PackageManager, ressources, langues)
    testImplementation(libs.robolectric)
    testImplementation(libs.androidx.test.core)
    testImplementation(libs.androidx.test.ext.junit)
    // Écrans Compose rendus sur la JVM (Robolectric) et injection Hilt dans les tests de services
    testImplementation(composeBom)
    testImplementation(libs.compose.ui.test.junit4)
    testImplementation(libs.hilt.android.testing)
    testImplementation(libs.coil.test) // images servies hors-ligne dans les tests
    kspTest(libs.hilt.compiler)

    // Tests end-to-end (émulateur Android TV)
    androidTestImplementation(libs.androidx.test.runner)
    androidTestImplementation(libs.androidx.test.ext.junit)
    androidTestImplementation(libs.compose.ui.test.junit4)
    androidTestImplementation(libs.hilt.android.testing)
    kspAndroidTest(libs.hilt.compiler)
}

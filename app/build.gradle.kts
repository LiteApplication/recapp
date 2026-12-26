import java.util.Properties

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
}

// Release signing: keystore.properties (gitignored, see keystore.properties.example) or the RECAPP_* environment variables
val keystoreProps = Properties().apply {
    rootProject.file("keystore.properties").takeIf { it.exists() }?.inputStream()?.use { load(it) }
}
fun signingValue(key: String, env: String): String? = keystoreProps.getProperty(key) ?: System.getenv(env)

android {
    namespace = "cz.recapp"
    compileSdk {
        version = release(37)
    }

    defaultConfig {
        applicationId = "cz.recapp"
        minSdk = 27
        targetSdk = 37
        versionCode = 13
        versionName = "1.5.1"

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }

    signingConfigs {
        val storeFile = signingValue("storeFile", "RECAPP_STORE_FILE")
        if (storeFile != null) {
            create("release") {
                this.storeFile = rootProject.file(storeFile)
                storePassword = signingValue("storePassword", "RECAPP_STORE_PASSWORD")
                keyAlias = signingValue("keyAlias", "RECAPP_KEY_ALIAS")
                keyPassword = signingValue("keyPassword", "RECAPP_KEY_PASSWORD") ?: signingValue("storePassword", "RECAPP_STORE_PASSWORD")
            }
        }
    }

    buildTypes {
        // Debug builds use the release key too, so they install over (and are updatable by) release builds
        debug {
            signingConfigs.findByName("release")?.let { signingConfig = it }
        }
        release {
            signingConfigs.findByName("release")?.let { signingConfig = it }
            // R8: shrinks and obfuscates the code; the mapping file goes into the bundle so Play can deobfuscate crashes
            optimization {
                enable = true
            }
            // Native debug symbols of the bundled .so files (LiteRT-LM) go into the bundle too, for native crash reports
            ndk {
                debugSymbolLevel = "FULL"
            }
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_11
        targetCompatibility = JavaVersion.VERSION_11
    }
    // The E2B model is split in two on-demand asset packs, as a pack can be 1.5 GB at most (see scripts/split-e2b-model.sh)
    assetPacks += listOf(":model_e2b_1", ":model_e2b_2", ":model_embeddinggemma")
    buildFeatures {
        compose = true
    }
}

dependencies {
    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.compose.material3)
    implementation(libs.androidx.compose.material.icons.extended)
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.ui.graphics)
    implementation(libs.androidx.compose.ui.tooling.preview)
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.lifecycle.runtime.ktx)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.androidx.lifecycle.runtime.compose)
    testImplementation(libs.junit)
    androidTestImplementation(platform(libs.androidx.compose.bom))
    androidTestImplementation(libs.androidx.compose.ui.test.junit4)
    androidTestImplementation(libs.androidx.espresso.core)
    androidTestImplementation(libs.androidx.junit)
    debugImplementation(libs.androidx.compose.ui.test.manifest)
    debugImplementation(libs.androidx.compose.ui.tooling)

    // LiteRT for local inference
    implementation(libs.litertlm.android)
    // Plain LiteRT runs the EmbeddingGemma model for the semantic search, in the same build that LiteRT-LM depends on
    implementation(libs.litert)

    implementation(libs.androidx.navigation.compose)
    implementation(libs.androidx.media3.exoplayer)
    implementation(libs.androidx.work.runtime.ktx)
    implementation(libs.play.asset.delivery)
    // play-services-basement (via asset delivery) drags in the outdated fragment 1.1.0, which Play flags
    implementation("androidx.fragment:fragment:1.8.9")
}
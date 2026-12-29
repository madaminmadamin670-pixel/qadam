import java.util.Properties
import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
}

/** A value from gradle.properties, as the text of a Java string. */
fun setting(name: String): String = "\"" + providers.gradleProperty(name).orElse("").get().trim() + "\""

// Not in version control: the upload key and its passwords.
val upload = Properties().apply {
    val file = rootProject.file("keystore.properties")
    if (file.exists()) file.inputStream().use(::load)
}

android {
    namespace = "uz.qadam.app"
    compileSdk { version = release(37) { minorApiLevel = 1 } }

    defaultConfig {
        applicationId = "uz.qadam.app"
        minSdk = 26
        targetSdk = 36
        versionCode = 3
        versionName = "2.1"

        buildConfigField("String", "FIREBASE_API_KEY", setting("qadam.firebase.apiKey"))
        buildConfigField("String", "FIREBASE_PROJECT_ID", setting("qadam.firebase.projectId"))
        buildConfigField("String", "GOOGLE_WEB_CLIENT_ID", setting("qadam.google.webClientId"))
        buildConfigField("String", "SUPPORT_EMAIL", setting("qadam.support.email"))
        buildConfigField("boolean", "GUESTS_ALLOWED", providers.gradleProperty("qadam.guests").orElse("true").get().trim())
    }

    androidResources {
        localeFilters += listOf("en", "uz", "b+uz+Cyrl", "ru")
    }

    // The language is chosen inside the app, so Google Play has to deliver all of them.
    bundle {
        language { enableSplit = false }
    }

    signingConfigs {
        if (!upload.isEmpty) {
            create("upload") {
                storeFile = rootProject.file(upload.getProperty("storeFile"))
                storePassword = upload.getProperty("storePassword")
                keyAlias = upload.getProperty("keyAlias")
                keyPassword = upload.getProperty("keyPassword")
            }
        }
    }

    lint {
        // The app has no fragments. Lint sees an old version of them that comes along with Google's sign in.
        disable += "InvalidFragmentVersionForActivityResult"
    }
    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            signingConfig = signingConfigs.findByName("upload")
        }
    }

    buildFeatures {
        compose = true
        buildConfig = true
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    testOptions {
        unitTests.isIncludeAndroidResources = true
        unitTests.all {
            it.maxHeapSize = "2g"
            it.maxParallelForks = 2
            it.systemProperty("robolectric.pixelCopyRenderMode", "hardware")
            // Where ScreensTest puts its pictures.
            it.systemProperty("screens", layout.buildDirectory.dir("screens").get().asFile.path)
        }
    }
}

kotlin {
    compilerOptions { jvmTarget = JvmTarget.JVM_17 }
}

dependencies {
    implementation(project(":shared"))
    implementation(libs.serialization.json)
    implementation(libs.coroutines.android)

    implementation(libs.core.ktx)
    implementation(libs.activity.compose)
    implementation(libs.lifecycle.runtime.compose)
    implementation(libs.lifecycle.viewmodel.compose)
    implementation(platform(libs.compose.bom))
    implementation(libs.compose.ui)
    implementation(libs.compose.foundation)
    implementation(libs.compose.material3)
    implementation(libs.room.runtime)
    implementation(libs.work.runtime)
    implementation(libs.credentials)
    implementation(libs.credentials.play)
    implementation(libs.googleid)

    testImplementation(libs.junit)
    testImplementation(libs.kotlin.test)
    testImplementation(libs.robolectric)
    testImplementation(platform(libs.compose.bom))
    testImplementation(libs.compose.ui.test.junit4)
    testImplementation(libs.work.testing)
    debugImplementation(libs.compose.ui.test.manifest)
}

import org.jetbrains.kotlin.gradle.dsl.JvmTarget

// The app itself: data, texts and every screen, the same on Android and on the iPhone.
// What each of them does in its own way stands behind `Device` and `Host`.
plugins {
    alias(libs.plugins.kotlin.multiplatform)
    alias(libs.plugins.android.library)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.ksp)
}

val texts = tasks.register<TextsTask>("generateTexts") {
    res = rootProject.layout.projectDirectory.dir("app/src/main/res")
    out = layout.buildDirectory.dir("generated/texts")
}

val computer = listOf("windows", "mac", "linux").first { it in System.getProperty("os.name").lowercase() }.replace("mac", "macos") +
    if (System.getProperty("os.arch") in setOf("aarch64", "arm64")) "-arm64" else "-x64"

fun setting(name: String) = providers.gradleProperty(name).orElse("").map(String::trim)

val config = tasks.register<ConfigTask>("generateConfig") {
    values.put("FIREBASE_KEY", setting("qadam.firebase.iosApiKey").zip(setting("qadam.firebase.apiKey")) { own, common -> own.ifEmpty { common } })
    values.put("FIREBASE_PROJECT", setting("qadam.firebase.projectId"))
    values.put("SUPPORT_EMAIL", setting("qadam.support.email"))
    values.put("GUESTS", providers.gradleProperty("qadam.guests").orElse("true").map(String::trim))
    values.put("APP_STORE_ID", setting("qadam.appstore.id"))
    out = layout.buildDirectory.dir("generated/config")
}

kotlin {
    android {
        namespace = "uz.qadam.shared"
        compileSdk { version = release(37) { minorApiLevel = 1 } }
        minSdk { version = release(26) }
        compilerOptions { jvmTarget = JvmTarget.JVM_17 }
    }
    // Not for people: lets a computer draw the screens the way the iPhone draws them, and test them.
    jvm { compilerOptions { jvmTarget = JvmTarget.JVM_17 } }
    listOf(iosArm64(), iosSimulatorArm64()).forEach { target ->
        target.binaries.framework {
            baseName = "Shared"
            isStatic = true
        }
    }
    compilerOptions { freeCompilerArgs.add("-Xexpect-actual-classes") }

    sourceSets {
        commonMain {
            kotlin.srcDir(texts)
            dependencies {
                api(project(":core"))
                api(libs.cmp.ui)
                api(libs.cmp.foundation)
                api(libs.cmp.material3)
                api(libs.cmp.lifecycle.runtime)
                api(libs.cmp.lifecycle.viewmodel)
                api(libs.room.runtime)
                implementation(libs.serialization.json)
                implementation(libs.coroutines.core)
            }
        }
        androidMain.dependencies {
            implementation(libs.activity.compose)
        }
        iosMain {
            kotlin.srcDir(config)
            dependencies {
                implementation(libs.cmp.backhandler)
                implementation(libs.sqlite.bundled)
            }
        }
        jvmMain.dependencies {
            implementation(libs.sqlite.bundled)
        }
        jvmTest.dependencies {
            implementation(kotlin("test-junit"))
            implementation(libs.junit)
            implementation(libs.coroutines.test)
            // Skia, which draws on the iPhone too, for the computer that runs the tests.
            implementation("org.jetbrains.compose.desktop:desktop-jvm-$computer:${libs.versions.cmp.asProvider().get()}")
        }
    }
}

// Every version of the database is written down, so the next one can be migrated and tested.
ksp { arg("room.schemaLocation", "$projectDir/schemas") }

dependencies {
    for (target in listOf("Android", "Jvm", "IosArm64", "IosSimulatorArm64")) add("ksp$target", libs.room.compiler)
}

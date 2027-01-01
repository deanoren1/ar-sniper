import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
}

android {
    namespace = "com.arsniper"
    compileSdk = 35

    defaultConfig {
        applicationId = "com.arsniper"
        minSdk = 26
        targetSdk = 34
        // מספר הבנייה ב-GitHub Actions (build.yml מעביר -PbuildNumber); עולה בכל בנייה, כך שהעדכון מתוך המשחק מזהה גרסה חדשה
        versionCode = (project.findProperty("buildNumber") as String?)?.toIntOrNull() ?: 1
        versionName = "1.0"

        ndk {
            abiFilters += listOf("arm64-v8a")
            // בדיקת הרובוט באמולטור (play-test.yml) בונה גם x86_64; הבנייה הרגילה לטלפון לא משתנה
            if (project.hasProperty("emulatorAbi")) {
                abiFilters += listOf("x86_64")
            }
        }
    }

    signingConfigs {
        getByName("debug") {
            storeFile = file("debug.keystore")
            storePassword = "android"
            keyAlias = "androiddebugkey"
            keyPassword = "android"
        }
    }

    buildTypes {
        getByName("debug") {
            signingConfig = signingConfigs.getByName("debug")
            // a debuggable app runs Kotlin code without optimizations (the scan, the search for people and the game itself).
            // Only the emulator checks need it (run-as); the build for phones does not
            isDebuggable = project.hasProperty("emulatorAbi")
            // פרסומות לדוגמה של גוגל: מותר ללחוץ עליהן, בלי סיכון לחשבון AdMob
            manifestPlaceholders["admobAppId"] = "ca-app-pub-3940256099942544~3347511713"
            resValue("string", "admob_revive_unit", "ca-app-pub-3940256099942544/5224354917")
        }
        getByName("release") {
            isMinifyEnabled = false
            // הגרסה לחנות: הפרסומות האמיתיות מחשבון AdMob של SnapBoo
            manifestPlaceholders["admobAppId"] = "ca-app-pub-3981514584507979~4075831866"
            resValue("string", "admob_revive_unit", "ca-app-pub-3981514584507979/2411608433")
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    // this check runs by itself for a build that is not debuggable, and crashes on a bug of its own (NonNullableMutableLiveDataDetector)
    lint { checkReleaseBuilds = false }

    buildFeatures {
        compose = true
    }

    // UI screenshots of the shop screens at many phone sizes (Robolectric, .github/workflows/ui-shots.yml); not part of the APK
    testOptions {
        unitTests {
            isIncludeAndroidResources = true
            all {
                it.systemProperty("robolectric.graphicsMode", "NATIVE")
                // ui-shots.yml pre-downloads Robolectric's Android jar (its own in-test download failed on the runner)
                (project.findProperty("roboDeps") as String?)?.let { dir ->
                    it.systemProperty("robolectric.offline", "true")
                    it.systemProperty("robolectric.dependency.dir", dir)
                }
                // without the Roborazzi gradle plugin, captureRoboImage writes nothing unless record mode is on
                if (project.hasProperty("uiShots")) it.systemProperty("roborazzi.test.record", "true")
            }
        }
    }

    androidResources {
        noCompress += "tflite"
    }

    packaging {
        jniLibs {
            pickFirsts += "**/libc++_shared.so"
        }
    }
}

kotlin {
    compilerOptions {
        jvmTarget.set(JvmTarget.JVM_17)
    }
}

dependencies {
    val composeBom = platform("androidx.compose:compose-bom:2024.10.01")
    implementation(composeBom)
    implementation("androidx.work:work-runtime-ktx:2.9.1")
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.ui:ui-graphics")
    implementation("androidx.compose.foundation:foundation")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.activity:activity-compose:1.9.3")
    implementation("androidx.core:core-ktx:1.13.1")

    val cameraVersion = "1.3.4"
    implementation("androidx.camera:camera-core:$cameraVersion")
    implementation("androidx.camera:camera-camera2:$cameraVersion")
    implementation("androidx.camera:camera-lifecycle:$cameraVersion")
    implementation("androidx.camera:camera-view:$cameraVersion")

    implementation("com.google.ai.edge.litert:litert:2.1.0")
    // משחק משותף: חיבור WebSocket לשרת החדרים
    implementation("com.squareup.okhttp3:okhttp:4.12.0")
    // פרסומת מתגמלת (צפייה = החייאה), ads/ReviveAd.kt
    implementation("com.google.android.gms:play-services-ads:23.6.0")
    // בוס הקרח: ניגון סרטוני הבוס (עמידה, הכנה, מתקפות, פגיעות, מוות)
    implementation("androidx.media3:media3-exoplayer:1.4.1")
    // Crystal Hunt: Dean's opponents in real-time 3D (glTF models rigged and animated in Blender)
    val filamentVersion = "1.56.0" // newer releases need compileSdk 37 (AGP upgrade)
    implementation("com.google.android.filament:filament-android:$filamentVersion")
    implementation("com.google.android.filament:gltfio-android:$filamentVersion")

    // screenshot tests only (never in the APK unless -PuiShots, which only ui-shots.yml passes)
    testImplementation("junit:junit:4.13.2")
    testImplementation("org.robolectric:robolectric:4.14.1")
    testImplementation("io.github.takahirom.roborazzi:roborazzi:1.39.0")
    testImplementation("io.github.takahirom.roborazzi:roborazzi-compose:1.39.0")
    testImplementation(composeBom)
    testImplementation("androidx.compose.ui:ui-test-junit4")
    if (project.hasProperty("uiShots")) debugImplementation("androidx.compose.ui:ui-test-manifest")
}

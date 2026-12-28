import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
    id("com.google.devtools.ksp")
}

android {
    namespace = "com.amala.app"
    compileSdk = 34
    ndkVersion = "27.3.13750724"

    defaultConfig {
        applicationId = "com.amala"
        minSdk = 26
        targetSdk = 34
        versionCode = 13
        versionName = "2.3.1"
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"

        ndk {
            abiFilters += listOf("arm64-v8a", "armeabi-v7a", "x86_64")
        }
        externalNativeBuild {
            cmake {
                cppFlags += listOf("-std=c++17", "-fexceptions", "-frtti")
                // Google Oboe's prefab library is built against the shared STL.
                arguments += listOf("-DANDROID_STL=c++_shared")
            }
        }
    }

    signingConfigs {
        create("release") {
            storeFile = file("amla-release.jks")
            storePassword = providers.environmentVariable("AMLA_STORE_PASSWORD")
                .orElse(providers.gradleProperty("amla.storePassword"))
                .orNull ?: ""
            keyAlias = providers.environmentVariable("AMLA_KEY_ALIAS")
                .orElse(providers.gradleProperty("amla.keyAlias"))
                .orNull ?: "amla"
            keyPassword = providers.environmentVariable("AMLA_KEY_PASSWORD")
                .orElse(providers.gradleProperty("amla.keyPassword"))
                .orNull ?: ""
        }
    }

    buildTypes {
        release {
            signingConfig = signingConfigs.getByName("release")
            isMinifyEnabled = false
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
        prefab = true
    }

    externalNativeBuild {
        cmake {
            path = file("src/main/cpp/CMakeLists.txt")
        }
    }

    testOptions {
        unitTests.isReturnDefaultValues = true
    }
}

kotlin {
    compilerOptions {
        jvmTarget.set(JvmTarget.JVM_17)
    }
}

tasks.withType<Test>().configureEach {
    testLogging {
        events("passed", "skipped", "failed")
    }
}

dependencies {
    val composeBom = platform("androidx.compose:compose-bom:2024.09.03")
    implementation(composeBom)
    androidTestImplementation(composeBom)

    implementation("androidx.core:core-ktx:1.13.1")
    implementation("androidx.media:media:1.7.0")
    implementation("androidx.media3:media3-exoplayer:1.4.1")
    implementation("androidx.media3:media3-session:1.4.1")
    implementation("androidx.media3:media3-common:1.4.1")
    implementation("androidx.room:room-runtime:2.6.1")
    implementation("androidx.room:room-ktx:2.6.1")
    ksp("androidx.room:room-compiler:2.6.1")
    implementation("androidx.activity:activity-compose:1.9.2")
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.ui:ui-tooling-preview")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.material:material-icons-extended")
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.8.6")
    implementation("androidx.lifecycle:lifecycle-viewmodel-compose:2.8.6")
    implementation("androidx.lifecycle:lifecycle-viewmodel-ktx:2.8.6")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.8.1")
    // Apache-2.0 low-latency native audio I/O (optional system-capture DSP mode).
    implementation("com.google.oboe:oboe:1.11.2")

    debugImplementation("androidx.compose.ui:ui-tooling")

    testImplementation("junit:junit:4.13.2")
    testImplementation("org.jetbrains.kotlinx:kotlinx-coroutines-test:1.8.1")
    androidTestImplementation("androidx.test:runner:1.5.2")
    androidTestImplementation("androidx.test.ext:junit:1.1.5")
    androidTestImplementation("androidx.test.espresso:espresso-core:3.5.1")
    androidTestImplementation("androidx.compose.ui:ui-test-junit4")
    debugImplementation("androidx.compose.ui:ui-test-manifest")
}

/**
 * Verifiable privacy promise: fail the build if any merged manifest grants
 * network access. Runs automatically for `check` and `assembleRelease`.
 */
val forbiddenNetworkPermissions = setOf(
    "android.permission.INTERNET",
    "android.permission.ACCESS_NETWORK_STATE",
    "android.permission.ACCESS_WIFI_STATE",
    "android.permission.CHANGE_WIFI_STATE",
)

val verifyNoNetworkPermissions = tasks.register("verifyNoNetworkPermissions") {
    dependsOn("processDebugManifest", "processReleaseManifest")
    val manifestRoot = layout.buildDirectory.dir("intermediates/merged_manifests")
    inputs.files(manifestRoot)

    doLast {
        fun mergedManifest(variant: String): File? =
            manifestRoot.get().asFile.resolve(variant)
                .takeIf { it.exists() }
                ?.walkTopDown()
                ?.firstOrNull { it.isFile && it.name == "AndroidManifest.xml" }

        val permissionPattern = Regex("""<uses-permission\s+android:name="([^"]+)"""")
        for (variant in listOf("debug", "release")) {
            val file = mergedManifest(variant)
                ?: throw GradleException(
                    "Privacy check: $variant merged manifest not found under " +
                        manifestRoot.get().asFile.absolutePath,
                )
            val permissions = permissionPattern.findAll(file.readText())
                .map { it.groupValues[1] }
                .toSortedSet()
            println("Privacy check: $variant permissions = ${permissions.joinToString(", ")}")
            val forbidden = permissions.intersect(forbiddenNetworkPermissions)
            if (forbidden.isNotEmpty()) {
                throw GradleException(
                    "Privacy check FAILED: $variant merged manifest contains network permission(s): " +
                        forbidden.sorted().joinToString(", ") +
                        ". Amla promises no internet access.",
                )
            }
        }
        println("Privacy check PASSED: no network permissions in debug or release manifests.")
    }
}

val verifyNotificationRemoteViews = tasks.register("verifyNotificationRemoteViews") {
    val notificationLayouts = fileTree("src/main/res/layout") {
        include("notification_*.xml")
    }
    inputs.files(notificationLayouts)

    doLast {
        // RemoteViews only allows a fixed set of widget classes. Plain
        // android.view.View ("spacer"/"divider") is rejected by Android's
        // inflater and triggers BadForegroundServiceNotificationException.
        val blocked = Regex("""<(View|Space|ViewStub|SurfaceView|TextureView|WebView|androidx\.[^\s>]+|com\.[^\s>]+)[\s/>]""")
        notificationLayouts.forEach { file ->
            val found = blocked.findAll(file.readText()).map { it.groupValues[1] }.toSet()
            if (found.isNotEmpty()) {
                throw GradleException(
                    "RemoteViews check FAILED: ${file.name} uses blocked class(es) ${found.joinToString(", ")}. " +
                        "Use TextView with background instead of View.",
                )
            }
        }
        println("RemoteViews check PASSED: ${notificationLayouts.files.size} notification layout(s).")
    }
}

tasks.named("check") {
    dependsOn(verifyNoNetworkPermissions, verifyNotificationRemoteViews)
}
tasks.matching { it.name == "assembleRelease" }.configureEach {
    dependsOn(verifyNoNetworkPermissions, verifyNotificationRemoteViews)
}

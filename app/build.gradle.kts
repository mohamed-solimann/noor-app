plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}
android {
    namespace = "com.soliman.noor"
    compileSdk = 36
    defaultConfig {
        applicationId = "com.soliman.masira"
        minSdk = 24
        targetSdk = 36
        versionCode = 60
        versionName = "3.9.30"
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }
    signingConfigs {
        create("stableDebug") {
            storeFile = file("noor-debug.keystore")
            storePassword = "noordebug"
            keyAlias = "noordebug"
            keyPassword = "noordebug"
        }
    }
    // The Play upload key never lives in the repository: CI decodes it from repository secrets into
    // a file and points MASIRA_KEYSTORE at it. Without that file the release build stays unsigned,
    // which is what keeps a stray local bundle from being mistaken for an uploadable one.
    val uploadStore = file(System.getenv("MASIRA_KEYSTORE") ?: "masira-upload.jks")
    val hasUploadKey = uploadStore.exists()
    if (hasUploadKey) {
        signingConfigs.create("upload") {
            storeFile = uploadStore
            storePassword = System.getenv("MASIRA_STORE_PASSWORD")
            keyAlias = System.getenv("MASIRA_KEY_ALIAS") ?: "masira"
            keyPassword = System.getenv("MASIRA_KEY_PASSWORD")
        }
    }
    buildTypes {
        debug {
            signingConfig = signingConfigs.getByName("stableDebug")
        }
        release {
            // Play reported code optimization at 0% and no deobfuscation file with the bundle:
            // R8 shrinks and optimizes the code, the resources are shrunk with it, and the mapping
            // file it writes goes up beside the bundle.
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            if (hasUploadKey) signingConfig = signingConfigs.getByName("upload")
        }
        // The same R8 run as the bundle that goes to Play, signed with the debug key so it installs
        // on the emulator. The instrumented tests address the app's own classes by name, so this
        // variant keeps those names; everything else — shrinking, optimization, resource shrinking
        // and the mapping file — is the release configuration.
        create("minified") {
            initWith(getByName("release"))
            signingConfig = signingConfigs.getByName("stableDebug")
            matchingFallbacks += listOf("release")
            proguardFile("proguard-test-keeps.pro")
            // The test APK is not what ships: R8 keeps it whole and quiet, so the only thing being
            // shrunk and obfuscated in this run is the app the tests are testing.
            testProguardFiles("proguard-test-apk.pro")
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions {
        jvmTarget = "17"
        // Compose foundation Pager / pager state are still experimental in this BOM
        freeCompilerArgs += listOf("-opt-in=androidx.compose.foundation.ExperimentalFoundationApi")
    }
    // The instrumented tests live on the debug variant by default. The Minified check workflow asks
    // for the minified one instead, so the tests run against the R8 configuration that goes to Play.
    testBuildType = (project.findProperty("testBuildType") as String?) ?: "debug"
    buildFeatures { compose = true }
    composeOptions { kotlinCompilerExtensionVersion = "1.5.14" }
    packaging { resources.excludes += "/META-INF/{AL2.0,LGPL2.1}" }
}
dependencies {
    implementation(platform("androidx.compose:compose-bom:2024.06.00"))
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.ui:ui-graphics")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.material:material-icons-extended")
    implementation("androidx.activity:activity-compose:1.9.0")
    implementation("androidx.core:core-ktx:1.13.1")
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.8.2")
    testImplementation("junit:junit:4.13.2")
    // The Adhkar screenshot is drawn from the real screen, so the layout is seen, not assumed.
    // Each configuration needs the Compose BOM of its own: a platform declared on `implementation`
    // does not pin versions for the androidTest or debug classpaths, and without it the test
    // dependency resolves to no version at all.
    androidTestImplementation(platform("androidx.compose:compose-bom:2024.06.00"))
    androidTestImplementation("androidx.compose.ui:ui-test-junit4")
    debugImplementation(platform("androidx.compose:compose-bom:2024.06.00"))
    debugImplementation("androidx.compose.ui:ui-test-manifest")
    // The Compose test rule launches androidx.activity.ComponentActivity, which this artifact puts in
    // the manifest. The minified test build needs the same thing, or the rule cannot resolve the
    // activity and the two screenshot tests die before their bodies run.
    "minifiedImplementation"(platform("androidx.compose:compose-bom:2024.06.00"))
    "minifiedImplementation"("androidx.compose.ui:ui-test-manifest")
    androidTestImplementation("androidx.test:core:1.5.0")
    androidTestImplementation("androidx.test.ext:junit:1.1.5")
    androidTestImplementation("androidx.test:runner:1.5.2")
}

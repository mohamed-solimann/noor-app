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
        versionCode = 57
        versionName = "3.9.27"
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
            isMinifyEnabled = false
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            if (hasUploadKey) signingConfig = signingConfigs.getByName("upload")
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
    androidTestImplementation("androidx.test:core:1.5.0")
    androidTestImplementation("androidx.test.ext:junit:1.1.5")
    androidTestImplementation("androidx.test:runner:1.5.2")
}

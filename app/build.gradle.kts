plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.plugin.compose")
}
android {
    namespace = "io.github.sonothamin.qiyam"
    compileSdk = 37
    defaultConfig {
        applicationId = "io.github.sonothamin.qiyam"
        minSdk = 26
        targetSdk = 37
        // CI counts up, as Play refuses a repeated code.
        versionCode = System.getenv("VERSION_CODE")?.toInt() ?: 1
        versionName = "1.0.1"
    }
    buildFeatures { compose = true }
    // Ships as built by AndroidX; there is nothing to strip.
    packaging { jniLibs { keepDebugSymbols += "**/libandroidx.graphics.path.so" } }
    val keystore = System.getenv("KEYSTORE_FILE")
    signingConfigs {
        if (keystore != null) create("upload") {
            storeFile = file(keystore)
            storePassword = System.getenv("KEYSTORE_PASSWORD")
            keyAlias = System.getenv("KEY_ALIAS")
            keyPassword = System.getenv("KEY_PASSWORD")
        }
    }
    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"))
            signingConfig = signingConfigs.findByName("upload")
        }
    }
    lint {
        abortOnError = true
        checkReleaseBuilds = true
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
}
dependencies {
    implementation("androidx.compose.material3:material3:1.5.0")
    implementation("androidx.activity:activity-compose:1.13.1")
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.11.1")
    implementation("androidx.compose.material:material-icons-extended:1.7.8")
    implementation("com.batoulapps.adhan:adhan:1.2.1")
    implementation("nl.dionsegijn:konfetti-compose:2.0.5")
    testImplementation("junit:junit:4.13.2")
    // Android's own org.json is only a stub in local tests.
    testImplementation("org.json:json:20240303")
}

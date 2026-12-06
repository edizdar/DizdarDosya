plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.compose.compiler)
}

android {
    namespace = "com.eroldizdar.dizdardosya"
    compileSdk = 36

    defaultConfig {
        applicationId = "com.eroldizdar.dizdardosya"
        minSdk = 24
        targetSdk = 36
        versionCode = 1
        versionName = "1.0.0"
    }

    buildTypes {
        release {
            isMinifyEnabled = false
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    buildFeatures {
        compose = true
        aidl = false
        buildConfig = true
        shaders = false
    }

    packaging {
        resources {
            excludes += "/META-INF/{AL2.0,LGPL2.1}"
        }
    }
}

val appVersionName = android.defaultConfig.versionName ?: "1.0.0"

tasks.register("copyRenameApk") {
    val buildDirProvider = layout.buildDirectory
    val ver = appVersionName
    doLast {
        val buildDir = buildDirProvider.asFile.get()
        val debugApk = File(buildDir, "outputs/apk/debug/app-debug.apk")
        if (debugApk.exists()) {
            val destination = File(buildDir, "outputs/apk/debug/DizdarDosya-v$ver.apk")
            debugApk.copyTo(destination, overwrite = true)
            println("APK copied: ${destination.absolutePath}")
        }
    }
}

tasks.matching { it.name.startsWith("assemble") }.configureEach {
    finalizedBy("copyRenameApk")
}

kotlin {
    jvmToolchain(17)
}

dependencies {
    val composeBom = platform(libs.androidx.compose.bom)
    implementation(composeBom)
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.lifecycle.runtime.ktx)
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.material3)
    testImplementation(libs.junit)
}

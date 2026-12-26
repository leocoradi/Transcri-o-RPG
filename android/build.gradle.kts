plugins {
    alias(libs.plugins.android.app)
    alias(libs.plugins.compose.compiler)
}

android {
    namespace = "rolou.android"
    compileSdk { version = release(37) { minorApiLevel = 2 } }
    defaultConfig {
        applicationId = "rolou.app"
        minSdk = 26
        targetSdk = 37
        versionCode = 3
        versionName = "0.2.1"
        // Celulares de verdade são ARM; as versões x86 da biblioteca de fala somam 40 MB que ninguém usaria.
        ndk { abiFilters += listOf("arm64-v8a", "armeabi-v7a") }
    }
    buildTypes {
        release {
            isMinifyEnabled = false
        }
    }
    // O pacote de fala e o onnxruntime trazem a mesma biblioteca, na mesma versão.
    packaging { jniLibs.pickFirsts += "**/libonnxruntime.so" }
    // Portas para C e C++ da biblioteca de fala, que o app não usa: 14 MB a menos.
    packaging { jniLibs.excludes += listOf("**/libsherpa-onnx-c-api.so", "**/libsherpa-onnx-cxx-api.so") }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
}

dependencies {
    implementation(project(":compartilhado"))
    implementation(libs.activity.compose)
    implementation(libs.splashscreen)
}

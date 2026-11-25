plugins {
    id("com.android.application")
}

val repo: File = rootProject.projectDir.parentFile
val sdkAndroid: File = providers.gradleProperty("topspin4.sdk").orNull?.let { file(it) }
    ?: rootProject.projectDir.resolve("../../../sdk/rexglue-android-perf").canonicalFile
val sdlJava = File(sdkAndroid, "thirdparty/sdl3/android-project/app/src/main/java")
val sinNativo = providers.gradleProperty("topspinSinNativo").orNull == "true"
// Las .so ya compiladas en src/main/jniLibs (p. ej. desde out/android-native): sin el CMake de Gradle, pero se puede jugar.
val nativoPrecompilado = providers.gradleProperty("topspinNativoPrecompilado").orNull == "true"
require(File(sdlJava, "org/libsdl/app/SDLActivity.java").isFile) {
    "Falta SDLActivity.java en $sdlJava. Indicá el SDK con -Ptopspin4.sdk=<carpeta>."
}

android {
    namespace = "com.topspin4.recomp"
    compileSdk = 36
    ndkVersion = "28.2.13676358"

    defaultConfig {
        applicationId = "com.topspin4.recomp"
        minSdk = 26
        targetSdk = 35
        versionCode = 1
        versionName = "0.1.0"
        ndk { abiFilters += "arm64-v8a" }
        buildConfigField("boolean", "SIN_NATIVO", sinNativo.toString())
        if (!sinNativo && !nativoPrecompilado) {
            externalNativeBuild {
                cmake {
                    arguments += listOf(
                        "-DANDROID_STL=c++_shared",
                        "-DCMAKE_BUILD_TYPE=Release",
                        "-DTOPSPIN4_REPO=${repo.absolutePath}",
                        "-DTOPSPIN4_SDK_DIR=${sdkAndroid.absolutePath}",
                        "-DREX_BUILD_DIAGNOSTICS=OFF",
                    )
                }
            }
        }
    }

    if (!sinNativo && !nativoPrecompilado) {
        externalNativeBuild {
            cmake {
                path = file("src/main/cpp/CMakeLists.txt")
                version = "3.31.6"
            }
        }
    }
    buildFeatures { buildConfig = true }
    buildTypes {
        release {
            isMinifyEnabled = false
            signingConfig = signingConfigs.getByName("debug")
        }
    }
    packaging {
        // dlopen y adrenotools necesitan las bibliotecas como archivos.
        jniLibs { useLegacyPackaging = true }
    }
    sourceSets {
        getByName("main") { java.directories.add(sdlJava.absolutePath) }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
}

import java.util.Properties

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.kotlin.serialization)
}

val tinyasrCommit = "82df8aaa266baacd80f54f80459028dd24e55b31"
val tinyasrDir = layout.buildDirectory.dir("tinyasr").get().asFile

val signingProps = Properties().apply {
    val f = rootProject.file("signing.properties")
    if (f.isFile) f.inputStream().use { load(it) }
}

android {
    namespace = "app.shizutalk"
    compileSdk = 37
    ndkVersion = "27.0.12077973"

    defaultConfig {
        applicationId = "app.shizutalk"

        minSdk = 34
        targetSdk = 37
        versionCode = 37
        versionName = "2.21"
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
        ndk { abiFilters += "arm64-v8a" }
        externalNativeBuild {
            cmake {
                arguments += listOf("-DCMAKE_BUILD_TYPE=Release", "-DANDROID_STL=c++_static")
                arguments += "-DTINYASR_DIR=$tinyasrDir"
                cFlags += "-ffile-prefix-map=$rootDir=."
                cppFlags += "-ffile-prefix-map=$rootDir=."
            }
        }
    }

    externalNativeBuild {
        cmake {
            path = file("src/main/cpp/CMakeLists.txt")
            version = "3.22.1"
        }
    }

    signingConfigs {
        if (signingProps.getProperty("storeFile") != null) {
            create("release") {
                storeFile = file(signingProps.getProperty("storeFile"))
                storePassword = signingProps.getProperty("storePassword")
                keyAlias = signingProps.getProperty("keyAlias")
                keyPassword = signingProps.getProperty("keyPassword")
            }
        }
    }

    buildTypes {
        debug {
            applicationIdSuffix = ".debug"
        }
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            signingConfig = signingConfigs.findByName("release")
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    buildFeatures {
        compose = true
        buildConfig = true
        aidl = true
        prefab = true
    }

    androidResources {
        localeFilters += listOf("en", "es", "pt", "hi", "in", "ru", "de", "fr", "ja", "ar", "tr", "iw")
        generateLocaleConfig = true
    }

    packaging {
        resources {
            excludes += listOf("META-INF/DEPENDENCIES", "META-INF/LICENSE*", "META-INF/NOTICE*")
        }
        jniLibs {
            useLegacyPackaging = false

            excludes += listOf(
                "**/libggml-cpu-android_armv8.2_1.so", "**/libggml-cpu-android_armv9.*.so",
                "lib/armeabi-v7a/**", "lib/x86/**", "lib/x86_64/**",
            )
        }
    }

    testOptions {
        unitTests.isReturnDefaultValues = true
    }
}

val tinyasrSrc = tinyasrDir.resolve("src")
val tinyasrPinned = tinyasrDir.resolve("src.commit")
val fetchTinyasr = tasks.register<Exec>("fetchTinyasr") {
    outputs.dir(tinyasrSrc)
    outputs.upToDateWhen {
        tinyasrSrc.resolve("Cargo.toml").isFile && tinyasrPinned.isFile && tinyasrPinned.readText().trim() == tinyasrCommit
    }
    commandLine(
        "sh", "-c",
        """
        set -e
        rm -rf "$tinyasrSrc" "$tinyasrPinned"
        mkdir -p "$tinyasrSrc"
        cd "$tinyasrSrc"
        git init -q
        git remote add origin https://github.com/dkaraush/tinyasr.git
        git fetch -q --depth 1 --filter=blob:none origin $tinyasrCommit
        git sparse-checkout set --no-cone /Cargo.toml /LICENSE /src/ /include/
        git -c advice.detachedHead=false checkout -q FETCH_HEAD
        test "${'$'}(git rev-parse HEAD)" = $tinyasrCommit
        echo $tinyasrCommit > "$tinyasrPinned"
        """.trimIndent(),
    )
}
val home = System.getProperty("user.home")
val cargo = providers.gradleProperty("cargo").orNull?.let(::File)
    ?: (listOf("$home/.cargo/bin", "/opt/homebrew/opt/rustup/bin", "/usr/local/opt/rustup/bin") + System.getenv("PATH").orEmpty().split(':'))
        .map { File(it, "cargo") }.firstOrNull { it.canExecute() }
val cargoTinyasr = tasks.register<Exec>("cargoTinyasr") {
    dependsOn(fetchTinyasr)
    inputs.file(tinyasrPinned)
    outputs.file(tinyasrDir.resolve("target/aarch64-linux-android/release/libtinyasr.a"))
    environment("RUSTFLAGS", "--remap-path-prefix=$rootDir=. --remap-path-prefix=$home=.")
    if (cargo != null) environment("PATH", "${cargo.parent}:${System.getenv("PATH")}")
    doFirst {
        if (cargo == null) {
            throw GradleException("Rust is needed to build the speech engine: install rustup, then run rustup default stable and rustup target add aarch64-linux-android")
        }
    }
    commandLine(
        cargo?.path ?: "cargo", "build", "--release", "--lib", "--features", "c-api",
        "--target", "aarch64-linux-android",
        "--manifest-path", tinyasrSrc.resolve("Cargo.toml").path,
        "--target-dir", tinyasrDir.resolve("target").path,
    )
}
tasks.configureEach {
    if (name.startsWith("configureCMake") || name.startsWith("buildCMake")) dependsOn(cargoTinyasr)
}

dependencies {
    implementation(platform(libs.compose.bom))
    implementation(libs.compose.ui)
    implementation(libs.compose.foundation)
    implementation(libs.compose.material3)
    implementation(libs.compose.material.icons)
    implementation(libs.compose.ui.tooling.preview)
    debugImplementation(libs.compose.ui.tooling)
    implementation(libs.activity.compose)
    implementation(libs.lifecycle.viewmodel.compose)
    implementation(libs.lifecycle.runtime.compose)
    implementation(libs.navigation3.runtime)
    implementation(libs.navigation3.ui)
    implementation(libs.kotlinx.serialization.json)
    implementation(libs.kotlinx.coroutines.android)
    implementation(libs.shizuku.api)
    implementation(libs.shizuku.provider)
    implementation(libs.boringssl)
    implementation(libs.glance.appwidget)
    implementation(libs.glance.material3)
    implementation(libs.work.runtime)
    implementation(libs.genai.prompt)
    implementation(libs.media3.exoplayer)
    implementation(libs.media3.session)
    implementation(libs.dynamicanimation)
    implementation(libs.play.services.auth)
    implementation(libs.kotlinx.coroutines.play.services)

    testImplementation(libs.junit)
}

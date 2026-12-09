import java.util.Properties

plugins {
    id("com.android.application")
}

val signingFile = rootProject.file("signing.properties")
val localSigning = Properties()
if (signingFile.isFile) {
    signingFile.inputStream().use { localSigning.load(it) }
}

android {
    namespace = "io.github.lmk26.hypervolumedeck"
    compileSdk = 36

    defaultConfig {
        applicationId = "io.github.lmk26.hypervolumedeck"
        minSdk = 34
        targetSdk = 36
        versionCode = 100
        versionName = "1.0.0"
    }

    if (signingFile.isFile) {
        signingConfigs.create("localRelease") {
            storeFile = rootProject.file(localSigning.getProperty("signing.storeFile"))
            storePassword = localSigning.getProperty("signing.storePassword")
            keyAlias = localSigning.getProperty("signing.keyAlias")
            keyPassword = localSigning.getProperty("signing.keyPassword")
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = true
            signingConfig = signingConfigs.findByName("localRelease") ?: signingConfigs.getByName("debug")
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
}

dependencies {
    compileOnly("io.github.libxposed:api:102.0.0")
}







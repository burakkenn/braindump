plugins {
    id("com.android.application")
}

android {
    namespace = "dev.braindump.app"
    compileSdk = 37

    defaultConfig {
        applicationId = "dev.braindump.app"
        minSdk = 33
        targetSdk = 36
        versionCode = 8
        versionName = "1.7"
    }

    // Bu bilgisayardaki ortak imza. Değişirse telefondaki uygulama güncellenemez.
    signingConfigs {
        create("ev") {
            storeFile = file(System.getProperty("user.home") + "/.android/debug.keystore")
            storePassword = "android"
            keyAlias = "androiddebugkey"
            keyPassword = "android"
        }
    }
    buildTypes {
        release { signingConfig = signingConfigs.getByName("ev") }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    testOptions { unitTests.isIncludeAndroidResources = true }
    testBuildType = "release"
}

dependencies {
    testImplementation("junit:junit:4.13.2")
    testImplementation("org.robolectric:robolectric:4.18")
}

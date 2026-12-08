plugins {
    id("com.android.application") version "8.5.2" apply false
    id("com.android.library") version "8.5.2" apply false
    id("org.jetbrains.kotlin.android") version "2.0.20" apply false
}

android {
    namespace = "com.abood.zakariya"
    compileSdk = 34

    defaultConfig {
        applicationId = "com.abood.zakariya"
        minSdk = 26
        targetSdk = 34
        versionCode = 2
        versionName = "2.0"
    }

    // التوقيع: القيم تأتي من متغيرات البيئة (أسرار جيت هب). بدونها يُبنى release غير موقّع.
    val ksPath = System.getenv("ZAKARIYA_KEYSTORE_PATH")
    val ksStorePass = System.getenv("ZAKARIYA_STORE_PASSWORD")
    val ksKeyPass = System.getenv("ZAKARIYA_KEY_PASSWORD")
    val canSign = !ksPath.isNullOrEmpty() && !ksStorePass.isNullOrEmpty() && !ksKeyPass.isNullOrEmpty()

    signingConfigs {
        if (canSign) {
            create("release") {
                storeFile = file(ksPath!!)
                storePassword = ksStorePass
                keyAlias = "zakariya"
                keyPassword = ksKeyPass
            }
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = false
            if (canSign) signingConfig = signingConfigs.getByName("release")
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions {
        jvmTarget = "17"
    }
}

dependencies {
    implementation("androidx.appcompat:appcompat:1.7.0")
    implementation("androidx.core:core-ktx:1.13.1")
    implementation("androidx.recyclerview:recyclerview:1.3.2")
    implementation("androidx.drawerlayout:drawerlayout:1.2.0")
    implementation("androidx.viewpager2:viewpager2:1.1.0")
}

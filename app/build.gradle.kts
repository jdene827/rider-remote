plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.kotlin.compose)
}

android {
    namespace = "com.jdene.riderremote"
    compileSdk = 36

    defaultConfig {
        applicationId = "com.jdene.riderremote"
        minSdk = 26
        @Suppress("OldTargetApi")
        targetSdk = 36
        versionCode = 10
        versionName = "0.2.8"

        vectorDrawables { useSupportLibrary = true }
    }

    /**
     * 0.2.4: 저장소에 들어 있는 고정 디버그 키스토어로 항상 같은 인증서로 서명합니다.
     *
     * 예전에는 CI(ubuntu-latest)가 빌드할 때마다 새 `~/.android/debug.keystore`를 만들어
     * 서명 인증서가 매번 달라졌고, 그래서 폰에서 "업데이트"가 되지 않아 앱을 지우고 다시 깔아야 했습니다.
     * 표준 디버그 키 규격(alias androiddebugkey · storepass/keypass android · RSA 2048 · 10000일)을
     * `app/debug.keystore`로 커밋해 두어, 이제는 몇 번을 빌드해도 같은 인증서로 서명됩니다.
     */
    signingConfigs {
        getByName("debug") {
            storeFile = file("debug.keystore")
            storePassword = "android"
            keyAlias = "androiddebugkey"
            keyPassword = "android"
        }
    }

    buildTypes {
        debug {
            // 개인 폰에 직접 설치하는 용도라 debug 서명 그대로 씁니다.
            versionNameSuffix = "-debug"
            signingConfig = signingConfigs.getByName("debug")
        }
        release {
            // 개인용이라 코드 축소 없이 단순하게 유지합니다.
            isMinifyEnabled = false
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions { jvmTarget = "17" }

    buildFeatures {
        compose = true
        buildConfig = true
    }

    packaging {
        resources { excludes += "/META-INF/{AL2.0,LGPL2.1}" }
    }
}

dependencies {
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.lifecycle.runtime.ktx)
    implementation(libs.androidx.activity.compose)

    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.ui)
    implementation(libs.androidx.ui.graphics)
    implementation(libs.androidx.ui.tooling.preview)
    implementation(libs.androidx.material3)

    debugImplementation(libs.androidx.ui.tooling)

    testImplementation(libs.junit)
    androidTestImplementation(libs.androidx.junit)
    androidTestImplementation(libs.androidx.espresso.core)
}

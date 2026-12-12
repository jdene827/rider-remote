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
        versionCode = 12
        versionName = "1.1.0"

        vectorDrawables { useSupportLibrary = true }
    }

    /**
     * 1.0.0 스토어 준비: 저장소에 들어 있는 고정 디버그 키스토어로 항상 같은 인증서로 서명합니다.
     *
     * 표준 디버그 키 규격(alias androiddebugkey · storepass/keypass android · RSA 2048 · 10000일)을
     * `app/debug.keystore`로 커밋해 두어, 빌드할 때마다 같은 인증서로 서명됩니다.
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
            // 직접 설치 테스트용이라 debug 서명을 그대로 씁니다.
            versionNameSuffix = "-debug"
            signingConfig = signingConfigs.getByName("debug")
        }
        release {
            // 코드 축소 없이 단순하게 유지합니다.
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

    // 1.1.0: 홈 화면 맨 아래 배너 광고(Google Mobile Ads).
    // 광고는 홈 화면 한 곳에서만 부르고, 접근성 서비스·오버레이·매크로 실행 흐름에는 넣지 않습니다.
    implementation("com.google.android.gms:play-services-ads:23.6.0")

    debugImplementation(libs.androidx.ui.tooling)

    testImplementation(libs.junit)
    androidTestImplementation(libs.androidx.junit)
    androidTestImplementation(libs.androidx.espresso.core)
}

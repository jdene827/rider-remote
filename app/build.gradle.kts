plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.kotlin.compose)

    // 1.2.0: Firebase — google-services 가 app/google-services.json 을 읽어 리소스로 바꿉니다.
    //        Crashlytics 플러그인은 릴리즈 매핑 업로드용입니다(minify 를 켜지 않으면 그냥 건너뜁니다).
    id("com.google.gms.google-services") version "4.4.4"
    id("com.google.firebase.crashlytics") version "3.0.2"
}

android {
    namespace = "com.jdene.riderremote"
    compileSdk = 36

    defaultConfig {
        applicationId = "com.jdene.riderremote"
        minSdk = 26
        @Suppress("OldTargetApi")
        targetSdk = 36
        versionCode = 48
        versionName = "1.2.22"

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

        /**
         * 1.1.8 Play 스토어 제출용 업로드 서명.
         *
         * 저장소에는 키를 넣지 않고, CI 실행 환경에 KEYSTORE_PATH·KEYSTORE_PASSWORD·KEY_ALIAS·KEY_PASSWORD
         * 네 값이 모두 준비된 때에만 release 서명 설정을 만듭니다. 값이 없으면 이 설정이 아예 생기지 않으므로
         * 지금까지의 debug APK 빌드는 예전과 똑같이 동작합니다.
         */
        val uploadKeystorePath = System.getenv("KEYSTORE_PATH")?.takeIf { it.isNotBlank() && file(it).exists() }
        val uploadStorePassword = System.getenv("KEYSTORE_PASSWORD")?.takeIf { it.isNotBlank() }
        val uploadKeyAlias = System.getenv("KEY_ALIAS")?.takeIf { it.isNotBlank() }
        val uploadKeyPassword = System.getenv("KEY_PASSWORD")?.takeIf { it.isNotBlank() }
        if (uploadKeystorePath != null &&
            uploadStorePassword != null &&
            uploadKeyAlias != null &&
            uploadKeyPassword != null
        ) {
            create("release") {
                storeFile = file(uploadKeystorePath)
                storePassword = uploadStorePassword
                keyAlias = uploadKeyAlias
                keyPassword = uploadKeyPassword
            }
        }
    }

    buildTypes {
        debug {
            // 직접 설치 테스트용이라 debug 서명을 그대로 씁니다.
            versionNameSuffix = "-debug"
            signingConfig = signingConfigs.getByName("debug")
        }
        release {
            // 2027-02-15 Google Play DEX 코드 최적화 요구사항 대응:
            //   DEX 합계가 10MB를 넘는 앱은 최적화·축소·난독화(R8)를 최소 25% 이상 적용해야 합니다.
            //   R8 로 죽은 코드 제거(축소) · 이름 줄이기(난독화) · 최적화를 켜고, 쓰지 않는 리소스도 함께 줄입니다.
            //   직렬화(enum name)·매니페스트 컴포넌트용 keep 규칙은 app/proguard-rules.pro 에 둡니다.
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
            // 업로드 키가 준비된 실행에서만 릴리즈 서명을 붙입니다(없으면 지금처럼 서명 없는 번들).
            signingConfigs.findByName("release")?.let { signingConfig = it }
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

    lint {
        /**
         * Play 업로드용 release 번들은 :app:lintVitalRelease 를 거칩니다.
         * 이 앱은 Fragment 를 쓰지 않는데도, androidx.activity 린트가 "Fragment 버전을 확인할 수 없다"는
         * 이유로 InvalidFragmentVersionForActivityResult 를 fatal 로 올려 릴리즈 빌드가 실패합니다(알려진 오탐).
         * 그래서 그 검사 하나만 끄고 나머지 fatal 검사는 그대로 둡니다.
         */
        disable += "InvalidFragmentVersionForActivityResult"
    }
}

// 1.2.11: 단위 테스트(TextClickPolicyTest) 결과를 CI 로그에 하나씩 남깁니다.
tasks.withType<org.gradle.api.tasks.testing.Test>().configureEach {
    testLogging {
        events("passed", "skipped", "failed")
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

    // 1.2.22: Google UMP(User Messaging Platform) — EEA·영국·스위스 동의 양식과 광고 개인정보 설정
    implementation("com.google.android.ump:user-messaging-platform:4.0.0")

    debugImplementation(libs.androidx.ui.tooling)

    testImplementation(libs.junit)
    androidTestImplementation(libs.androidx.junit)
    androidTestImplementation(libs.androidx.espresso.core)

    // 1.2.0: Firebase Analytics · Crashlytics (BoM 34.0.0 → analytics 23.0.0, crashlytics 20.0.0)
    //        BoM 35.3.0 은 play-services-measurement 24.0.0(Kotlin 2.4.0 메타데이터)을 끌어와
    //        Kotlin 2.0.21 컴파일러에서 :app:compileDebugKotlin 이 실패합니다(main CI 런 49694477419).
    implementation(platform("com.google.firebase:firebase-bom:34.0.0"))
    implementation("com.google.firebase:firebase-analytics")
    implementation("com.google.firebase:firebase-crashlytics")
}
# 퀵터치(RiderRemote) — release R8 축소·난독화 규칙
#
# 2027-02-15 Google Play DEX 코드 최적화 요구사항(DEX 10MB 초과 앱 → R8 등 25% 이상 적용) 대응.
# versionCode 42 / versionName 1.2.16 유지, 기능 코드는 바꾸지 않습니다.
#
# 이 앱은 리플렉션·Gson·kotlinx.serialization 을 쓰지 않습니다.
#   - 저장/백업 JSON: org.json(안드로이드 프레임워크)으로 직접 toJson/fromJson
#   - SharedPreferences: 키·문자열 직접 저장
#   - 시스템 호출: 매니페스트 컴포넌트 이름, 접근성 서비스 클래스 이름 문자열 비교
# 그래서 keep 범위는 "이름으로 찾는 것"에만 좁게 겁니다. 패키지 통째 keep(`-keep class X.** { *; }`)은
# R8 축소·최적화·난독화 점수를 크게 깎으므로 쓰지 않습니다(옛 `service.** { *; }` 규칙을 대체).

# --- 크래시 스택 가독성 / mapping.txt ---
# mapping.txt 는 빌드마다 app/build/outputs/mapping/release/mapping.txt 에 생성되고,
# AAB 안 BUNDLE-METADATA/com.android.tools.build.obfuscation/proguard.map 로도 묶여 Play Console
# 디오브퓨스케이션에 쓰입니다. Crashlytics 스택의 줄 번호를 원래대로 되돌리려면 아래 두 줄이 필요합니다.
-keepattributes SourceFile,LineNumberTable
-renamesourcefileattribute SourceFile
-keepattributes *Annotation*,Signature,InnerClasses,EnclosingMethod

# --- AndroidManifest.xml 컴포넌트 (시스템이 클래스 이름으로 생성) ---
# 클래스 이름과 기본 생성자만 유지합니다. 나머지 멤버는 R8 이 그대로 축소·난독화합니다
# (프레임워크 메서드 override 는 R8 이 자동으로 유지).
-keep class com.jdene.riderremote.RiderRemoteApp { <init>(); }
-keep class com.jdene.riderremote.MainActivity { <init>(); }
-keep class com.jdene.riderremote.service.RiderAccessibilityService { <init>(); }
-keep class com.jdene.riderremote.service.AimOverlayService { <init>(); }
-keep class com.jdene.riderremote.service.VoiceMicForegroundService { <init>(); }
-keep class com.jdene.riderremote.service.VoiceToggleReceiver { <init>(); }

# 접근성 서비스 클래스 이름은 코드에서 문자열로도 비교합니다.
#   VoiceToggleReceiver.isAccessibilityEnabled / MainActivity:
#     "$packageName/${RiderAccessibilityService::class.java.name}" == Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES
# 그리고 res/xml/accessibility_service_config.xml 의 settingsActivity="com.jdene.riderremote.MainActivity",
# 매니페스트 .service.RiderAccessibilityService 도 이름 고정이 필요합니다(위 -keep 이 이름을 유지).
-keepnames class com.jdene.riderremote.service.RiderAccessibilityService
-keepnames class com.jdene.riderremote.MainActivity

# --- SharedPreferences · 백업 JSON 직렬화 enum ---
# MacroModels/MacroStore/BoardLayout/RewardStore/RemoteKeyFilter 는 enum 의 name()(또는 storageValue)을
# JSON/SharedPreferences 에 저장하고 Enum.valueOf(String) · entries.firstOrNull { it.name } 으로 되읽습니다.
# 예) PressType(SINGLE/DOUBLE/TRIPLE/LONG), ActionType(TAP/SWIPE/AUTO_TEXT/LAUNCH_APP/BACK/VOICE),
#     SwipeDirection(UP/DOWN/LEFT/RIGHT), SlotShape, AimSlot(START/END/BOTH), KeyFilterMode
# R8 enum unboxing 이 이름을 없애지 않도록 상수 필드와 values()/valueOf() 를 유지합니다.
-keepclassmembers enum com.jdene.riderremote.** {
    public static **[] values();
    public static ** valueOf(java.lang.String);
    public static final ** *;
}

# --- Google UMP(User Messaging Platform) — 개인정보 동의 양식 (1.2.22) ---
# UMP SDK 가 동의 정보 갱신·양식 표시 콜백과 내부 이름을 바꾸지 않도록 해당 패키지만 유지합니다.
# (`com.google.android.ump` 패키지는 작고, 이 한 줄이 R8 축소·난독화 점수에 미치는 영향은 미미합니다.)
-keep class com.google.android.ump.** { *; }

# --- 참고: 라이브러리 ---
# Firebase(Analytics·Crashlytics), Play Services Ads(AdMob), AndroidX(Compose·Lifecycle·Activity),
# Kotlin stdlib/coroutines 는 각 AAR 의 consumer ProGuard 규칙을 그대로 따릅니다. 여기서 다시 keep 하지 않습니다.
# org.json, android.speech.SpeechRecognizer, AudioManager.setCommunicationDevice/startBluetoothSco,
# NotificationCompat, AccessibilityService, GestureDescription 은 플랫폼/AndroidX API 라 별도 규칙이 필요 없습니다.

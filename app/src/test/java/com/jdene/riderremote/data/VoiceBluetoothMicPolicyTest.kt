package com.jdene.riderremote.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * 1.2.14 v19 순수 단위 테스트 — 블루투스 헤드셋 마이크 라우팅 (`헤드셋 마이크 사용` ON/OFF)
 *
 *  ① API 레벨·권한·설정에 따른 라우팅 방식(API 31+ 통화 장치 / API <31 레거시 SCO / 안 함)
 *  ② 블루투스 마이크 장치 선택 — SCO 우선, 없으면 BLE, 그 외(스피커·유선·A2DP)는 무시
 *  ③ 성공·폴백 안내 문구와 최근 기록(`publishInfo`) 병합
 *  ④ 소스 가드 — `startListening()` 전 라우팅, 정리 경로 원복, 저장·UI·문자열 연결
 */
class VoiceBluetoothMicPolicyTest {

    // ---- ① 라우팅 방식 판정 ----

    @Test
    fun routingMode_respectsSettingPermissionAndApiLevel() {
        // OFF → 아무것도 하지 않음 (권한·API 무관)
        assertEquals(
            VoiceBluetoothMicPolicy.RoutingMode.NONE,
            VoiceBluetoothMicPolicy.routingMode(false, 34, true)
        )
        assertEquals(
            VoiceBluetoothMicPolicy.RoutingMode.NONE,
            VoiceBluetoothMicPolicy.routingMode(false, 30, true)
        )

        // API 31+ 이고 BLUETOOTH_CONNECT 허용 → setCommunicationDevice
        assertEquals(
            VoiceBluetoothMicPolicy.RoutingMode.COMMUNICATION_DEVICE,
            VoiceBluetoothMicPolicy.routingMode(true, 31, true)
        )
        assertEquals(
            VoiceBluetoothMicPolicy.RoutingMode.COMMUNICATION_DEVICE,
            VoiceBluetoothMicPolicy.routingMode(true, 34, true)
        )

        // API 31+ 인데 권한 거부 → 안 함(폰 마이크로 대체)
        assertEquals(
            VoiceBluetoothMicPolicy.RoutingMode.NONE,
            VoiceBluetoothMicPolicy.routingMode(true, 31, false)
        )
        assertEquals(
            VoiceBluetoothMicPolicy.RoutingMode.NONE,
            VoiceBluetoothMicPolicy.routingMode(true, 36, false)
        )

        // API 30 이하 → 레거시 startBluetoothSco (권한 플래그와 상관없이 일반 권한)
        assertEquals(
            VoiceBluetoothMicPolicy.RoutingMode.LEGACY_SCO,
            VoiceBluetoothMicPolicy.routingMode(true, 30, true)
        )
        assertEquals(
            VoiceBluetoothMicPolicy.RoutingMode.LEGACY_SCO,
            VoiceBluetoothMicPolicy.routingMode(true, 30, false)
        )
        assertEquals(
            VoiceBluetoothMicPolicy.RoutingMode.LEGACY_SCO,
            VoiceBluetoothMicPolicy.routingMode(true, 26, false)
        )
    }

    @Test
    fun connectPermissionOnlyRequiredFromApi31() {
        assertTrue(VoiceBluetoothMicPolicy.requiresConnectPermission(31))
        assertTrue(VoiceBluetoothMicPolicy.requiresConnectPermission(34))
        assertFalse(VoiceBluetoothMicPolicy.requiresConnectPermission(30))
        assertFalse(VoiceBluetoothMicPolicy.requiresConnectPermission(26))

        assertTrue(VoiceBluetoothMicPolicy.isPermissionSatisfied(34, true))
        assertFalse(VoiceBluetoothMicPolicy.isPermissionSatisfied(34, false))
        assertTrue(VoiceBluetoothMicPolicy.isPermissionSatisfied(30, false))
    }

    // ---- ② 장치 선택 ----

    @Test
    fun bluetoothMicTypesOnlyScoAndBleHeadset() {
        assertTrue(VoiceBluetoothMicPolicy.isBluetoothMicType(VoiceBluetoothMicPolicy.TYPE_BLUETOOTH_SCO))
        assertTrue(VoiceBluetoothMicPolicy.isBluetoothMicType(VoiceBluetoothMicPolicy.TYPE_BLE_HEADSET))
        // 스피커(2) · 유선 헤드셋(3) · A2DP(8) · BLE 스피커(27) 는 마이크 라우팅 대상이 아님
        for (other in listOf(2, 3, 4, 8, 9, 22, 27)) {
            assertFalse("type=$other", VoiceBluetoothMicPolicy.isBluetoothMicType(other))
        }
        assertEquals(7, VoiceBluetoothMicPolicy.TYPE_BLUETOOTH_SCO)
        assertEquals(26, VoiceBluetoothMicPolicy.TYPE_BLE_HEADSET)
        assertEquals(31, VoiceBluetoothMicPolicy.API_S)
    }

    @Test
    fun selectDevice_prefersScoThenBleHeadset() {
        // SCO 가 있으면 BLE 보다 SCO 우선(목록 순서와 상관없이)
        val withBoth = listOf(
            VoiceBluetoothMicPolicy.Device(type = 2, id = 1),
            VoiceBluetoothMicPolicy.Device(type = 26, id = 2),
            VoiceBluetoothMicPolicy.Device(type = 7, id = 3)
        )
        assertEquals(3, VoiceBluetoothMicPolicy.selectDevice(withBoth)?.id)

        // SCO 없이 BLE 헤드셋만 있으면 BLE 선택
        val bleOnly = listOf(
            VoiceBluetoothMicPolicy.Device(type = 2, id = 1),
            VoiceBluetoothMicPolicy.Device(type = 8, id = 4),
            VoiceBluetoothMicPolicy.Device(type = 26, id = 2)
        )
        assertEquals(2, VoiceBluetoothMicPolicy.selectDevice(bleOnly)?.id)

        // 블루투스 마이크가 없으면 null (폰 마이크로 폴백)
        assertNull(
            VoiceBluetoothMicPolicy.selectDevice(
                listOf(
                    VoiceBluetoothMicPolicy.Device(type = 2, id = 1),
                    VoiceBluetoothMicPolicy.Device(type = 3, id = 2),
                    VoiceBluetoothMicPolicy.Device(type = 8, id = 3)
                )
            )
        )
        assertNull(VoiceBluetoothMicPolicy.selectDevice(emptyList()))
        assertNotNull(withBoth)
    }

    // ---- ③ 결과·안내 문구·최근 기록 ----

    @Test
    fun outcomeLabelsAndFallbackNotes() {
        assertEquals(
            VoiceBluetoothMicPolicy.RouteOutcome.ROUTED_SCO,
            VoiceBluetoothMicPolicy.routedOutcome(VoiceBluetoothMicPolicy.TYPE_BLUETOOTH_SCO)
        )
        assertEquals(
            VoiceBluetoothMicPolicy.RouteOutcome.ROUTED_BLE,
            VoiceBluetoothMicPolicy.routedOutcome(VoiceBluetoothMicPolicy.TYPE_BLE_HEADSET)
        )
        assertTrue(VoiceBluetoothMicPolicy.isRouted(VoiceBluetoothMicPolicy.RouteOutcome.ROUTED_SCO))
        assertTrue(VoiceBluetoothMicPolicy.isRouted(VoiceBluetoothMicPolicy.RouteOutcome.ROUTED_BLE))
        for (o in listOf(
            VoiceBluetoothMicPolicy.RouteOutcome.OFF,
            VoiceBluetoothMicPolicy.RouteOutcome.NO_PERMISSION,
            VoiceBluetoothMicPolicy.RouteOutcome.NO_DEVICE,
            VoiceBluetoothMicPolicy.RouteOutcome.FAILED
        )) {
            assertFalse(o.name, VoiceBluetoothMicPolicy.isRouted(o))
            assertTrue("폴백 안내가 있어야 합니다: $o", VoiceBluetoothMicPolicy.logNote(o).contains("마이크"))
        }
        assertTrue(
            VoiceBluetoothMicPolicy.logNote(VoiceBluetoothMicPolicy.RouteOutcome.ROUTED_SCO)
                .contains("헤드셋 마이크 사용 중")
        )
        assertTrue(
            VoiceBluetoothMicPolicy.logNote(VoiceBluetoothMicPolicy.RouteOutcome.ROUTED_BLE, "Buds")
                .contains("Buds")
        )
        assertTrue(
            VoiceBluetoothMicPolicy.logNote(VoiceBluetoothMicPolicy.RouteOutcome.NO_DEVICE)
                .contains("폰 마이크로 대체")
        )
        assertTrue(
            VoiceBluetoothMicPolicy.logNote(VoiceBluetoothMicPolicy.RouteOutcome.NO_PERMISSION)
                .contains("권한 없음")
        )
        assertTrue(
            VoiceBluetoothMicPolicy.logNote(VoiceBluetoothMicPolicy.RouteOutcome.FAILED)
                .contains("폰 마이크로 대체")
        )
        assertEquals("헤드셋 마이크", VoiceBluetoothMicPolicy.LOG_ACTION)
    }

    @Test
    fun publishInfo_mergesConsecutiveDuplicatesAndKeepsState() {
        VoiceTelemetry.clearLogs()
        VoiceTelemetry.resetIdle()
        VoiceTelemetry.setKind(VoiceTelemetry.KIND_READY, "준비됨 · 말하세요")
        val before = VoiceTelemetry.state.value

        VoiceTelemetry.publishInfo("헤드셋 마이크", "헤드셋 마이크 사용 중(통화 모드)")
        val first = VoiceTelemetry.state.value.logs.first()
        assertEquals("헤드셋 마이크", first.action)
        assertTrue(first.info)
        assertTrue(first.success)
        assertTrue(first.note.contains("헤드셋 마이크 사용 중"))
        // 실행 결과가 아닌 진단 기록이라 진행 중인 상태를 바꾸지 않습니다.
        assertEquals(before.kind, VoiceTelemetry.state.value.kind)
        assertEquals(before.stateText, VoiceTelemetry.state.value.stateText)
        assertEquals(before.lastAction, VoiceTelemetry.state.value.lastAction)

        // 상시 듣기 재시작처럼 같은 안내가 연달아 오면 새 줄을 쌓지 않고 시각만 갱신합니다.
        VoiceTelemetry.publishInfo("헤드셋 마이크", "헤드셋 마이크 사용 중(통화 모드)")
        VoiceTelemetry.publishInfo("헤드셋 마이크", "헤드셋 마이크 사용 중(통화 모드)")
        assertEquals(1, VoiceTelemetry.state.value.logs.size)

        // 다른 안내(폴백 등)는 새 줄로 남습니다.
        VoiceTelemetry.publishInfo("헤드셋 마이크", "블루투스 헤드셋 없음 · 폰 마이크로 대체")
        assertEquals(2, VoiceTelemetry.state.value.logs.size)
        assertEquals(
            "블루투스 헤드셋 없음 · 폰 마이크로 대체",
            VoiceTelemetry.state.value.logs.first().note
        )
    }

    // ---- 1.2.18: 통화 모드 전환 · 라우팅 진단 로그 (`#41382` 블루투스 인식안됨) ----

    @Test
    fun v1218_audioModeAndDeviceTypeNames() {
        assertEquals(0, VoiceBluetoothMicPolicy.AUDIO_MODE_NORMAL)
        assertEquals(3, VoiceBluetoothMicPolicy.AUDIO_MODE_IN_COMMUNICATION) // AudioManager.MODE_IN_COMMUNICATION
        assertEquals(8, VoiceBluetoothMicPolicy.TYPE_BLUETOOTH_A2DP)
        assertEquals("NORMAL", VoiceBluetoothMicPolicy.audioModeName(0))
        assertEquals("IN_COMMUNICATION", VoiceBluetoothMicPolicy.audioModeName(3))
        assertEquals("?", VoiceBluetoothMicPolicy.audioModeName(null))
        assertTrue(VoiceBluetoothMicPolicy.audioModeName(99).contains("99"))

        assertEquals("BLUETOOTH_SCO", VoiceBluetoothMicPolicy.deviceTypeName(7))
        assertEquals("BLE_HEADSET", VoiceBluetoothMicPolicy.deviceTypeName(26))
        assertEquals("BUILTIN_SPEAKER", VoiceBluetoothMicPolicy.deviceTypeName(2))
        // A2DP 는 출력 전용이라 로그에 `미지원` 으로 표기
        val a2dp = VoiceBluetoothMicPolicy.deviceTypeName(8)
        assertTrue(a2dp.contains("BLUETOOTH_A2DP"))
        assertTrue(a2dp.contains("미지원"))
        assertTrue(VoiceBluetoothMicPolicy.isUnsupportedBluetoothType(8))
        assertFalse(VoiceBluetoothMicPolicy.isUnsupportedBluetoothType(7))
        assertFalse(VoiceBluetoothMicPolicy.isUnsupportedBluetoothType(26))
        assertEquals("TYPE(77)", VoiceBluetoothMicPolicy.deviceTypeName(77))
    }

    @Test
    fun v1218_diagnosticNote_showsTypesModePermissionAndOutcome() {
        // API 31+ 성공: 장치 목록 타입(미지원 A2DP 포함)·mode 전환·선택·set 결과·통화장치·권한
        val routed = VoiceBluetoothMicPolicy.RoutingDiagnostics(
            apiLevel = 34,
            useBluetoothMic = true,
            bluetoothConnectGranted = true,
            routingMode = VoiceBluetoothMicPolicy.RoutingMode.COMMUNICATION_DEVICE,
            outcome = VoiceBluetoothMicPolicy.RouteOutcome.ROUTED_SCO,
            candidateTypes = listOf(2, 7, 8),
            selectedType = 7,
            audioModeBefore = 0,
            audioModeAfter = 3,
            setCommunicationDeviceResult = true,
            communicationDeviceType = 7,
            communicationDeviceId = 5,
            deviceName = "Buds"
        )
        val okNote = VoiceBluetoothMicPolicy.diagnosticNote(routed)
        assertTrue(okNote.contains("✓"))
        assertTrue(okNote.contains("SCO 라우팅 성공"))
        assertTrue(okNote.contains("BT_CONNECT=허용"))
        assertTrue(okNote.contains("mode NORMAL→IN_COMMUNICATION"))
        assertTrue(okNote.contains("후보[BUILTIN_SPEAKER, BLUETOOTH_SCO, BLUETOOTH_A2DP(출력전용·미지원)]"))
        assertTrue(okNote.contains("선택 BLUETOOTH_SCO"))
        assertTrue(okNote.contains("setCommunicationDevice=true"))
        assertTrue(okNote.contains("통화장치 BLUETOOTH_SCO"))
        assertTrue(okNote.contains("Buds"))

        // 블루투스 마이크 없음(후보에 스피커·A2DP 뿐)
        val noDevice = VoiceBluetoothMicPolicy.diagnosticNote(
            routed.copy(
                outcome = VoiceBluetoothMicPolicy.RouteOutcome.NO_DEVICE,
                candidateTypes = listOf(2, 8),
                selectedType = null,
                setCommunicationDeviceResult = null,
                communicationDeviceType = null,
                communicationDeviceId = null,
                deviceName = null
            )
        )
        assertTrue(noDevice.contains("✗"))
        assertTrue(noDevice.contains("블루투스 마이크 없음"))
        assertTrue(noDevice.contains("통화장치 없음"))
        assertTrue(noDevice.contains("BLUETOOTH_A2DP(출력전용·미지원)"))

        // 권한 거부
        val noPerm = VoiceBluetoothMicPolicy.diagnosticNote(
            VoiceBluetoothMicPolicy.RoutingDiagnostics(
                apiLevel = 34,
                useBluetoothMic = true,
                bluetoothConnectGranted = false,
                routingMode = VoiceBluetoothMicPolicy.RoutingMode.NONE,
                outcome = VoiceBluetoothMicPolicy.RouteOutcome.NO_PERMISSION
            )
        )
        assertTrue(noPerm.contains("BT_CONNECT=거부"))
        assertTrue(noPerm.contains("권한 없음"))
        assertTrue(noPerm.contains("후보[]"))

        // API 30 이하(legacy SCO): 권한 불필요 표기
        val legacy = VoiceBluetoothMicPolicy.diagnosticNote(
            VoiceBluetoothMicPolicy.RoutingDiagnostics(
                apiLevel = 30,
                useBluetoothMic = true,
                bluetoothConnectGranted = false,
                routingMode = VoiceBluetoothMicPolicy.RoutingMode.LEGACY_SCO,
                outcome = VoiceBluetoothMicPolicy.RouteOutcome.ROUTED_SCO,
                audioModeBefore = 0,
                audioModeAfter = 3
            )
        )
        assertTrue(legacy.contains("BT_CONNECT=불필요(API30)"))
        assertTrue(legacy.contains("mode NORMAL→IN_COMMUNICATION"))
        assertFalse(legacy.contains("통화장치"))
    }

    // ---- ④ 소스 가드 ----

    @Test
    fun sourceGuards_wiringOfRoutingAndCleanup() {
        val store = readSource("app/src/main/java/com/jdene/riderremote/data/MacroStore.kt")
        val controller = readSource("app/src/main/java/com/jdene/riderremote/service/VoiceTouchController.kt")
        val screen = readSource("app/src/main/java/com/jdene/riderremote/ui/VoiceScreen.kt")
        val main = readSource("app/src/main/java/com/jdene/riderremote/MainActivity.kt")
        val koXml = readSource("app/src/main/res/values-ko/strings_v1214_v19.xml")
        val enXml = readSource("app/src/main/res/values/strings_v1214_v19.xml")

        // 저장 설정: 기본값 false + 키 이름
        assertTrue(store.contains("var voiceUseBluetoothMic: Boolean"))
        assertTrue(store.contains("get() = prefs.getBoolean(KEY_VOICE_USE_BLUETOOTH_MIC, false)"))
        assertTrue(store.contains("const val KEY_VOICE_USE_BLUETOOTH_MIC = \"voice_use_bluetooth_mic\""))

        // beginRecognition: startListening 전에 라우팅
        val begin = controller.substringAfter("private fun beginRecognition(", "")
            .substringBefore("private fun buildIntent(")
        val routeAt = begin.indexOf("applyBluetoothMicRouting(ctx)")
        val startAt = begin.indexOf("rec.startListening(buildIntent(ctx))")
        assertTrue("beginRecognition 에 라우팅 호출이 있어야 합니다", routeAt >= 0)
        assertTrue("라우팅은 startListening 전에 불러야 합니다", startAt > routeAt)

        // 라우팅 본문: 통화 모드 전환 → API 31+ 통화 장치 / 레거시 SCO / 예외 폴백
        val apply = controller.substringAfter("private fun applyBluetoothMicRouting(", "")
            .substringBefore("private fun reportBluetoothMicOutcome(")
        val modeAt = apply.indexOf("am.mode = AudioManager.MODE_IN_COMMUNICATION")
        assertTrue("1.2.18: 통화 모드(MODE_IN_COMMUNICATION) 전환이 있어야 합니다", modeAt >= 0)
        assertTrue(apply.contains("previousAudioMode = modeBefore"))
        assertTrue(
            "통화 모드 전환은 setCommunicationDevice·startBluetoothSco 보다 먼저여야 합니다",
            modeAt < apply.indexOf("am.setCommunicationDevice(device)") &&
                modeAt < apply.indexOf("am.startBluetoothSco()")
        )
        assertTrue(apply.contains("am.communicationDevice"))
        assertTrue(apply.contains("VoiceBluetoothMicPolicy.RoutingDiagnostics("))
        assertTrue(controller.contains("private var previousAudioMode: Int? = null"))
        assertTrue(controller.contains("private fun restoreAudioMode(am: AudioManager)"))
        assertTrue(controller.contains("VoiceBluetoothMicPolicy.diagnosticNote(diag)"))
        assertTrue(apply.contains("availableCommunicationDevices"))
        assertTrue(apply.contains("VoiceBluetoothMicPolicy.selectDevice(candidates)"))
        assertTrue(apply.contains("am.setCommunicationDevice(device)"))
        assertTrue(apply.contains("am.startBluetoothSco()"))
        assertTrue(apply.contains("am.isBluetoothScoOn = true"))
        assertTrue(apply.contains("catch (t: Throwable)"))
        assertTrue(apply.contains("RouteOutcome.NO_DEVICE"))
        assertTrue(apply.contains("RouteOutcome.NO_PERMISSION"))
        assertTrue(apply.contains("RouteOutcome.FAILED"))
        assertTrue(controller.contains("Manifest.permission.BLUETOOTH_CONNECT"))

        // 원복: clearCommunicationDevice / stopBluetoothSco + isBluetoothScoOn=false + 이전 통화 모드 복원
        val clear = controller.substringAfter("private fun clearBluetoothMicRouting(", "")
            .substringBefore("fun clearBluetoothRouting(")
        assertTrue(clear.contains("am.clearCommunicationDevice()"))
        assertTrue(clear.contains("am.stopBluetoothSco()"))
        assertTrue(clear.contains("am.isBluetoothScoOn = false"))
        assertTrue("1.2.18: 저장해 둔 이전 오디오 모드로 원복해야 합니다", clear.contains("restoreAudioMode(am)"))
        assertTrue(clear.contains("previousAudioMode = null"))
        val restore = controller.substringAfter("private fun restoreAudioMode(", "")
            .substringBefore("private fun clearBluetoothMicRouting(")
        assertTrue("이전 모드 원복은 한 번만(null 로 지워 중복 복원 방지)", restore.contains("previousAudioMode = null"))
        assertTrue(restore.contains("runCatching { am.mode = restore }"))

        // 정리 경로마다 원복 호출
        val cleanup = controller.substringAfter("private fun cleanupResources(", "")
            .substringBefore("// ------------------------------------------------------------------ 1.2.14 v15")
        assertTrue(cleanup.contains("clearBluetoothMicRouting()"))
        val stopAlways = controller.substringAfter("private fun stopAlwaysInternal() {", "")
            .substringBefore("private fun startSession(")
        assertTrue(stopAlways.contains("clearBluetoothMicRouting()"))
        val release = controller.substringAfter("fun release() {", "")
            .substringBefore("private fun cancelInternal(")
        assertTrue(release.contains("clearBluetoothMicRouting()"))
        val cancelFn = controller.substringAfter("fun cancel() {", "")
            .substringBefore("fun release() {")
        assertTrue(cancelFn.contains("clearBluetoothMicRouting()"))
        val watchdog = controller.substringAfter("private fun scheduleWatchdog(", "")
            .substringBefore("// ------------------------------------------------------------------ 정리")
        assertTrue(watchdog.contains("recognizer?.stopListening()"))
        assertTrue(watchdog.contains("clearBluetoothMicRouting()"))

        // 매니페스트 권한 유지 (기존 접근성·마이크 권한 훼손 금지)
        val manifest = readSource("app/src/main/AndroidManifest.xml")
        assertTrue("1.2.18: am.mode 전환에는 MODIFY_AUDIO_SETTINGS 권한이 필요합니다", manifest.contains("android.permission.MODIFY_AUDIO_SETTINGS"))
        assertTrue(manifest.contains("android.permission.BLUETOOTH_CONNECT"))
        assertTrue(manifest.contains("android.permission.RECORD_AUDIO"))
        assertTrue(manifest.contains("android.permission.FOREGROUND_SERVICE_MICROPHONE"))
        assertTrue(manifest.contains("android.permission.BIND_ACCESSIBILITY_SERVICE"))

        // UI + 권한 요청 + 저장 연결
        assertTrue(screen.contains("voiceUseBluetoothMic: Boolean"))
        assertTrue(screen.contains("R.string.voice_bluetooth_mic_title"))
        assertTrue(screen.contains("R.string.voice_bluetooth_mic_desc"))
        assertTrue(screen.contains("onToggleUseBluetoothMic"))
        assertTrue(main.contains("Manifest.permission.BLUETOOTH_CONNECT"))
        assertTrue(main.contains("bluetoothConnectPermissionLauncher"))
        assertTrue(main.contains("store.voiceUseBluetoothMic = true"))
        assertTrue(main.contains("VoiceTouchController.clearBluetoothRouting(this)"))
        assertTrue(main.contains("voiceUseBluetoothMic = voiceUseBluetoothMic.value"))

        // 문자열 ko/en
        assertTrue(koXml.contains("<string name=\"voice_bluetooth_mic_title\">헤드셋 마이크 사용</string>"))
        assertTrue(koXml.contains("통화 모드(HFP)"))
        assertTrue(koXml.contains("폰 마이크로 자동 대체"))
        assertTrue(enXml.contains("<string name=\"voice_bluetooth_mic_title\">Use headset microphone</string>"))
        assertTrue(enXml.contains("falls back to the phone microphone"))
    }

    private fun readSource(relative: String): String {
        val file = locateSource(relative)
        assertNotNull("소스를 찾을 수 없습니다: $relative", file)
        return file!!.readText()
    }

    /** Gradle 단위 테스트 작업 디렉터리(모듈 `app/` 또는 저장소 루트)에서 소스 파일을 찾습니다. */
    private fun locateSource(relative: String): File? {
        var dir: File? = File(System.getProperty("user.dir") ?: ".").absoluteFile
        var hops = 0
        while (dir != null && hops < 8) {
            val direct = File(dir, relative)
            if (direct.isFile) return direct
            val underApp = File(dir, "app/$relative")
            if (underApp.isFile) return underApp
            dir = dir.parentFile
            hops++
        }
        return null
    }
}

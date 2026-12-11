package com.jdene.riderremote.service

import android.content.Context
import android.content.Intent
import android.util.Log
import android.widget.Toast

/**
 * '앱 켜기'(LAUNCH_APP) 매크로를 실행합니다.
 *
 * 저장된 패키지의 런처 인텐트를 받아 새 작업으로 띄웁니다.
 * 이미 그 앱이 다른 작업(task)에서 떠 있으면 그 화면으로 되돌아옵니다
 * (FLAG_ACTIVITY_RESET_TASK_IF_NEEDED + NEW_TASK 조합).
 *
 * 앱이 지워졌거나 실행 인텐트가 없으면 예외를 던지지 않고 토스트로 알려 줍니다.
 * 리모콘 키 처리 경로라 여기서 앱이 죽으면 안 됩니다.
 */
object AppLauncher {

    private const val TAG = "AppLauncher"

    /**
     * @return 실행을 시작했으면 true, 앱이 없거나 실행에 실패하면 false
     */
    fun launch(context: Context, bindingPackage: String?, launchLabel: String?): Boolean {
        val packageName = bindingPackage?.takeIf { it.isNotBlank() }
        if (packageName == null) {
            return fail(context, "실행할 앱이 지정되어 있지 않습니다. 매크로를 편집해 주세요")
        }

        val displayName = launchLabel?.takeIf { it.isNotBlank() } ?: packageName
        val launchIntent = try {
            context.packageManager.getLaunchIntentForPackage(packageName)
        } catch (e: Exception) {
            Log.w(TAG, "런처 인텐트 조회 실패: $packageName", e)
            null
        }

        if (launchIntent == null) {
            Log.w(TAG, "런처 인텐트 없음(미설치이거나 실행 화면이 없음): $packageName")
            return fail(context, "$displayName 앱을 찾을 수 없습니다. 설치되어 있는지 확인해 주세요")
        }

        launchIntent.addFlags(
            Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED
        )

        return try {
            context.startActivity(launchIntent)
            true
        } catch (e: Exception) {
            Log.w(TAG, "앱 실행 실패: $packageName", e)
            fail(context, "$displayName 앱을 실행하지 못했습니다")
        }
    }

    private fun fail(context: Context, message: String): Boolean {
        try {
            Toast.makeText(context.applicationContext, message, Toast.LENGTH_SHORT).show()
        } catch (_: Exception) {
            // 토스트를 못 띄우는 상황(백그라운드 제한 등)이어도 매크로 처리는 계속됩니다.
        }
        return false
    }
}

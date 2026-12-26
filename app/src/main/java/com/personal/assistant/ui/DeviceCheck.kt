package com.personal.assistant.ui

import android.app.Activity
import android.app.KeyguardManager
import android.content.Context
import android.hardware.biometrics.BiometricManager.Authenticators
import android.hardware.biometrics.BiometricPrompt
import android.os.Build
import android.os.CancellationSignal
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.*
import androidx.compose.ui.platform.LocalContext

/** A successful Android challenge authorizes one action only. Nothing is saved across recreation. */
@Composable
internal fun rememberDeviceCheck(): (String, () -> Unit) -> Unit {
    val ctx = LocalContext.current
    val km = remember(ctx) { ctx.getSystemService(Context.KEYGUARD_SERVICE) as KeyguardManager }
    var pending by remember { mutableStateOf<(() -> Unit)?>(null) }
    var signal by remember { mutableStateOf<CancellationSignal?>(null) }
    fun finish(success: Boolean) {
        val callback = pending
        pending = null
        signal = null
        if (success && km.isDeviceSecure) callback?.invoke()
    }
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) {
        finish(it.resultCode == Activity.RESULT_OK)
    }
    DisposableEffect(Unit) {
        onDispose { pending = null; signal?.cancel() }
    }
    return check@{ purpose, success ->
        if (pending != null) return@check
        if (!km.isDeviceSecure) {
            Toast.makeText(ctx, "Set a screen lock in Android Settings first.", Toast.LENGTH_LONG).show()
            return@check
        }
        pending = success
        try {
            if (Build.VERSION.SDK_INT >= 30) {
                val token = CancellationSignal()
                signal = token
                BiometricPrompt.Builder(ctx).setTitle("Tampo").setSubtitle(purpose)
                    .setAllowedAuthenticators(Authenticators.BIOMETRIC_STRONG or Authenticators.DEVICE_CREDENTIAL)
                    .build().authenticate(token, ctx.mainExecutor, object : BiometricPrompt.AuthenticationCallback() {
                        override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) {
                            if (signal === token) finish(true)
                        }
                        override fun onAuthenticationError(code: Int, message: CharSequence) {
                            if (signal === token) finish(false)
                        }
                    })
            } else {
                @Suppress("DEPRECATION")
                val challenge = km.createConfirmDeviceCredentialIntent("Tampo", purpose)
                if (challenge != null) launcher.launch(challenge) else finish(false)
            }
        } catch (_: Exception) {
            finish(false)
            Toast.makeText(ctx, "Device verification unavailable. Try again.", Toast.LENGTH_LONG).show()
        }
    }
}

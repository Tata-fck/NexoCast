package com.huawei.music

import android.app.Activity
import android.app.ActivityOptions
import android.app.PendingIntent
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.util.Log

/**
 * Actividad LAUNCHER invisible (trampolín).
 *
 * Al tocar la cápsula Live View o la tarjeta del Centro de Control, EMUI
 * (com.huawei.mediacontroller) no usa el sessionActivity ni el contentIntent de la
 * notificación: lanza la actividad LAUNCHER del paquete com.aspiro.tidal. Esta
 * actividad recibe ese intent y abre el reproductor real que está sonando.
 */
class PlayerLauncherActivity : Activity() {

    companion object {
        private const val TAG = "NexoCast"
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        logLaunchIntent()

        // Los launchers (Nova, Launcher3) rellenan sourceBounds al tocar un icono;
        // EMUI no lo hace al tocar la cápsula. Así el icono sigue abriendo los ajustes.
        val fromHomeIcon = intent?.sourceBounds != null
        if (fromHomeIcon || !openActivePlayer()) {
            openSettings()
        }
        finish()
        @Suppress("DEPRECATION")
        overridePendingTransition(0, 0)
    }

    private fun openActivePlayer(): Boolean {
        val controller = MediaInterceptorService.currentPlayer
        if (controller == null) {
            Log.d(TAG, "Trampolín: no hay reproductor activo")
            return false
        }
        val pkg = controller.packageName

        val launchIntent = packageManager.getLaunchIntentForPackage(pkg)
        if (launchIntent != null) {
            launchIntent.addFlags(
                Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED
            )
            try {
                startActivity(launchIntent)
                Log.d(TAG, "Trampolín: abriendo $pkg")
                return true
            } catch (e: Exception) {
                Log.w(TAG, "Trampolín: no se pudo abrir $pkg con su launch intent", e)
            }
        }

        // Reproductores sin actividad LAUNCHER: usar el PendingIntent de su propia sesión.
        val sessionActivity = controller.sessionActivity ?: return false
        return try {
            sendAllowingBackgroundStart(sessionActivity)
            Log.d(TAG, "Trampolín: abriendo $pkg con su sessionActivity")
            true
        } catch (e: Exception) {
            Log.w(TAG, "Trampolín: falló el sessionActivity de $pkg", e)
            false
        }
    }

    private fun sendAllowingBackgroundStart(pendingIntent: PendingIntent) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            // Android 14+: quien envía el PendingIntent debe ceder explícitamente su
            // permiso para abrir actividades.
            val options = ActivityOptions.makeBasic().setPendingIntentBackgroundActivityStartMode(
                ActivityOptions.MODE_BACKGROUND_ACTIVITY_START_ALLOWED
            )
            pendingIntent.send(this, 0, null, null, null, null, options.toBundle())
        } else {
            pendingIntent.send()
        }
    }

    private fun openSettings() {
        startActivity(Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }

    /** Registra qué manda EMUI al tocar la cápsula: útil para depurar con logcat. */
    private fun logLaunchIntent() {
        val launch = intent ?: return
        val extras = launch.extras
        val extrasText = extras?.keySet()?.joinToString { key ->
            @Suppress("DEPRECATION")
            "$key=${extras.get(key)}"
        }
        Log.d(
            TAG,
            "Trampolín lanzado: action=${launch.action} " +
                "flags=0x${Integer.toHexString(launch.flags)} " +
                "bounds=${launch.sourceBounds} referrer=$referrer extras=[$extrasText]"
        )
    }
}

package dev.rendid.raikirix

import android.app.Activity
import android.app.ActivityManager
import android.content.Context
import android.content.pm.PackageManager
import android.opengl.EGL14
import android.opengl.EGLConfig
import android.opengl.EGLContext
import android.opengl.EGLDisplay
import android.opengl.EGLSurface
import android.opengl.GLES20
import android.os.Build
import android.os.PowerManager
import android.view.Display

data class DeviceReport(
    val manufacturer: String,
    val model: String,
    val device: String,
    val soc: String,
    val android: String,
    val sdk: Int,
    val abi: String,
    val ramGb: String,
    val glVersion: String,
    val glRenderer: String,
    val vulkan: String,
    val maxHz: String,
    val thermal: String
)

object DeviceDiagnostics {
    fun collect(activity: Activity): DeviceReport {
        val pm = activity.packageManager
        val am = activity.getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager
        val mem = ActivityManager.MemoryInfo()
        am.getMemoryInfo(mem)
        val glInfo = am.deviceConfigurationInfo
        val (renderer, version) = readGl()
        val hasVk = pm.hasSystemFeature(PackageManager.FEATURE_VULKAN_HARDWARE_LEVEL)
        val vkVersion = try {
            val raw = pm.getSystemAvailableFeatures().firstOrNull { it.name == PackageManager.FEATURE_VULKAN_HARDWARE_VERSION }?.version ?: 0
            if (raw > 0) {
                val major = (raw shr 22) and 0x3ff
                val minor = (raw shr 12) and 0x3ff
                "$major.$minor"
            } else "versão não anunciada"
        } catch (_: Exception) { "versão não anunciada" }
        val display = activity.windowManager.defaultDisplay
        val hz = try { display.supportedModes.maxByOrNull { it.refreshRate }?.refreshRate?.let { "${it.toInt()} Hz" } ?: "indisponível" } catch (_: Exception) { "indisponível" }
        val thermal = try {
            val power = activity.getSystemService(Context.POWER_SERVICE) as PowerManager
            if (Build.VERSION.SDK_INT >= 29) {
                when (power.currentThermalStatus) {
                    PowerManager.THERMAL_STATUS_NONE -> "Normal"
                    PowerManager.THERMAL_STATUS_LIGHT -> "Leve"
                    PowerManager.THERMAL_STATUS_MODERATE -> "Moderado"
                    PowerManager.THERMAL_STATUS_SEVERE -> "Severo"
                    PowerManager.THERMAL_STATUS_CRITICAL -> "Crítico"
                    PowerManager.THERMAL_STATUS_EMERGENCY -> "Emergência"
                    PowerManager.THERMAL_STATUS_SHUTDOWN -> "Desligamento"
                    else -> "Desconhecido"
                }
            } else "API não fornece status térmico"
        } catch (_: Exception) { "Não disponível" }
        return DeviceReport(
            Build.MANUFACTURER ?: "Desconhecido",
            Build.MODEL ?: "Desconhecido",
            Build.DEVICE ?: "Desconhecido",
            if (Build.VERSION.SDK_INT >= 31) Build.SOC_MODEL.ifBlank { Build.HARDWARE ?: "Não informado" } else Build.HARDWARE ?: "Não informado",
            Build.VERSION.RELEASE ?: "Desconhecido",
            Build.VERSION.SDK_INT,
            Build.SUPPORTED_ABIS.joinToString(", "),
            String.format("%.1f GB", mem.totalMem / (1024.0 * 1024.0 * 1024.0)),
            version.ifBlank { "OpenGL ES ${glInfo.reqGlEsVersion.toString(16)}" },
            renderer,
            if (hasVk) "Vulkan presente (nível ${vkVersion})" else "Vulkan não anunciado pelo Android",
            hz,
            thermal
        )
    }

    private fun readGl(): Pair<String, String> {
        var display: EGLDisplay = EGL14.EGL_NO_DISPLAY
        var context: EGLContext = EGL14.EGL_NO_CONTEXT
        var surface: EGLSurface = EGL14.EGL_NO_SURFACE
        try {
            display = EGL14.eglGetDisplay(EGL14.EGL_DEFAULT_DISPLAY)
            val versions = IntArray(2)
            if (display == EGL14.EGL_NO_DISPLAY || !EGL14.eglInitialize(display, versions, 0, versions, 1)) return "não lido" to ""
            val attrs = intArrayOf(EGL14.EGL_RENDERABLE_TYPE, EGL14.EGL_OPENGL_ES2_BIT, EGL14.EGL_RED_SIZE, 8, EGL14.EGL_GREEN_SIZE, 8, EGL14.EGL_BLUE_SIZE, 8, EGL14.EGL_NONE)
            val configs = arrayOfNulls<EGLConfig>(1)
            val count = IntArray(1)
            if (!EGL14.eglChooseConfig(display, attrs, 0, configs, 0, 1, count, 0) || count[0] == 0) return "não lido" to ""
            val ctxAttrs = intArrayOf(EGL14.EGL_CONTEXT_CLIENT_VERSION, 2, EGL14.EGL_NONE)
            context = EGL14.eglCreateContext(display, configs[0], EGL14.EGL_NO_CONTEXT, ctxAttrs, 0)
            val surfAttrs = intArrayOf(EGL14.EGL_WIDTH, 1, EGL14.EGL_HEIGHT, 1, EGL14.EGL_NONE)
            surface = EGL14.eglCreatePbufferSurface(display, configs[0], surfAttrs, 0)
            if (context == EGL14.EGL_NO_CONTEXT || surface == EGL14.EGL_NO_SURFACE || !EGL14.eglMakeCurrent(display, surface, surface, context)) return "não lido" to ""
            return (GLES20.glGetString(GLES20.GL_RENDERER) ?: "não identificado") to (GLES20.glGetString(GLES20.GL_VERSION) ?: "")
        } catch (_: Exception) {
            return "não lido" to ""
        } finally {
            try { if (display != EGL14.EGL_NO_DISPLAY) { EGL14.eglMakeCurrent(display, EGL14.EGL_NO_SURFACE, EGL14.EGL_NO_SURFACE, EGL14.EGL_NO_CONTEXT); if (surface != EGL14.EGL_NO_SURFACE) EGL14.eglDestroySurface(display, surface); if (context != EGL14.EGL_NO_CONTEXT) EGL14.eglDestroyContext(display, context); EGL14.eglTerminate(display) } } catch (_: Exception) { }
        }
    }
}

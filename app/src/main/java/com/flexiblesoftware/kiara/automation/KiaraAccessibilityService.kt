package com.flexiblesoftware.kiara.automation

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.GestureDescription
import android.graphics.Bitmap
import android.graphics.Path
import android.graphics.Rect
import android.os.Build
import android.os.Bundle
import android.util.Base64
import android.view.Display
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import com.flexiblesoftware.kiara.KiaraApplication
import com.flexiblesoftware.kiara.security.DiagnosticLogger
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.suspendCancellableCoroutine
import java.io.ByteArrayOutputStream
import kotlin.coroutines.resume

data class ScreenNodeSummary(
    val text: String,
    val contentDesc: String,
    val className: String,
    val clickable: Boolean,
    val editable: Boolean,
    val bounds: Rect
)

data class ScreenSnapshot(
    val packageName: String,
    val capturedAt: Long,
    val isSensitiveBlocked: Boolean,
    val nodes: List<ScreenNodeSummary>
) {
    fun toPromptSummary(): String {
        if (isSensitiveBlocked) return "BLOCKED: Sensitive password/banking/OTP screen detected. KIARA paused screen inspection for safety."
        val lines = nodes.take(60).mapIndexed { idx, n ->
            val label = n.text.ifBlank { n.contentDesc }.take(120)
            val tags = buildList {
                if (n.clickable) add("clickable")
                if (n.editable) add("input")
            }.joinToString(",")
            "$idx. [$tags] $label (${n.bounds.centerX()},${n.bounds.centerY()})"
        }
        return "Active App: $packageName\nVisible Screen Elements:\n${lines.joinToString("\n")}"
    }
}

class KiaraAccessibilityService : AccessibilityService() {
    companion object {
        @Volatile
        var instance: KiaraAccessibilityService? = null
            private set

        private val _isRunning = MutableStateFlow(false)
        val isRunning: StateFlow<Boolean> = _isRunning.asStateFlow()

        private val _activityLog = MutableStateFlow<List<String>>(emptyList())
        val activityLog: StateFlow<List<String>> = _activityLog.asStateFlow()

        private val _lastSnapshot = MutableStateFlow<ScreenSnapshot?>(null)
        val lastSnapshot: StateFlow<ScreenSnapshot?> = _lastSnapshot.asStateFlow()

        private val sensitivePackageHints = listOf(
            "bank", "upi", "paytm", "phonepe", "gpay", "tez", "bhim", "authenticator", "keepass", "bitwarden", "1password"
        )

        private fun recordLog(msg: String) {
            _activityLog.value = (_activityLog.value + msg).takeLast(80)
            DiagnosticLogger.info("Accessibility", msg)
        }
    }

    override fun onServiceConnected() {
        super.onServiceConnected()
        instance = this
        _isRunning.value = true
        recordLog("KIARA Accessibility Service connected.")
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        val pkg = event?.packageName?.toString() ?: return
        if (event.eventType == AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED) {
            (application as? KiaraApplication)?.container?.eventTriggerEngine?.onAppOpened(pkg)
        }
    }

    override fun onInterrupt() {
        recordLog("Accessibility service interrupted by system.")
    }

    override fun onDestroy() {
        super.onDestroy()
        instance = null
        _isRunning.value = false
        recordLog("KIARA Accessibility Service stopped.")
    }

    private fun isSensitiveScreen(root: AccessibilityNodeInfo?, pkg: String): Boolean {
        if (sensitivePackageHints.any { pkg.lowercase().contains(it) }) return true
        if (root == null) return false
        val queue = ArrayDeque<AccessibilityNodeInfo>()
        queue.add(root)
        var inspected = 0
        while (queue.isNotEmpty() && inspected < 120) {
            val node = queue.removeFirst()
            inspected++
            if (node.isPassword) return true
            val txt = "${node.text ?: ""} ${node.contentDescription ?: ""}".lowercase()
            if (txt.contains("enter upi pin") || txt.contains("enter otp") || txt.contains("enter password")) {
                return true
            }
            for (i in 0 until node.childCount) {
                node.getChild(i)?.let { queue.add(it) }
            }
        }
        return false
    }

    fun captureScreenSnapshot(): ScreenSnapshot {
        val root = rootInActiveWindow
        val pkg = root?.packageName?.toString() ?: "unknown"
        if (isSensitiveScreen(root, pkg)) {
            val blocked = ScreenSnapshot(pkg, System.currentTimeMillis(), true, emptyList())
            _lastSnapshot.value = blocked
            recordLog("Safety Guardrail: Blocked inspection on sensitive screen ($pkg).")
            return blocked
        }
        val list = mutableListOf<ScreenNodeSummary>()
        fun traverse(node: AccessibilityNodeInfo?, depth: Int) {
            if (node == null || depth > 14 || list.size >= 100) return
            val text = node.text?.toString()?.trim().orEmpty()
            val desc = node.contentDescription?.toString()?.trim().orEmpty()
            if (text.isNotEmpty() || desc.isNotEmpty() || node.isClickable || node.isEditable) {
                val rect = Rect()
                node.getBoundsInScreen(rect)
                if (!rect.isEmpty) {
                    list += ScreenNodeSummary(
                        text = text,
                        contentDesc = desc,
                        className = node.className?.toString()?.substringAfterLast('.') ?: "View",
                        clickable = node.isClickable,
                        editable = node.isEditable,
                        bounds = rect
                    )
                }
            }
            for (i in 0 until node.childCount) {
                traverse(node.getChild(i), depth + 1)
            }
        }
        traverse(root, 0)
        val snap = ScreenSnapshot(pkg, System.currentTimeMillis(), false, list)
        _lastSnapshot.value = snap
        recordLog("Captured screen snapshot ($pkg, ${list.size} elements).")
        return snap
    }

    suspend fun captureScreenshotBase64Jpeg(): String? {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) return null
        val root = rootInActiveWindow
        val pkg = root?.packageName?.toString() ?: "unknown"
        if (isSensitiveScreen(root, pkg)) {
            recordLog("Safety Guardrail: Blocked screenshot on sensitive screen ($pkg).")
            return null
        }
        return suspendCancellableCoroutine { cont ->
            takeScreenshot(Display.DEFAULT_DISPLAY, mainExecutor, object : TakeScreenshotCallback {
                override fun onSuccess(screenshot: ScreenshotResult) {
                    val b64 = runCatching {
                        val hw = Bitmap.wrapHardwareBuffer(screenshot.hardwareBuffer, screenshot.colorSpace)
                        val sw = hw?.copy(Bitmap.Config.ARGB_8888, false)
                        screenshot.hardwareBuffer.close()
                        if (sw == null) return@runCatching null
                        val scaled = Bitmap.createScaledBitmap(sw, (sw.width * 0.5f).toInt().coerceAtLeast(360), (sw.height * 0.5f).toInt().coerceAtLeast(640), true)
                        val out = ByteArrayOutputStream()
                        scaled.compress(Bitmap.CompressFormat.JPEG, 70, out)
                        Base64.encodeToString(out.toByteArray(), Base64.NO_WRAP)
                    }.getOrNull()
                    recordLog("Captured visual screenshot for AI analysis.")
                    cont.resume(b64)
                }

                override fun onFailure(errorCode: Int) {
                    recordLog("Screenshot failed (code=$errorCode).")
                    cont.resume(null)
                }
            })
        }
    }

    fun clickNodeByText(targetText: String): Boolean {
        val root = rootInActiveWindow ?: return false
        val pkg = root.packageName?.toString() ?: ""
        if (isSensitiveScreen(root, pkg)) {
            recordLog("Blocked tap on sensitive screen ($pkg).")
            return false
        }
        val matches = root.findAccessibilityNodeInfosByText(targetText)
        for (node in matches) {
            var current: AccessibilityNodeInfo? = node
            while (current != null) {
                if (current.isClickable) {
                    val ok = current.performAction(AccessibilityNodeInfo.ACTION_CLICK)
                    recordLog("Tapped node '$targetText' -> $ok")
                    return ok
                }
                current = current.parent
            }
            val rect = Rect()
            node.getBoundsInScreen(rect)
            if (!rect.isEmpty) {
                return tapCoordinates(rect.centerX().toFloat(), rect.centerY().toFloat())
            }
        }
        recordLog("Node '$targetText' not found on screen.")
        return false
    }

    fun setTextOnFocusedInput(text: String): Boolean {
        val root = rootInActiveWindow ?: return false
        val pkg = root.packageName?.toString() ?: ""
        if (isSensitiveScreen(root, pkg)) {
            recordLog("Blocked text input on sensitive screen ($pkg).")
            return false
        }
        val target = root.findFocus(AccessibilityNodeInfo.FOCUS_INPUT) ?: return false
        if (target.isPassword) {
            recordLog("Blocked text input on password field.")
            return false
        }
        val args = Bundle().apply { putCharSequence(AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE, text) }
        val ok = target.performAction(AccessibilityNodeInfo.ACTION_SET_TEXT, args)
        recordLog("Entered text into focused input -> $ok")
        return ok
    }

    fun tapCoordinates(x: Float, y: Float): Boolean {
        val root = rootInActiveWindow
        val pkg = root?.packageName?.toString() ?: ""
        if (isSensitiveScreen(root, pkg)) {
            recordLog("Blocked coordinate tap on sensitive screen ($pkg).")
            return false
        }
        val path = Path().apply { moveTo(x, y) }
        val stroke = GestureDescription.StrokeDescription(path, 0, 60)
        val gesture = GestureDescription.Builder().addStroke(stroke).build()
        val ok = dispatchGesture(gesture, null, null)
        recordLog("Dispatched tap at (${x.toInt()}, ${y.toInt()}) -> $ok")
        return ok
    }

    fun swipe(startX: Float, startY: Float, endX: Float, endY: Float, durationMs: Long = 320): Boolean {
        val path = Path().apply { moveTo(startX, startY); lineTo(endX, endY) }
        val stroke = GestureDescription.StrokeDescription(path, 0, durationMs)
        val ok = dispatchGesture(GestureDescription.Builder().addStroke(stroke).build(), null, null)
        recordLog("Dispatched swipe (${startX.toInt()},${startY.toInt()} -> ${endX.toInt()},${endY.toInt()}) -> $ok")
        return ok
    }

    fun navigateBack(): Boolean {
        val ok = performGlobalAction(GLOBAL_ACTION_BACK)
        recordLog("Global BACK -> $ok")
        return ok
    }

    fun navigateHome(): Boolean {
        val ok = performGlobalAction(GLOBAL_ACTION_HOME)
        recordLog("Global HOME -> $ok")
        return ok
    }
}

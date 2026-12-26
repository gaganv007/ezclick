package com.ezclick

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.GestureDescription
import android.graphics.Path
import android.graphics.Rect
import android.os.Handler
import android.util.Log
import android.view.accessibility.AccessibilityNodeInfo

/**
 * Finds and presses buttons on WhatsApp's call screen, the way a sighted person would tap them.
 * Used for things WhatsApp's notification can't do, like switching the camera.
 *
 * WhatsApp changes its screens from time to time. Each button is found by its internal id
 * and by its spoken label, so a small WhatsApp update should not break it.
 */
class WhatsAppScreen(
    private val service: AccessibilityService,
    private val handler: Handler,
) {
    private class Target(
        val ids: List<String>,
        val label: Regex,
        val exclude: Regex? = null,
    )

    private val answer = Target(
        listOf("accept_incoming_call", "answer_call", "accept_call", "call_accept"),
        Regex("^(answer|accept|swipe up to accept|answer call|accept call)$", RegexOption.IGNORE_CASE),
    )
    private val endCall = Target(
        listOf("end_call_button", "end_call_btn", "footer_end_call", "end_call", "hangup"),
        Regex("^(end call|end|hang up|leave call|leave)$", RegexOption.IGNORE_CASE),
    )
    private val switchCamera = Target(
        listOf(
            "camera_switch_btn", "calling_camera_switch_wds_button",
            "camera_switch", "switch_camera", "flip_camera", "camera_flip",
        ),
        Regex("(switch|flip) camera|camera (switch|flip)", RegexOption.IGNORE_CASE),
    )
    private val toggleVideo = Target(
        listOf("camera_button", "toggle_video", "video_btn", "camera_btn", "video_button"),
        Regex(
            "^(turn (on|off) (camera|video)|(camera|video)( (on|off))?|turn (camera|video) (on|off))$",
            RegexOption.IGNORE_CASE,
        ),
        exclude = Regex("switch|flip", RegexOption.IGNORE_CASE),
    )
    private val speaker = Target(
        listOf("speaker_btn", "speaker_button", "audio_route", "speaker"),
        Regex("speaker", RegexOption.IGNORE_CASE),
    )

    // ---- Actions used by Brain ----

    fun answer(): Boolean {
        if (clickTarget(answer)) return true
        // WhatsApp's ringing screen answers with a swipe up from the green button.
        val (w, h) = screenSize()
        return swipe(w / 2f, h * 0.86f, w / 2f, h * 0.35f, 350)
    }

    fun endCall(done: (Boolean) -> Unit) = clickWithReveal(endCall, done)

    fun flipCamera(done: (Boolean) -> Unit) = clickWithReveal(switchCamera, done)

    fun toggleVideo(done: (Boolean) -> Unit) = clickWithReveal(toggleVideo, done)

    /** Turns on WhatsApp's loudspeaker button if it is off. */
    fun ensureSpeakerOn() {
        val node = find(speaker) ?: return
        val desc = (node.contentDescription ?: node.text ?: "").toString().lowercase()
        val isOff = when {
            node.isCheckable -> !node.isChecked
            desc.contains("off") || desc.contains("turn on") -> true
            else -> false
        }
        if (isOff) click(node)
    }

    /**
     * Sometimes WhatsApp opens a chat or asks "Start call?" instead of calling straight away.
     * This presses the call button for us.
     */
    fun confirmOutgoing(video: Boolean): Boolean {
        val label = if (video) {
            Regex("^(video call|start video call|video)$", RegexOption.IGNORE_CASE)
        } else {
            Regex("^(voice call|audio call|call|start call|start voice call)$", RegexOption.IGNORE_CASE)
        }
        val ids = if (video) listOf("menuitem_videocall") else listOf("menuitem_call", "menuitem_voicecall")
        return clickTarget(Target(ids, label))
    }

    // ---- Finding things on screen ----

    private fun roots(): List<AccessibilityNodeInfo> {
        val result = mutableListOf<AccessibilityNodeInfo>()
        try {
            for (window in service.windows) {
                val root = window.root ?: continue
                if (root.packageName?.toString() in CallMonitor.WHATSAPP_PACKAGES) result.add(root)
            }
        } catch (e: Exception) {
            Log.w(TAG, "Could not list windows: ${e.message}")
        }
        if (result.isEmpty()) {
            service.rootInActiveWindow?.let {
                if (it.packageName?.toString() in CallMonitor.WHATSAPP_PACKAGES) result.add(it)
            }
        }
        return result
    }

    private fun find(target: Target): AccessibilityNodeInfo? {
        for (root in roots()) {
            val queue = ArrayDeque<AccessibilityNodeInfo>()
            queue.add(root)
            var visited = 0
            while (queue.isNotEmpty() && visited < 2000) {
                val node = queue.removeFirst()
                visited++
                if (matches(node, target)) return node
                for (i in 0 until node.childCount) node.getChild(i)?.let { queue.add(it) }
            }
        }
        return null
    }

    private fun matches(node: AccessibilityNodeInfo, target: Target): Boolean {
        if (!node.isVisibleToUser) return false
        val id = node.viewIdResourceName.orEmpty()
        val desc = node.contentDescription?.toString()?.trim().orEmpty()
        val text = node.text?.toString()?.trim().orEmpty()
        target.exclude?.let { ex ->
            if (ex.containsMatchIn(desc) || ex.containsMatchIn(text) || ex.containsMatchIn(id)) return false
        }
        val idPart = id.substringAfter(":id/", id)
        if (idPart.isNotEmpty() && target.ids.any { idPart.equals(it, ignoreCase = true) }) return true
        return (desc.isNotEmpty() && target.label.containsMatchIn(desc)) ||
            (text.isNotEmpty() && target.label.containsMatchIn(text))
    }

    // ---- Pressing things ----

    private fun clickTarget(target: Target): Boolean {
        val node = find(target)
        if (node == null) {
            Log.i(TAG, "Not on screen: ${target.ids.firstOrNull()}")
            return false
        }
        Log.i(TAG, "Pressing ${node.viewIdResourceName ?: node.contentDescription}")
        return click(node)
    }

    /** WhatsApp hides call buttons after a few seconds. Tap the screen to show them, then press. */
    private fun clickWithReveal(target: Target, done: (Boolean) -> Unit) {
        if (clickTarget(target)) {
            done(true)
            return
        }
        val (w, h) = screenSize()
        tap(w / 2f, h / 2f)
        handler.postDelayed({ done(clickTarget(target)) }, 700)
    }

    private fun click(node: AccessibilityNodeInfo): Boolean {
        var current: AccessibilityNodeInfo? = node
        var depth = 0
        while (current != null && depth < 6) {
            if (current.isClickable && current.isEnabled &&
                current.performAction(AccessibilityNodeInfo.ACTION_CLICK)
            ) {
                return true
            }
            current = current.parent
            depth++
        }
        val r = Rect()
        node.getBoundsInScreen(r)
        if (r.isEmpty) return false
        return tap(r.exactCenterX(), r.exactCenterY())
    }

    private fun tap(x: Float, y: Float): Boolean {
        val path = Path().apply { moveTo(x, y) }
        val gesture = GestureDescription.Builder()
            .addStroke(GestureDescription.StrokeDescription(path, 0, 60))
            .build()
        return dispatch(gesture)
    }

    private fun swipe(x1: Float, y1: Float, x2: Float, y2: Float, durationMs: Long): Boolean {
        val path = Path().apply {
            moveTo(x1, y1)
            lineTo(x2, y2)
        }
        val gesture = GestureDescription.Builder()
            .addStroke(GestureDescription.StrokeDescription(path, 0, durationMs))
            .build()
        return dispatch(gesture)
    }

    /** Sends a tap or swipe. If the touch lock is on, lifts it for a moment so our own tap gets through. */
    private fun dispatch(gesture: GestureDescription): Boolean {
        val shield = ButtonService.instance?.shield
        if (shield != null && shield.letGestureThrough()) {
            handler.postDelayed({ service.dispatchGesture(gesture, null, null) }, 200)
            return true
        }
        return service.dispatchGesture(gesture, null, null)
    }

    private fun screenSize(): Pair<Int, Int> {
        val m = service.resources.displayMetrics
        return m.widthPixels to m.heightPixels
    }

    companion object {
        private const val TAG = "EzScreen"
    }
}

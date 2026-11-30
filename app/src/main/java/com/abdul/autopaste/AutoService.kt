package com.abdul.autopaste

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.GestureDescription
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.graphics.Path
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

class AutoService : AccessibilityService() {

    companion object {
        @Volatile
        var instance: AutoService? = null
    }

    @Volatile
    private var running = false
    private val main = Handler(Looper.getMainLooper())

    val isRunning: Boolean get() = running

    override fun onServiceConnected() {
        instance = this
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {}

    override fun onInterrupt() {}

    override fun onUnbind(intent: Intent?): Boolean {
        running = false
        instance = null
        return super.onUnbind(intent)
    }

    fun stop() {
        running = false
    }

    /**
     * Har line ke liye: paste coordinate par tap -> line paste -> click coordinate par tap.
     * Alag thread me chalta hai, isliye app band/background hone par bhi chalta rehta hai.
     */
    fun start(
        lines: List<String>,
        px: Int, py: Int,
        cx: Int, cy: Int,
        delayMs: Long,
        status: (String) -> Unit
    ) {
        if (running) return
        running = true
        Thread {
            val total = lines.size
            try {
                Thread.sleep(3000) // target app kholne ka time
                for ((i, line) in lines.withIndex()) {
                    if (!running) break
                    tap(px, py)
                    Thread.sleep(400)
                    pasteText(line)
                    Thread.sleep(delayMs / 2)
                    tap(cx, cy)
                    Thread.sleep(delayMs)
                    post(status, "[${i + 1}/$total] $line")
                }
                post(status, if (running) "Done: saari lines khatam." else "Roka gaya.")
            } catch (e: InterruptedException) {
                post(status, "Roka gaya.")
            } finally {
                running = false
            }
        }.start()
    }

    private fun post(status: (String) -> Unit, msg: String) {
        main.post { status(msg) }
    }

    private fun tap(x: Int, y: Int) {
        val path = Path().apply { moveTo(x.toFloat(), y.toFloat()) }
        val gesture = GestureDescription.Builder()
            .addStroke(GestureDescription.StrokeDescription(path, 0, 60))
            .build()
        val latch = CountDownLatch(1)
        dispatchGesture(gesture, object : GestureResultCallback() {
            override fun onCompleted(g: GestureDescription?) {
                latch.countDown()
            }

            override fun onCancelled(g: GestureDescription?) {
                latch.countDown()
            }
        }, null)
        latch.await(2, TimeUnit.SECONDS)
    }

    private fun pasteText(text: String) {
        val cm = getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        cm.setPrimaryClip(ClipData.newPlainText("line", text))
        val node = rootInActiveWindow?.findFocus(AccessibilityNodeInfo.FOCUS_INPUT)
        if (node != null) {
            val ok = node.performAction(AccessibilityNodeInfo.ACTION_PASTE)
            if (!ok) {
                val args = Bundle().apply {
                    putCharSequence(
                        AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE,
                        text
                    )
                }
                node.performAction(AccessibilityNodeInfo.ACTION_SET_TEXT, args)
            }
        }
    }
}

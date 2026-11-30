package com.abdul.autopaste

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.provider.Settings
import android.text.InputType
import android.view.ViewGroup
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast

class MainActivity : Activity() {

    private val prefs by lazy { getSharedPreferences("autopaste", Context.MODE_PRIVATE) }
    private var lines: List<String> = emptyList()
    private lateinit var status: TextView
    private lateinit var fileInfo: TextView
    private val fields = LinkedHashMap<String, EditText>()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(40, 40, 40, 40)
        }

        root.addView(label("AutoPaste", 22f))
        root.addView(label("Tip: Developer options me 'Pointer location' ON karo, touch karne pe X,Y dikhega.", 13f))

        addField(root, "px", "PASTE X")
        addField(root, "py", "PASTE Y")
        addField(root, "cx", "CLICK X")
        addField(root, "cy", "CLICK Y")
        addField(root, "delay", "Delay (ms) har step ke beech", "1000")

        root.addView(button("Save coordinates") {
            fields.forEach { (k, v) -> prefs.edit().putString(k, v.text.toString()).apply() }
            toast("Save ho gaya")
        })

        fileInfo = label("Koi file attach nahi hai", 14f)
        root.addView(button("File attach karo (.txt)") { pickFile() })
        root.addView(fileInfo)

        root.addView(button("1. Accessibility ON karo") {
            startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
        })
        root.addView(button("2. START") { startRun() })
        root.addView(button("STOP") {
            AutoService.instance?.stop()
        })

        status = label("", 14f)
        root.addView(status)

        setContentView(ScrollView(this).apply { addView(root) })
    }

    private fun label(text: String, size: Float) = TextView(this).apply {
        this.text = text
        textSize = size
        setPadding(0, 16, 0, 16)
    }

    private fun button(text: String, onClick: () -> Unit) = Button(this).apply {
        this.text = text
        layoutParams = LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT,
            ViewGroup.LayoutParams.WRAP_CONTENT
        )
        setOnClickListener { onClick() }
    }

    private fun addField(parent: LinearLayout, key: String, hint: String, default: String = "") {
        val et = EditText(this).apply {
            this.hint = hint
            inputType = InputType.TYPE_CLASS_NUMBER
            setText(prefs.getString(key, default))
        }
        fields[key] = et
        parent.addView(et)
    }

    private fun pickFile() {
        val i = Intent(Intent.ACTION_OPEN_DOCUMENT).apply {
            addCategory(Intent.CATEGORY_OPENABLE)
            type = "text/*"
        }
        startActivityForResult(i, 1)
    }

    @Deprecated("Deprecated in Java")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode == 1 && resultCode == RESULT_OK) {
            val uri: Uri = data?.data ?: return
            try {
                lines = contentResolver.openInputStream(uri)!!
                    .bufferedReader(Charsets.UTF_8)
                    .readLines()
                    .map { it.trim() }
                    .filter { it.isNotEmpty() }
                fileInfo.text = "File attach: ${lines.size} lines"
            } catch (e: Exception) {
                toast("File nahi padh paya: ${e.message}")
            }
        }
    }

    private fun num(key: String): Int? = fields[key]?.text?.toString()?.trim()?.toIntOrNull()

    private fun startRun() {
        val svc = AutoService.instance
        if (svc == null) {
            toast("Pehle Accessibility me AutoPaste ON karo")
            return
        }
        if (lines.isEmpty()) {
            toast("Pehle file attach karo")
            return
        }
        val px = num("px"); val py = num("py"); val cx = num("cx"); val cy = num("cy")
        if (px == null || py == null || cx == null || cy == null) {
            toast("Saare coordinates bharo")
            return
        }
        val delay = (num("delay") ?: 1000).toLong().coerceAtLeast(200)
        fields.forEach { (k, v) -> prefs.edit().putString(k, v.text.toString()).apply() }

        status.text = "3 second me shuru... target app/screen kholo"
        svc.start(lines, px, py, cx, cy, delay) { status.text = it }
    }

    private fun toast(msg: String) = Toast.makeText(this, msg, Toast.LENGTH_SHORT).show()
}

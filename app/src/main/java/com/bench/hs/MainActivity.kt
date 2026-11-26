package com.bench.hs

import android.app.Activity
import android.content.Intent
import android.media.projection.MediaProjectionManager
import android.net.Uri
import android.os.Bundle
import android.provider.Settings
import android.text.InputType
import android.view.View
import android.widget.Button
import android.widget.CheckBox
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast

class MainActivity : Activity() {

    private lateinit var status: TextView
    private lateinit var colourIn: EditText
    private lateinit var tolIn: EditText
    private lateinit var sensIn: EditText
    private lateinit var aimBox: CheckBox
    private lateinit var espBox: CheckBox

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(40, 80, 40, 40)
        }
        fun add(v: View) = root.addView(v)
        fun button(label: String, f: () -> Unit) =
            add(Button(this).apply { text = label; setOnClickListener { f() } })
        fun field(hint: String, value: String, type: Int) = EditText(this).apply {
            this.hint = hint
            setText(value)
            inputType = type
        }.also { add(it) }

        status = TextView(this)
        add(status)

        button("1. Allow draw over other apps") {
            startActivity(Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:$packageName")))
        }
        button("2. Turn on Bench Aim (Accessibility)") {
            startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
        }

        colourIn = field("Target colour hex, e.g. FF0000", "FF0000", InputType.TYPE_CLASS_TEXT)
        tolIn = field("Colour tolerance 0-255", "40", InputType.TYPE_CLASS_NUMBER)
        sensIn = field("Sensitivity 0.05-2", "0.55",
            InputType.TYPE_CLASS_NUMBER or InputType.TYPE_NUMBER_FLAG_DECIMAL)
        aimBox = CheckBox(this).apply { text = "Aim"; isChecked = true }
        espBox = CheckBox(this).apply { text = "ESP boxes"; isChecked = true }
        add(aimBox)
        add(espBox)

        button("3. Start") { start() }
        button("Stop") { stopService(Intent(this, CaptureService::class.java)) }

        setContentView(ScrollView(this).apply { addView(root) })
    }

    override fun onResume() {
        super.onResume()
        val overlayOk = Settings.canDrawOverlays(this)
        val aimOk = AimService.instance != null
        status.text = "Draw over apps: ${if (overlayOk) "on" else "OFF"}\n" +
            "Aim service: ${if (aimOk) "on" else "OFF"}"
    }

    private fun start() {
        val rgb = colourIn.text.toString().trim().removePrefix("#").toIntOrNull(16)
            ?.takeIf { it in 0..0xFFFFFF }
        val tol = tolIn.text.toString().toIntOrNull()?.takeIf { it in 0..255 }
        val sens = sensIn.text.toString().toFloatOrNull()?.takeIf { it in 0.05f..2f }
        if (rgb == null || tol == null || sens == null) {
            Toast.makeText(this, "Check colour, tolerance and sensitivity", Toast.LENGTH_LONG).show()
            return
        }
        Config.targetRgb = rgb
        Config.tol = tol
        Config.sens = sens
        Config.aimOn = aimBox.isChecked
        Config.espOn = espBox.isChecked
        val mpm = getSystemService(MediaProjectionManager::class.java)
        @Suppress("DEPRECATION")
        startActivityForResult(mpm.createScreenCaptureIntent(), 1)
    }

    @Suppress("DEPRECATION")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode == 1 && resultCode == RESULT_OK && data != null) {
            startForegroundService(
                Intent(this, CaptureService::class.java)
                    .putExtra(CaptureService.EXTRA_CODE, resultCode)
                    .putExtra(CaptureService.EXTRA_DATA, data))
        }
    }
}

package com.moyu.stockbar

import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.provider.Settings
import android.widget.Button
import android.widget.EditText
import android.widget.Switch
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity

class MainActivity : AppCompatActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)

        val etCodes = findViewById<EditText>(R.id.etCodes)
        val rgMode = findViewById<android.widget.RadioGroup>(R.id.rgMode)
        val etX = findViewById<EditText>(R.id.etX)
        val etY = findViewById<EditText>(R.id.etY)
        val prefs = getSharedPreferences("cfg", MODE_PRIVATE)
        etCodes.setText(prefs.getString("codes", "sh600519,sz000001"))
        etX.setText(prefs.getInt("x", 70).toString())
        etY.setText(prefs.getInt("y", 6).toString())
        when (prefs.getInt("mode", 0)) {
            1 -> rgMode.check(R.id.rbPct)
            2 -> rgMode.check(R.id.rbFull)
            3 -> rgMode.check(R.id.rbClock)
            else -> rgMode.check(R.id.rbPrice)
        }

        findViewById<Button>(R.id.btnStart).setOnClickListener {
            if (!Settings.canDrawOverlays(this)) {
                Toast.makeText(this, "请先授予悬浮窗权限", Toast.LENGTH_LONG).show()
                startActivity(Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                    Uri.parse("package:$packageName")))
                return@setOnClickListener
            }
            val mode = when (rgMode.checkedRadioButtonId) {
                R.id.rbPct -> 1
                R.id.rbFull -> 2
                R.id.rbClock -> 3
                else -> 0
            }
            prefs.edit()
                .putString("codes", etCodes.text.toString().trim())
                .putInt("mode", mode)
                .putInt("x", etX.text.toString().toIntOrNull() ?: 70)
                .putInt("y", etY.text.toString().toIntOrNull() ?: 6)
                .apply()
            startService(Intent(this, StockOverlayService::class.java))
            Toast.makeText(this, "已开启，看屏幕顶部时钟旁边", Toast.LENGTH_SHORT).show()
        }

        findViewById<Button>(R.id.btnStop).setOnClickListener {
            stopService(Intent(this, StockOverlayService::class.java))
        }
    }
}

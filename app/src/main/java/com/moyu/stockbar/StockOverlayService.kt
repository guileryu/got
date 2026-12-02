package com.moyu.stockbar

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.Intent
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.Typeface
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.util.TypedValue
import android.view.Gravity
import android.view.WindowManager
import android.widget.TextView
import java.net.HttpURLConnection
import java.net.URL
import java.text.DecimalFormat
import java.util.concurrent.Executors

/**
 * 在状态栏时钟旁边叠加显示实时股价的悬浮窗服务。
 * 行情数据源：腾讯行情接口（免费、无需 key），约 3 秒刷新一次。
 */
class StockOverlayService : Service() {

    private lateinit var wm: WindowManager
    private lateinit var overlay: TextView
    private val handler = Handler(Looper.getMainLooper())
    private val io = Executors.newSingleThreadExecutor()
    private val df = DecimalFormat("0.00")

    private val ticker = object : Runnable {
        override fun run() {
            fetchAndUpdate()
            handler.postDelayed(this, 3000)
        }
    }

    override fun onCreate() {
        super.onCreate()
        startForeground(1, buildNotification())

        wm = getSystemService(WINDOW_SERVICE) as WindowManager
        overlay = TextView(this).apply {
            setTextColor(Color.WHITE)                       // 状态栏图标白，融入状态栏
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f)    // 与时钟字号接近
            typeface = Typeface.DEFAULT
            text = "--"
        }

        val params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            // 不可点击、不抢焦点、触摸穿透——完全不影响正常操作
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
                WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
            PixelFormat.TRANSLUCENT
        ).apply {
            // 荣耀100Pro（MagicOS）时钟在状态栏最左侧，行情贴在它右边；
            // 偏移量在 App 界面可调
            gravity = Gravity.TOP or Gravity.START
            val prefs = getSharedPreferences("cfg", MODE_PRIVATE)
            x = dp(prefs.getInt("x", 70))
            y = dp(prefs.getInt("y", 6))
        }
        wm.addView(overlay, params)
        handler.post(ticker)
    }

    private fun fetchAndUpdate() {
        val prefs = getSharedPreferences("cfg", MODE_PRIVATE)
        val codes = prefs.getString("codes", "") ?: return
        val mode = prefs.getInt("mode", 0)   // 0=纯价格 1=纯百分比 2=完整
        if (codes.isBlank()) return

        io.execute {
            try {
                val url = URL("https://qt.gtimg.cn/q=$codes")
                val conn = url.openConnection() as HttpURLConnection
                conn.connectTimeout = 4000
                conn.readTimeout = 4000
                val body = conn.inputStream.bufferedReader(charset("GBK")).use { it.readText() }
                conn.disconnect()

                val parts = mutableListOf<String>()
                val prices = mutableListOf<Double>()
                for (line in body.split(";")) {
                    val f = line.split("~")
                    if (f.size > 45 && f[1].isNotBlank()) {
                        val price = f[3].toDoubleOrNull() ?: continue
                        val pct = f[32].toDoubleOrNull() ?: 0.0
                        val name = f[1]
                        prices.add(price)
                        val pctStr = "${if (pct >= 0) "+" else ""}${df.format(pct)}%"
                        parts.add(
                            when (mode) {
                                1 -> pctStr
                                2 -> "$name ${df.format(price)} $pctStr"
                                else -> df.format(price)
                            }
                        )
                    }
                }
                val text = if (mode == 3) {
                    // 伪装时钟：只输出 ":尾数"，紧贴真时钟后拼成 09:41:80 的效果
                    // 多只票时如 ":80 03"（第二只起不带冒号）
                    ":" + prices.joinToString(" ") {
                        (it.toInt() % 100).toString().padStart(2, '0')
                    }
                } else {
                    parts.joinToString("  ")
                }
                handler.post {
                    overlay.setTextColor(Color.WHITE)
                    overlay.text = text
                    // 同步更新常驻通知，锁屏界面不解锁也能看到行情
                    updateNotification(text)
                }
            } catch (_: Exception) {
                // 网络异常保持上次数据
            }
        }
    }

    private fun buildNotification(content: String = "记事本正在运行"): Notification {
        val ch = NotificationChannel("stock", "后台服务", NotificationManager.IMPORTANCE_MIN)
        getSystemService(NotificationManager::class.java)?.createNotificationChannel(ch)
        return Notification.Builder(this, "stock")
            .setContentTitle(content)
            .setSmallIcon(android.R.drawable.ic_menu_edit)
            .setOnlyAlertOnce(true)          // 更新通知不响铃不震动
            .setVisibility(Notification.VISIBILITY_PUBLIC)  // 锁屏可见
            .build()
    }

    private fun updateNotification(content: String) {
        getSystemService(NotificationManager::class.java)
            ?.notify(1, buildNotification(content))
    }

    private fun dp(v: Int): Int = (v * resources.displayMetrics.density).toInt()

    override fun onDestroy() {
        handler.removeCallbacks(ticker)
        io.shutdownNow()
        if (::overlay.isInitialized) wm.removeView(overlay)
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null
}

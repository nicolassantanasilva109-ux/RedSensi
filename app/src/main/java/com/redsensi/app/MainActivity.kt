package com.redsensi.app

import android.app.*
import android.content.*
import android.graphics.*
import android.net.*
import android.os.*
import android.provider.Settings
import android.util.Base64
import android.webkit.*
import org.json.*
import java.io.ByteArrayOutputStream

class MainActivity : Activity() {
    override fun onCreate(s: Bundle?) {
        super.onCreate(s)
        val w = WebView(this)
        w.settings.javaScriptEnabled = true
        w.settings.domStorageEnabled = true
        w.addJavascriptInterface(Bridge(), "Android")
        w.loadUrl("file:///android_asset/index.html")
        setContentView(w)
    }

    inner class Bridge {
        @JavascriptInterface fun info(): String {
            val mem = ActivityManager.MemoryInfo()
            (getSystemService(ACTIVITY_SERVICE) as ActivityManager).getMemoryInfo(mem)
            val disk = StatFs(Environment.getDataDirectory().path)
            val bat = registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
            val level = bat?.getIntExtra(BatteryManager.EXTRA_LEVEL, -1) ?: -1
            val scale = bat?.getIntExtra(BatteryManager.EXTRA_SCALE, 100) ?: 100
            val temp = bat?.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, -1) ?: -1
            val cm = getSystemService(CONNECTIVITY_SERVICE) as ConnectivityManager
            val net = cm.getNetworkCapabilities(cm.activeNetwork)
            val dm = resources.displayMetrics
            @Suppress("DEPRECATION") val display = windowManager.defaultDisplay
            val mode = display.mode
            return JSONObject()
                .put("brand", Build.MANUFACTURER).put("model", Build.MODEL)
                .put("name", Settings.Global.getString(contentResolver, "device_name") ?: Build.DEVICE)
                .put("android", Build.VERSION.RELEASE)
                .put("cpu", if (Build.VERSION.SDK_INT >= 31) Build.SOC_MODEL else Build.HARDWARE)
                .put("arch", Build.SUPPORTED_ABIS.firstOrNull() ?: "")
                .put("cores", Runtime.getRuntime().availableProcessors())
                .put("ramT", mem.totalMem).put("ramF", mem.availMem)
                .put("diskT", disk.totalBytes).put("diskF", disk.availableBytes)
                .put("res", "${mode.physicalWidth} × ${mode.physicalHeight}")
                .put("dpi", dm.densityDpi).put("hz", Math.round(display.refreshRate))
                .put("bat", if (level < 0) -1 else level * 100 / scale)
                .put("charging", (bat?.getIntExtra(BatteryManager.EXTRA_PLUGGED, 0) ?: 0) != 0)
                .put("temp", if (temp < 0) -1.0 else temp / 10.0)
                .put("net", when {
                    net == null -> "Sem conexão"
                    net.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) -> "Wi-Fi"
                    net.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) -> "Dados móveis"
                    else -> "Outra"
                }).toString()
        }

        @JavascriptInterface fun apps(): String {
            val pm = packageManager
            val q = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
            val out = JSONArray()
            pm.queryIntentActivities(q, 0).sortedBy { it.loadLabel(pm).toString().lowercase() }.forEach {
                val bmp = Bitmap.createBitmap(72, 72, Bitmap.Config.ARGB_8888)
                val d = it.loadIcon(pm); d.setBounds(0, 0, 72, 72); d.draw(Canvas(bmp))
                val b = ByteArrayOutputStream(); bmp.compress(Bitmap.CompressFormat.PNG, 100, b)
                out.put(JSONObject().put("id", it.activityInfo.packageName).put("n", it.loadLabel(pm).toString())
                    .put("i", Base64.encodeToString(b.toByteArray(), Base64.NO_WRAP)))
            }
            return out.toString()
        }

        @JavascriptInterface fun open(id: String) = runOnUiThread {
            packageManager.getLaunchIntentForPackage(id)?.let { startActivity(it) }
        }
        @JavascriptInterface fun settings(action: String) = runOnUiThread {
            try { startActivity(Intent(action)) } catch (e: ActivityNotFoundException) { startActivity(Intent(Settings.ACTION_SETTINGS)) }
        }
        @JavascriptInterface fun copy(t: String) =
            (getSystemService(CLIPBOARD_SERVICE) as ClipboardManager).setPrimaryClip(ClipData.newPlainText("sensi", t))
    }
}

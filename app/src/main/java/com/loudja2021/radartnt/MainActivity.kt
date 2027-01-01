package com.loudja2021.radartnt

import android.Manifest
import android.app.Activity
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Color
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.location.GnssMeasurementsEvent
import android.location.GnssStatus
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.os.Build
import android.os.Bundle
import android.view.View
import android.view.WindowManager
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.Button
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.abs

class MainActivity : Activity(), SensorEventListener {

    private lateinit var out: TextView
    private lateinit var listBox: LinearLayout
    private lateinit var freezeBtn: Button
    private lateinit var web: WebView
    private lateinit var sky: SkyView
    private var pageReady = false
    private lateinit var lm: LocationManager
    private lateinit var sm: SensorManager

    private var lat = 0.0
    private var lon = 0.0
    private var alt = 0.0
    private var acc = 0f
    private var spd = 0f
    private var bearing = 0f
    private var vAcc = 0f
    private var locTime = 0L
    private var heading = 0f
    private var pressure = 0f
    private var last = 0L
    private var frozen = false
    private var sortSignal = false
    private var usedOnly = false
    private var recording = false
    private val log = StringBuilder()
    private val doppler = mutableMapOf<String, Double>()

    private fun f(v: Double, d: Int) = String.format(Locale.US, "%.${d}f", v)

    override fun onSensorChanged(e: SensorEvent) {
        if (e.sensor.type == Sensor.TYPE_ROTATION_VECTOR) {
            val m = FloatArray(9)
            SensorManager.getRotationMatrixFromVector(m, e.values)
            val o = FloatArray(3)
            SensorManager.getOrientation(m, o)
            heading = ((Math.toDegrees(o[0].toDouble()).toFloat() + 360f) % 360f)
            sky.heading = heading
            sky.invalidate()
        } else if (e.sensor.type == Sensor.TYPE_PRESSURE) {
            pressure = e.values[0]
        }
    }

    override fun onAccuracyChanged(s: Sensor?, a: Int) {}

    private val locListener = object : LocationListener {
        override fun onLocationChanged(l: Location) {
            lat = l.latitude
            lon = l.longitude
            locTime = l.time
            alt = if (l.hasAltitude()) l.altitude else 0.0
            acc = if (l.hasAccuracy()) l.accuracy else 0f
            spd = if (l.hasSpeed()) l.speed else 0f
            bearing = if (l.hasBearing()) l.bearing else 0f
            vAcc = if (Build.VERSION.SDK_INT >= 26 && l.hasVerticalAccuracy())
                l.verticalAccuracyMeters else 0f
        }
    }

    private val measCallback = object : GnssMeasurementsEvent.Callback() {
        override fun onGnssMeasurementsReceived(event: GnssMeasurementsEvent) {
            for (m in event.measurements) {
                doppler["${m.constellationType}-${m.svid}"] = m.pseudorangeRateMetersPerSecond
            }
        }
    }

    private val gnss = object : GnssStatus.Callback() {
        override fun onSatelliteStatusChanged(s: GnssStatus) {
            if (frozen) return
            val now = System.currentTimeMillis()
            if (now - last < 3000) return
            last = now

            var valid = (0 until s.satelliteCount).filter { s.getElevationDegrees(it) > 0f }
            var used = 0
            val counts = mutableMapOf<Int, Int>()
            val usedCounts = mutableMapOf<Int, Int>()
            for (i in valid) {
                val type = s.getConstellationType(i)
                counts[type] = (counts[type] ?: 0) + 1
                if (s.usedInFix(i)) {
                    used++
                    usedCounts[type] = (usedCounts[type] ?: 0) + 1
                }
            }
            val cn0s = valid.map { s.getCn0DbHz(it) }.filter { it > 0 }
            val avgCn0 = if (cn0s.isEmpty()) 0f else cn0s.average().toFloat()
            val maxCn0 = cn0s.maxOrNull() ?: 0f

            if (usedOnly) valid = valid.filter { s.usedInFix(it) }
            if (sortSignal) valid = valid.sortedByDescending { s.getCn0DbHz(it) }

            val jsItems = mutableListOf<String>()
            listBox.removeAllViews()

            for (i in valid) {
                val type = s.getConstellationType(i)
                val isUsed = s.usedInFix(i)
                val short = SatInfo.short(type, s.getSvid(i))
                val freq = if (s.hasCarrierFrequencyHz(i))
                    f(s.getCarrierFrequencyHz(i) / 1000000.0, 2) else "؟"
                val band = if (s.hasCarrierFrequencyHz(i))
                    SatInfo.band(s.getCarrierFrequencyHz(i) / 1000000.0) else "؟"
                val base = if (Build.VERSION.SDK_INT >= 30 && s.hasBasebandCn0DbHz(i))
                    " | القاعدة: ${s.getBasebandCn0DbHz(i).toInt()}" else ""
                val rate = doppler["$type-${s.getSvid(i)}"]
                val speedTxt = if (rate != null) {
                    val dir = if (rate > 0) "يبتعد" else "يقترب"
                    "\nسرعته: $dir ${f(abs(rate) / 1000.0, 2)} كم/ثانية"
                } else ""
                val benefit = if (isUsed) "يساعد في الموقع والوقت" else "ظاهر فقط، غير مستعمل"

                var subTxt = "نقطة إسقاطه: في انتظار موقعك"
                var slantKm = 0.0
                if (lat != 0.0 || lon != 0.0) {
                    val sub = Geo.subPoint(
                        lat, lon,
                        s.getElevationDegrees(i),
                        s.getAzimuthDegrees(i),
                        SatInfo.altitudeKm(type)
                    )
                    slantKm = sub.slantKm
                    subTxt = "نقطة إسقاطه: ${f(sub.lat, 3)} ، ${f(sub.lon, 3)}\n" +
                        "بعيدة عليك: ${sub.groundKm.toInt()} كم"
                    jsItems.add(
                        "[${f(sub.lat, 5)},${f(sub.lon, 5)}," +
                            "'${SatInfo.colorHex(type)}','$short']"
                    )
                }

                val txt = "${SatInfo.name(type)} رقم ${s.getSvid(i)} | الإشارة: " +
                    "${s.getCn0DbHz(i).toInt()} (${SatInfo.quality(s.getCn0DbHz(i))})$base\n" +
                    "الارتفاع: ${s.getElevationDegrees(i).toInt()} درجة | الاتجاه: " +
                    "${s.getAzimuthDegrees(i).toInt()} (${SatInfo.dirName(s.getAzimuthDegrees(i))})\n" +
                    "التردد: $freq MHz | النطاق: $band\n" +
                    "المدار: ${SatInfo.altitudeKm(type).toInt()} كم | بعده عليك: ${slantKm.toInt()} كم$speedTxt\n" +
                    "$benefit\n" + subTxt + "\n"

                listBox.addView(TextView(this@MainActivity).apply {
                    text = txt
                    setTextColor(if (isUsed) Color.GREEN else Color.GRAY)
                    textSize = 15f
                    layoutDirection = View.LAYOUT_DIRECTION_RTL
                    textDirection = View.TEXT_DIRECTION_RTL
                    setPadding(0, 10, 0, 10)
                    setOnClickListener {
                        if (pageReady) web.evaluateJavascript("highlight('$short')", null)
                        Toast.makeText(this@MainActivity, "تحدد $short في الخريطة", Toast.LENGTH_SHORT).show()
                    }
                })
            }

            fun cnt(t: Int, label: String) =
                "$label: ${counts[t] ?: 0} (مستعمل ${usedCounts[t] ?: 0})"

            val timeTxt = if (locTime > 0)
                SimpleDateFormat("HH:mm:ss", Locale.US).format(Date(locTime)) else "؟"
            val qb = if (lat != 0.0 || lon != 0.0) Geo.qibla(lat, lon) else 0.0 to 0.0
            sky.qiblaAz = qb.first.toFloat()
            val sun = if (lat != 0.0 || lon != 0.0) Geo.sunTimes(lat, lon) else "؟" to "؟"

            val prefs = getSharedPreferences("place", MODE_PRIVATE)
            val savedLat = prefs.getFloat("lat", 0f).toDouble()
            val savedLon = prefs.getFloat("lon", 0f).toDouble()
            val savedTxt = if ((savedLat != 0.0 || savedLon != 0.0) && (lat != 0.0 || lon != 0.0)) {
                val d = Geo.distanceKm(lat, lon, savedLat, savedLon)
                val b = Geo.bearingDeg(lat, lon, savedLat, savedLon)
                "\nالمكان المحفوظ: ${f(d, 2)} كم | اتجاهه: ${b.toInt()} درجة (${SatInfo.dirName(b.toFloat())})"
            } else ""

            out.text = "الأقمار الظاهرة: ${counts.values.sum()}   المستعملة: $used\n" +
                cnt(GnssStatus.CONSTELLATION_GPS, "الأمريكي GPS") + "\n" +
                cnt(GnssStatus.CONSTELLATION_GLONASS, "الروسي GLONASS") + "\n" +
                cnt(GnssStatus.CONSTELLATION_GALILEO, "الأوروبي Galileo") + "\n" +
                cnt(GnssStatus.CONSTELLATION_BEIDOU, "الصيني BeiDou") + "\n" +
                "متوسط الإشارة: ${f(avgCn0.toDouble(), 1)} | أقوى إشارة: ${maxCn0.toInt()}\n" +
                "خط العرض: ${f(lat, 6)}\nخط الطول: ${f(lon, 6)}\n" +
                "بالدرجات والدقائق: ${Geo.dms(lat, lon)}\n" +
                "UTM: ${Geo.utm(lat, lon)}\n" +
                "الارتفاع عن البحر: ${f(alt, 0)} متر   الدقة: ${f(acc.toDouble(), 1)} متر   دقة الارتفاع: ${f(vAcc.toDouble(), 1)} متر\n" +
                "السرعة: ${f(spd.toDouble(), 1)} متر/ثانية (${f(spd.toDouble() * 3.6, 1)} كم/ساعة)\n" +
                "اتجاه الحركة: ${bearing.toInt()} درجة (${SatInfo.dirName(bearing)}) | البوصلة: ${heading.toInt()} درجة (${SatInfo.dirName(heading)})\n" +
                "القبلة: ${qb.first.toInt()} درجة (${SatInfo.dirName(qb.first.toFloat())}) | المسافة لمكة: ${qb.second.toInt()} كم\n" +
                "الشروق: ${sun.first} | الغروب: ${sun.second}\n" +
                "الضغط الجوي: ${if (pressure > 0) f(pressure.toDouble(), 1) + " hPa" else "غير متوفر"} | وقت الموقع: $timeTxt" +
                savedTxt + "\n------------------------------"

            if (recording) {
                log.append("$timeTxt,${f(lat, 6)},${f(lon, 6)},$used,${f(avgCn0.toDouble(), 1)}\n")
            }

            if (pageReady && (lat != 0.0 || lon != 0.0)) {
                val js = "setSats([" + jsItems.joinToString(",") + "]," +
                    f(lat, 6) + "," + f(lon, 6) + ")"
                web.evaluateJavascript(js, null)
            }

            sky.sats = valid.filter { s.getCn0DbHz(it) > 0 }.map {
                floatArrayOf(
                    s.getAzimuthDegrees(it),
                    s.getElevationDegrees(it),
                    s.getSvid(it).toFloat(),
                    s.getConstellationType(it).toFloat(),
                    s.getCn0DbHz(it),
                    if (s.usedInFix(it)) 1f else 0f
                )
            }
            sky.invalidate()
        }
    }

    private fun addBtn(root: LinearLayout, label: String, action: (Button) -> Unit) {
        root.addView(Button(this).apply {
            text = label
            setOnClickListener { action(this) }
        })
    }

    override fun onCreate(b: Bundle?) {
        super.onCreate(b)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        lm = getSystemService(Context.LOCATION_SERVICE) as LocationManager
        sm = getSystemService(Context.SENSOR_SERVICE) as SensorManager
        sky = SkyView(this)
        sm.getDefaultSensor(Sensor.TYPE_ROTATION_VECTOR)?.let {
            sm.registerListener(this, it, SensorManager.SENSOR_DELAY_UI)
        }
        sm.getDefaultSensor(Sensor.TYPE_PRESSURE)?.let {
            sm.registerListener(this, it, SensorManager.SENSOR_DELAY_NORMAL)
        }

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(Color.BLACK)
            setPadding(40, 40, 40, 40)
        }
        root.addView(TextView(this).apply {
            text = "الأقمار الصناعية"
            textSize = 26f
            setTextColor(Color.GREEN)
            gravity = android.view.Gravity.CENTER
        })

        addBtn(root, "بدء المسح") { start() }
        freezeBtn = Button(this).apply {
            text = "تجميد القراءة"
            setOnClickListener {
                frozen = !frozen
                text = if (frozen) "إلغاء التجميد" else "تجميد القراءة"
            }
        }
        root.addView(freezeBtn)
        addBtn(root, "ترتيب حسب قوة الإشارة") {
            sortSignal = !sortSignal
            it.text = if (sortSignal) "الترتيب: حسب القوة" else "ترتيب حسب قوة الإشارة"
        }
        addBtn(root, "المستعملة فقط") {
            usedOnly = !usedOnly
            it.text = if (usedOnly) "إظهار الكل" else "المستعملة فقط"
        }
        addBtn(root, "إخفاء خطوط الخريطة") {
            if (pageReady) web.evaluateJavascript("toggleLines()", null)
        }
        addBtn(root, "تبديل نوع الخريطة") {
            if (pageReady) web.evaluateJavascript("toggleBase()", null)
        }
        addBtn(root, "توسيط الخريطة عليّ") {
            if (pageReady) web.evaluateJavascript("centerMe()", null)
        }
        addBtn(root, "مسح مسارات الأقمار") {
            if (pageReady) web.evaluateJavascript("clearTrails()", null)
        }
        addBtn(root, "تدوير خريطة السماء مع البوصلة") {
            sky.rotateWithCompass = !sky.rotateWithCompass
            sky.invalidate()
            it.text = if (sky.rotateWithCompass) "إيقاف تدوير خريطة السماء" else "تدوير خريطة السماء مع البوصلة"
        }
        addBtn(root, "حفظ هذا المكان") {
            getSharedPreferences("place", MODE_PRIVATE).edit()
                .putFloat("lat", lat.toFloat())
                .putFloat("lon", lon.toFloat())
                .apply()
            Toast.makeText(this, "تحفظ المكان", Toast.LENGTH_SHORT).show()
        }
        addBtn(root, "بدء تسجيل القراءات") {
            recording = !recording
            if (recording && log.isEmpty()) log.append("time,lat,lon,used,avgCn0\n")
            it.text = if (recording) "إيقاف التسجيل" else "بدء تسجيل القراءات"
        }
        addBtn(root, "مشاركة التسجيل") {
            val txt = if (log.isEmpty()) "ما كاش تسجيل" else log.toString()
            startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).apply {
                type = "text/plain"
                putExtra(Intent.EXTRA_TEXT, txt)
            }, "مشاركة التسجيل"))
        }
        addBtn(root, "نسخ إحداثياتي") {
            val cm = getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
            cm.setPrimaryClip(ClipData.newPlainText("loc", "${f(lat, 6)}, ${f(lon, 6)}"))
            Toast.makeText(this, "تنسخت الإحداثيات", Toast.LENGTH_SHORT).show()
        }
        addBtn(root, "مشاركة موقعي") {
            val txt = "موقعي: https://maps.google.com/?q=${f(lat, 6)},${f(lon, 6)}"
            startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).apply {
                type = "text/plain"
                putExtra(Intent.EXTRA_TEXT, txt)
            }, "مشاركة"))
        }
        addBtn(root, "إيقاف") { stop() }

        web = WebView(this).apply {
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, 1100
            )
            settings.javaScriptEnabled = true
            settings.domStorageEnabled = true
            webViewClient = object : WebViewClient() {
                override fun onPageFinished(view: WebView?, url: String?) {
                    pageReady = true
                }
            }
            loadDataWithBaseURL("https://example.com", MapHtml.HTML, "text/html", "UTF-8", null)
        }
        root.addView(web)

        sky.layoutParams = LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, 700
        )
        root.addView(sky)

        out = TextView(this).apply {
            text = "اضغط بدء المسح"
            setTextColor(Color.GREEN)
            textSize = 15f
            layoutDirection = View.LAYOUT_DIRECTION_RTL
            textDirection = View.TEXT_DIRECTION_RTL
        }
        root.addView(out)

        listBox = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        root.addView(listBox)

        setContentView(ScrollView(this).apply { addView(root) })
        if (!hasPerm()) requestPermissions(
            arrayOf(Manifest.permission.ACCESS_FINE_LOCATION), 100
        )
    }

    private fun hasPerm() =
        checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION) ==
            PackageManager.PERMISSION_GRANTED

    private fun start() {
        if (!hasPerm()) {
            requestPermissions(arrayOf(Manifest.permission.ACCESS_FINE_LOCATION), 100)
            return
        }
        frozen = false
        freezeBtn.text = "تجميد القراءة"
        last = 0L
        out.text = "جارٍ البحث..."
        lm.registerGnssStatusCallback(gnss, null)
        lm.registerGnssMeasurementsCallback(measCallback, null)
        lm.requestLocationUpdates(LocationManager.GPS_PROVIDER, 1000L, 0f, locListener)
    }

    private fun stop() {
        lm.unregisterGnssStatusCallback(gnss)
        lm.unregisterGnssMeasurementsCallback(measCallback)
        lm.removeUpdates(locListener)
        out.text = "تم الإيقاف"
    }

    override fun onDestroy() {
        stop()
        sm.unregisterListener(this)
        super.onDestroy()
    }
}

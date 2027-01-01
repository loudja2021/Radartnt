package com.loudja2021.radartnt

import android.Manifest
import android.app.Activity
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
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
    private var mslAlt = 0.0
    private var hasMsl = false
    private var acc = 0f
    private var spd = 0f
    private var bearing = 0f
    private var vAcc = 0f
    private var locTime = 0L
    private var heading = 0f
    private var pressure = 0f
    private var last = 0L
    private var frozen = false
    private var sortMode = 0
    private val sortNames = arrayOf("حسب الدولة", "حسب الإشارة", "حسب الارتفاع", "المستعمل أولا")
    private var filterType = -1
    private val filterNames = arrayOf("الكل", "أمريكي", "روسي", "أوروبي", "صيني", "ياباني", "هندي", "أخرى")
    private var filterIndex = 0

    // المفتاح: النوع-الرقم ، القيمة: الإشارة والتردد
    private val measSignals = mutableMapOf<String, DoubleArray>()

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
            hasMsl = Build.VERSION.SDK_INT >= 34 && l.hasMslAltitude()
            mslAlt = if (hasMsl) l.mslAltitudeMeters else alt - 35.0
            acc = if (l.hasAccuracy()) l.accuracy else 0f
            spd = if (l.hasSpeed()) l.speed else 0f
            bearing = if (l.hasBearing()) l.bearing else 0f
            vAcc = if (Build.VERSION.SDK_INT >= 26 && l.hasVerticalAccuracy())
                l.verticalAccuracyMeters else 0f
        }
    }

    private val measCallback = object : GnssMeasurementsEvent.Callback() {
        override fun onGnssMeasurementsReceived(event: GnssMeasurementsEvent) {
            measSignals.clear()
            for (m in event.measurements) {
                if (m.cn0DbHz > 0) {
                    val freqMhz = if (m.hasCarrierFrequencyHz())
                        m.carrierFrequencyHz / 1000000.0 else 0.0
                    measSignals["${m.constellationType}-${m.svid}"] =
                        doubleArrayOf(m.cn0DbHz, freqMhz)
                }
            }
        }
    }

    private fun passFilter(type: Int): Boolean {
        return when (filterType) {
            -1 -> true
            99 -> type != GnssStatus.CONSTELLATION_GPS &&
                    type != GnssStatus.CONSTELLATION_GLONASS &&
                    type != GnssStatus.CONSTELLATION_GALILEO &&
                    type != GnssStatus.CONSTELLATION_BEIDOU &&
                    type != GnssStatus.CONSTELLATION_QZSS &&
                    type != GnssStatus.CONSTELLATION_IRNSS
            else -> type == filterType
        }
    }

    private val gnss = object : GnssStatus.Callback() {
        override fun onSatelliteStatusChanged(s: GnssStatus) {
            if (frozen) return
            val now = System.currentTimeMillis()
            if (now - last < 3000) return
            last = now

            // غير اللي الهاتف يستقبل إشارتهم فعلا
            val received = (0 until s.satelliteCount)
                .filter { s.getCn0DbHz(it) > 0f }

            var used = 0
            val counts = mutableMapOf<Int, Int>()
            val usedCounts = mutableMapOf<Int, Int>()
            val statusKeys = mutableSetOf<String>()
            for (i in received) {
                val type = s.getConstellationType(i)
                statusKeys.add("$type-${s.getSvid(i)}")
                counts[type] = (counts[type] ?: 0) + 1
                if (s.usedInFix(i)) {
                    used++
                    usedCounts[type] = (usedCounts[type] ?: 0) + 1
                }
            }
            val extraKeys = measSignals.keys.filter { it !in statusKeys }

            val cn0s = received.map { s.getCn0DbHz(it) }
            val avgCn0 = if (cn0s.isEmpty()) 0f else cn0s.average().toFloat()
            val maxCn0 = cn0s.maxOrNull() ?: 0f

            var shown = received.filter { passFilter(s.getConstellationType(it)) }
            shown = when (sortMode) {
                1 -> shown.sortedByDescending { s.getCn0DbHz(it) }
                2 -> shown.sortedByDescending { s.getElevationDegrees(it) }
                3 -> shown.sortedWith(
                    compareByDescending<Int> { s.usedInFix(it) }
                        .thenByDescending { s.getCn0DbHz(it) }
                )
                else -> shown.sortedWith(
                    compareBy<Int> { s.getConstellationType(it) }
                        .thenBy { s.getSvid(it) }
                )
            }

            val jsItems = mutableListOf<String>()
            listBox.removeAllViews()
            var lastGroup = -999

            for (i in shown) {
                val type = s.getConstellationType(i)
                val isUsed = s.usedInFix(i)
                val el = s.getElevationDegrees(i)
                val short = SatInfo.short(type, s.getSvid(i))

                if (sortMode == 0 && type != lastGroup) {
                    lastGroup = type
                    listBox.addView(TextView(this@MainActivity).apply {
                        text = "=== ${SatInfo.emoji(type)} ${SatInfo.name(type)} : ${counts[type] ?: 0} ==="
                        setTextColor(Color.YELLOW)
                        textSize = 17f
                        layoutDirection = View.LAYOUT_DIRECTION_RTL
                        textDirection = View.TEXT_DIRECTION_RTL
                        setPadding(0, 16, 0, 4)
                    })
                }

                if ((lat != 0.0 || lon != 0.0) && el > -5f) {
                    val sub = Geo.subPoint(
                        lat, lon, maxOf(el, 0f), s.getAzimuthDegrees(i),
                        SatInfo.altitudeKm(type)
                    )
                    jsItems.add(
                        "[${f(sub.lat, 5)},${f(sub.lon, 5)}," +
                                "'${SatInfo.colorHex(type, s.getSvid(i))}','$short']"
                    )
                }

                val guess = if (type == 0 && s.hasCarrierFrequencyHz(i)) {
                    val mhz = s.getCarrierFrequencyHz(i) / 1000000.0
                    "التردد: ${f(mhz, 2)} MHz (${SatInfo.band(mhz)})\n" +
                            SatInfo.guessByFreq(mhz) + "\n"
                } else if (type == 0) {
                    "التردد: مجهول، لا يمكن التعرف عليها\n"
                } else ""

                val txt = "${SatInfo.emoji(type)} ${SatInfo.name(type)} رقم ${s.getSvid(i)}\n" +
                        "الإشارة: ${s.getCn0DbHz(i).toInt()} (${SatInfo.quality(s.getCn0DbHz(i))})\n" +
                        "الارتفاع: ${el.toInt()} درجة | الاتجاه: ${s.getAzimuthDegrees(i).toInt()} (${SatInfo.dirName(s.getAzimuthDegrees(i))})\n" +
                        guess +
                        if (isUsed) "مستعمل في الموقع\n" else "غير مستعمل\n"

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

            val shownExtra = extraKeys.filter {
                passFilter(it.substringBefore("-").toIntOrNull() ?: 0)
            }
            if (shownExtra.isNotEmpty()) {
                listBox.addView(TextView(this@MainActivity).apply {
                    text = "=== إشارات قياس فقط : ${shownExtra.size} ==="
                    setTextColor(Color.YELLOW)
                    textSize = 17f
                    layoutDirection = View.LAYOUT_DIRECTION_RTL
                    textDirection = View.TEXT_DIRECTION_RTL
                    setPadding(0, 16, 0, 4)
                })
                for (key in shownExtra.sorted()) {
                    val type = key.substringBefore("-").toIntOrNull() ?: 0
                    val svid = key.substringAfter("-").toIntOrNull() ?: 0
                    val sig = measSignals[key] ?: doubleArrayOf(0.0, 0.0)
                    val guess = if (type == 0 && sig[1] > 0)
                        "التردد: ${f(sig[1], 2)} MHz (${SatInfo.band(sig[1])})\n" +
                                SatInfo.guessByFreq(sig[1]) + "\n"
                    else if (type == 0) "التردد: مجهول، لا يمكن التعرف عليها\n"
                    else ""
                    listBox.addView(TextView(this@MainActivity).apply {
                        text = "${SatInfo.emoji(type)} ${SatInfo.name(type)} رقم $svid\n" +
                                "الإشارة: ${sig[0].toInt()} (${SatInfo.quality(sig[0].toFloat())})\n" +
                                "الارتفاع والاتجاه: مجهولان\n" + guess
                        setTextColor(Color.rgb(255, 165, 0))
                        textSize = 15f
                        layoutDirection = View.LAYOUT_DIRECTION_RTL
                        textDirection = View.TEXT_DIRECTION_RTL
                        setPadding(0, 10, 0, 10)
                    })
                }
            }
                        fun cnt(t: Int, label: String) =
                "${SatInfo.emoji(t)} $label: ${counts[t] ?: 0} (مستعمل ${usedCounts[t] ?: 0})"

            val timeTxt = if (locTime > 0)
                SimpleDateFormat("HH:mm:ss", Locale.US).format(Date(locTime)) else "؟"
            val qb = if (lat != 0.0 || lon != 0.0) Geo.qibla(lat, lon) else 0.0 to 0.0
            sky.qiblaAz = qb.first.toFloat()
            val sun = if (lat != 0.0 || lon != 0.0) Geo.sunTimes(lat, lon) else "؟" to "؟"

            val otherCount = counts.entries
                .filter {
                    it.key != GnssStatus.CONSTELLATION_GPS &&
                            it.key != GnssStatus.CONSTELLATION_GLONASS &&
                            it.key != GnssStatus.CONSTELLATION_GALILEO &&
                            it.key != GnssStatus.CONSTELLATION_BEIDOU &&
                            it.key != GnssStatus.CONSTELLATION_QZSS &&
                            it.key != GnssStatus.CONSTELLATION_IRNSS &&
                            it.key != GnssStatus.CONSTELLATION_SBAS
                }.sumOf { it.value }

            out.text = "الإشارات المستقبلة: ${received.size + extraKeys.size} المستعملة: $used قياس فقط: ${extraKeys.size}\n" +
                    cnt(GnssStatus.CONSTELLATION_GPS, "الأمريكي GPS") + "\n" +
                    cnt(GnssStatus.CONSTELLATION_GALILEO, "الأوروبي Galileo") + "\n" +
                    cnt(GnssStatus.CONSTELLATION_GLONASS, "الروسي GLONASS") + "\n" +
                    cnt(GnssStatus.CONSTELLATION_BEIDOU, "الصيني BeiDou") + "\n" +
                    cnt(GnssStatus.CONSTELLATION_IRNSS, "الهندي NavIC") + "\n" +
                    cnt(GnssStatus.CONSTELLATION_QZSS, "الياباني QZSS") + "\n" +
                    cnt(GnssStatus.CONSTELLATION_SBAS, "تصحيح SBAS") + "\n" +
                    "⚪ مجهولة: $otherCount\n" +
                    "متوسط الإشارة: ${f(avgCn0.toDouble(), 1)} | أقوى إشارة: ${maxCn0.toInt()}\n" +
                    "خط العرض: ${f(lat, 6)}\nخط الطول: ${f(lon, 6)}\n" +
                    "بالدرجات والدقائق: ${Geo.dms(lat, lon)}\n" +
                    "UTM: ${Geo.utm(lat, lon)}\n" +
                    "الارتفاع على سطح البحر: ${f(mslAlt, 0)} متر${if (hasMsl) "" else " (تقريبي)"}\n" +
                    "ارتفاع GPS الخام: ${f(alt, 0)} متر | الدقة: ${f(acc.toDouble(), 1)} متر | دقة الارتفاع: ${f(vAcc.toDouble(), 1)} متر\n" +
                    "السرعة: ${f(spd.toDouble(), 1)} متر/ثانية (${f(spd.toDouble() * 3.6, 1)} كم/ساعة)\n" +
                    "اتجاه الحركة: ${bearing.toInt()} درجة (${SatInfo.dirName(bearing)}) | البوصلة: ${heading.toInt()} درجة (${SatInfo.dirName(heading)})\n" +
                    "القبلة: ${qb.first.toInt()} درجة (${SatInfo.dirName(qb.first.toFloat())}) | المسافة لمكة: ${qb.second.toInt()} كم\n" +
                    "الشروق: ${sun.first} | الغروب: ${sun.second}\n" +
                    "الضغط الجوي: ${if (pressure > 0) f(pressure.toDouble(), 1) + " hPa" else "غير متوفر"} | وقت الموقع: $timeTxt\n" +
                    "------------------------------"

            if (pageReady && (lat != 0.0 || lon != 0.0)) {
                val js = "setSats([" + jsItems.joinToString(",") + "]," +
                        f(lat, 6) + "," + f(lon, 6) + ")"
                web.evaluateJavascript(js, null)
            }

            sky.sats = shown.map {
                floatArrayOf(
                    s.getAzimuthDegrees(it), maxOf(s.getElevationDegrees(it), 0f),
                    s.getSvid(it).toFloat(), s.getConstellationType(it).toFloat(),
                    s.getCn0DbHz(it), if (s.usedInFix(it)) 1f else 0f
                )
            }
            sky.invalidate()
        }
    }

    private fun btnRow(
        root: LinearLayout,
        a: Pair<String, (Button) -> Unit>,
        b: Pair<String, (Button) -> Unit>
    ) {
        val row = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        for (item in listOf(a, b)) {
            row.addView(Button(this).apply {
                text = item.first
                layoutParams = LinearLayout.LayoutParams(
                    0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f
                )
                setOnClickListener { item.second(this) }
            })
        }
        root.addView(row)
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

        btnRow(root,
            "بدء المسح" to { start() },
            "إيقاف" to { stop() }
        )

        freezeBtn = Button(this).apply {
            text = "تجميد القراءة"
            setOnClickListener {
                frozen = !frozen
                text = if (frozen) "إلغاء التجميد" else "تجميد القراءة"
            }
        }
        root.addView(freezeBtn)

        btnRow(root,
            "الفرز: حسب الدولة" to {
                sortMode = (sortMode + 1) % sortNames.size
                it.text = "الفرز: " + sortNames[sortMode]
                last = 0L
            },
            "إظهار: الكل" to {
                filterIndex = (filterIndex + 1) % filterNames.size
                filterType = when (filterIndex) {
                    1 -> GnssStatus.CONSTELLATION_GPS
                    2 -> GnssStatus.CONSTELLATION_GLONASS
                    3 -> GnssStatus.CONSTELLATION_GALILEO
                    4 -> GnssStatus.CONSTELLATION_BEIDOU
                    5 -> GnssStatus.CONSTELLATION_QZSS
                    6 -> GnssStatus.CONSTELLATION_IRNSS
                    7 -> 99
                    else -> -1
                }
                it.text = "إظهار: " + filterNames[filterIndex]
                last = 0L
            }
        )

        btnRow(root,
            "توسيط موقعي" to {
                if (pageReady) web.evaluateJavascript("centerMe()", null)
            },
            "نسخ إحداثياتي" to {
                val cm = getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                cm.setPrimaryClip(ClipData.newPlainText("loc", "$lat,$lon"))
                Toast.makeText(this, "تنسخت الإحداثيات", Toast.LENGTH_SHORT).show()
            }
        )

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

        // مفتاح ألوان الخريطة بخط صغير
        root.addView(TextView(this).apply {
            text = "🔴 أمريكي 🟠 أوروبي 🟢 روسي 🔵 صيني 🟡 هندي 🟣 ياباني 🟤 تصحيح ⚪ مجهول"
            textSize = 12f
            setTextColor(Color.WHITE)
            gravity = android.view.Gravity.CENTER
            layoutDirection = View.LAYOUT_DIRECTION_RTL
            textDirection = View.TEXT_DIRECTION_RTL
            setPadding(0, 8, 0, 8)
        })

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

        // خانة التبرع للمطور
        root.addView(TextView(this).apply {
            text = "------------------------------\n💚 تبرع للمطور\nCCP: 6898349/12"
            setTextColor(Color.YELLOW)
            textSize = 17f
            gravity = android.view.Gravity.CENTER
            layoutDirection = View.LAYOUT_DIRECTION_RTL
            textDirection = View.TEXT_DIRECTION_RTL
            setPadding(0, 30, 0, 10)
        })
        root.addView(Button(this).apply {
            text = "نسخ رقم CCP"
            setOnClickListener {
                val cm = getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                cm.setPrimaryClip(ClipData.newPlainText("CCP", "6898349/12"))
                Toast.makeText(this@MainActivity, "تنسخ الرقم", Toast.LENGTH_SHORT).show()
            }
        })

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

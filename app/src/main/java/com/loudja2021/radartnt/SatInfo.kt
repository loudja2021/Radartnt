package com.loudja2021.radartnt

import android.graphics.Color
import android.location.GnssStatus

object SatInfo {

    // مخزون ألوان للمنظومات الجديدة والمجهولة
    private val reserveColors = arrayOf(
        "#ff69b4", // وردي
        "#00e5ff", // سماوي
        "#9e9e9e", // رمادي
        "#c6ff00", // ليموني
        "#7c4dff", // بنفسجي غامق
        "#ff4081", // وردي غامق
        "#64ffda", // فيروزي
        "#ffd740"  // ذهبي فاتح
    )

    fun name(type: Int): String = when (type) {
        GnssStatus.CONSTELLATION_GPS -> "الأمريكي GPS"
        GnssStatus.CONSTELLATION_GLONASS -> "الروسي GLONASS"
        GnssStatus.CONSTELLATION_GALILEO -> "الأوروبي Galileo"
        GnssStatus.CONSTELLATION_BEIDOU -> "الصيني BeiDou"
        GnssStatus.CONSTELLATION_QZSS -> "الياباني QZSS"
        GnssStatus.CONSTELLATION_IRNSS -> "الهندي NavIC"
        GnssStatus.CONSTELLATION_SBAS -> "تصحيح SBAS"
        else -> "مجهول"
    }

    fun emoji(type: Int): String = when (type) {
        GnssStatus.CONSTELLATION_GPS -> "🔴"
        GnssStatus.CONSTELLATION_GALILEO -> "🟠"
        GnssStatus.CONSTELLATION_GLONASS -> "🟢"
        GnssStatus.CONSTELLATION_BEIDOU -> "🔵"
        GnssStatus.CONSTELLATION_IRNSS -> "🟡"
        GnssStatus.CONSTELLATION_QZSS -> "🟣"
        GnssStatus.CONSTELLATION_SBAS -> "🟤"
        else -> "⚪"
    }

    fun short(type: Int, svid: Int): String {
        val letter = when (type) {
            GnssStatus.CONSTELLATION_GPS -> "G"
            GnssStatus.CONSTELLATION_GLONASS -> "R"
            GnssStatus.CONSTELLATION_GALILEO -> "E"
            GnssStatus.CONSTELLATION_BEIDOU -> "C"
            GnssStatus.CONSTELLATION_QZSS -> "J"
            GnssStatus.CONSTELLATION_IRNSS -> "I"
            GnssStatus.CONSTELLATION_SBAS -> "S"
            else -> "?"
        }
        return letter + svid
    }

    fun colorHex(type: Int, svid: Int): String = when (type) {
        GnssStatus.CONSTELLATION_GPS -> "#ff2222"      // 🔴 أمريكي
        GnssStatus.CONSTELLATION_GALILEO -> "#ff8c00"  // 🟠 أوروبي
        GnssStatus.CONSTELLATION_GLONASS -> "#22dd22"  // 🟢 روسي
        GnssStatus.CONSTELLATION_BEIDOU -> "#2266ff"   // 🔵 صيني
        GnssStatus.CONSTELLATION_IRNSS -> "#ffff00"    // 🟡 هندي
        GnssStatus.CONSTELLATION_QZSS -> "#aa44ff"     // 🟣 ياباني
        GnssStatus.CONSTELLATION_SBAS -> "#aa6633"     // 🟤 تصحيح
        else -> reserveColors[Math.abs(svid) % reserveColors.size]
    }

    fun colorHex(type: Int): String = colorHex(type, 0)

    fun colorInt(type: Int, svid: Int): Int = Color.parseColor(colorHex(type, svid))

    fun colorInt(type: Int): Int = colorInt(type, 0)

    fun altitudeKm(type: Int): Double = when (type) {
        GnssStatus.CONSTELLATION_GPS -> 20200.0
        GnssStatus.CONSTELLATION_GLONASS -> 19100.0
        GnssStatus.CONSTELLATION_GALILEO -> 23222.0
        GnssStatus.CONSTELLATION_BEIDOU -> 21500.0
        GnssStatus.CONSTELLATION_QZSS -> 35800.0
        GnssStatus.CONSTELLATION_IRNSS -> 35786.0
        GnssStatus.CONSTELLATION_SBAS -> 35786.0
        else -> 20200.0
    }

    fun band(mhz: Double): String = when {
        mhz in 1560.0..1565.0 -> "B1"
        mhz in 1570.0..1580.0 -> "L1/E1"
        mhz in 1595.0..1610.0 -> "G1"
        mhz in 1170.0..1180.0 -> "L5/E5a"
        mhz in 1200.0..1210.0 -> "E5b/B2"
        mhz in 1220.0..1235.0 -> "L2"
        mhz in 1240.0..1255.0 -> "G2"
        mhz in 1265.0..1280.0 -> "E6/B3"
        mhz in 2485.0..2500.0 -> "S"
        else -> "؟"
    }

    // التعريف الاحتمالي للمجهولة من ترددها
    fun guessByFreq(mhz: Double): String = when {
        mhz in 1560.0..1565.0 -> "يُحتمل أنها صينية BeiDou"
        mhz in 1595.0..1610.0 -> "يُحتمل أنها روسية GLONASS"
        mhz in 1240.0..1255.0 -> "يُحتمل أنها روسية GLONASS"
        mhz in 1220.0..1235.0 -> "يُحتمل أنها أمريكية GPS"
        mhz in 2485.0..2500.0 -> "يُحتمل أنها هندية NavIC"
        mhz in 1570.0..1580.0 -> "يُحتمل أنها أمريكية أو أوروبية أو يابانية"
        mhz in 1170.0..1180.0 -> "يُحتمل أنها أمريكية أو أوروبية أو يابانية أو هندية"
        mhz in 1200.0..1210.0 -> "يُحتمل أنها أوروبية أو صينية"
        mhz in 1265.0..1280.0 -> "يُحتمل أنها أوروبية أو صينية"
        else -> "لا يمكن التعرف عليها من التردد"
    }

    fun quality(cn0: Float): String = when {
        cn0 >= 35 -> "قوية جدا"
        cn0 >= 28 -> "قوية"
        cn0 >= 20 -> "متوسطة"
        cn0 > 0 -> "ضعيفة"
        else -> "منعدمة"
    }

    fun dirName(az: Float): String {
        val dirs = arrayOf(
            "الشمال", "الشمال الشرقي", "الشرق", "الجنوب الشرقي",
            "الجنوب", "الجنوب الغربي", "الغرب", "الشمال الغربي"
        )
        val a = ((az % 360f) + 360f) % 360f
        return dirs[(((a + 22.5f) % 360f) / 45f).toInt()]
    }
}

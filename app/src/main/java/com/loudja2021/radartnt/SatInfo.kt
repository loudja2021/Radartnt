package com.loudja2021.radartnt

import android.graphics.Color
import android.location.GnssStatus

object SatInfo {

    fun name(type: Int): String = when (type) {
        GnssStatus.CONSTELLATION_GPS -> "الأمريكي GPS"
        GnssStatus.CONSTELLATION_GLONASS -> "الروسي GLONASS"
        GnssStatus.CONSTELLATION_GALILEO -> "الأوروبي Galileo"
        GnssStatus.CONSTELLATION_BEIDOU -> "الصيني BeiDou"
        GnssStatus.CONSTELLATION_QZSS -> "الياباني QZSS"
        GnssStatus.CONSTELLATION_IRNSS -> "الهندي IRNSS"
        GnssStatus.CONSTELLATION_SBAS -> "تصحيحي SBAS"
        else -> "أخرى"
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

    fun colorHex(type: Int): String = when (type) {
        GnssStatus.CONSTELLATION_GPS -> "#ff2222"
        GnssStatus.CONSTELLATION_GLONASS -> "#22dd22"
        GnssStatus.CONSTELLATION_GALILEO -> "#ff8c00"
        GnssStatus.CONSTELLATION_BEIDOU -> "#50a0ff"
        GnssStatus.CONSTELLATION_QZSS -> "#ff00ff"
        GnssStatus.CONSTELLATION_IRNSS -> "#00dddd"
        GnssStatus.CONSTELLATION_SBAS -> "#aaaaaa"
        else -> "#ffffff"
    }

    fun colorInt(type: Int): Int = when (type) {
        GnssStatus.CONSTELLATION_GPS -> Color.RED
        GnssStatus.CONSTELLATION_GLONASS -> Color.GREEN
        GnssStatus.CONSTELLATION_GALILEO -> Color.rgb(255, 140, 0)
        GnssStatus.CONSTELLATION_BEIDOU -> Color.rgb(80, 160, 255)
        GnssStatus.CONSTELLATION_QZSS -> Color.MAGENTA
        GnssStatus.CONSTELLATION_IRNSS -> Color.CYAN
        GnssStatus.CONSTELLATION_SBAS -> Color.GRAY
        else -> Color.WHITE
    }

    fun altitudeKm(type: Int): Double = when (type) {
        GnssStatus.CONSTELLATION_GPS -> 20200.0
        GnssStatus.CONSTELLATION_GLONASS -> 19100.0
        GnssStatus.CONSTELLATION_GALILEO -> 23222.0
        GnssStatus.CONSTELLATION_BEIDOU -> 21500.0
        GnssStatus.CONSTELLATION_QZSS -> 36000.0
        GnssStatus.CONSTELLATION_IRNSS -> 35786.0
        GnssStatus.CONSTELLATION_SBAS -> 35786.0
        else -> 20200.0
    }

    fun band(mhz: Double): String = when {
        mhz in 1560.0..1610.0 -> "L1/E1"
        mhz in 1160.0..1190.0 -> "L5/E5"
        mhz in 1215.0..1240.0 -> "L2"
        mhz in 1260.0..1280.0 -> "E6"
        mhz in 1240.0..1260.0 -> "G3"
        else -> "أخرى"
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
        return dirs[(((az + 22.5f) % 360f) / 45f).toInt()]
    }
}

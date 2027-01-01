package com.loudja2021.radartnt

import java.util.Calendar
import java.util.Locale
import java.util.TimeZone
import kotlin.math.*

object Geo {

    const val EARTH_R = 6371.0

    data class SubPoint(
        val lat: Double,
        val lon: Double,
        val groundKm: Double,
        val slantKm: Double
    )

    fun subPoint(lat: Double, lon: Double, elDeg: Float, azDeg: Float, hKm: Double): SubPoint {
        val el = Math.toRadians(elDeg.toDouble())
        val az = Math.toRadians(azDeg.toDouble())
        val slant = sqrt((EARTH_R + hKm).pow(2) - (EARTH_R * cos(el)).pow(2)) - EARTH_R * sin(el)
        val psi = acos(EARTH_R / (EARTH_R + hKm) * cos(el)) - el
        val la1 = Math.toRadians(lat)
        val lo1 = Math.toRadians(lon)
        val la2 = asin(sin(la1) * cos(psi) + cos(la1) * sin(psi) * cos(az))
        val lo2 = lo1 + atan2(
            sin(az) * sin(psi) * cos(la1),
            cos(psi) - sin(la1) * sin(la2)
        )
        val subLat = Math.toDegrees(la2)
        val subLon = ((Math.toDegrees(lo2) + 540.0) % 360.0) - 180.0
        return SubPoint(subLat, subLon, EARTH_R * psi, slant)
    }

    fun distanceKm(lat1: Double, lon1: Double, lat2: Double, lon2: Double): Double {
        val la1 = Math.toRadians(lat1)
        val la2 = Math.toRadians(lat2)
        val dLa = la2 - la1
        val dLo = Math.toRadians(lon2 - lon1)
        val h = sin(dLa / 2).pow(2) + cos(la1) * cos(la2) * sin(dLo / 2).pow(2)
        return EARTH_R * 2 * asin(sqrt(h))
    }

    fun bearingDeg(lat1: Double, lon1: Double, lat2: Double, lon2: Double): Double {
        val la1 = Math.toRadians(lat1)
        val la2 = Math.toRadians(lat2)
        val dLo = Math.toRadians(lon2 - lon1)
        val y = sin(dLo) * cos(la2)
        val x = cos(la1) * sin(la2) - sin(la1) * cos(la2) * cos(dLo)
        return (Math.toDegrees(atan2(y, x)) + 360.0) % 360.0
    }

    fun qibla(lat: Double, lon: Double): Pair<Double, Double> {
        val kaabaLat = 21.4225
        val kaabaLon = 39.8262
        return bearingDeg(lat, lon, kaabaLat, kaabaLon) to
                distanceKm(lat, lon, kaabaLat, kaabaLon)
    }

    private fun dmsOne(value: Double, pos: String, neg: String): String {
        val hemi = if (value >= 0) pos else neg
        val a = abs(value)
        var d = a.toInt()
        val mFull = (a - d) * 60.0
        var m = mFull.toInt()
        var s = (mFull - m) * 60.0
        if (s >= 59.95) { s = 0.0; m++ }
        if (m >= 60) { m = 0; d++ }
        return String.format(Locale.US, "%d° %d' %.1f\" %s", d, m, s, hemi)
    }

    fun dms(lat: Double, lon: Double): String {
        return dmsOne(lat, "N", "S") + " " + dmsOne(lon, "E", "W")
    }

    fun utm(lat: Double, lon: Double): String {
        val a = 6378137.0
        val f = 1.0 / 298.257223563
        val k0 = 0.9996
        val e2 = f * (2 - f)
        val ep2 = e2 / (1 - e2)
        val zone = (((lon + 180) / 6).toInt() + 1).coerceIn(1, 60)
        val lon0 = Math.toRadians((zone - 1) * 6 - 180 + 3.0)
        val la = Math.toRadians(lat)
        val lo = Math.toRadians(lon)
        val sinLa = sin(la)
        val cosLa = cos(la)
        val tanLa = tan(la)
        val n = a / sqrt(1 - e2 * sinLa * sinLa)
        val t = tanLa * tanLa
        val c = ep2 * cosLa * cosLa
        val aa = cosLa * (lo - lon0)
        val m = a * ((1 - e2 / 4 - 3 * e2.pow(2) / 64 - 5 * e2.pow(3) / 256) * la
                - (3 * e2 / 8 + 3 * e2.pow(2) / 32 + 45 * e2.pow(3) / 1024) * sin(2 * la)
                + (15 * e2.pow(2) / 256 + 45 * e2.pow(3) / 1024) * sin(4 * la)
                - (35 * e2.pow(3) / 3072) * sin(6 * la))
        val x = k0 * n * (aa + (1 - t + c) * aa.pow(3) / 6
                + (5 - 18 * t + t * t + 72 * c - 58 * ep2) * aa.pow(5) / 120) + 500000.0
        var y = k0 * (m + n * tanLa * (aa * aa / 2
                + (5 - t + 9 * c + 4 * c * c) * aa.pow(4) / 24
                + (61 - 58 * t + t * t + 600 * c - 330 * ep2) * aa.pow(6) / 720))
        if (lat < 0) y += 10000000.0
        val hemi = if (lat >= 0) "N" else "S"
        return String.format(Locale.US, "%d%s %.0f %.0f", zone, hemi, x, y)
    }

    fun sunTimes(lat: Double, lon: Double): Pair<String, String> {
        val cal = Calendar.getInstance()
        val dayOfYear = cal.get(Calendar.DAY_OF_YEAR)
        val tzHours = TimeZone.getDefault().getOffset(cal.timeInMillis) / 3600000.0
        val gamma = 2 * PI / 365 * (dayOfYear - 1)
        val eqTime = 229.18 * (0.000075 + 0.001868 * cos(gamma) - 0.032077 * sin(gamma)
                - 0.014615 * cos(2 * gamma) - 0.040849 * sin(2 * gamma))
        val decl = 0.006918 - 0.399912 * cos(gamma) + 0.070257 * sin(gamma)
                - 0.006758 * cos(2 * gamma) + 0.000907 * sin(2 * gamma)
                - 0.002697 * cos(3 * gamma) + 0.00148 * sin(3 * gamma)
        val la = Math.toRadians(lat)
        val cosHa = (cos(Math.toRadians(90.833)) / (cos(la) * cos(decl))) - tan(la) * tan(decl)
        if (cosHa < -1 || cosHa > 1) return "؟" to "؟"
        val haDeg = Math.toDegrees(acos(cosHa))
        val sunriseMin = 720 - 4 * (lon + haDeg) - eqTime + tzHours * 60
        val sunsetMin = 720 - 4 * (lon - haDeg) - eqTime + tzHours * 60
        fun fmt(min: Double): String {
            val total = ((min.toInt() % 1440) + 1440) % 1440
            return String.format(Locale.US, "%02d:%02d", total / 60, total % 60)
        }
        return fmt(sunriseMin) to fmt(sunsetMin)
    }
}

package com.kekestudio.kimchi.tools.kskill

import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.math.tan

/** 위도·경도(WGS84) → KATEC(오피넷 주유소 API 좌표). 베셀 타원체 TM, 원점 38°N 128°E, k=0.9999, +400000/+600000 */
object Katec {
    private const val A_W = 6378137.0; private const val F_W = 1 / 298.257223563
    private const val A_B = 6377397.155; private const val F_B = 1 / 299.1528128
    // WGS84 로 가는 7매개변수(-115.80, 474.99, 674.11, 1.16", -2.31", -1.63", 6.43ppm)의 역변환
    private const val DX = -115.80; private const val DY = 474.99; private const val DZ = 674.11
    private val RX = Math.toRadians(1.16 / 3600); private val RY = Math.toRadians(-2.31 / 3600); private val RZ = Math.toRadians(-1.63 / 3600)
    private const val S = 6.43e-6

    fun fromWgs84(lat: Double, lon: Double): Pair<Double, Double> {
        // 1) WGS84 위경도 → 지심 좌표
        val e2w = F_W * (2 - F_W); val p = Math.toRadians(lat); val l = Math.toRadians(lon)
        val n = A_W / sqrt(1 - e2w * sin(p).pow(2))
        val xw = n * cos(p) * cos(l); val yw = n * cos(p) * sin(l); val zw = n * (1 - e2w) * sin(p)
        // 2) 베셀로: Xb = Rᵀ (Xw − T) / (1+s)
        val tx = xw - DX; val ty = yw - DY; val tz = zw - DZ; val k = 1 / (1 + S)
        val xb = k * (tx + RZ * ty - RY * tz); val yb = k * (-RZ * tx + ty + RX * tz); val zb = k * (RY * tx - RX * ty + tz)
        // 3) 지심 → 베셀 위경도
        val e2 = F_B * (2 - F_B); val r = sqrt(xb * xb + yb * yb)
        var phi = atan2(zb, r * (1 - e2))
        repeat(6) { val nn = A_B / sqrt(1 - e2 * sin(phi).pow(2)); phi = atan2(zb + e2 * nn * sin(phi), r) }
        val lam = atan2(yb, xb)
        // 4) TM 투영
        val phi0 = Math.toRadians(38.0); val lam0 = Math.toRadians(128.0); val k0 = 0.9999
        val ep2 = e2 / (1 - e2)
        fun m(f: Double) = A_B * ((1 - e2 / 4 - 3 * e2 * e2 / 64 - 5 * e2.pow(3) / 256) * f - (3 * e2 / 8 + 3 * e2 * e2 / 32 + 45 * e2.pow(3) / 1024) * sin(2 * f) +
            (15 * e2 * e2 / 256 + 45 * e2.pow(3) / 1024) * sin(4 * f) - (35 * e2.pow(3) / 3072) * sin(6 * f))
        val nn = A_B / sqrt(1 - e2 * sin(phi).pow(2)); val t = tan(phi).pow(2); val c = ep2 * cos(phi).pow(2); val a = (lam - lam0) * cos(phi)
        val x = 400000 + k0 * nn * (a + (1 - t + c) * a.pow(3) / 6 + (5 - 18 * t + t * t + 72 * c - 58 * ep2) * a.pow(5) / 120)
        val y = 600000 + k0 * (m(phi) - m(phi0) + nn * tan(phi) * (a * a / 2 + (5 - t + 9 * c + 4 * c * c) * a.pow(4) / 24 + (61 - 58 * t + t * t + 600 * c - 330 * ep2) * a.pow(6) / 720))
        return x to y
    }

    /** KATEC → 위도·경도(WGS84). 오피넷이 주는 주유소 좌표를 지도·길안내에 쓴다 */
    fun toWgs84(x: Double, y: Double): Pair<Double, Double> {
        val e2 = F_B * (2 - F_B); val ep2 = e2 / (1 - e2); val k0 = 0.9999
        val phi0 = Math.toRadians(38.0); val lam0 = Math.toRadians(128.0)
        fun m(f: Double) = A_B * ((1 - e2 / 4 - 3 * e2 * e2 / 64 - 5 * e2.pow(3) / 256) * f - (3 * e2 / 8 + 3 * e2 * e2 / 32 + 45 * e2.pow(3) / 1024) * sin(2 * f) +
            (15 * e2 * e2 / 256 + 45 * e2.pow(3) / 1024) * sin(4 * f) - (35 * e2.pow(3) / 3072) * sin(6 * f))
        // 역 TM: 발점 위도
        val mm = m(phi0) + (y - 600000) / k0
        val mu = mm / (A_B * (1 - e2 / 4 - 3 * e2 * e2 / 64 - 5 * e2.pow(3) / 256))
        val e1 = (1 - sqrt(1 - e2)) / (1 + sqrt(1 - e2))
        val f1 = mu + (3 * e1 / 2 - 27 * e1.pow(3) / 32) * sin(2 * mu) + (21 * e1 * e1 / 16 - 55 * e1.pow(4) / 32) * sin(4 * mu) +
            (151 * e1.pow(3) / 96) * sin(6 * mu) + (1097 * e1.pow(4) / 512) * sin(8 * mu)
        val n1 = A_B / sqrt(1 - e2 * sin(f1).pow(2)); val t1 = tan(f1).pow(2); val c1 = ep2 * cos(f1).pow(2)
        val r1 = A_B * (1 - e2) / (1 - e2 * sin(f1).pow(2)).pow(1.5); val d = (x - 400000) / (n1 * k0)
        val phi = f1 - (n1 * tan(f1) / r1) * (d * d / 2 - (5 + 3 * t1 + 10 * c1 - 4 * c1 * c1 - 9 * ep2) * d.pow(4) / 24 +
            (61 + 90 * t1 + 298 * c1 + 45 * t1 * t1 - 252 * ep2 - 3 * c1 * c1) * d.pow(6) / 720)
        val lam = lam0 + (d - (1 + 2 * t1 + c1) * d.pow(3) / 6 + (5 - 2 * c1 + 28 * t1 - 3 * c1 * c1 + 8 * ep2 + 24 * t1 * t1) * d.pow(5) / 120) / cos(f1)
        // 베셀 위경도 → 지심 → WGS84: Xw = T + (1+s) R Xb
        val n = A_B / sqrt(1 - e2 * sin(phi).pow(2))
        val xb = n * cos(phi) * cos(lam); val yb = n * cos(phi) * sin(lam); val zb = n * (1 - e2) * sin(phi)
        val k = 1 + S
        val xw = DX + k * (xb - RZ * yb + RY * zb); val yw = DY + k * (RZ * xb + yb - RX * zb); val zw = DZ + k * (-RY * xb + RX * yb + zb)
        val e2w = F_W * (2 - F_W); val r = sqrt(xw * xw + yw * yw)
        var p = atan2(zw, r * (1 - e2w))
        repeat(6) { val nn = A_W / sqrt(1 - e2w * sin(p).pow(2)); p = atan2(zw + e2w * nn * sin(p), r) }
        return Math.toDegrees(p) to Math.toDegrees(atan2(yw, xw))
    }

    /** 오피넷 반경 조회 주소에 lat·lng 로 들어온 좌표를 x·y(KATEC)로 바꾼다. 해당 없으면 그대로 */
    fun fixOpinetUrl(url: String): String {
        if (!url.contains("/opinet/around")) return url
        val q = { k: String -> Regex("[?&]$k=([-0-9.]+)").find(url)?.groupValues?.get(1)?.toDoubleOrNull() }
        val lat = q("lat") ?: q("latitude") ?: q("y")?.takeIf { it in 30.0..45.0 } ?: return url
        val lon = q("lng") ?: q("lon") ?: q("longitude") ?: q("x")?.takeIf { it in 120.0..135.0 } ?: return url
        val (x, y) = fromWgs84(lat, lon)
        val rest = url.replace(Regex("([?&])(lat|latitude|lng|lon|longitude|x|y)=[-0-9.]+"), "$1").replace(Regex("[?&]+$"), "").replace(Regex("\\?&+"), "?").replace(Regex("&{2,}"), "&")
        return rest + (if (rest.contains("?")) "&" else "?") + "x=%.1f&y=%.1f".format(java.util.Locale.US, x, y)
    }
}

package com.hourly.widget

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.location.Location
import android.location.LocationManager
import android.os.Build
import android.os.CancellationSignal
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.time.LocalDateTime
import java.util.Locale
import kotlin.coroutines.resume

const val SITE = "https://victorhorta.github.io/hourly-weather/"

class Forecast(
    val time: List<LocalDateTime>, val temp: List<Double>, val rain: List<Int>,
    val code: List<Int>, val isDay: List<Boolean>, val place: String, val updated: Long
)

object Store {
    private fun prefs(c: Context) = c.getSharedPreferences("hourly", Context.MODE_PRIVATE)

    fun save(c: Context, json: String, place: String, lat: Double, lon: Double) = prefs(c).edit()
        .putString("json", json).putString("place", place).putLong("ts", System.currentTimeMillis())
        .putString("lat", lat.toString()).putString("lon", lon.toString()).apply()

    fun lastCoords(c: Context): Pair<Double, Double>? {
        val p = prefs(c); val la = p.getString("lat", null)?.toDoubleOrNull(); val lo = p.getString("lon", null)?.toDoubleOrNull()
        return if (la != null && lo != null) la to lo else null
    }

    fun load(c: Context): Forecast? {
      val p = prefs(c)
      val raw = p.getString("json", null) ?: return null
      return try {
        val h = JSONObject(raw).getJSONObject("hourly")
        val t = h.getJSONArray("time"); val n = t.length()
        val tp = h.getJSONArray("temperature_2m"); val pr = h.getJSONArray("precipitation_probability")
        val wc = h.getJSONArray("weather_code"); val dy = h.getJSONArray("is_day")
        Forecast(
            (0 until n).map { LocalDateTime.parse(t.getString(it)) },
            (0 until n).map { tp.optDouble(it, 0.0) },
            (0 until n).map { pr.optInt(it, 0) },
            (0 until n).map { wc.optInt(it, 0) },
            (0 until n).map { dy.optInt(it, 1) == 1 },
            p.getString("place", "") ?: "", p.getLong("ts", 0)
        )
      } catch (e: Exception) { null }
    }
}

object Net {
    private fun get(url: String): String {
        val c = URL(url).openConnection() as HttpURLConnection
        c.connectTimeout = 15000; c.readTimeout = 15000
        c.setRequestProperty("User-Agent", "HourlyWeatherWidget/1.0")
        try { return c.inputStream.bufferedReader().readText() } finally { c.disconnect() }
    }

    suspend fun refresh(ctx: Context): Boolean = withContext(Dispatchers.IO) {
        val loc = Loc.current(ctx)
        val (lat, lon) = if (loc != null) loc.latitude to loc.longitude else Store.lastCoords(ctx) ?: return@withContext false
        val la = String.format(Locale.US, "%.5f", lat); val lo = String.format(Locale.US, "%.5f", lon)
        val json = get("https://api.open-meteo.com/v1/forecast?latitude=$la&longitude=$lo" +
            "&hourly=temperature_2m,precipitation_probability,weather_code,is_day&timezone=auto&forecast_days=3")
        JSONObject(json).getJSONObject("hourly") // validate
        var place = ""
        try {
            val a = JSONObject(get("https://nominatim.openstreetmap.org/reverse?format=json&zoom=17&lat=$la&lon=$lo"))
                .optJSONObject("address") ?: JSONObject()
            val near = listOf("neighbourhood", "quarter", "suburb", "city_district", "hamlet", "road").map { a.optString(it) }.firstOrNull { it.isNotEmpty() } ?: ""
            val city = listOf("city", "town", "village", "municipality", "county").map { a.optString(it) }.firstOrNull { it.isNotEmpty() } ?: ""
            place = listOf(near, city).filter { it.isNotEmpty() }.distinct().joinToString(", ")
        } catch (e: Exception) { }
        Store.save(ctx, json, place, lat, lon)
        true
    }
}

object Loc {
    fun granted(c: Context) =
        c.checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED ||
        c.checkSelfPermission(Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED

    @SuppressLint("MissingPermission")
    suspend fun current(c: Context): Location? {
        if (!granted(c)) return null
        val lm = c.getSystemService(LocationManager::class.java) ?: return null
        val providers = try { lm.getProviders(true) } catch (e: Exception) { emptyList<String>() }
        val last = providers.mapNotNull { try { lm.getLastKnownLocation(it) } catch (e: Exception) { null } }.maxByOrNull { it.time }
        if (last != null && System.currentTimeMillis() - last.time < 15 * 60_000) return last
        if (Build.VERSION.SDK_INT >= 30) {
            val prov = when {
                LocationManager.NETWORK_PROVIDER in providers -> LocationManager.NETWORK_PROVIDER
                LocationManager.GPS_PROVIDER in providers -> LocationManager.GPS_PROVIDER
                else -> return last
            }
            val fresh = try {
                withTimeoutOrNull(20_000) {
                    suspendCancellableCoroutine<Location?> { cont ->
                        val cs = CancellationSignal()
                        cont.invokeOnCancellation { cs.cancel() }
                        lm.getCurrentLocation(prov, cs, c.mainExecutor) { if (cont.isActive) cont.resume(it) }
                    }
                }
            } catch (e: Exception) { null }
            return fresh ?: last
        }
        return last
    }
}

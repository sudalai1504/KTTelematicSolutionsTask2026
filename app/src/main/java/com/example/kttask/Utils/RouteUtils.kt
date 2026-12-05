package com.example.kttask.Utils

import android.location.Location
import android.util.Log
import com.example.kttask.Modelclass.LocationModel
import com.google.android.gms.maps.model.LatLng
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.util.Locale

object RouteUtils {

    private const val API_KEY = "AIzaSyCfQXdehEqZ4E_e3WZ1CfyNyA8-W2ZnaRk"

    fun removeSpikes(points: List<LocationModel>): List<LocationModel> {
        if (points.size < 3) return points

        val filtered = mutableListOf<LocationModel>()
        filtered.add(points[0])

        var i = 1
        while (i < points.size - 1) {
            val prev = filtered.last()
            val curr = points[i]
            val next = points[i + 1]

            val distPrevCurr = FloatArray(1)
            Location.distanceBetween(prev.latitude, prev.longitude, curr.latitude, curr.longitude, distPrevCurr)

            val distCurrNext = FloatArray(1)
            Location.distanceBetween(curr.latitude, curr.longitude, next.latitude, next.longitude, distCurrNext)

            val distPrevNext = FloatArray(1)
            Location.distanceBetween(prev.latitude, prev.longitude, next.latitude, next.longitude, distPrevNext)

            val pathSum = distPrevCurr[0] + distCurrNext[0]
            val directDist = distPrevNext[0]


            if (pathSum > directDist + 20f && directDist < pathSum * 0.6f) {
                Log.d("RouteUtils", "Removing GPS spike/hook point at: ${curr.latitude}, ${curr.longitude}")
                i++
                continue
            }

            filtered.add(curr)
            i++
        }

        filtered.add(points.last())
        return filtered
    }

    fun filterPoints(points: List<LocationModel>): List<LocationModel> {
        if (points.size < 2) return points

        val deSpiked = removeSpikes(points)
        val filtered = mutableListOf<LocationModel>()
        filtered.add(deSpiked.first())

        for (i in 1 until deSpiked.size) {
            val prev = filtered.last()
            val curr = deSpiked[i]

            val dist = FloatArray(1)
            Location.distanceBetween(prev.latitude, prev.longitude, curr.latitude, curr.longitude, dist)

            if (dist[0] < 6f) continue

            filtered.add(curr)
        }

        return filtered
    }

    suspend fun snapToRoads(latLngList: List<LatLng>): List<LatLng> = withContext(Dispatchers.IO) {
        if (latLngList.size < 2) return@withContext latLngList

        try {
            val pathString = latLngList.joinToString("|") {
                String.format(Locale.US, "%.6f,%.6f", it.latitude, it.longitude)
            }

            val urlString = "https://roads.googleapis.com/v1/snapToRoads?interpolate=true&path=$pathString&key=$API_KEY"
            val url = URL(urlString)
            val connection = url.openConnection() as HttpURLConnection
            connection.requestMethod = "GET"
            connection.connectTimeout = 5000
            connection.readTimeout = 5000

            val responseCode = connection.responseCode
            val inputStream = if (responseCode == HttpURLConnection.HTTP_OK) {
                connection.inputStream
            } else {
                connection.errorStream
            }

            val text = inputStream?.bufferedReader()?.use { it.readText() } ?: ""
            Log.d("SNAP", "Roads API Response (code $responseCode): ${text.take(300)}")

            if (responseCode == HttpURLConnection.HTTP_OK && text.isNotEmpty()) {
                val json = JSONObject(text)
                if (json.has("snappedPoints")) {
                    val snappedArray = json.getJSONArray("snappedPoints")
                    val resultList = mutableListOf<LatLng>()
                    for (i in 0 until snappedArray.length()) {
                        val obj = snappedArray.getJSONObject(i)
                        val loc = obj.getJSONObject("location")
                        val lat = loc.getDouble("latitude")
                        val lng = loc.getDouble("longitude")
                        resultList.add(LatLng(lat, lng))
                    }
                    if (resultList.isNotEmpty()) {
                        return@withContext resultList
                    }
                }
            }
        } catch (e: Exception) {
            Log.e("SNAP", "Google Roads API call error: ${e.message}", e)
        }

        return@withContext fallbackSmoothRoads(latLngList)
    }

    private fun fallbackSmoothRoads(latLngList: List<LatLng>, stepsPerSegment: Int = 12): List<LatLng> {
        if (latLngList.size < 2) return latLngList
        if (latLngList.size == 2) return interpolateSegment(latLngList[0], latLngList[1], stepsPerSegment)

        val smoothList = mutableListOf<LatLng>()
        val ext = mutableListOf<LatLng>()
        ext.add(latLngList.first())
        ext.addAll(latLngList)
        ext.add(latLngList.last())

        for (i in 0 until ext.size - 3) {
            val p0 = ext[i]
            val p1 = ext[i + 1]
            val p2 = ext[i + 2]
            val p3 = ext[i + 3]

            for (step in 0 until stepsPerSegment) {
                val t = step.toFloat() / stepsPerSegment
                val t2 = t * t
                val t3 = t2 * t

                val lat = 0.5f * ((2 * p1.latitude) +
                        (-p0.latitude + p2.latitude) * t +
                        (2 * p0.latitude - 5 * p1.latitude + 4 * p2.latitude - p3.latitude) * t2 +
                        (-p0.latitude + 3 * p1.latitude - 3 * p2.latitude + p3.latitude) * t3)

                val lng = 0.5f * ((2 * p0.longitude) +
                        (-p0.longitude + p2.longitude) * t +
                        (2 * p0.longitude - 5 * p1.longitude + 4 * p2.longitude - p3.longitude) * t2 +
                        (-p0.longitude + 3 * p1.longitude - 3 * p2.longitude + p3.longitude) * t3)

                smoothList.add(LatLng(lat, lng))
            }
        }
        smoothList.add(latLngList.last())
        return smoothList
    }

    private fun interpolateSegment(start: LatLng, end: LatLng, steps: Int): List<LatLng> {
        val list = mutableListOf<LatLng>()
        for (i in 0..steps) {
            val fraction = i.toFloat() / steps
            val lat = start.latitude + (end.latitude - start.latitude) * fraction
            val lng = start.longitude + (end.longitude - start.longitude) * fraction
            list.add(LatLng(lat, lng))
        }
        return list
    }
}

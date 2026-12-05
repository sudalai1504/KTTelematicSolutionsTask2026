package com.example.kttask.Service

import android.Manifest
import android.annotation.SuppressLint
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.location.Geocoder
import android.location.Location
import android.os.Build
import android.os.IBinder
import android.os.Looper
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.example.kttask.Modelclass.AppDatabase
import com.example.kttask.Modelclass.LocationEntity
import com.example.kttask.R
import com.google.android.gms.location.FusedLocationProviderClient
import com.google.android.gms.location.LocationCallback
import com.google.android.gms.location.LocationRequest
import com.google.android.gms.location.LocationResult
import com.google.android.gms.location.LocationServices
import com.google.android.gms.location.Priority
import com.google.android.gms.tasks.CancellationTokenSource
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class LocationService : Service() {

    private val serviceScope = CoroutineScope(Dispatchers.IO + SupervisorJob())
    private lateinit var fusedLocationClient: FusedLocationProviderClient
    private var locationCallback: LocationCallback? = null
    private val dbMutex = Mutex()
    private var started = false

    companion object {
        private const val TAG = "LocationService"
        private const val CHANNEL_ID = "location_tracker_channel"
        private const val NOTIFICATION_ID = 1001

        private const val LOCATION_INTERVAL = 15 * 60 * 1000L
        private const val MIN_SAVE_GAP_MS = 14 * 60 * 1000L
        private const val MAX_ACCURACY_METERS = 500f
    }

    override fun onCreate() {
        super.onCreate()
        fusedLocationClient = LocationServices.getFusedLocationProviderClient(this)
        createNotificationChannel()

        val notification = createNotification("Tracking location every 15 minutes")
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            try {
                startForeground(
                    NOTIFICATION_ID,
                    notification,
                    ServiceInfo.FOREGROUND_SERVICE_TYPE_LOCATION
                )
            } catch (e: Exception) {
                Log.e(TAG, "Error starting foreground service with type", e)
                try {
                    startForeground(NOTIFICATION_ID, notification)
                } catch (ex: Exception) {
                    Log.e(TAG, "Error starting basic foreground service", ex)
                }
            }
        } else {
            startForeground(NOTIFICATION_ID, notification)
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (!started) {
            started = true
            setupLocationUpdates()
        }
        return START_STICKY
    }

    @SuppressLint("MissingPermission")
    private fun setupLocationUpdates() {
        val finePermission = ContextCompat.checkSelfPermission(this, Manifest.permission.ACCESS_FINE_LOCATION)
        val coarsePermission = ContextCompat.checkSelfPermission(this, Manifest.permission.ACCESS_COARSE_LOCATION)

        if (finePermission != PackageManager.PERMISSION_GRANTED && coarsePermission != PackageManager.PERMISSION_GRANTED) {
            Log.e(TAG, "Location permissions not granted in service")
            return
        }

        val request = LocationRequest.Builder(
            Priority.PRIORITY_HIGH_ACCURACY,
            LOCATION_INTERVAL
        )
            .setMinUpdateIntervalMillis(LOCATION_INTERVAL)
            .setMinUpdateDistanceMeters(0f)
            .setWaitForAccurateLocation(false)
            .build()

        locationCallback = object : LocationCallback() {
            override fun onLocationResult(result: LocationResult) {
                for (location in result.locations) {
                    saveLocationToDatabase(location)
                }
            }
        }

        try {
            fusedLocationClient.requestLocationUpdates(
                request,
                locationCallback!!,
                Looper.getMainLooper()
            )
            fetchCurrentLocation()
        } catch (e: Exception) {
            Log.e(TAG, "Error requesting location updates", e)
        }
    }

    @SuppressLint("MissingPermission")
    private fun fetchCurrentLocation() {
        try {
            fusedLocationClient.lastLocation.addOnSuccessListener { location ->
                location?.let(::saveLocationToDatabase)
            }

            val cts = CancellationTokenSource()
            fusedLocationClient.getCurrentLocation(Priority.PRIORITY_HIGH_ACCURACY, cts.token)
                .addOnSuccessListener { location ->
                    location?.let(::saveLocationToDatabase)
                }
        } catch (e: Exception) {
            Log.e(TAG, "Error fetching current location", e)
        }
    }

    private fun saveLocationToDatabase(location: Location) {
        serviceScope.launch {
            if (location.hasAccuracy() && location.accuracy > MAX_ACCURACY_METERS) {
                Log.d(TAG, "Skipping low accuracy fix: ${location.accuracy}m")
                return@launch
            }

            val timestamp = if (location.time > 0) location.time else System.currentTimeMillis()

            val email = getSharedPreferences("session", Context.MODE_PRIVATE)
                .getString("email", "user@gmail.com") ?: "user@gmail.com"


            val address = getAddress(location.latitude, location.longitude)
            val timeStr = SimpleDateFormat("hh:mm a", Locale.getDefault()).format(Date(timestamp))

            dbMutex.withLock {
                val dao = AppDatabase.get(applicationContext).locationDao()
                val lastSaved = dao.getLastSavedLocation(email)

                if (lastSaved != null &&
                    kotlin.math.abs(timestamp - lastSaved.timestamp) < MIN_SAVE_GAP_MS
                ) return@withLock

                dao.insert(
                    LocationEntity(
                        userEmail = email,
                        time = timeStr,
                        address = address,
                        latitude = location.latitude,
                        longitude = location.longitude,
                        timestamp = timestamp
                    )
                )
                Log.d(TAG, "Saved: $address at $timeStr")
            }
        }
    }

    private suspend fun getAddress(lat: Double, lng: Double): String =
        withContext(Dispatchers.IO) {
            val fallback = String.format(Locale.getDefault(), "Lat: %.4f, Lng: %.4f", lat, lng)
            try {
                withTimeoutOrNull(3000L) {
                    @Suppress("DEPRECATION")
                    val a = Geocoder(this@LocationService, Locale.getDefault())
                        .getFromLocation(lat, lng, 1)?.firstOrNull()
                    if (a != null) {
                        val sub = a.subLocality ?: a.locality ?: a.adminArea
                        val loc = a.locality ?: a.adminArea
                        val parts = listOfNotNull(sub, loc.takeIf { it != sub }).filter { it.isNotEmpty() }

                        if (parts.isNotEmpty()) parts.joinToString(", ")
                        else a.getAddressLine(0) ?: fallback
                    } else fallback
                } ?: fallback
            } catch (e: Exception) {
                fallback
            }
        }

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID, "Location Tracking Service", NotificationManager.IMPORTANCE_LOW
            ).apply { description = "Tracks location periodically in background" }
            getSystemService(NotificationManager::class.java).createNotificationChannel(channel)
        }
    }

    private fun createNotification(text: String): Notification =
        NotificationCompat.Builder(this, CHANNEL_ID)
            .setContentTitle("Location Tracker Active")
            .setContentText(text)
            .setSmallIcon(R.drawable.ic_pin)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setOngoing(true)
            .build()

    override fun onDestroy() {
        locationCallback?.let { fusedLocationClient.removeLocationUpdates(it) }
        serviceScope.cancel()
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null
}
package com.example.kttask.Activity

import android.graphics.Color
import android.os.Bundle
import android.view.View
import android.widget.ImageView
import androidx.activity.enableEdgeToEdge
import androidx.appcompat.app.AppCompatActivity
import androidx.appcompat.widget.AppCompatButton
import androidx.core.content.ContextCompat
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.lifecycle.lifecycleScope
import com.example.kttask.Modelclass.AppDatabase
import com.example.kttask.Modelclass.LocationModel
import com.example.kttask.R
import com.google.android.gms.maps.CameraUpdateFactory
import com.google.android.gms.maps.GoogleMap
import com.google.android.gms.maps.OnMapReadyCallback
import com.google.android.gms.maps.SupportMapFragment
import com.google.android.gms.maps.model.BitmapDescriptorFactory
import com.google.android.gms.maps.model.LatLng
import com.google.android.gms.maps.model.LatLngBounds
import com.google.android.gms.maps.model.Marker
import com.google.android.gms.maps.model.MarkerOptions
import com.google.android.gms.maps.model.PolylineOptions
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.firstOrNull
import kotlinx.coroutines.launch

class LocationPlaybackActivity : AppCompatActivity(), OnMapReadyCallback {

    private lateinit var btnBack: ImageView
    private lateinit var btnPlayback: AppCompatButton
    private var googleMap: GoogleMap? = null

    private var playbackJob: Job? = null
    private var isPlaying = false
    private var movingMarker: Marker? = null

    private val routePoints = mutableListOf<LocationModel>()

    private val defaultRoute = listOf(
        LocationModel("09:00 AM", "Airport", 9.8340, 78.0930),
        LocationModel("09:15 AM", "Mattuthavani", 9.9252, 78.1198),
        LocationModel("09:30 AM", "Anna Nagar", 9.9265, 78.1340),
        LocationModel("09:45 AM", "Sellur", 9.9390, 78.1240)
    )

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContentView(R.layout.activity_location_playback)

        setupWindowInsets()
        initViews()
        setupMapFragment()
    }

    private fun setupWindowInsets() {
        val topBar = findViewById<View>(R.id.topBar)
        val bottomContainer = findViewById<View>(R.id.bottomContainer)

        val initialTopPadding = topBar.paddingTop
        val initialBottomPadding = bottomContainer.paddingBottom

        ViewCompat.setOnApplyWindowInsetsListener(findViewById(R.id.mainLayout)) { _, insets ->
            val systemBars = insets.getInsets(WindowInsetsCompat.Type.systemBars())

            topBar.setPadding(
                topBar.paddingLeft,
                initialTopPadding + systemBars.top,
                topBar.paddingRight,
                topBar.paddingBottom
            )

            bottomContainer.setPadding(
                bottomContainer.paddingLeft,
                bottomContainer.paddingTop,
                bottomContainer.paddingRight,
                initialBottomPadding + systemBars.bottom
            )

            insets
        }
    }

    private fun initViews() {
        btnBack = findViewById(R.id.btnBack)
        btnPlayback = findViewById(R.id.btnPlayback)

        btnBack.setOnClickListener {
            finish()
        }

        btnPlayback.setOnClickListener {
            togglePlayback()
        }
    }

    private fun setupMapFragment() {
        val mapFragment = supportFragmentManager.findFragmentById(R.id.mapFragment) as? SupportMapFragment
        mapFragment?.getMapAsync(this)
    }

    override fun onMapReady(map: GoogleMap) {
        googleMap = map
        googleMap?.uiSettings?.isZoomControlsEnabled = true

        loadRouteAndDraw()
    }

    private fun loadRouteAndDraw() {
        lifecycleScope.launch {
            val sharedPref = getSharedPreferences("session", MODE_PRIVATE)
            val email = sharedPref.getString("email", "user@gmail.com") ?: "user@gmail.com"

            val savedEntities = AppDatabase.get(this@LocationPlaybackActivity)
                .locationDao()
                .getLocationsForUser(email)
                .firstOrNull()

            routePoints.clear()
            if (!savedEntities.isNullOrEmpty()) {
                // Reverse list to display in chronological sequence (oldest -> newest)
                val sortedList = savedEntities.reversed().map {
                    LocationModel(it.time, it.address, it.latitude, it.longitude)
                }
                routePoints.addAll(sortedList)
            } else {
                routePoints.addAll(defaultRoute)
            }

            drawRouteOnMap()
        }
    }

    private fun drawRouteOnMap() {
        val map = googleMap ?: return
        if (routePoints.isEmpty()) return

        map.clear()

        val latLngList = routePoints.map { LatLng(it.latitude, it.longitude) }


        val polylineOptions = PolylineOptions()
            .addAll(latLngList)
            .color(Color.parseColor("#6539E8"))
            .width(12f)
            .geodesic(true)

        map.addPolyline(polylineOptions)
        val boundsBuilder = LatLngBounds.Builder()

        latLngList.forEachIndexed { index, latLng ->
            boundsBuilder.include(latLng)
            val location = routePoints[index]

            if (index == 0) {
                map.addMarker(
                    MarkerOptions()
                        .position(latLng)
                        .title("Start: ${location.address}")
                        .icon(BitmapDescriptorFactory.defaultMarker(BitmapDescriptorFactory.HUE_GREEN))
                )
            } else if (index == latLngList.size - 1) {
                // End Point (Red marker)
                map.addMarker(
                    MarkerOptions()
                        .position(latLng)
                        .title("End: ${location.address}")
                        .icon(BitmapDescriptorFactory.defaultMarker(BitmapDescriptorFactory.HUE_RED))
                )
            } else {

                map.addMarker(
                    MarkerOptions()
                        .position(latLng)
                        .title(location.address)
                        .snippet(location.time)
                        .icon(BitmapDescriptorFactory.defaultMarker(270f))
                )
            }
        }

        if (latLngList.size == 1) {
            val firstLatLng = latLngList.first()
            map.animateCamera(CameraUpdateFactory.newLatLngZoom(firstLatLng, 15f))
        } else {
            try {
                val bounds = boundsBuilder.build()
                map.animateCamera(CameraUpdateFactory.newLatLngBounds(bounds, 120))
            } catch (e: Exception) {
                val firstLatLng = latLngList.first()
                map.animateCamera(CameraUpdateFactory.newLatLngZoom(firstLatLng, 15f))
            }
        }


        movingMarker = map.addMarker(
            MarkerOptions()
                .position(latLngList.first())
                .title("Current Position")
                .icon(BitmapDescriptorFactory.defaultMarker(BitmapDescriptorFactory.HUE_AZURE))
        )
    }

    private fun togglePlayback() {
        if (isPlaying) {
            pausePlayback()
        } else {
            startPlayback()
        }
    }

    private fun startPlayback() {
        if (routePoints.size < 2) return

        isPlaying = true
        btnPlayback.text = "Pause"
        btnPlayback.setCompoundDrawablesWithIntrinsicBounds(R.drawable.ic_pause, 0, 0, 0)

        playbackJob = lifecycleScope.launch {
            val map = googleMap ?: return@launch
            val points = routePoints.map { LatLng(it.latitude, it.longitude) }

            for (i in 0 until points.size - 1) {
                val start = points[i]
                val end = points[i + 1]


                val steps = 30
                for (step in 0..steps) {
                    if (!isPlaying) return@launch

                    val fraction = step.toFloat() / steps
                    val currentLat = start.latitude + (end.latitude - start.latitude) * fraction
                    val currentLng = start.longitude + (end.longitude - start.longitude) * fraction
                    val currentPos = LatLng(currentLat, currentLng)

                    movingMarker?.position = currentPos
                    val currentZoom = map.cameraPosition.zoom
                    val zoomToUse = if (currentZoom < 13f) 15f else currentZoom
                    map.animateCamera(CameraUpdateFactory.newLatLngZoom(currentPos, zoomToUse))

                    delay(40)
                }
            }

            // Playback completed
            isPlaying = false
            btnPlayback.text = "Playback"
            btnPlayback.setCompoundDrawablesWithIntrinsicBounds(R.drawable.ic_play, 0, 0, 0)
        }
    }

    private fun pausePlayback() {
        isPlaying = false
        playbackJob?.cancel()
        btnPlayback.text = "Playback"
        btnPlayback.setCompoundDrawablesWithIntrinsicBounds(R.drawable.ic_play, 0, 0, 0)
    }

    override fun onDestroy() {
        super.onDestroy()
        playbackJob?.cancel()
    }
}

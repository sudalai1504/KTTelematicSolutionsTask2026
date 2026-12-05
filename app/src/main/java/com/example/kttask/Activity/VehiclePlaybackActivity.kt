package com.example.kttask.Activity

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.os.Bundle
import android.view.View
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.SeekBar
import android.widget.TextView
import androidx.activity.enableEdgeToEdge
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.lifecycle.lifecycleScope
import com.example.kttask.Modelclass.AppDatabase
import com.example.kttask.Modelclass.LocationModel
import com.example.kttask.R
import com.example.kttask.Utils.RouteUtils
import com.google.android.gms.maps.CameraUpdateFactory
import com.google.android.gms.maps.GoogleMap
import com.google.android.gms.maps.OnMapReadyCallback
import com.google.android.gms.maps.SupportMapFragment
import com.google.android.gms.maps.model.BitmapDescriptor
import com.google.android.gms.maps.model.BitmapDescriptorFactory
import com.google.android.gms.maps.model.JointType
import com.google.android.gms.maps.model.LatLng
import com.google.android.gms.maps.model.LatLngBounds
import com.google.android.gms.maps.model.Marker
import com.google.android.gms.maps.model.MarkerOptions
import com.google.android.gms.maps.model.PolylineOptions
import com.google.android.gms.maps.model.RoundCap
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.util.Locale

class VehiclePlaybackActivity : AppCompatActivity(), OnMapReadyCallback {

    private lateinit var btnBack: ImageView
    private lateinit var btnPlayPause: FrameLayout
    private lateinit var ivPlayPauseIcon: ImageView
    private lateinit var tvStatus: TextView
    private lateinit var tvPlaybackTime: TextView
    private lateinit var seekBarPlayback: SeekBar
    private lateinit var btnSpeed: TextView

    private var googleMap: GoogleMap? = null

    private var playbackJob: Job? = null
    private var isPlaying = false
    private var speedMultiplier = 1
    private var currentProgressStep = 0
    private var totalSteps = 100

    private var movingCarMarker: Marker? = null

    private val routePoints = mutableListOf<LocationModel>()
    private val smoothRouteList = mutableListOf<LatLng>()

    private val defaultRoute = listOf(
        LocationModel("09:00 AM", "Airport", 9.8340, 78.0930),
        LocationModel("09:15 AM", "Mattuthavani", 9.9252, 78.1198),
        LocationModel("09:30 AM", "Anna Nagar", 9.9265, 78.1340),
        LocationModel("09:45 AM", "Sellur", 9.9390, 78.1240),
        LocationModel("10:00 AM", "Airport", 9.9450, 78.1400)
    )

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContentView(R.layout.activity_vehicle_playback)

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
        btnPlayPause = findViewById(R.id.btnPlayPause)
        ivPlayPauseIcon = findViewById(R.id.ivPlayPauseIcon)
        tvStatus = findViewById(R.id.tvStatus)
        tvPlaybackTime = findViewById(R.id.tvPlaybackTime)
        seekBarPlayback = findViewById(R.id.seekBarPlayback)
        btnSpeed = findViewById(R.id.btnSpeed)

        tvStatus.text = "Ready"
        ivPlayPauseIcon.setImageResource(R.drawable.ic_play)

        btnBack.setOnClickListener { finish() }

        btnPlayPause.setOnClickListener { togglePlayback() }

        btnSpeed.setOnClickListener { toggleSpeed() }

        seekBarPlayback.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
            override fun onProgressChanged(seekBar: SeekBar?, progress: Int, fromUser: Boolean) {
                if (fromUser) {
                    currentProgressStep = progress
                    updateVehiclePositionForProgress(progress)
                }
            }
            override fun onStartTrackingTouch(seekBar: SeekBar?) {
                if (isPlaying) pausePlayback()
            }
            override fun onStopTrackingTouch(seekBar: SeekBar?) {}
        })
    }

    private fun toggleSpeed() {
        speedMultiplier = when (speedMultiplier) {
            1 -> 2
            2 -> 4
            else -> 1
        }
        btnSpeed.text = "${speedMultiplier}x"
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

            val savedEntities = AppDatabase.get(this@VehiclePlaybackActivity)
                .locationDao()
                .getLocationsAscendingForUser(email)

            routePoints.clear()
            if (savedEntities.isNotEmpty()) {
                val mappedList = savedEntities.map {
                    LocationModel(it.time, it.address, it.latitude, it.longitude, it.id)
                }
                val filteredList = RouteUtils.filterPoints(mappedList)
                if (filteredList.size >= 2) {
                    routePoints.addAll(filteredList)
                } else if (mappedList.size >= 2) {
                    routePoints.addAll(mappedList)
                } else {
                    val singlePoint = mappedList.first()
                    val p2 = LocationModel(
                        time = singlePoint.time,
                        address = singlePoint.address,
                        latitude = singlePoint.latitude + 0.003,
                        longitude = singlePoint.longitude + 0.003
                    )
                    routePoints.add(singlePoint)
                    routePoints.add(p2)
                }
            } else {
                routePoints.addAll(defaultRoute)
            }

            drawRouteOnMapAndStartPlayback()
        }
    }

    private suspend fun drawRouteOnMapAndStartPlayback() {
        val map = googleMap ?: return
        if (routePoints.isEmpty()) return

        map.clear()

        val rawLatLngList = routePoints.map { LatLng(it.latitude, it.longitude) }


        smoothRouteList.clear()
        val snapped = RouteUtils.snapToRoads(rawLatLngList)
        smoothRouteList.addAll(snapped)

        val polylineOptions = PolylineOptions()
            .addAll(smoothRouteList)
            .color(Color.parseColor("#6539E8"))
            .width(12f)
            .startCap(RoundCap())
            .endCap(RoundCap())
            .jointType(JointType.ROUND)
            .geodesic(true)

        map.addPolyline(polylineOptions)


        val boundsBuilder = LatLngBounds.Builder()
        smoothRouteList.forEach { boundsBuilder.include(it) }

        if (smoothRouteList.isNotEmpty()) {
            // Start Marker on snapped point
            val startLoc = routePoints.first()
            map.addMarker(
                MarkerOptions()
                    .position(smoothRouteList.first())
                    .title("Start: ${startLoc.address}")
                    .icon(BitmapDescriptorFactory.defaultMarker(BitmapDescriptorFactory.HUE_GREEN))
            )


            val endLoc = routePoints.last()
            map.addMarker(
                MarkerOptions()
                    .position(smoothRouteList.last())
                    .title("End: ${endLoc.address}")
                    .icon(BitmapDescriptorFactory.defaultMarker(BitmapDescriptorFactory.HUE_RED))
            )


            if (routePoints.size > 2) {
                val stepCount = routePoints.size - 1
                for (i in 1 until stepCount) {
                    val location = routePoints[i]
                    val snappedIndex = ((i.toFloat() / stepCount) * (smoothRouteList.size - 1)).toInt().coerceIn(0, smoothRouteList.size - 1)
                    val snappedPoint = smoothRouteList[snappedIndex]

                    map.addMarker(
                        MarkerOptions()
                            .position(snappedPoint)
                            .title(location.address)
                            .snippet(location.time)
                            .icon(BitmapDescriptorFactory.defaultMarker(270f))
                    )
                }
            }
        }


        val carIconDescriptor = getCarMarkerBitmapDescriptor()
        movingCarMarker = map.addMarker(
            MarkerOptions()
                .position(smoothRouteList.first())
                .title("Vehicle")
                .icon(carIconDescriptor)
                .anchor(0.5f, 0.5f)
        )

        updateTimeLabel(0)


        val cameraUpdate = if (smoothRouteList.size == 1) {
            CameraUpdateFactory.newLatLngZoom(smoothRouteList.first(), 15f)
        } else {
            try {
                val bounds = boundsBuilder.build()
                CameraUpdateFactory.newLatLngBounds(bounds, 120)
            } catch (e: Exception) {
                CameraUpdateFactory.newLatLngZoom(smoothRouteList.first(), 15f)
            }
        }

        map.animateCamera(cameraUpdate, 1500, object : GoogleMap.CancelableCallback {
            override fun onFinish() {
                lifecycleScope.launch {
                    delay(400)
                    if (!isDestroyed && !isFinishing) {
                        startPlayback()
                    }
                }
            }

            override fun onCancel() {
                startPlayback()
            }
        })
    }

    private fun getCarMarkerBitmapDescriptor(): BitmapDescriptor {
        val size = (44 * resources.displayMetrics.density).toInt()
        val bitmap = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)

        val circlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#4A80F0")
            style = Paint.Style.FILL
        }
        val strokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            style = Paint.Style.STROKE
            strokeWidth = 3 * resources.displayMetrics.density
        }

        val radius = size / 2f
        canvas.drawCircle(radius, radius, radius - strokePaint.strokeWidth, circlePaint)
        canvas.drawCircle(radius, radius, radius - strokePaint.strokeWidth, strokePaint)

        val carDrawable = ContextCompat.getDrawable(this, R.drawable.ic_car)
        carDrawable?.let {
            it.setTint(Color.WHITE)
            val inset = (9 * resources.displayMetrics.density).toInt()
            it.setBounds(inset, inset, size - inset, size - inset)
            it.draw(canvas)
        }

        return BitmapDescriptorFactory.fromBitmap(bitmap)
    }

    private fun togglePlayback() {
        if (isPlaying) {
            pausePlayback()
        } else {
            startPlayback()
        }
    }

    private fun startPlayback() {
        playbackJob?.cancel()

        if (smoothRouteList.size < 2) return

        if (currentProgressStep >= totalSteps) {
            currentProgressStep = 0
        }

        isPlaying = true
        tvStatus.text = "Playing..."
        ivPlayPauseIcon.setImageResource(R.drawable.ic_pause)

        playbackJob = lifecycleScope.launch {
            while (isPlaying && currentProgressStep <= totalSteps) {
                seekBarPlayback.progress = currentProgressStep
                updateVehiclePositionForProgress(currentProgressStep)

                val delayTime = (40L / speedMultiplier).coerceAtLeast(10L)
                delay(delayTime)

                currentProgressStep++
            }

            if (currentProgressStep > totalSteps) {
                currentProgressStep = totalSteps
                isPlaying = false
                tvStatus.text = "Completed"
                ivPlayPauseIcon.setImageResource(R.drawable.ic_play)
            }
        }
    }

    private fun pausePlayback() {
        isPlaying = false
        playbackJob?.cancel()
        tvStatus.text = "Paused"
        ivPlayPauseIcon.setImageResource(R.drawable.ic_play)
    }

    private fun updateVehiclePositionForProgress(progressPercent: Int) {
        if (smoothRouteList.isEmpty()) return

        val fraction = progressPercent.toFloat() / totalSteps
        val indexFloat = fraction * (smoothRouteList.size - 1)
        val index = indexFloat.toInt().coerceIn(0, smoothRouteList.size - 1)

        val currentPos = smoothRouteList[index]
        movingCarMarker?.position = currentPos

        val currentZoom = googleMap?.cameraPosition?.zoom ?: 15f
        val zoomToUse = if (currentZoom < 13f) 15f else currentZoom
        googleMap?.animateCamera(CameraUpdateFactory.newLatLngZoom(currentPos, zoomToUse))

        val waypointIndex = (fraction * (routePoints.size - 1)).toInt().coerceIn(0, routePoints.size - 1)
        updateTimeLabel(waypointIndex)
    }

    private fun updateTimeLabel(currentIndex: Int) {
        val startTime = routePoints.firstOrNull()?.time ?: "09:00 AM"
        val currentTime = routePoints.getOrNull(currentIndex)?.time ?: startTime
        val endTime = routePoints.lastOrNull()?.time ?: "10:00 AM"

        tvPlaybackTime.text = String.format(Locale.getDefault(), "%s / %s", currentTime, endTime)
    }

    override fun onDestroy() {
        super.onDestroy()
        playbackJob?.cancel()
    }
}

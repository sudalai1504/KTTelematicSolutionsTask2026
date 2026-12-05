package com.example.kttask

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Color
import android.os.Build
import android.os.Bundle
import android.view.View
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.drawerlayout.widget.DrawerLayout
import androidx.lifecycle.lifecycleScope
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.example.kttask.Activity.LoginActivity
import com.example.kttask.Activity.VehiclePlaybackActivity
import com.example.kttask.Adapter.LocationAdapter
import com.example.kttask.Modelclass.AppDatabase
import com.example.kttask.Modelclass.LocationModel
import com.example.kttask.Service.LocationService
import com.google.android.gms.maps.CameraUpdateFactory
import com.google.android.gms.maps.GoogleMap
import com.google.android.gms.maps.OnMapReadyCallback
import com.google.android.gms.maps.SupportMapFragment
import com.google.android.gms.maps.model.BitmapDescriptorFactory
import com.google.android.gms.maps.model.LatLng
import com.google.android.gms.maps.model.MarkerOptions
import com.google.android.material.navigation.NavigationView
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class MainActivity : AppCompatActivity(), OnMapReadyCallback {

    private lateinit var drawerLayout: DrawerLayout
    private lateinit var navigationView: NavigationView
    private lateinit var rvLocations: RecyclerView
    private lateinit var adapter: LocationAdapter

    private lateinit var layoutHistoryContainer: View
    private lateinit var layoutMapContainer: View
    private lateinit var cardMapInfo: View

    private lateinit var tvCardAddress: TextView
    private lateinit var tvCardDateTime: TextView
    private lateinit var tvCardLatLng: TextView
    private lateinit var btnCloseCard: ImageView

    private lateinit var tvHistory: TextView
    private lateinit var tvMap: TextView

    private lateinit var navHome: LinearLayout
    private lateinit var navMap: LinearLayout
    private lateinit var navPlayback: LinearLayout
    private lateinit var navProfile: LinearLayout

    private var googleMap: GoogleMap? = null
    private var selectedLocation: LocationModel? = null
    private val currentLocationsList = mutableListOf<LocationModel>()

    private val defaultLocations = mutableListOf(
        LocationModel("10:00 AM", "Airport, Madurai", 9.8340, 78.0930),
        LocationModel("09:45 AM", "Mattuthavani, Madurai", 9.9252, 78.1198),
        LocationModel("09:30 AM", "Anna Nagar, Madurai", 9.9265, 78.1340),
        LocationModel("09:15 AM", "Sellur, Madurai", 9.9390, 78.1240),
        LocationModel("09:00 AM", "Madurai, Tamil Nadu", 9.9252, 78.1198)
    )

    private val locationPermissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { permissions ->
        val fineGranted = permissions[Manifest.permission.ACCESS_FINE_LOCATION] ?: false
        val coarseGranted = permissions[Manifest.permission.ACCESS_COARSE_LOCATION] ?: false

        if (fineGranted || coarseGranted) {
            startLocationService()
            enableMyLocationOnMap()
        } else {
            Toast.makeText(this, "Location permission required to track location", Toast.LENGTH_LONG).show()
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContentView(R.layout.activity_main)

        setupWindowInsets()
        initViews()
        setupMapFragment()
        setupToolbar()
        setupRecyclerView()
        setupSideNavigation()
        setupHeaderView()
        setupTabs()
        setupBottomNav()
        updateCurrentDate()
        checkLocationPermissionsAndStartService()
        observeSavedLocations()
    }

    private fun initViews() {
        drawerLayout = findViewById(R.id.drawerLayout)
        navigationView = findViewById(R.id.navigationView)
        rvLocations = findViewById(R.id.rvLocations)

        layoutHistoryContainer = findViewById(R.id.layoutHistoryContainer)
        layoutMapContainer = findViewById(R.id.layoutMapContainer)
        cardMapInfo = findViewById(R.id.cardMapInfo)

        tvCardAddress = findViewById(R.id.tvCardAddress)
        tvCardDateTime = findViewById(R.id.tvCardDateTime)
        tvCardLatLng = findViewById(R.id.tvCardLatLng)
        btnCloseCard = findViewById(R.id.btnCloseCard)

        tvHistory = findViewById(R.id.tvHistory)
        tvMap = findViewById(R.id.tvMap)

        navHome = findViewById(R.id.navHome)
        navMap = findViewById(R.id.navMap)
        navPlayback = findViewById(R.id.navPlayback)
        navProfile = findViewById(R.id.navProfile)

        btnCloseCard.setOnClickListener {
            cardMapInfo.visibility = View.GONE
        }
    }

    private fun setupMapFragment() {
        val mapFragment = supportFragmentManager.findFragmentById(R.id.mapFragment) as? SupportMapFragment
        mapFragment?.getMapAsync(this)
    }

    override fun onMapReady(map: GoogleMap) {
        googleMap = map
        googleMap?.uiSettings?.isZoomControlsEnabled = true
        googleMap?.uiSettings?.isMyLocationButtonEnabled = true

        enableMyLocationOnMap()

        selectedLocation?.let {
            displayLocationOnMap(it)
        }
    }

    private fun enableMyLocationOnMap() {
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED) {
            try {
                googleMap?.isMyLocationEnabled = true
            } catch (e: SecurityException) {
                e.printStackTrace()
            }
        }
    }

    private fun updateCurrentDate() {
        val tvDate = findViewById<TextView>(R.id.tvDate)
        val dateFormat = SimpleDateFormat("MMM dd, yyyy", Locale.getDefault())
        tvDate.text = "Today, ${dateFormat.format(Date())}"
    }

    private fun checkLocationPermissionsAndStartService() {
        val fineLocationGranted = ContextCompat.checkSelfPermission(
            this, Manifest.permission.ACCESS_FINE_LOCATION
        ) == PackageManager.PERMISSION_GRANTED

        val coarseLocationGranted = ContextCompat.checkSelfPermission(
            this, Manifest.permission.ACCESS_COARSE_LOCATION
        ) == PackageManager.PERMISSION_GRANTED

        if (fineLocationGranted || coarseLocationGranted) {
            startLocationService()
        } else {
            val permissionsToRequest = mutableListOf(
                Manifest.permission.ACCESS_FINE_LOCATION,
                Manifest.permission.ACCESS_COARSE_LOCATION
            )
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                permissionsToRequest.add(Manifest.permission.POST_NOTIFICATIONS)
            }
            locationPermissionLauncher.launch(permissionsToRequest.toTypedArray())
        }
    }

    private fun startLocationService() {
        val intent = Intent(this, LocationService::class.java)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            startForegroundService(intent)
        } else {
            startService(intent)
        }
    }

    private fun observeSavedLocations() {
        val sharedPref = getSharedPreferences("session", MODE_PRIVATE)
        val email = sharedPref.getString("email", "user@gmail.com") ?: "user@gmail.com"

        lifecycleScope.launch {
            val dao = AppDatabase.get(this@MainActivity).locationDao()
            dao.getLocationsForUser(email).collectLatest { savedList ->
                if (savedList.isEmpty()) {
                    seedDefaultLocations(email)
                } else {
                    currentLocationsList.clear()
                    val mappedList = savedList.map { entity ->
                        LocationModel(entity.time, entity.address, entity.latitude, entity.longitude, entity.id)
                    }
                    currentLocationsList.addAll(mappedList)
                    adapter.updateLocations(currentLocationsList)
                }
            }
        }
    }

    private suspend fun seedDefaultLocations(email: String) {
        val dao = AppDatabase.get(this@MainActivity).locationDao()
        val now = System.currentTimeMillis()
        val sdf = SimpleDateFormat("hh:mm a", Locale.getDefault())
        defaultLocations.forEachIndexed { index, loc ->
            val timestamp = now - (index * 15 * 60 * 1000L)
            val timeStr = sdf.format(Date(timestamp))
            dao.insert(
                com.example.kttask.Modelclass.LocationEntity(
                    userEmail = email,
                    time = timeStr,
                    address = loc.address,
                    latitude = loc.latitude,
                    longitude = loc.longitude,
                    timestamp = timestamp
                )
            )
        }
    }

    private fun setupHeaderView() {
        val headerView = navigationView.getHeaderView(0)
        val tvUserName = headerView.findViewById<TextView>(R.id.tvUserName)
        val tvUserEmail = headerView.findViewById<TextView>(R.id.tvUserEmail)

        val sharedPref = getSharedPreferences("session", MODE_PRIVATE)
        val email = sharedPref.getString("email", "user@gmail.com")
        val name = sharedPref.getString("name", "Location Tracker")

        tvUserName?.text = if (!name.isNullOrEmpty()) name else "Location Tracker"
        tvUserEmail?.text = email ?: "user@gmail.com"
    }

    private fun setupWindowInsets() {
        val topBar = findViewById<View>(R.id.topBar)
        val bottomNav = findViewById<View>(R.id.bottomNav)

        val initialTopPadding = topBar.paddingTop
        val initialBottomPadding = bottomNav.paddingBottom

        ViewCompat.setOnApplyWindowInsetsListener(findViewById(R.id.drawerLayout)) { _, insets ->
            val systemBars = insets.getInsets(WindowInsetsCompat.Type.systemBars())

            topBar.setPadding(
                topBar.paddingLeft,
                initialTopPadding + systemBars.top,
                topBar.paddingRight,
                topBar.paddingBottom
            )

            bottomNav.setPadding(
                bottomNav.paddingLeft,
                bottomNav.paddingTop,
                bottomNav.paddingRight,
                initialBottomPadding + systemBars.bottom
            )

            insets
        }
    }

    private fun setupToolbar() {
        findViewById<View>(R.id.btnMenu).setOnClickListener {
            drawerLayout.openDrawer(navigationView)
        }

        findViewById<ImageView>(R.id.ivNotification).setOnClickListener {
            showMessage("Notifications clicked")
        }

        findViewById<ImageView>(R.id.ivProfile).setOnClickListener {
            showMessage("Profile clicked")
        }
    }

    private fun setupRecyclerView() {
        adapter = LocationAdapter(
            mutableListOf(),
            onItemClick = { location ->
                openLocationOnMap(location)
            },
            onDeleteClick = { location ->
                deleteLocation(location)
            }
        )

        rvLocations.layoutManager = LinearLayoutManager(this)
        rvLocations.adapter = adapter
    }

    private fun deleteLocation(location: LocationModel) {
        lifecycleScope.launch {
            AppDatabase.get(this@MainActivity).locationDao().deleteById(location.id)
            Toast.makeText(this@MainActivity, "Location deleted", Toast.LENGTH_SHORT).show()
        }
    }

    private fun openLocationOnMap(location: LocationModel) {
        showMapView()
        displayLocationOnMap(location)
    }

    private fun displayLocationOnMap(location: LocationModel) {
        selectedLocation = location

        tvCardAddress.text = location.address
        val currentDateStr = SimpleDateFormat("MMM dd, yyyy", Locale.getDefault()).format(Date())
        tvCardDateTime.text = "$currentDateStr, ${location.time}"
        tvCardLatLng.text = String.format(Locale.getDefault(), "Lat: %.4f, Lng: %.4f", location.latitude, location.longitude)
        cardMapInfo.visibility = View.VISIBLE

        googleMap?.let { map ->
            map.clear()
            val latLng = LatLng(location.latitude, location.longitude)
            val markerOptions = MarkerOptions()
                .position(latLng)
                .title(location.address)
                .icon(BitmapDescriptorFactory.defaultMarker(270f))

            map.addMarker(markerOptions)
            map.animateCamera(CameraUpdateFactory.newLatLngZoom(latLng, 15f))
        }
    }

    private fun showHistoryView() {
        selectTab(tvHistory, tvMap)
        layoutHistoryContainer.visibility = View.VISIBLE
        layoutMapContainer.visibility = View.GONE
    }

    private fun showMapView() {
        selectTab(tvMap, tvHistory)
        val navItems = listOf(navHome, navMap, navPlayback, navProfile)
        updateBottomNavSelection(1, navItems)

        layoutHistoryContainer.visibility = View.GONE
        layoutMapContainer.visibility = View.VISIBLE

        val locationToShow = selectedLocation ?: currentLocationsList.firstOrNull() ?: defaultLocations.first()
        displayLocationOnMap(locationToShow)
    }

    private fun setupSideNavigation() {
        navigationView.setNavigationItemSelectedListener { item ->
            when (item.itemId) {
                R.id.menu_home -> {
                    showHistoryView()
                    val navItems = listOf(navHome, navMap, navPlayback, navProfile)
                    updateBottomNavSelection(0, navItems)
                }
                R.id.menu_map -> showMapView()
                R.id.menu_playback -> startActivity(Intent(this, VehiclePlaybackActivity::class.java))
                R.id.menu_profile -> showMessage("Profile Selected")
                R.id.menu_switch_user, R.id.menu_logout -> logoutUser()
            }
            drawerLayout.closeDrawer(navigationView)
            true
        }
    }

    private fun logoutUser() {
        getSharedPreferences("session", MODE_PRIVATE).edit().clear().apply()
        val intent = Intent(this, LoginActivity::class.java)
        intent.flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK
        startActivity(intent)
        finish()
    }

    private fun setupTabs() {
        tvHistory.setOnClickListener {
            showHistoryView()
            val navItems = listOf(navHome, navMap, navPlayback, navProfile)
            updateBottomNavSelection(0, navItems)
        }

        tvMap.setOnClickListener {
            showMapView()
        }
    }

    private fun selectTab(selected: TextView, unselected: TextView) {
        selected.setBackgroundResource(R.drawable.bg_selected_tab)
        selected.setTextColor(Color.WHITE)
        unselected.background = null
        unselected.setTextColor(Color.parseColor("#55516B"))
    }

    private fun setupBottomNav() {
        val navItems = listOf(navHome, navMap, navPlayback, navProfile)

        navHome.setOnClickListener {
            updateBottomNavSelection(0, navItems)
            showHistoryView()
        }

        navMap.setOnClickListener {
            updateBottomNavSelection(1, navItems)
            showMapView()
        }

        navPlayback.setOnClickListener {
            updateBottomNavSelection(2, navItems)
            startActivity(Intent(this, VehiclePlaybackActivity::class.java))
        }

        navProfile.setOnClickListener {
            updateBottomNavSelection(3, navItems)
            showMessage("Profile Tab")
        }
    }

    private fun updateBottomNavSelection(selectedIndex: Int, items: List<LinearLayout>) {
        items.forEachIndexed { index, layout ->
            val icon = layout.getChildAt(0) as? ImageView
            val text = layout.getChildAt(1) as? TextView

            if (index == selectedIndex) {
                layout.setBackgroundResource(R.drawable.bg_bottom_nav_item)
                icon?.setColorFilter(ContextCompat.getColor(this, R.color.purple_primary))
                text?.setTextColor(ContextCompat.getColor(this, R.color.purple_primary))
            } else {
                layout.background = null
                icon?.setColorFilter(Color.parseColor("#6B7280"))
                text?.setTextColor(Color.parseColor("#6B7280"))
            }
        }
    }

    private fun showMessage(message: String) {
        Toast.makeText(this, message, Toast.LENGTH_SHORT).show()
    }
}

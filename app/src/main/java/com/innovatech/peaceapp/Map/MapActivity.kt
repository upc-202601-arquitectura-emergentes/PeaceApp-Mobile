package com.innovatech.peaceapp.Map

import Beans.Location
import android.animation.ValueAnimator
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Rect
import android.graphics.drawable.Drawable
import android.os.Bundle
import android.os.Handler
import android.text.Editable
import android.text.TextWatcher
import android.util.Log
import android.view.MotionEvent
import android.view.View
import android.view.animation.AccelerateDecelerateInterpolator
import android.widget.EditText
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.activity.enableEdgeToEdge
import androidx.appcompat.app.AppCompatActivity
import androidx.appcompat.content.res.AppCompatResources
import androidx.cardview.widget.CardView
import androidx.constraintlayout.widget.ConstraintLayout
import androidx.core.app.ActivityCompat
import androidx.core.view.isVisible
import androidx.lifecycle.lifecycleScope
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.google.android.material.bottomnavigation.BottomNavigationView
import com.innovatech.peaceapp.Alert.AlertActivity
import com.innovatech.peaceapp.Alert.Beans.Alert
import com.innovatech.peaceapp.Alert.Beans.AlertSchema
import com.innovatech.peaceapp.DB.AppDatabase
import com.innovatech.peaceapp.DB.Entities.LocationModel
import com.innovatech.peaceapp.GlobalToken
import com.innovatech.peaceapp.GlobalUserEmail
import com.innovatech.peaceapp.Map.Adapters.AdapterLocationRecent
import com.innovatech.peaceapp.Map.Beans.PropertiesPlace
import com.innovatech.peaceapp.Map.Beans.Report
import com.innovatech.peaceapp.Map.Beans.AiCoordinate
import com.innovatech.peaceapp.Map.Beans.SafeRouteRequest
import com.innovatech.peaceapp.Map.Beans.SafeRouteResponse
import com.innovatech.peaceapp.Map.Models.RetrofitClient
import com.innovatech.peaceapp.Map.Models.RetrofitClientMapbox
import com.innovatech.peaceapp.Profile.Beans.UserProfile
import com.innovatech.peaceapp.Profile.MainProfileActivity
import com.innovatech.peaceapp.R
import com.innovatech.peaceapp.ShareLocation.ContactsListActivity
import com.innovatech.peaceapp.StartingPoint.GlobalRecentLocation
import com.mapbox.geojson.Point
import com.mapbox.maps.CameraOptions
import com.mapbox.maps.MapView
import com.mapbox.maps.plugin.animation.camera
import com.mapbox.maps.plugin.annotation.annotations
import com.mapbox.maps.plugin.annotation.generated.PointAnnotationManager
import com.mapbox.maps.plugin.annotation.generated.PointAnnotationOptions
import com.mapbox.maps.plugin.annotation.generated.createPointAnnotationManager
import com.mapbox.maps.plugin.attribution.attribution
import com.mapbox.maps.plugin.compass.compass
import com.mapbox.maps.plugin.gestures.gestures
import com.mapbox.maps.plugin.locationcomponent.LocationComponentPlugin
import com.mapbox.maps.plugin.locationcomponent.createDefault2DPuck
import com.mapbox.maps.plugin.locationcomponent.location
import com.mapbox.maps.plugin.logo.logo
import com.mapbox.maps.plugin.scalebar.scalebar
import com.mapbox.search.autocomplete.PlaceAutocomplete
import com.mapbox.search.autocomplete.PlaceAutocompleteOptions
import com.mapbox.search.autocomplete.PlaceAutocompleteResult
import com.mapbox.search.autocomplete.PlaceAutocompleteSuggestion
import com.mapbox.search.common.IsoCountryCode
import com.mapbox.search.common.IsoLanguageCode
import com.mapbox.search.ui.adapter.autocomplete.PlaceAutocompleteUiAdapter
import com.mapbox.search.ui.view.CommonSearchViewConfiguration
import com.mapbox.search.ui.view.DistanceUnitType
import com.mapbox.search.ui.view.SearchResultsView
import com.squareup.picasso.Picasso
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.GlobalScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import retrofit2.Call
import retrofit2.Callback
import retrofit2.Response
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt


class MapActivity : AppCompatActivity() {
    private lateinit var mapView: MapView
    private lateinit var token: String
    private lateinit var txtCurrentLocation: TextView
    private lateinit var placeAutocomplete: PlaceAutocomplete
    private lateinit var searchLocation: EditText
    private lateinit var searchResultsView: SearchResultsView
    private lateinit var placeAutocompleteUiAdapter: PlaceAutocompleteUiAdapter
    // Búsqueda restringida a Perú y en español: sin esto la Search Box API
    // devuelve resultados globales irrelevantes (Bolivia, México, etc.).
    private val placeAutocompleteOptions = PlaceAutocompleteOptions(
        limit = 10,
        countries = listOf(IsoCountryCode.PERU),
        language = IsoLanguageCode.SPANISH
    )
    private var ignoreNextQueryTextUpdate: Boolean = false
    private lateinit var mapPin: View
    private var coordinatesCurrentLocation: Point = Point.fromLngLat(0.0, 0.0)
    private var currentLocation: String = ""
    private var ignoreNextMapIdleEvent: Boolean = false
    private var isUserInteracting: Boolean = false
    private lateinit var userPhoto: ImageView
    private var c: Int = 0
    private var expandArrow: ImageView? = null
    private var compressedArrow: ImageView? = null
    private var isKeyboardVisible = false
    private var isExpanded = false
    private lateinit var searchBox: CardView
    private val processedReports = mutableSetOf<Int>() // This will store the ID of the reports that have already triggered an alert.
    private val popupTriggeredReports = mutableSetOf<Int>() // Tracks reports that have triggered a popup
    // Un solo manager de anotaciones reutilizado para TODOS los marcadores, y caché de íconos por tipo.
    // Antes se creaba un manager (capa de render) + un bitmap por cada marcador → el mapa colapsaba con miles de zonas.
    private var pointAnnotationManager: PointAnnotationManager? = null
    private val markerBitmapCache = HashMap<Int, Bitmap>()
    private var multiAlertPopupShown = false // el popup de "alerta en la zona" se muestra una sola vez
    private var userId: Int = 0
    private lateinit var email: String
    private lateinit var btnNewReport: LinearLayout
    private var lastRecentLongitude: Double = 0.0
    private var lastRecentLatitude: Double = 0.0
    // Posición GPS real del usuario: es el ORIGEN para la ruta segura de IA.
    // (coordinatesCurrentLocation no sirve: se sobrescribe con el destino al buscar.)
    private var userGpsLatitude: Double = 0.0
    private var userGpsLongitude: Double = 0.0

    private lateinit var handler: Handler
    private val proximityCheckRunnable = object : Runnable {
        override fun run() {
            val currentLat = coordinatesCurrentLocation.latitude()
            val currentLon = coordinatesCurrentLocation.longitude()

            // Llama a checkProximityToReports con las coordenadas actuales
            checkProximityToReports(currentLat, currentLon)

            // Repite el chequeo cada 5 s (antes 1 s: demasiado agresivo, saturaba la app
            // en zonas con muchas zonas rojas cercanas).
            handler.postDelayed(this, 5000)
        }
    }
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        // Un solo setContentView: inflar el layout dos veces creaba dos MapView,
        // y el MapView "fantasma" bloqueaba los gestos (zoom/arrastre) del visible.
        setContentView(R.layout.activity_map)
        handler = Handler()
        handler.post(proximityCheckRunnable)
        // Example function that updates the alert counter
        val sharedPref = getSharedPreferences("GlobalPrefs", MODE_PRIVATE)
        userId = sharedPref.getInt("userId", 0)
        var tk = GlobalToken
        Log.i("Token", tk.token.toString())
// In MapActivity - pass the current location to AlertActivity when the alert button is pressed
        // Botón flotante del chatbot de seguridad (IA)
        findViewById<ConstraintLayout>(R.id.btnChat).setOnClickListener {
            val intent = Intent(this, com.innovatech.peaceapp.Chat.ChatActivity::class.java)
            if (userGpsLatitude != 0.0 || userGpsLongitude != 0.0) {
                intent.putExtra("lat", userGpsLatitude)
                intent.putExtra("lng", userGpsLongitude)
            }
            startActivity(intent)
        }

        val warningButton = findViewById<ConstraintLayout>(R.id.iconButton)
        warningButton.setOnClickListener {

            // Start the AlertActivity as before
            val intent = Intent(this, AlertActivity::class.java)
            intent.putExtra("currentLocation", currentLocation) // Pass the current location
            startActivity(intent)
        }


        // PlaceAutocomplete (Search Box API) en lugar de AddressAutofill: AddressAutofill solo
        // indexa direcciones postales, por eso "Puente Primavera" no encontraba el POI real.
        placeAutocomplete = PlaceAutocomplete.create()
        searchLocation = findViewById(R.id.searchLocation)
        searchResultsView = findViewById(R.id.search_results_view)
        mapPin = findViewById(R.id.map_pin)
        txtCurrentLocation = findViewById(R.id.currentLocation)
        token = intent.getStringExtra("token")!!
        mapView = findViewById(R.id.mapView)
        userPhoto = findViewById(R.id.userPhoto)
        searchBox = findViewById(R.id.container_search);
        expandArrow = findViewById(R.id.expand_arrow);
        compressedArrow = findViewById(R.id.compressed_arrow);
        btnNewReport = findViewById(R.id.ll_create_new_report);
        email = GlobalUserEmail.email
        userPhoto.setOnClickListener {
            val intent = Intent(this, MainProfileActivity::class.java)
            startActivity(intent)

        }


        searchResultsView.initialize(
            SearchResultsView.Configuration(
                commonConfiguration = CommonSearchViewConfiguration(DistanceUnitType.METRIC)
            )
        )

        placeAutocompleteUiAdapter = PlaceAutocompleteUiAdapter(view = searchResultsView, placeAutocomplete = placeAutocomplete)
        placeAutocompleteUiAdapter.addSearchListener(object :
            PlaceAutocompleteUiAdapter.SearchListener {
            override fun onSuggestionSelected(suggestion: PlaceAutocompleteSuggestion) {
                /* when is selected a suggestion, the address is shown in the search bar */
                selectSuggestion(suggestion)
            }
            override fun onSuggestionsShown(suggestions: List<PlaceAutocompleteSuggestion>) {}
            override fun onPopulateQueryClick(suggestion: PlaceAutocompleteSuggestion) {
                searchLocation.setText(suggestion.name)
                searchLocation.setSelection(suggestion.name.length)
            }
            override fun onError(e: Exception) {}
        })

        /* when is received a click on the search bar, the search results view is shown */
        searchLocation.addTextChangedListener(object : TextWatcher {
            override fun onTextChanged(text: CharSequence, start: Int, before: Int, count: Int) {
                if (ignoreNextQueryTextUpdate) {
                    ignoreNextQueryTextUpdate = false
                    return
                }

                val query = text.toString().trim()
                if (query.isNotEmpty()) {
                    lifecycleScope.launchWhenStarted {
                        // proximity ordena los resultados por cercanía al usuario
                        // (sin esto Mapbox prioriza lugares de otras regiones del país)
                        placeAutocompleteUiAdapter.search(
                            query,
                            null,
                            searchProximity(),
                            placeAutocompleteOptions
                        )
                    }
                }
                searchResultsView.isVisible = query.isNotEmpty()
            }

            override fun beforeTextChanged(s: CharSequence, start: Int, count: Int, after: Int) {
                // Nothing to do
            }

            override fun afterTextChanged(s: Editable) {
                // Nothing to do
            }
        })

        // event: when the map is moved, flag for user interaction is set to true
        mapView.mapboxMap.addOnCameraChangeListener {
            isUserInteracting = true
        }
        // event: when the map is idle, the center of the map is obtained
        mapView.mapboxMap.addOnMapIdleListener {
            moveToRecentLocation()
            if (!isUserInteracting) { // if the map is being moved by the user, the center is not obtained
                return@addOnMapIdleListener
            }

            // the map is stopped and obtain the center
            val center = mapView.mapboxMap.cameraState.center
            Log.i("Center", center.toString())

            // ALERTA: solo comentar para pruebas seguras y especificas, ya que consume mucho
            // cada vez que se mueve el mapa, se obtiene la dirección del centro
            // es un costo adicional

            obtainNamePlace(center.longitude(), center.latitude())

            isUserInteracting = false
        }

        btnNewReport.setOnClickListener {
            val intent = Intent(this, TypeReportsActivity::class.java)
            intent.putExtra("token", token)
            startActivity(intent)
        }

        loadUserPhoto()
        listenKeyboard()
        locateCurrentPosition()
        obtainAllLocations()
        setupMap()
        navigationMenu()
        deleteAllAlerts()
        moveToRecentLocation()
        GlobalScope.launch {
            recoverRecentLocations()
        }
    }

    // ------------------------------------------------------------------
    // IA — RUTA SEGURA: consulta al AIService y muestra la alerta tipo Waze
    // ------------------------------------------------------------------
    private fun checkSafeRoute(destLatitude: Double, destLongitude: Double) {
        if (userGpsLatitude == 0.0 && userGpsLongitude == 0.0) {
            Log.i("SafeRouteAI", "Sin fix de GPS aún; no se evalúa la ruta")
            return
        }
        val service = RetrofitClient.getClient(token)
        val request = SafeRouteRequest(
            AiCoordinate(userGpsLatitude, userGpsLongitude),
            AiCoordinate(destLatitude, destLongitude)
        )
        Log.i("SafeRouteAI", "Consultando ruta segura: ($userGpsLatitude,$userGpsLongitude) -> ($destLatitude,$destLongitude)")
        service.getSafeRoute(request).enqueue(object : Callback<SafeRouteResponse> {
            override fun onResponse(call: Call<SafeRouteResponse>, response: Response<SafeRouteResponse>) {
                val body = response.body()
                if (response.isSuccessful && body != null) {
                    Log.i("SafeRouteAI", "Riesgo ${body.overallRisk}, zonas ${body.zonesOnRoute}: ${body.aiMessage}")
                    showAiAlert(body)
                } else {
                    Log.i("SafeRouteAI", "Respuesta no exitosa del AIService: ${response.code()}")
                }
            }
            override fun onFailure(call: Call<SafeRouteResponse>, t: Throwable) {
                Log.e("SafeRouteAI", "Error consultando AIService: ${t.message}")
            }
        })
    }

    private fun showAiAlert(result: SafeRouteResponse) {
        val banner = findViewById<com.google.android.material.card.MaterialCardView>(R.id.aiAlertBanner)
        val stripe = findViewById<View>(R.id.aiAlertStripe)
        val title = findViewById<TextView>(R.id.aiAlertTitle)
        val message = findViewById<TextView>(R.id.aiAlertMessage)
        val close = findViewById<TextView>(R.id.aiAlertClose)

        val riskText: String
        val colorRes: Int
        when (result.overallRisk) {
            "HIGH" -> { riskText = "ALTO"; colorRes = R.color.red }
            "MEDIUM" -> { riskText = "MEDIO"; colorRes = R.color.orange }
            "LOW" -> { riskText = "BAJO"; colorRes = R.color.green }
            else -> { riskText = "SIN INCIDENCIAS"; colorRes = R.color.green }
        }
        title.text = "⚠️ Riesgo $riskText en tu ruta (${result.totalIncidentsOnRoute} reportes)"
        message.text = result.aiMessage ?: ""
        stripe.setBackgroundColor(resources.getColor(colorRes))
        close.setOnClickListener { banner.visibility = View.GONE }
        banner.visibility = View.VISIBLE
    }

    private fun moveToRecentLocation() {
        if((GlobalRecentLocation.latitude != 0.0 || GlobalRecentLocation.longitude != 0.0) && lastRecentLongitude != GlobalRecentLocation.longitude && lastRecentLatitude != GlobalRecentLocation.latitude) {
            moveCamera(GlobalRecentLocation.longitude, GlobalRecentLocation.latitude)
            lastRecentLongitude = GlobalRecentLocation.longitude
            lastRecentLatitude = GlobalRecentLocation.latitude
            Log.i("andriushinis", "komovamos")
        }
    }

    private fun loadUserPhoto() {
        val service = com.innovatech.peaceapp.Profile.Models.RetrofitClient.getClient(token)

        service.getUserByEmail(email)
            .enqueue(
                object: Callback<UserProfile> {
                    override fun onResponse(call: Call<UserProfile>, response:
                    Response<UserProfile>) {
                        val userProfile = response.body()
                        if (userProfile != null) {
                            Picasso.get().load(userProfile.profileImage).into(userPhoto)
                        }
                    }

                    override fun onFailure(p0: Call<UserProfile>, p1: Throwable) {
                        p1.printStackTrace()
                    }
                })


    }
    private fun sharedGlobalCoordinates() {
        val sharedPref = getSharedPreferences("GlobalPrefs", MODE_PRIVATE)
        with(sharedPref.edit()) {
            putString("currentLocation", txtCurrentLocation.text.toString())
            putString("latitude", coordinatesCurrentLocation.latitude().toString())
            putString("longitude", coordinatesCurrentLocation.longitude().toString())
            apply()
        }
    }

    // Sesgo de cercanía para el buscador: GPS real del usuario y, si aún no hay
    // fix, el centro de Lima (mejor que nada: el filtro de país ya limita a Perú).
    private fun searchProximity(): Point =
        if (userGpsLatitude != 0.0 || userGpsLongitude != 0.0)
            Point.fromLngLat(userGpsLongitude, userGpsLatitude)
        else
            Point.fromLngLat(-77.0428, -12.0464)

    // function to select the suggestion
    private fun selectSuggestion(suggestion: PlaceAutocompleteSuggestion) {
        lifecycleScope.launchWhenStarted {
            val response = placeAutocomplete.select(suggestion)
            response.onValue { result ->
                Log.i("PlaceAutocomplete SELECTSUGGESTION", "Selected suggestion: $result")
                // obtaining the point of the selected location
                coordinatesCurrentLocation = result.coordinate
                val firstAddress = result.name
                val secondAddress = result.address?.formattedAddress ?: suggestion.formattedAddress ?: result.name

                val recentLocation = LocationModel(
                    null,
                    coordinatesCurrentLocation.latitude(),
                    coordinatesCurrentLocation.longitude(),
                    firstAddress,
                    secondAddress
                )

                sharedGlobalCoordinates()
                // showing the result.address
                showSelectedPlace(result)

                // IA: consulta la seguridad de la ruta hacia el destino elegido (estilo Waze)
                checkSafeRoute(
                    coordinatesCurrentLocation.latitude(),
                    coordinatesCurrentLocation.longitude()
                )

                GlobalScope.launch(Dispatchers.IO) {
                    obtainRecentLocations(recentLocation)
                }


            }.onError {
                Log.e("PlaceAutocomplete", "Error selecting suggestion: $it")
            }
        }
    }

    // function to show the address in the map
    private fun showSelectedPlace(result: PlaceAutocompleteResult) {
        Log.i("PlaceAutocomplete showSelectedPlace", "Place: ${result.name}, address: ${result.address}")

        // move the camera to the selected location
        moveCamera(coordinatesCurrentLocation.longitude(), coordinatesCurrentLocation.latitude())
        ignoreNextMapIdleEvent = true
        ignoreNextQueryTextUpdate = true

        // El nombre del lugar (POI/calle); las direcciones postales de un POI suelen venir vacías
        txtCurrentLocation.text = result.name
        searchLocation.clearFocus()

        // clear the edit text
        searchLocation.text.clear()
        searchResultsView.isVisible = false
        collapseSearchBox()
    }

    private suspend fun recoverRecentLocations() {
        val db = AppDatabase.getDatabase(this)
        val recycler = findViewById<RecyclerView>(R.id.locationsRecyclerView)
        GlobalScope.launch {
            var locations = db.reportDAO().listLocations()

            // sort descending
            locations = locations.sortedByDescending { it.id }

            Log.i("andriush", locations.toString())

            withContext(Dispatchers.Main) {
                recycler.layoutManager = LinearLayoutManager(applicationContext)
                recycler.adapter = AdapterLocationRecent(locations)
            }

        }
    }

    private suspend fun saveRecentLocation(location: LocationModel) {
        val db = AppDatabase.getDatabase(this)
        GlobalScope.launch(Dispatchers.IO) {
            db.reportDAO().insert(location)
        }
    }

    private suspend fun recoverLocations(): List<LocationModel> {
        val db = AppDatabase.getDatabase(this)
        var locations = emptyList<LocationModel>()
        GlobalScope.launch {
            locations = db.reportDAO().listLocations()
            locations = locations.sortedByDescending { it.id }
        }
        return locations
    }

    private suspend fun obtainRecentLocations(location: LocationModel) {
        var locationsRecents: List<LocationModel>
        val db = AppDatabase.getDatabase(this)
        // Use withContext to suspend until recoverLocations() is complete
        withContext(Dispatchers.IO) {
            locationsRecents = recoverLocations()
            Log.i("andriush2", locationsRecents.toString())
            if (locationsRecents.size < 2) {
                // Save the recent location in a background coroutine
                withContext(Dispatchers.IO) {
                    saveRecentLocation(location)
                    recoverRecentLocations()

                }
            } else {
                withContext(Dispatchers.IO) {
                    db.reportDAO().delete(locationsRecents[0])
                    saveRecentLocation(location)
                    recoverRecentLocations()
                }
            }
        }


    }

    private fun navigationMenu() {
        val bottomNavigationView = findViewById<BottomNavigationView>(R.id.bottom_navigation)

        bottomNavigationView.setOnNavigationItemSelectedListener { item ->

            // check the icon for default with the actual activity

            bottomNavigationView.menu.findItem(R.id.nav_map).setIcon(R.drawable.location_icon)
            bottomNavigationView.menu.findItem(R.id.nav_report).setIcon(R.drawable.reports_icon)
            bottomNavigationView.menu.findItem(R.id.nav_shared_location).setIcon(R.drawable.share_location_icon)

            if(item.isChecked) {
                return@setOnNavigationItemSelectedListener false
            }
            when (item.itemId) {
                R.id.nav_map -> {
                    val intent = Intent(this, MapActivity::class.java)
                    intent.putExtra("token", token)
                    startActivity(intent)
                    true
                }
                R.id.nav_report -> {
                    val intent = Intent(this, ListReportsActivity::class.java)
                    intent.putExtra("token", token)
                    startActivity(intent)
                    true
                }
                R.id.nav_shared_location -> {
                    val intent = Intent(this, ContactsListActivity::class.java)
                    intent.putExtra("token", token)
                    startActivity(intent)
                    true
                }
                else -> false
            }

        }

        bottomNavigationView.menu.findItem(R.id.nav_map).setChecked(true)
    }

    private fun obtainAllLocations() {
        val service = RetrofitClient.getClient(token)
        val reportsLocations = HashMap<Int, String>()
        service.getAllReports().enqueue(object: Callback<List<Report>> {
            override fun onResponse(call: Call<List<Report>>, response: Response<List<Report>>) {
                val reports = response.body()
                if (reports != null) {
                    for(report in reports) {
                        reportsLocations[report.id] = report.type
                    }
                }
            }

            override fun onFailure(call: Call<List<Report>>, t: Throwable) {
                Log.e("Error MAP", t.message.toString())
            }
        })

        service.getLocations().enqueue(object: Callback<List<Beans.Location>> {
            override fun onResponse(call: Call<List<Beans.Location>>, response: Response<List<Beans.Location>>) {
                val locations = response.body()
                Log.d("MapActivity", "Locations: ${locations?.size}") // Log the count
                if (locations != null) {
                    // Un solo manager para TODOS los marcadores + creación en lote (rendimiento con miles de zonas)
                    val manager = pointAnnotationManager
                        ?: mapView.annotations.createPointAnnotationManager()
                            .also { pointAnnotationManager = it }

                    val options = ArrayList<PointAnnotationOptions>(locations.size)
                    for (location in locations) {
                        if(location.latitude == 0.0 && location.longitude == 0.0) continue

                        var typeReport = R.drawable.alert_marker
                        when (reportsLocations[location.idReport]) {
                            "Robo" -> typeReport = R.drawable.alert_marker
                            "Accidente" -> typeReport = R.drawable.accident_marker
                            "Falta de iluminación" -> typeReport = R.drawable.illumination_marker
                            "Acoso" -> typeReport = R.drawable.acoso_marker
                            "Otro" -> typeReport = R.drawable.other_marker
                        }

                        options.add(
                            PointAnnotationOptions()
                                .withPoint(Point.fromLngLat(location.longitude, location.latitude))
                                .withIconImage(markerBitmap(typeReport))
                                .withIconSize(0.5)
                        )
                    }
                    manager.create(options) // una sola llamada para todos los marcadores
                }
            }

            override fun onFailure(call: Call<List<Beans.Location>>, t: Throwable) {
                Log.e("Error MAP", t.message.toString())
            }
        })

    }

    // Devuelve el bitmap del ícono cacheado por tipo (se genera una sola vez por cada drawable).
    private fun markerBitmap(svgResId: Int): Bitmap {
        return markerBitmapCache.getOrPut(svgResId) {
            drawableToBitmap(AppCompatResources.getDrawable(this, svgResId)!!)
        }
    }
    private fun drawableToBitmap(drawable: Drawable): Bitmap {
        val bitmap = Bitmap.createBitmap(
            drawable.intrinsicWidth,
            drawable.intrinsicHeight,
            Bitmap.Config.ARGB_8888
        )
        val canvas = Canvas(bitmap)
        drawable.setBounds(0, 0, canvas.width, canvas.height)
        drawable.draw(canvas)
        return bitmap
    }

    private fun locateCurrentPosition() {
        if (ActivityCompat.checkSelfPermission(
                this,
                android.Manifest.permission.ACCESS_FINE_LOCATION
            ) != android.content.pm.PackageManager.PERMISSION_GRANTED
        ) {
            ActivityCompat.requestPermissions(
                this,
                arrayOf(android.Manifest.permission.ACCESS_FINE_LOCATION),
                1
            )
            return
        }

        val locationComponentPlugin: LocationComponentPlugin = mapView.location
        locationComponentPlugin.updateSettings {
            enabled = true
            pulsingEnabled = true
            // Puck por defecto (punto azul) para que el usuario vea su ubicación
            locationPuck = createDefault2DPuck(withBearing = true)
        }

        locationComponentPlugin.addOnIndicatorPositionChangedListener { point ->
            val latitude = point.latitude()
            val longitude = point.longitude()

            userGpsLatitude = latitude
            userGpsLongitude = longitude

            if (c == 0) {
                obtainNamePlace(longitude, latitude)
                moveCamera(longitude, latitude)
                sharedGlobalCoordinates()
                c++
            }
        }
    }

    // Se ejecuta cuando el usuario responde al diálogo de permisos.
    // Sin esto, al conceder el permiso por primera vez el mapa nunca se centraba
    // en la ubicación del usuario y se quedaba en la vista global ("el mundo").
    override fun onRequestPermissionsResult(
        requestCode: Int,
        permissions: Array<out String>,
        grantResults: IntArray
    ) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        if (requestCode == 1) {
            val granted = grantResults.isNotEmpty() &&
                    grantResults[0] == android.content.pm.PackageManager.PERMISSION_GRANTED
            if (granted) {
                // El usuario aceptó: reiniciamos el flujo para centrar la cámara en su posición.
                c = 0
                locateCurrentPosition()
            } else {
                Toast.makeText(
                    this,
                    "Necesitas conceder el permiso de ubicación para ver tu posición en el mapa",
                    Toast.LENGTH_LONG
                ).show()
            }
        }
    }


    private fun obtainNamePlace(longitude: Double, latitude: Double) {
        // obtaining the name of the current location
        val service = RetrofitClientMapbox.getClient()
        Log.i("Geocoding API obtainNamePlace", "Longitude: $longitude, Latitude: $latitude")
        service.getPlace(longitude, latitude, getString(R.string.mapbox_access_token)).enqueue(object: Callback<PropertiesPlace> {
            override fun onResponse(call: Call<PropertiesPlace>, response: Response<PropertiesPlace>) {
                val place = response.body()
                Log.i("Place", place.toString())

                // Set the name of the current location}
                var features = place?.features
                if (features != null) {
                    if (features.isEmpty()){
                        Toast.makeText(this@MapActivity, "Activar ubicación", Toast.LENGTH_SHORT)
                            .show()

                    }else{
                        currentLocation = place?.features?.get(0)?.properties?.name_preferred.toString()
                        coordinatesCurrentLocation = Point.fromLngLat(longitude, latitude)
                        txtCurrentLocation.text = currentLocation

                        sharedGlobalCoordinates() // Store coordinates if needed

                    }
                }
            }

            override fun onFailure(call: Call<PropertiesPlace>, t: Throwable) {
                Log.e("Error MAP", t.message.toString())
            }
        })
    }


    private fun moveCamera(longitude: Double, latitude: Double) {
        mapView.camera.easeTo(
            CameraOptions.Builder()
                .center(Point.fromLngLat(longitude, latitude))
                .zoom(15.0)
                .build()
        )
    }

    private fun setupMap() {
        mapView.logo.updateSettings {
            enabled = false
        }

        mapView.compass.updateSettings {
            enabled = false
        }

        // disable scale bar of mapbox on the top left corner of the screen
        mapView.scalebar.updateSettings {
            enabled = false
        }

        // disable the information icon next of mapbox logo
        mapView.attribution.updateSettings {
            enabled = false
        }

        // Habilitar gestos del mapa: zoom (pellizco / doble toque), arrastre, rotación e inclinación
        mapView.gestures.updateSettings {
            scrollEnabled = true
            pinchToZoomEnabled = true
            doubleTapToZoomInEnabled = true
            doubleTouchToZoomOutEnabled = true
            quickZoomEnabled = true
            rotateEnabled = true
            pitchEnabled = true
        }

        // Zoom con la RUEDA del mouse / trackpad (no es un gesto táctil, Mapbox no lo trae por defecto).
        // Útil en el emulador y en escritorio: hace zoom hacia donde está el cursor.
        mapView.setOnGenericMotionListener { _, event ->
            if (event.actionMasked == MotionEvent.ACTION_SCROLL) {
                val vscroll = event.getAxisValue(MotionEvent.AXIS_VSCROLL)
                if (vscroll != 0f) {
                    val zoomActual = mapView.mapboxMap.cameraState.zoom
                    val nuevoZoom = (zoomActual + if (vscroll > 0) 0.6 else -0.6).coerceIn(0.0, 22.0)
                    val anclaCursor = com.mapbox.maps.ScreenCoordinate(event.x.toDouble(), event.y.toDouble())
                    mapView.mapboxMap.setCamera(
                        CameraOptions.Builder().zoom(nuevoZoom).anchor(anclaCursor).build()
                    )
                    return@setOnGenericMotionListener true
                }
            }
            false
        }
    }

    private fun listenKeyboard() {
        val mainLayout = findViewById<ConstraintLayout>(R.id.main)
        mainLayout.viewTreeObserver.addOnGlobalLayoutListener {
            val r = Rect()
            mainLayout.getWindowVisibleDisplayFrame(r)
            val screenHeight = mainLayout.rootView.height
            val keypadHeight = screenHeight - r.bottom
            if (keypadHeight > screenHeight * 0.15) {
                // Teclado visible, expandir caja de búsqueda
                if (!isKeyboardVisible) {
                    expandSearchBox()
                    isKeyboardVisible = true
                }
            } else {
                if (isKeyboardVisible) {
                    collapseSearchBox()
                    isKeyboardVisible = false
                }
            }
        }

        expandArrowManually()
    }

    private fun expandArrowManually() {
        expandArrow!!.setOnClickListener { v: View? ->
            if (isExpanded) {
                collapseSearchBox()
            } else {
                expandSearchBox()
            }
            toggleArrow()
            isExpanded = !isExpanded
        }

        compressedArrow!!.setOnClickListener { v: View? ->
            if (isExpanded) {
                collapseSearchBox()
            } else {
                expandSearchBox()
            }
            toggleArrow()
            isExpanded = !isExpanded
        }
    }

    private fun expandSearchBox() {
        expandArrow!!.visibility = View.GONE
        compressedArrow!!.visibility = View.VISIBLE
        val animator = ValueAnimator.ofInt(searchBox.height, 1300)
        animator.addUpdateListener { valueAnimator: ValueAnimator ->
            val `val` = valueAnimator.animatedValue as Int
            searchBox.layoutParams.height = `val`
            searchBox.requestLayout()
        }
        animator.interpolator = AccelerateDecelerateInterpolator()
        animator.setDuration(300)
        animator.start()

    }

    private fun collapseSearchBox() {
        expandArrow!!.visibility = View.VISIBLE
        compressedArrow!!.visibility = View.GONE
        val animator = ValueAnimator.ofInt(searchBox.height, 450)
        animator.addUpdateListener { valueAnimator: ValueAnimator ->
            val `val` = valueAnimator.animatedValue as Int
            searchBox.layoutParams.height = `val`
            searchBox.requestLayout()
        }
        animator.interpolator = AccelerateDecelerateInterpolator()
        animator.setDuration(300)
        animator.start()
    }
    private fun toggleArrow() {
        if (isExpanded) {
            expandArrow!!.visibility = View.VISIBLE
            compressedArrow!!.visibility = View.GONE
        } else {
            expandArrow!!.visibility = View.GONE
            compressedArrow!!.visibility = View.VISIBLE
        }
    }
    // Function to calculate the distance between two coordinates
    private fun calculateDistance(lat1: Double, lon1: Double, lat2: Double, lon2: Double): Double {
        val earthRadius = 6371.0 // Radius of the Earth in kilometers
        val dLat = Math.toRadians(lat2 - lat1)
        val dLon = Math.toRadians(lon2 - lon1)
        val a = sin(dLat / 2) * sin(dLat / 2) +
                cos(Math.toRadians(lat1)) * cos(Math.toRadians(lat2)) *
                sin(dLon / 2) * sin(dLon / 2)
        val c = 2 * atan2(sqrt(a), sqrt(1 - a))
        return earthRadius * c
    }
    // Function to check proximity to reports and create alerts if needed
// ======================= checkProximityToReports =======================
    private fun checkProximityToReports(userLat: Double, userLon: Double) {
        val radius = 0.5 // km = 500m
        val service = RetrofitClient.getClient(token)

        Log.i("AlertCheck", "📡 Ejecutando checkProximityToReports()...")

        service.getLocations().enqueue(object : Callback<List<Beans.Location>> {
            override fun onResponse(call: Call<List<Beans.Location>>, response: Response<List<Beans.Location>>) {
                val locations = response.body()
                if (locations != null) {
                    Log.i("AlertCheck", "📍 Total de ubicaciones recibidas: ${locations.size}")

                    var nearbyAlertCount = 0
                    for (location in locations) {
                        if (location.latitude == 0.0 && location.longitude == 0.0) continue
                        Log.i("AlertCheck", "🧭 Analizando ubicación: $location")

                        // Evitar procesar el mismo reporte varias veces
                        if (processedReports.contains(location.idReport)) {
                            Log.i("AlertCheck", "🔁 Reporte ${location.idReport} ya procesado, saltando.")
                            continue
                        }

                        // Calcular distancia
                        val distance = calculateDistance(userLat, userLon, location.latitude, location.longitude)
                        Log.i("AlertCheck", "📏 Distancia a reporte ${location.idReport}: ${(distance * 1000).toInt()}m")

                        if (distance <= radius) {
                            Log.i("AlertCheck", "✅ Reporte ${location.idReport} dentro de rango, creando alerta...")
                            createNewAlert(location)
                            processedReports.add(location.idReport)
                            nearbyAlertCount++
                            // Tope de 3 alertas nuevas por pasada: en zonas con muchas zonas rojas
                            // cercanas (p. ej. UPC Monterrico) evita lanzar cientos de peticiones de
                            // golpe y colgar la app. Las restantes se procesan en los siguientes ciclos.
                            if (nearbyAlertCount >= 3) break
                        }
                    }

                    Log.i("AlertCheck", "📊 Total de alertas creadas o detectadas en esta pasada: $nearbyAlertCount")
                    // El popup se muestra UNA sola vez por sesión: antes reaparecía en cada
                    // ciclo en zonas con muchas alertas cercanas y resultaba molesto.
                    if (nearbyAlertCount > 1 && !multiAlertPopupShown) {
                        multiAlertPopupShown = true
                        showAlertPopupForMultipleAlerts()
                    }
                } else {
                    Log.w("AlertCheck", "⚠️ No se recibieron ubicaciones del backend.")
                }
            }

            override fun onFailure(call: Call<List<Beans.Location>>, t: Throwable) {
                Log.e("AlertCheck", "❌ Error al obtener ubicaciones: ${t.message}")
            }
        })
    }
    // ======================= createNewAlert =======================
    private fun createNewAlert(location: Beans.Location) {
        val sharedPref = getSharedPreferences("GlobalPrefs", MODE_PRIVATE)
        val userId = sharedPref.getInt("userId", 0)

        Log.i("AlertCreate", "👤 Retrieved User ID: $userId")

        if (userId == 0) {
            Log.e("AlertCreate", "⚠️ User ID not found in shared preferences, cancelando creación.")
            return
        }

        val service = RetrofitClient.getClient(token)
        service.getAllReports().enqueue(object : Callback<List<Report>> {
            override fun onResponse(call: Call<List<Report>>, response: Response<List<Report>>) {
                val reports = response.body()
                val report = reports?.find { it.id == location.idReport }

                if (report == null) {
                    Log.w("AlertCreate", "⚠️ Reporte no encontrado para loc.idReport=${location.idReport}")
                    return
                }

                Log.i("AlertCreate", "🚀 Creando alerta para reporte ID ${report.id} (${report.type})")

                val alertSchema = AlertSchema(
                    location = report.location,
                    type = report.type,
                    description = report.description,
                    userId = userId,
                    imageUrl = report.imageUrl,
                    reportId = report.id
                )

                Log.i("AlertCreate", "🛰️ Preparando alerta para enviar: $alertSchema")

                checkForDuplicateAlert(alertSchema) { exists ->
                    if (!exists) {
                        Log.i("AlertCreate", "📤 Enviando alerta al backend...")
                        postAlert(alertSchema)
                    } else {
                        Log.i("AlertCreate", "⚠️ Alerta duplicada detectada, no se enviará.")
                    }
                }
            }

            override fun onFailure(call: Call<List<Report>>, t: Throwable) {
                Log.e("AlertCreate", "❌ Error al obtener reportes: ${t.message}")
            }
        })
    }

    // Function to check for duplicate alerts based on the id or alert schema
    private fun checkForDuplicateAlert(alertSchema: AlertSchema, callback: (exists: Boolean) -> Unit) {
        val service = RetrofitClient.getClient(token)

        // Query to get all alerts for the user
        service.getAllAlerts().enqueue(object : Callback<List<Alert>> {
            override fun onResponse(call: Call<List<Alert>>, response: Response<List<Alert>>) {
                val alerts = response.body()
                if (alerts != null) {
                    // Check if any alert matches the current alert schema or has the same id
                    val duplicateAlert = alerts.find {
                                (it.location == alertSchema.location &&
                                        it.type == alertSchema.type &&
                                        it.description == alertSchema.description)
                    }
                    callback(duplicateAlert != null) // Return true if duplicate is found, else false
                } else {
                    callback(false) // No alerts, so no duplicates
                }
            }

            override fun onFailure(call: Call<List<Alert>>, t: Throwable) {
                Log.e("Error", "Failed to fetch alerts: ${t.message}")
                callback(false) // On failure, assume no duplicates
            }
        })
    }

    // Function to show a popup when multiple alerts are detected
    private fun showAlertPopupForMultipleAlerts() {
        val alertDialog = android.app.AlertDialog.Builder(this)
        alertDialog.setTitle("Alerta Detectada")
        alertDialog.setMessage("Se ha detectado una alerta en la zona.")
        alertDialog.setPositiveButton("OK") { dialog, _ -> dialog.dismiss() }
        alertDialog.show()
    }
    private fun postAlert(alertSchema: AlertSchema) {
        val service = RetrofitClient.getClient(token)

        // 🔍 Log del objeto antes de enviarlo
        Log.i("AlertDebug", "📦 Enviando JSON: ${com.google.gson.Gson().toJson(alertSchema)}")

        service.postAlert(alertSchema).enqueue(object : Callback<Alert> {
            override fun onResponse(call: Call<Alert>, response: Response<Alert>) {
                Log.i("AlertDebug", "📡 Código de respuesta: ${response.code()}")

                if (response.isSuccessful) {
                    Log.i("AlertDebug", "✅ Alerta creada correctamente: ${response.body()}")
                } else {
                    try {
                        val errorBody = response.errorBody()?.string()
                        Log.e("AlertDebug", "❌ Error del servidor (${response.code()}): $errorBody")
                    } catch (e: Exception) {
                        Log.e("AlertDebug", "⚠️ No se pudo leer errorBody: ${e.message}")
                    }
                }
            }

            override fun onFailure(call: Call<Alert>, t: Throwable) {
                Log.e("AlertDebug", "💥 Falló conexión al backend: ${t.message}")
                t.printStackTrace()
            }
        })
    }
    private fun deleteAllAlerts() {
        val service = RetrofitClient.getClient(token)
        val sharedPref = getSharedPreferences("GlobalPrefs", MODE_PRIVATE)
        val userId = sharedPref.getInt("userId", 0)

        if (userId == 0) {
            Log.e("MapActivity", "User ID not found, cannot delete alerts.")
            return
        }

        service.deleteAlertsByUserId(userId).enqueue(object : Callback<Void> {
            override fun onResponse(call: Call<Void>, response: Response<Void>) {
                if (response.isSuccessful) {
                    Log.i("MapActivity", "✅ All alerts deleted successfully for user $userId.")
                } else {
                    Log.e("MapActivity", "❌ Failed to delete alerts: ${response.errorBody()?.string()}")
                }
            }

            override fun onFailure(call: Call<Void>, t: Throwable) {
                Log.e("MapActivity", "💥 Error deleting alerts: ${t.message}")
            }
        })
    }

}
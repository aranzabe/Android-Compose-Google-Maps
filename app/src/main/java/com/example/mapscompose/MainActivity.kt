package com.example.mapscompose

import android.Manifest
import android.annotation.SuppressLint
import android.content.pm.PackageManager
import android.location.Location
import android.os.Bundle
import android.util.Log
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.core.app.ActivityCompat
import com.example.mapscompose.ui.theme.MapsComposeTheme
import com.example.mapscompose.ui.theme.screen_map.MapMarker
import com.example.mapscompose.ui.theme.screen_map.MapViewModel
import com.google.android.gms.location.LocationServices
import com.google.android.gms.maps.CameraUpdateFactory
import com.google.android.gms.maps.model.CameraPosition
import com.google.android.gms.maps.model.LatLng
import com.google.maps.android.compose.Circle
import com.google.maps.android.compose.GoogleMap
import com.google.maps.android.compose.MapProperties
import com.google.maps.android.compose.MapType
import com.google.maps.android.compose.MapUiSettings
import com.google.maps.android.compose.Marker
import com.google.maps.android.compose.MarkerInfoWindow
import com.google.maps.android.compose.MarkerState
import com.google.maps.android.compose.Polyline
import com.google.maps.android.compose.rememberCameraPositionState

class MainActivity : ComponentActivity() {
    val TAG = "Fernando"
    val viewModel = MapViewModel()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            MapsComposeTheme {
                MapScreen(viewModel)
            }
        }
    }

    @SuppressLint("UnrememberedMutableState")
    @Composable
    fun MapScreen(viewModel: MapViewModel) {
        val context = LocalContext.current

        val markers by viewModel.markers.collectAsState()
        val cameraPosition by viewModel.cameraPosition.collectAsState()
        val selectedCoordinates by viewModel.selectedCoordinates.collectAsState()

        val locationPermissionGranted = remember { mutableStateOf(false) }
        val fusedLocationClient = LocationServices.getFusedLocationProviderClient(context)
        val location = remember { mutableStateOf<Location?>(null) }
        val cameraPositionState = rememberCameraPositionState { position = cameraPosition }
        val markerToDelete = remember { mutableStateOf<MapMarker?>(null) }

        val inclinacionCamara by remember { mutableFloatStateOf(0f) } //45f
        val orientacionCamara by remember { mutableFloatStateOf(90f) }
        val zoomCamara by remember { mutableFloatStateOf(15f) }


        val mapProperties = remember(locationPermissionGranted.value) {
            MapProperties(
                mapType = MapType.HYBRID,
                isMyLocationEnabled = locationPermissionGranted.value
            )
        }


        val locationPermissionLauncher = rememberLauncherForActivityResult(
            ActivityResultContracts.RequestPermission()
        ) { granted ->
            locationPermissionGranted.value = granted
        }

        //Solicitamos permisos y manejamos ubicación en tiempo real.
        LaunchedEffect(locationPermissionGranted.value) {
            if (!locationPermissionGranted.value) {
                locationPermissionLauncher.launch(Manifest.permission.ACCESS_FINE_LOCATION)
            } else {
                if (ActivityCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION)
                    == PackageManager.PERMISSION_GRANTED
                ) {
                    fusedLocationClient.lastLocation.addOnSuccessListener { loc ->
                        location.value = loc
                        Log.d(TAG, "Location: ${loc?.latitude}, ${loc?.longitude}")
                    }
                }
            }
        }

        //Sincroniza la posición de la cámara con el estado del ViewModel.
        LaunchedEffect(cameraPosition) {
            //Con lo siguiene la actualización es inmediata.
//            cameraPositionState.move(
//                CameraUpdateFactory.newCameraPosition(cameraPosition)
//            )
//            cameraPositionState.position = cameraPosition
            //Con esto el movimiento de cámara es más suave.
            cameraPositionState.animate(
                update = CameraUpdateFactory.newCameraPosition(cameraPosition),
                durationMs = 400 //Duración de la animación (opcional)
            )
        }

        //Esto actualiza la posición de la cámara con la ubicación inicial / cada vez que mueva la cámara.
        LaunchedEffect(location.value) {
            location.value?.let { loc ->
                cameraPositionState.position = CameraPosition(
                    LatLng(loc.latitude, loc.longitude), // Coordenadas
                    zoomCamara, // Zoom
//                    cameraPositionState.position.tilt, // Mantener inclinación actual
//                    cameraPositionState.position.bearing // Mantener orientación actual
                    inclinacionCamara, // Mantener inclinación actual
                    orientacionCamara // Mantener orientación actual
                )
            }
        }

        Column(modifier = Modifier.fillMaxSize()) {
            GoogleMap(
                modifier = Modifier
                    .systemBarsPadding()
                    .fillMaxWidth()
                    .height(500.dp),
                cameraPositionState = cameraPositionState,
                properties = mapProperties,
                uiSettings = MapUiSettings(
                    myLocationButtonEnabled = true,
                    tiltGesturesEnabled = true,
                    rotationGesturesEnabled = true
                ),
                onMapLongClick = { latLng ->
                    viewModel.addMarker(latLng)
                    viewModel.selectCoordinates(latLng)
                    viewModel.updateCoordinates(latLng)
//                    viewModel.updateCameraPosition(latLng)
                },
                onPOIClick = { poi ->
                    Toast.makeText(context, "POI: ${poi.name}", Toast.LENGTH_SHORT).show()
                    viewModel.selectCoordinates(poi.latLng)
                    viewModel.updateCoordinates(poi.latLng)
//                    viewModel.updateCameraPosition(poi.latLng)
                },
                onMapClick = { latLng ->
                    viewModel.selectCoordinates(latLng)
                    viewModel.updateCoordinates(latLng)
                    viewModel.updateCameraPosition(latLng, cameraPositionState.position.zoom, cameraPositionState.position.tilt, cameraPositionState.position.bearing) //Para mantener el zoom actual.
                },
                onMyLocationButtonClick = {
                    viewModel.irAHome()
                    Toast.makeText(context, "Volviendo a casa", Toast.LENGTH_SHORT).show()
                    true
                },
                onMapLoaded = {
                    Log.d(TAG, "onMapLoaded")
                },
                //Se lanza cuando pulsamos en el punto azul de mi localización en tiempo real.
                onMyLocationClick = {
                    viewModel.updateCoordinates(LatLng(it.latitude,it.longitude))
                    Toast.makeText(context, "Estoy aquí", Toast.LENGTH_SHORT).show()
                }
            ) {

                //Dibuja los marcadores almacenados en el viewmodel, usando MarkerInfoWindow.
//                markers.forEach { marker ->
//                    MarkerInfoWindow(
//                        state = MarkerState(position = marker.position),
//                        title = marker.title,
//                        snippet = marker.snippet,
//                        onInfoWindowClick = {
//                            viewModel.removeMarker(marker)
//                            Toast.makeText(context, "Marcador eliminado", Toast.LENGTH_SHORT).show()
//                        },
//                        onInfoWindowLongClick = {
//                            Toast.makeText(context, "Haciendo long click en el título del marcador", Toast.LENGTH_SHORT).show()
//                        }
//                    ) { _ ->
//                        Column(modifier = Modifier.padding(4.dp)) {
//                            Text(marker.title)
//                            marker.snippet?.let { Text(it) }
//                        }
//                    }
//                }
                //Dibuja los marcadores almacenados en el viewmodel, usando Marker..
                markers.forEach { marker ->
                    Marker(
                        state = MarkerState(position = marker.position),
                        title = marker.title,
                        snippet = marker.snippet,
                        onClick = {
                            Toast.makeText(context, "Marcador pulsado ${it.title},${it.snippet}", Toast.LENGTH_SHORT).show()
                            //Toast.makeText(context, "Marcador pulsado ${it.position.latitude}, ${it.position.longitude}", Toast.LENGTH_SHORT).show()
                            false
                        },
                        onInfoWindowLongClick = {
                            markerToDelete.value = marker
                        }
                    )
                }

                //Podemos dibujar figuras geométricas entre o alrededor de posiciones.
                location.value?.let {
                    //Esto dibuja una línea entre la ubicación del usuario y el marcador.
                        Polyline(
                            points = listOf(viewModel.cameraPosition.collectAsState().value.target, viewModel.home),
                            color = Color.Blue,
                            width = 9f
                        )

                    //Esto dibuja un círculo azul en la ubicación del usuario.
                    Circle(
                        center = LatLng(it.latitude, it.longitude),
                        radius = 70.0,
                        strokeColor = Color.Blue,
                        fillColor = Color.Blue.copy(alpha = 0.4f)
                    )
                }

                //Calculamos la distancia entre la ubicación del usuario y el marcador.
                //Se podía haber puesto en el bloque anterior pero aquí puede que quede más claro.
                location.value?.let { loc ->
                    val userLocation = Location("")
                    userLocation.latitude = viewModel.cameraPosition.collectAsState().value.target.latitude
                    userLocation.longitude = viewModel.cameraPosition.collectAsState().value.target.longitude

                    val markerLocation = Location("")
                    markerLocation.latitude = viewModel.home.latitude
                    markerLocation.longitude = viewModel.home.longitude

                    val distanceInMeters = userLocation.distanceTo(markerLocation)
                    Log.e(TAG, "Distancia: $distanceInMeters metros")
                }
            }

            Spacer(modifier = Modifier.height(16.dp))

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                OutlinedTextField(
                    value = selectedCoordinates?.latitude?.toString().orEmpty(),
                    onValueChange = {},
                    label = { Text("Latitude") },
                    modifier = Modifier.weight(1f).padding(end = 8.dp)
                )
                OutlinedTextField(
                    value = selectedCoordinates?.longitude?.toString().orEmpty(),
                    onValueChange = {},
                    label = { Text("Longitude") },
                    modifier = Modifier.weight(1f).padding(start = 8.dp)
                )
            }

            markerToDelete.value?.let { marker ->
                AlertDialog(
                    onDismissRequest = { markerToDelete.value = null },
                    title = { Text("Eliminar marcador") },
                    text = { Text("¿Quieres eliminar \"${marker.title}\"?") },
                    confirmButton = {
                        TextButton(onClick = {
                            viewModel.removeMarker(marker)
                            markerToDelete.value = null
                            Toast.makeText(context, "Marcador eliminado", Toast.LENGTH_SHORT).show()
                        }) { Text("Eliminar") }
                    },
                    dismissButton = {
                        TextButton(onClick = { markerToDelete.value = null }) { Text("Cancelar") }
                    }
                )
            }

        }


    }

}


# MapsCompose - Apuntes para DAM2

Proyecto de ejemplo para aprender a integrar **Google Maps** en una app Android moderna usando **Jetpack Compose**, el patrón **MVVM** y la librería **Maps Compose**.

## 1. Objetivo del proyecto

La app muestra un mapa interactivo y permite:

- Visualizar Google Maps dentro de Compose.
- Pedir permisos de ubicación en tiempo de ejecución.
- Obtener la última ubicación conocida del dispositivo.
- Mover la cámara del mapa con animación.
- Añadir marcadores con pulsación larga sobre el mapa.
- Mostrar coordenadas seleccionadas en pantalla.
- Eliminar un marcador mediante pulsación larga en su ventana de información, con confirmación previa.
- Dibujar un círculo sobre la ubicación del usuario.
- Responder a eventos: click en mapa, click en POI, click en "Mi ubicación", botón de localización.

## 2. Tecnologías y librerías

| Tecnología | Uso |
|---|---|
| Kotlin | Lenguaje principal |
| Jetpack Compose | UI declarativa |
| Material 3 | Componentes visuales (`AlertDialog`, `OutlinedTextField`, `TextButton`) |
| ViewModel + StateFlow | Estado y lógica de pantalla (MVVM) |
| Google Maps SDK for Android | Motor del mapa |
| Maps Compose | Composables para usar Maps en Compose |
| Fused Location Provider | Obtención de ubicación del dispositivo |

Dependencias relevantes en `app/build.gradle.kts`:

```kotlin
implementation("com.google.android.gms:play-services-maps:19.0.0")
implementation("com.google.maps.android:maps-compose:6.4.1")
implementation("com.google.android.gms:play-services-location:21.3.0")
```

## 3. Configuración previa (imprescindible)

### 3.1. Obtener API Key de Google Maps

1. Entra en [Google Cloud Console](https://console.cloud.google.com/).
2. Crea o selecciona un proyecto.
3. Habilita **Maps SDK for Android**.
4. Ve a **APIs & Services > Credentials** y crea una **API Key**.
5. Restringe la clave (recomendado):
   - Tipo: Android apps.
   - Añade paquete: `com.example.mapscompose`.
   - Añade la huella SHA-1 de tu certificado de debug/release.

> Importante: no publiques la API key en repositorios públicos. En proyectos reales, usa `secrets-gradle-plugin` o variables seguras.

### 3.2. Añadir la API Key al Manifest

Archivo: `app/src/main/AndroidManifest.xml`

```xml
<meta-data
    android:name="com.google.android.geo.API_KEY"
    android:value="TU_API_KEY_AQUI" />
```

### 3.3. Permisos necesarios

```xml
<uses-permission android:name="android.permission.INTERNET" />
<uses-permission android:name="android.permission.ACCESS_FINE_LOCATION" />
<uses-permission android:name="android.permission.ACCESS_COARSE_LOCATION" />
```

- `INTERNET`: descarga de teselas/datos del mapa.
- `FINE/COARSE_LOCATION`: ubicación del usuario. Se solicitan en tiempo de ejecución.

## 4. Estructura del proyecto

```text
app/src/main/java/com/example/mapscompose/
├── MainActivity.kt                  # UI Compose, mapa, permisos, eventos
└── ui/theme/screen_map/
    ├── MapViewModel.kt              # Estado y lógica (MVVM)
    └── MapMarker.kt                 # Modelo de datos del marcador
```

## 5. Modelo de datos: `MapMarker`

Archivo: `ui/theme/screen_map/MapMarker.kt`

```kotlin
data class MapMarker(
    val position: LatLng,
    val title: String,
    val snippet: String? = null
)
```

Representa un marcador del mapa: posición geográfica, título y descripción opcional.

## 6. ViewModel: estado y lógica

Archivo: `ui/theme/screen_map/MapViewModel.kt`

### 6.1. Estado con StateFlow

El ViewModel expone estado inmutable a la UI:

```kotlin
private val _markers = MutableStateFlow<List<MapMarker>>(emptyList())
val markers: StateFlow<List<MapMarker>> = _markers

private val _cameraPosition = MutableStateFlow(...)
val cameraPosition: StateFlow<CameraPosition> = _cameraPosition

private val _selectedCoordinates = MutableStateFlow<LatLng?>(null)
val selectedCoordinates: StateFlow<LatLng?> = _selectedCoordinates
```

La UI se suscribe con `collectAsState()` y se recompone automáticamente cuando cambia el estado.

### 6.2. Funciones principales

| Función | Qué hace |
|---|---|
| `addMarker(latLng, title, snippet)` | Añade un marcador a la lista |
| `removeMarker(marker)` | Elimina un marcador |
| `irAHome()` | Mueve la cámara a la posición "home" manteniendo zoom/tilt/bearing actuales |
| `updateCameraPosition(...)` | Actualiza la cámara; permite conservar zoom/tilt/bearing |
| `updateCoordinates(latLng)` | Actualiza lat/lng como strings |
| `selectCoordinates(latLng)` | Guarda las coordenadas seleccionadas |

### 6.3. Posición inicial

`home` apunta al CIFP Virgen de Gracia:

```kotlin
val home = LatLng(38.693245786259595, -4.108508457997148)
```

La cámara inicial se crea con `CameraPosition.Builder()` definiendo `target`, `zoom`, `tilt` y `bearing`.

## 7. UI y mapa: `MainActivity`

Archivo: `MainActivity.kt`

### 7.1. Inicialización

```kotlin
class MainActivity : ComponentActivity() {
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
}
```

### 7.2. Estados en Compose

```kotlin
val markers by viewModel.markers.collectAsState()
val cameraPosition by viewModel.cameraPosition.collectAsState()
val selectedCoordinates by viewModel.selectedCoordinates.collectAsState()

val locationPermissionGranted = remember { mutableStateOf(false) }
val location = remember { mutableStateOf<Location?>(null) }
val cameraPositionState = rememberCameraPositionState { position = cameraPosition }
val markerToDelete = remember { mutableStateOf<MapMarker?>(null) }
```

- `collectAsState()`: observa StateFlow del ViewModel.
- `remember { mutableStateOf(...) }`: estado local de UI.
- `markerToDelete`: controla si se muestra el AlertDialog de borrado.

### 7.3. Permisos de ubicación

Se usa el launcher moderno de Activity Result:

```kotlin
val locationPermissionLauncher = rememberLauncherForActivityResult(
    ActivityResultContracts.RequestPermission()
) { granted ->
    locationPermissionGranted.value = granted
}
```

En `LaunchedEffect(locationPermissionGranted.value)`:

- Si no hay permiso, se solicita `ACCESS_FINE_LOCATION`.
- Si hay permiso, se obtiene la última ubicación con `FusedLocationProviderClient`.

```kotlin
fusedLocationClient.lastLocation.addOnSuccessListener { loc ->
    location.value = loc
}
```

### 7.4. Configuración del mapa

```kotlin
val mapProperties = remember(locationPermissionGranted.value) {
    MapProperties(
        mapType = MapType.HYBRID,
        isMyLocationEnabled = locationPermissionGranted.value
    )
}
```

> Buenas práctica: `isMyLocationEnabled` solo debe ser `true` cuando el permiso está concedido; si no, puede provocar `SecurityException`.

Opciones de UI del mapa:

```kotlin
uiSettings = MapUiSettings(
    myLocationButtonEnabled = true,
    tiltGesturesEnabled = true,
    rotationGesturesEnabled = true
)
```

### 7.5. Composable `GoogleMap`

```kotlin
GoogleMap(
    modifier = Modifier.systemBarsPadding().fillMaxWidth().height(500.dp),
    cameraPositionState = cameraPositionState,
    properties = mapProperties,
    uiSettings = mapUiSettings,
    onMapLongClick = { ... },
    onPOIClick = { ... },
    onMapClick = { ... },
    onMyLocationButtonClick = { ... },
    onMyLocationClick = { ... }
) { ... }
```

### 7.6. Eventos del mapa

| Evento | Comportamiento |
|---|---|
| `onMapLongClick` | Añade marcador, selecciona y actualiza coordenadas |
| `onPOIClick` | Muestra Toast con el nombre del POI y actualiza coordenadas |
| `onMapClick` | Actualiza coordenadas y mueve cámara manteniendo zoom/tilt/bearing |
| `onMyLocationButtonClick` | Vuelve a `home` (comportamiento personalizado) y devuelve `true` |
| `onMyLocationClick` | Actualiza coordenadas con la posición real del usuario |

### 7.7. Marcadores y borrado con confirmación

Los marcadores se dibujan recorriendo el StateFlow:

```kotlin
markers.forEach { marker ->
    Marker(
        state = MarkerState(position = marker.position),
        title = marker.title,
        snippet = marker.snippet,
        onClick = { false },
        onInfoWindowLongClick = {
            markerToDelete.value = marker
        }
    )
}
```

- `onClick = { false }`: permite el comportamiento por defecto (mostrar ventana de información).
- `onInfoWindowLongClick`: **el long click se detecta sobre la ventana de información del marcador**, no sobre el icono. Al hacerlo, se guarda el marcador a eliminar.

El `AlertDialog` confirma el borrado:

```kotlin
markerToDelete.value?.let { marker ->
    AlertDialog(
        onDismissRequest = { markerToDelete.value = null },
        title = { Text("Eliminar marcador") },
        text = { Text("¿Quieres eliminar \"${marker.title}\"?") },
        confirmButton = {
            TextButton(onClick = {
                viewModel.removeMarker(marker)
                markerToDelete.value = null
            }) { Text("Eliminar") }
        },
        dismissButton = {
            TextButton(onClick = { markerToDelete.value = null }) { Text("Cancelar") }
        }
    )
}
```

### 7.8. Cámara y animación

El estado de cámara se crea con:

```kotlin
val cameraPositionState = rememberCameraPositionState { position = cameraPosition }
```

Cuando cambia `cameraPosition` en el ViewModel, se anima:

```kotlin
LaunchedEffect(cameraPosition) {
    cameraPositionState.animate(
        update = CameraUpdateFactory.newCameraPosition(cameraPosition),
        durationMs = 400
    )
}
```

### 7.9. Dibujar formas

Ejemplo de círculo alrededor de la ubicación del usuario:

```kotlin
Circle(
    center = LatLng(it.latitude, it.longitude),
    radius = 70.0,
    strokeColor = Color.Blue,
    fillColor = Color.Blue.copy(alpha = 0.4f)
)
```

El proyecto también incluye código comentado para `Polyline`.

### 7.10. Mostrar coordenadas seleccionadas

Debajo del mapa se muestran latitud y longitud en dos `OutlinedTextField` de solo lectura:

```kotlin
OutlinedTextField(
    value = selectedCoordinates?.latitude?.toString().orEmpty(),
    onValueChange = {},
    label = { Text("Latitude") }
)
```

## 8. Flujo de funcionamiento

1. La app arranca y muestra el mapa centrado en `home`.
2. Solicita permiso de ubicación.
3. Si se concede, activa "Mi ubicación" y obtiene la última localización.
4. El usuario puede:
   - Pulsar largo en el mapa: crea marcador.
   - Pulsar un marcador: se muestra su info window.
   - Mantener pulsada la info window: aparece diálogo para eliminar.
   - Pulsar en el mapa: actualiza coordenadas.
   - Pulsar un POI: muestra su nombre.
5. Las coordenadas seleccionadas se muestran en los campos inferiores.

## 9. Ejecución del proyecto

1. Abre el proyecto en Android Studio.
2. Configura tu API Key en `AndroidManifest.xml`.
3. Comprueba que tienes un emulador o dispositivo con Google Play Services.
4. Ejecuta la app.

Desde terminal:

```bash
./gradlew :app:assembleDebug
```

## 10. Problemas comunes

| Problema | Causa probable | Solución |
|---|---|---|
| Mapa en gris/vacío | API Key inválida, no configurada o sin Maps SDK habilitado | Revisar clave, restricciones y API habilitada en Google Cloud |
| `SecurityException` al activar ubicación | `isMyLocationEnabled=true` sin permiso | Activarlo solo cuando el permiso esté concedido |
| No aparece ubicación | Permiso denegado, GPS desactivado o emulador sin ubicación | Conceder permiso y configurar ubicación en el emulador |
| No compila por versiones | Incompatibilidad Kotlin/AGP/dependencias | Alinear versiones de Maps Compose, Kotlin y AGP |
| Long click no borra | Se pulsa el marcador, no la info window | Pulsar marcador para abrir info window y hacer long click sobre ella |

## 11. Posibles mejoras para practicar

- Pedir permiso con rationale y pantalla de ajuste cuando se deniegue.
- Guardar marcadores en Room o DataStore.
- Personalizar info window con `MarkerInfoWindow(content = ...)`.
- Permitir editar título/snippet del marcador.
- Usar `rememberUpdatedMarkerState` o clustering para muchos marcadores.
- Implementar seguimiento de ubicación en tiempo real con `LocationCallback`.
- Mover la API Key a `secrets.properties`.

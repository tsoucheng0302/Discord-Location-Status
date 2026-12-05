package app.discordlocation

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.location.Geocoder
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import com.google.android.gms.location.*
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.util.Locale
import java.util.concurrent.Executors

private val Ink = Color(0xFF24272B)
private val Paper = Color(0xFFF4F3F0)
private val Green = Color(0xFF34C759)

class MainActivity : ComponentActivity() {
    private val prefs by lazy { getSharedPreferences("settings", Context.MODE_PRIVATE) }
    private val worker = Executors.newSingleThreadExecutor()
    private val locationClient by lazy { LocationServices.getFusedLocationProviderClient(this) }
    private var locationCallback: LocationCallback? = null
    private var enabled by mutableStateOf(false)
    private var status by mutableStateOf("Location sharing is off")
    private var settingsOpen by mutableStateOf(false)
    private val fields = mutableStateMapOf("coordinates" to true, "country" to false, "city" to true, "district" to false)
    private var language by mutableStateOf("中文")
    private var appearance by mutableStateOf("自動")

    private val locationPermission = registerForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { result ->
        if (result.values.any { it }) startUpdates() else { enabled = false; status = "Location permission is required" }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        fields.keys.toList().forEach { key -> fields[key] = prefs.getBoolean(key, key == "coordinates" || key == "city") }
        language = prefs.getString("language", "中文") ?: "中文"
        appearance = prefs.getString("appearance", "自動") ?: "自動"
        setContent { Screen() }
    }

    override fun onDestroy() {
        stopUpdates()
        worker.shutdown()
        super.onDestroy()
    }

    private fun toggle(on: Boolean) {
        if (!on) { enabled = false; status = "Location sharing is off"; stopUpdates(); send(JSONObject().put("active", false)); return }
        val fine = ContextCompat.checkSelfPermission(this, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED
        val coarse = ContextCompat.checkSelfPermission(this, Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED
        if (fine || coarse) startUpdates() else locationPermission.launch(arrayOf(Manifest.permission.ACCESS_COARSE_LOCATION, Manifest.permission.ACCESS_FINE_LOCATION))
    }

    @Suppress("MissingPermission")
    private fun startUpdates() {
        enabled = true
        status = if (language == "中文") "正在取得位置…" else "Getting location…"
        val request = LocationRequest.Builder(Priority.PRIORITY_BALANCED_POWER_ACCURACY, 60_000L).setMinUpdateIntervalMillis(30_000L).build()
        val callback = object : LocationCallback() {
            override fun onLocationResult(result: LocationResult) { result.lastLocation?.let(::publishLocation) }
        }
        locationCallback = callback
        locationClient.requestLocationUpdates(request, callback, mainLooper).addOnFailureListener { status = "Could not start location updates" }
    }

    private fun stopUpdates() { locationCallback?.let { locationClient.removeLocationUpdates(it) }; locationCallback = null }

    @Suppress("DEPRECATION")
    private fun publishLocation(location: android.location.Location) {
        if (!enabled) return
        val data = JSONObject().put("active", true)
        if (fields["coordinates"] == true) data.put("coordinates", String.format(Locale.US, "%.5f, %.5f", location.latitude, location.longitude))
        try {
            val address = Geocoder(this, Locale.getDefault()).getFromLocation(location.latitude, location.longitude, 1)?.firstOrNull()
            if (address != null) {
                if (fields["country"] == true) data.put("country", address.countryName ?: "")
                if (fields["city"] == true) data.put("city", address.locality ?: address.subAdminArea ?: "")
                if (fields["district"] == true) data.put("district", address.subLocality ?: address.subAdminArea ?: "")
            }
        } catch (_: Exception) { }
        val names = listOf(data.optString("city"), data.optString("district")).filter { it.isNotBlank() }
        status = names.joinToString(" · ").ifBlank { if (data.has("coordinates")) data.getString("coordinates") else "Location ready" }
        send(data)
    }

    private fun send(data: JSONObject) {
        val base = prefs.getString("bridgeUrl", "")?.trimEnd('/') ?: ""
        val token = prefs.getString("token", "") ?: ""
        if (base.isBlank() || token.isBlank()) { if (enabled) status = if (language == "中文") "請先在設定輸入橋接資訊" else "Add bridge details in Settings"; return }
        worker.execute {
            try {
                val connection = URL("$base/location").openConnection() as HttpURLConnection
                connection.requestMethod = "POST"
                connection.connectTimeout = 3500
                connection.readTimeout = 3500
                connection.doOutput = true
                connection.setRequestProperty("Content-Type", "application/json")
                connection.setRequestProperty("Authorization", "Bearer $token")
                connection.outputStream.use { it.write(data.toString().toByteArray(Charsets.UTF_8)) }
                val code = connection.responseCode
                connection.disconnect()
                if (code !in 200..299) runOnUiThread { status = "Bridge error ($code)" }
            } catch (_: Exception) { runOnUiThread { status = "Bridge unavailable — check Wi-Fi and Settings" } }
        }
    }

    @Composable
    private fun Screen() {
        val dark = when (appearance) { "深色" -> true; "淺色" -> false; else -> isSystemInDarkTheme() }
        val background = if (dark) Color(0xFF161719) else Paper
        val foreground = if (dark) Color(0xFFF6F4F0) else Ink
        MaterialTheme(colorScheme = if (dark) darkColorScheme(background = background, surface = background, onSurface = foreground) else lightColorScheme(background = background, surface = background, onSurface = foreground)) {
            Surface(Modifier.fillMaxSize(), color = background) {
                Box(Modifier.fillMaxSize()) {
                    TextButton(onClick = { settingsOpen = true }, modifier = Modifier.align(Alignment.TopStart).padding(12.dp)) { Text("☰", color = foreground, style = MaterialTheme.typography.headlineSmall) }
                    Column(Modifier.align(Alignment.Center).padding(30.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                        Text("LOCATION STATUS", color = foreground.copy(alpha = .52f), style = MaterialTheme.typography.labelLarge, letterSpacing = 3.sp)
                        Spacer(Modifier.height(38.dp))
                        Box(Modifier.width(142.dp).height(82.dp).shadow(8.dp, RoundedCornerShape(48.dp)).background(if (enabled) Green else Color(0xFFD7D7D2), RoundedCornerShape(48.dp)).clickable { toggle(!enabled) }.padding(8.dp), contentAlignment = if (enabled) Alignment.CenterEnd else Alignment.CenterStart) {
                            Box(Modifier.size(66.dp).shadow(3.dp, CircleShape).background(Color.White, CircleShape))
                        }
                        Spacer(Modifier.height(30.dp))
                        Text(if (language == "中文") { if (enabled) "正在分享位置" else "位置分享已暫停" } else { if (enabled) "Sharing location" else "Location is paused" }, color = foreground, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold)
                        Spacer(Modifier.height(8.dp))
                        Text(status, color = foreground.copy(alpha = .66f), style = MaterialTheme.typography.bodyMedium)
                        Spacer(Modifier.height(22.dp))
                        Text("Discord Rich Presence", color = foreground.copy(alpha = .46f), style = MaterialTheme.typography.labelMedium)
                    }
                    if (settingsOpen) SettingsDialog(dark)
                }
            }
        }
    }

    @Composable
    private fun SettingsDialog(dark: Boolean) {
        val foreground = if (dark) Color.White else Ink
        var url by remember { mutableStateOf(prefs.getString("bridgeUrl", "") ?: "") }
        var token by remember { mutableStateOf(prefs.getString("token", "") ?: "") }
        AlertDialog(
            onDismissRequest = { settingsOpen = false },
            title = { Text(if (language == "中文") "設定" else "Settings") },
            text = {
                Column(Modifier.heightIn(max = 540.dp).widthIn(min = 260.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                    Text(if (language == "中文") "顯示欄位" else "Fields to share", fontWeight = FontWeight.SemiBold)
                    val labels = if (language == "中文") mapOf("coordinates" to "經緯度", "country" to "國家", "city" to "縣市", "district" to "鄉鎮") else mapOf("coordinates" to "Coordinates", "country" to "Country", "city" to "City", "district" to "District")
                    labels.forEach { (key, label) -> Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) { Text(label, color = foreground, modifier = Modifier.weight(1f)); Switch(checked = fields[key] == true, onCheckedChange = { fields[key] = it }) } }
                    Text(if (language == "中文") "顯示語言" else "Language", fontWeight = FontWeight.SemiBold)
                    ChoiceRow(listOf("中文", "English"), language) { language = it }
                    Text(if (language == "中文") "介面外觀" else "Appearance", fontWeight = FontWeight.SemiBold)
                    ChoiceRow(listOf("自動", "深色", "淺色"), appearance) { appearance = it }
                    OutlinedTextField(url, { url = it }, label = { Text("Desktop bridge URL") }, singleLine = true)
                    OutlinedTextField(token, { token = it }, label = { Text("Pairing token") }, singleLine = true)
                }
            },
            confirmButton = { TextButton(onClick = { prefs.edit().putString("bridgeUrl", url).putString("token", token).apply(); fields.forEach { (k, v) -> prefs.edit().putBoolean(k, v).apply() }; prefs.edit().putString("language", language).putString("appearance", appearance).apply(); settingsOpen = false }) { Text(if (language == "中文") "儲存" else "Save") } },
            dismissButton = { TextButton(onClick = { settingsOpen = false }) { Text(if (language == "中文") "關閉" else "Close") } }
        )
    }

    @Composable
    private fun ChoiceRow(options: List<String>, selected: String, onPick: (String) -> Unit) {
        Row { options.forEach { label -> FilterChip(selected = selected == label, onClick = { onPick(label) }, label = { Text(label) }, modifier = Modifier.padding(end = 4.dp)) } }
    }
}

package com.johnnydev.ev3remotedev

import android.app.Activity
import android.net.Uri
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.List
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import kotlinx.coroutines.delay
import java.io.File
import java.text.SimpleDateFormat
import java.util.*

class DevSettingsActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        
        WindowCompat.setDecorFitsSystemWindows(window, false)
        val controller = WindowInsetsControllerCompat(window, window.decorView)
        controller.hide(WindowInsetsCompat.Type.systemBars())
        controller.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE

        setContent {
            val prefs = getSharedPreferences("EV3Prefs", MODE_PRIVATE)
            var isDarkTheme by remember { mutableStateOf(prefs.getBoolean("isDarkTheme", true)) }
            
            MaterialTheme(colorScheme = if (isDarkTheme) darkColorScheme() else lightColorScheme()) {
                Surface(
                    modifier = Modifier.fillMaxSize(),
                    color = MaterialTheme.colorScheme.background
                ) {
                    DevSettingsScreen()
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DevSettingsScreen() {
    val context = LocalContext.current
    val prefs = context.getSharedPreferences("EV3Prefs", ComponentActivity.MODE_PRIVATE)
    val scrollState = rememberScrollState()

    var showSaveMessage by remember { mutableStateOf(false) }
    var updateProgress by remember { mutableFloatStateOf(0f) }
    var isUpdating by remember { mutableStateOf(false) }
    var updateSource by remember { mutableStateOf(prefs.getString("updateSource", "Stable") ?: "Stable") }
    var showSourceMenu by remember { mutableStateOf(false) }
    var showExperimentalWarning by remember { mutableStateOf(false) }

    // State variables
    var debugLogging by remember { mutableStateOf(prefs.getBoolean("debugLogging", false)) }
    var rawBluetoothData by remember { mutableStateOf(prefs.getBoolean("rawBluetoothData", false)) }
    var skipPermissionCheck by remember { mutableStateOf(prefs.getBoolean("skipPermissionCheck", false)) }
    var fakeBatteryEnabled by remember { mutableStateOf(prefs.getBoolean("fakeBatteryEnabled", false)) }
    var fakeBatteryLevel by remember { mutableIntStateOf(prefs.getInt("fakeBatteryLevel", 100)) }
    var connectionTimeout by remember { mutableFloatStateOf(prefs.getFloat("connectionTimeout", 10f)) }
    var showFps by remember { mutableStateOf(prefs.getBoolean("showFps", false)) }
    var lowLatencyBt by remember { mutableStateOf(prefs.getBoolean("lowLatencyBt", true)) }
    var experimentalEngine by remember { mutableStateOf(prefs.getBoolean("experimentalEngine", false)) }
    var commandInterval by remember { mutableFloatStateOf(prefs.getFloat("commandInterval", 50f)) }
    var vibrateOnCommand by remember { mutableStateOf(prefs.getBoolean("vibrateOnCommand", false)) }
    var showConsole by remember { mutableStateOf(prefs.getBoolean("showConsole", false)) }
    
    // Joystick/Input Settings
    var sensitivity by remember { mutableFloatStateOf(prefs.getFloat("sensitivity", 1.0f)) }
    var deadzone by remember { mutableFloatStateOf(prefs.getFloat("deadzone", 0.15f)) }

    // New Dev Settings
    var keepScreenOn by remember { mutableStateOf(prefs.getBoolean("keepScreenOn", false)) }
    var packetCapture by remember { mutableStateOf(prefs.getBoolean("packetCapture", false)) }
    var simulateLag by remember { mutableStateOf(prefs.getBoolean("simulateLag", false)) }
    var forceAllPorts by remember { mutableStateOf(prefs.getBoolean("forceAllPorts", false)) }
    
    // Profiles
    var activeProfile by remember { mutableStateOf(prefs.getString("activeProfile", "Default") ?: "Default") }
    val profileList = remember { mutableStateListOf<String>().apply { 
        addAll(prefs.getStringSet("profileList", setOf("Default", "Developer")) ?: setOf("Default", "Developer"))
    }}
    var newProfileName by remember { mutableStateOf("") }
    var showAddProfile by remember { mutableStateOf(false) }

    val exportLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/octet-stream")) { uri: Uri? ->
        uri?.let {
            try {
                context.contentResolver.openOutputStream(it)?.use { stream ->
                    val allPrefs = prefs.all
                    val sb = StringBuilder()
                    allPrefs.forEach { (key, value) -> sb.append("$key=$value\n") }
                    stream.write(sb.toString().toByteArray())
                    Toast.makeText(context, "Settings Exported!", Toast.LENGTH_SHORT).show()
                }
            } catch (e: Exception) {
                Toast.makeText(context, "Export failed: ${e.message}", Toast.LENGTH_SHORT).show()
            }
        }
    }

    val importLauncher = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri: Uri? ->
        uri?.let {
            try {
                context.contentResolver.openInputStream(it)?.use { stream ->
                    val content = stream.bufferedReader().use { reader -> reader.readText() }
                    val editor = prefs.edit()
                    content.lines().forEach { line ->
                        if (line.isBlank()) return@forEach
                        val parts = line.split("=", limit = 2)
                        if (parts.size == 2) {
                            val key = parts[0]
                            val value = parts[1]
                            when {
                                value == "true" || value == "false" -> editor.putBoolean(key, value.toBoolean())
                                value.toIntOrNull() != null -> editor.putInt(key, value.toInt())
                                value.toFloatOrNull() != null -> editor.putFloat(key, value.toFloat())
                                else -> editor.putString(key, value)
                            }
                        }
                    }
                    editor.apply()
                    Toast.makeText(context, "Settings Imported!", Toast.LENGTH_SHORT).show()
                    (context as? Activity)?.recreate()
                }
            } catch (e: Exception) {
                Toast.makeText(context, "Import failed: ${e.message}", Toast.LENGTH_SHORT).show()
            }
        }
    }

    LaunchedEffect(showSaveMessage) {
        if (showSaveMessage) {
            delay(2000)
            showSaveMessage = false
        }
    }

    if (showExperimentalWarning) {
        AlertDialog(
            onDismissRequest = { showExperimentalWarning = false },
            title = { Text("Experimental Features") },
            text = { Text("Warning: These features are unstable and intended for development only. Using them may cause unexpected behavior or crashes.") },
            confirmButton = {
                TextButton(onClick = {
                    prefs.edit().apply {
                        putBoolean("debugLogging", debugLogging)
                        putBoolean("rawBluetoothData", rawBluetoothData)
                        putBoolean("skipPermissionCheck", skipPermissionCheck)
                        putBoolean("fakeBatteryEnabled", fakeBatteryEnabled)
                        putInt("fakeBatteryLevel", fakeBatteryLevel)
                        putFloat("connectionTimeout", connectionTimeout)
                        putBoolean("showFps", showFps)
                        putBoolean("lowLatencyBt", lowLatencyBt)
                        putBoolean("experimentalEngine", experimentalEngine)
                        putFloat("commandInterval", commandInterval)
                        putBoolean("vibrateOnCommand", vibrateOnCommand)
                        putBoolean("showConsole", showConsole)
                        putString("updateSource", updateSource)
                        putBoolean("keepScreenOn", keepScreenOn)
                        putBoolean("packetCapture", packetCapture)
                        putBoolean("simulateLag", simulateLag)
                        putBoolean("forceAllPorts", forceAllPorts)
                        putFloat("sensitivity", sensitivity)
                        putFloat("deadzone", deadzone)
                        putString("activeProfile", activeProfile)
                        putStringSet("profileList", profileList.toSet())
                        apply()
                    }
                    showExperimentalWarning = false
                    showSaveMessage = true
                    Handler(Looper.getMainLooper()).postDelayed({
                        (context as? Activity)?.finish()
                    }, 2000)
                }) {
                    Text("Save & Exit", color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = {
                TextButton(onClick = { showExperimentalWarning = false }) {
                    Text("Cancel")
                }
            }
        )
    }

    if (showAddProfile) {
        AlertDialog(
            onDismissRequest = { showAddProfile = false },
            title = { Text("New Custom Profile") },
            text = {
                OutlinedTextField(
                    value = newProfileName,
                    onValueChange = { newProfileName = it },
                    label = { Text("Profile Name") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    if (newProfileName.isNotBlank() && !profileList.contains(newProfileName)) {
                        profileList.add(newProfileName)
                        newProfileName = ""
                        showAddProfile = false
                    }
                }) { Text("Add") }
            },
            dismissButton = {
                TextButton(onClick = { showAddProfile = false }) { Text("Cancel") }
            }
        )
    }

    Box(modifier = Modifier.fillMaxSize()) {
        Column(modifier = Modifier
            .fillMaxSize()
            .padding(top = 48.dp, bottom = 16.dp, start = 16.dp, end = 16.dp)
            .verticalScroll(scrollState)
        ) {
            Text("Developer Mode", style = MaterialTheme.typography.headlineMedium, color = MaterialTheme.colorScheme.error, fontWeight = FontWeight.ExtraBold)
            Text("Internal tools for EV3 hardware debugging", style = MaterialTheme.typography.bodySmall)

            Spacer(modifier = Modifier.height(24.dp))

            DevSection("Profile Management") {
                Text("Select Active Profile", style = MaterialTheme.typography.labelMedium)
                profileList.forEach { profile ->
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(vertical = 2.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        RadioButton(selected = activeProfile == profile, onClick = { activeProfile = profile })
                        Text(profile, modifier = Modifier.weight(1f))
                        if (profile != "Default" && profile != "Developer") {
                            IconButton(onClick = { 
                                if (activeProfile == profile) activeProfile = "Default"
                                profileList.remove(profile) 
                            }) {
                                Icon(Icons.Default.Delete, contentDescription = "Delete", tint = Color.Red, modifier = Modifier.size(18.dp))
                            }
                        }
                    }
                }
                Button(onClick = { showAddProfile = true }, modifier = Modifier.fillMaxWidth().padding(top = 8.dp)) {
                    Icon(Icons.Default.Add, contentDescription = null)
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Add Custom Profile")
                }
            }

            DevSection("Joystick & Input") {
                DevSlider("Global Sensitivity", sensitivity, 0.5f..2.5f, "x") { sensitivity = it }
                DevSlider("Input Deadzone", deadzone, 0.05f..0.5f, "") { deadzone = it }
            }

            DevSection("Communication") {
                DevSwitch("Low Latency BT", lowLatencyBt, Icons.Default.SettingsBluetooth) { lowLatencyBt = it }
                DevSwitch("Experimental Engine", experimentalEngine, Icons.Default.FlashOn) { experimentalEngine = it }
                DevSwitch("Packet Capture", packetCapture, Icons.Default.Description) { packetCapture = it }
                DevSwitch("Simulate Network Lag", simulateLag, Icons.Default.History) { simulateLag = it }
                DevSwitch("Force 4-Motor Sync", forceAllPorts, Icons.Default.Sync) { forceAllPorts = it }
                DevSlider("Command Interval", commandInterval, 10f..200f, "ms") { commandInterval = it }
                DevSlider("Timeout", connectionTimeout, 2f..30f, "s") { connectionTimeout = it }
            }

            DevSection("Interface & Debug") {
                DevSwitch("Debug Console", showConsole, Icons.Default.Info) { showConsole = it }
                DevSwitch("Keep Screen On", keepScreenOn, Icons.Default.ScreenLockRotation) { keepScreenOn = it }
                DevSwitch("FPS Overlay", showFps, Icons.Default.Speed) { showFps = it }
                DevSwitch("Detailed Logging", debugLogging, Icons.AutoMirrored.Filled.List) { debugLogging = it }
                DevSwitch("Raw Data Stream", rawBluetoothData, Icons.Default.Code) { rawBluetoothData = it }
                DevSwitch("Vibrate on TX", vibrateOnCommand, Icons.Default.Vibration) { vibrateOnCommand = it }
            }

            DevSection("System Simulation") {
                DevSwitch("Fake Battery", fakeBatteryEnabled, Icons.Default.BatteryChargingFull) { fakeBatteryEnabled = it }
                DevSlider("Battery Level", fakeBatteryLevel.toFloat(), 0f..100f, "%", enabled = fakeBatteryEnabled) { fakeBatteryLevel = it.toInt() }
                DevSwitch("Bypass Permissions", skipPermissionCheck, Icons.Default.Warning) { skipPermissionCheck = it }
            }

            DevSection("Data Management") {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(
                        onClick = {
                            val timeStamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.getDefault()).format(Date())
                            exportLauncher.launch("data-$timeStamp.ev3d")
                        },
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(Icons.Default.Save, contentDescription = null)
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Export")
                    }

                    Button(
                        onClick = { importLauncher.launch("*/*") },
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(Icons.Default.FileUpload, contentDescription = null)
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Import")
                    }
                }
            }

            DevSection("Software Updates") {
                Box {
                    OutlinedButton(onClick = { showSourceMenu = true }, modifier = Modifier.fillMaxWidth()) {
                        Icon(Icons.Default.Build, contentDescription = null)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Channel: $updateSource")
                    }
                    DropdownMenu(expanded = showSourceMenu, onDismissRequest = { showSourceMenu = false }) {
                        listOf("Stable", "Pre-Release (Beta)").forEach { source ->
                            DropdownMenuItem(text = { Text(source) }, onClick = {
                                updateSource = source
                                showSourceMenu = false
                            })
                        }
                    }
                }
                
                Spacer(modifier = Modifier.height(8.dp))

                if (isUpdating) {
                    LinearProgressIndicator(progress = { updateProgress }, modifier = Modifier.fillMaxWidth())
                    Text("Checking $updateSource channel...", fontSize = 12.sp)
                } else {
                    Button(
                        onClick = {
                            isUpdating = true
                            Handler(Looper.getMainLooper()).post(object : Runnable {
                                var p = 0f
                                override fun run() {
                                    p += 0.05f
                                    updateProgress = p
                                    if (p < 1f) Handler(Looper.getMainLooper()).postDelayed(this, 100)
                                    else {
                                        isUpdating = false
                                        Toast.makeText(context, "Update check complete: $updateSource", Toast.LENGTH_LONG).show()
                                    }
                                }
                            })
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(Icons.Default.Refresh, contentDescription = null)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Check for Updates")
                    }
                }
            }

            Spacer(modifier = Modifier.height(32.dp))

            Button(
                onClick = {
                    showExperimentalWarning = true
                },
                modifier = Modifier.fillMaxWidth(),
                colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error)
            ) {
                Text("Save & Exit Dev Mode")
            }
            
            Spacer(modifier = Modifier.height(32.dp))
        }

        // Overlay message
        AnimatedVisibility(
            visible = showSaveMessage,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = 64.dp)
        ) {
            Surface(
                color = Color.Black.copy(alpha = 0.8f),
                shape = RoundedCornerShape(24.dp)
            ) {
                Text(
                    "Settings Saved! 🛠️",
                    color = Color.White,
                    modifier = Modifier.padding(horizontal = 24.dp, vertical = 12.dp)
                )
            }
        }
    }
}

@Composable
fun DevSection(title: String, content: @Composable ColumnScope.() -> Unit) {
    Card(
        modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.3f))
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Text(title, style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary)
            Spacer(modifier = Modifier.height(12.dp))
            content()
        }
    }
}

@Composable
fun DevSwitch(label: String, checked: Boolean, icon: ImageVector, onCheckedChange: (Boolean) -> Unit) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(icon, contentDescription = null, modifier = Modifier.size(18.dp), tint = MaterialTheme.colorScheme.secondary)
            Spacer(modifier = Modifier.width(12.dp))
            Text(label, fontSize = 14.sp)
        }
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}

@Composable
fun DevSlider(label: String, value: Float, range: ClosedFloatingPointRange<Float>, unit: String, enabled: Boolean = true, onValueChange: (Float) -> Unit) {
    Column(modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
        Text("$label: ${"%.2f".format(value)}$unit", fontSize = 12.sp, color = if (enabled) Color.Unspecified else Color.Gray)
        Slider(
            value = value,
            onValueChange = onValueChange,
            valueRange = range,
            enabled = enabled,
            modifier = Modifier.height(24.dp)
        )
    }
}

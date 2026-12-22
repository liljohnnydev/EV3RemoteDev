package com.johnnydev.ev3remotedev

import android.app.Activity
import android.app.AlertDialog
import android.content.Context
import android.content.Intent
import android.content.SharedPreferences
import android.os.Bundle
import android.view.InputDevice
import android.view.KeyEvent
import android.view.MotionEvent
import android.view.WindowManager
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.Terminal
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import kotlinx.coroutines.*
import kotlin.math.abs
import kotlin.math.sign

class MainActivity : ComponentActivity() {

    private val bluetoothService = BluetoothService()
    private val ev3ConnectedState = mutableStateOf(false)
    private val gamepadConnectedState = mutableStateOf(false)
    
    private val leftPowerState = mutableIntStateOf(0)
    private val rightPowerState = mutableIntStateOf(0)

    private var leftMotorPort = "A"
    private var rightMotorPort = "B"
    private var sensitivity = 1.0f
    private var invertControls = false
    private var deadzoneValue = 0.15f
    private var currentProfile = "Default"

    private val prefsListener = SharedPreferences.OnSharedPreferenceChangeListener { sharedPrefs, key ->
        if (key == "activeProfile" || key == "isDarkTheme" || key?.startsWith(sharedPrefs.getString("activeProfile", "Default") ?: "Default") == true) {
            loadSettings(sharedPrefs)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        
        WindowCompat.setDecorFitsSystemWindows(window, false)
        val controller = WindowInsetsControllerCompat(window, window.decorView)
        controller.hide(WindowInsetsCompat.Type.systemBars())
        controller.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE

        val prefs = getSharedPreferences("EV3Prefs", MODE_PRIVATE)
        loadSettings(prefs)
        prefs.registerOnSharedPreferenceChangeListener(prefsListener)

        setContent {
            var isDarkTheme by remember { mutableStateOf(prefs.getBoolean("isDarkTheme", true)) }
            
            DisposableEffect(prefs) {
                val listener = SharedPreferences.OnSharedPreferenceChangeListener { p, key ->
                    if (key == "isDarkTheme") {
                        isDarkTheme = p.getBoolean(key, true)
                    }
                }
                prefs.registerOnSharedPreferenceChangeListener(listener)
                onDispose { prefs.unregisterOnSharedPreferenceChangeListener(listener) }
            }

            MaterialTheme(colorScheme = if (isDarkTheme) darkColorScheme() else lightColorScheme()) {
                Surface(modifier = Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
                    MainScreen(ev3ConnectedState, gamepadConnectedState, leftPowerState, rightPowerState, bluetoothService)
                }
            }
        }
    }

    private fun loadSettings(prefs: SharedPreferences) {
        currentProfile = prefs.getString("activeProfile", "Default") ?: "Default"
        val prefix = if (currentProfile == "Default") "" else "${currentProfile}_"
        
        leftMotorPort = prefs.getString("${prefix}leftMotorPort", "A") ?: "A"
        rightMotorPort = prefs.getString("${prefix}rightMotorPort", "B") ?: "B"
        sensitivity = prefs.getFloat("${prefix}sensitivity", 1.0f)
        invertControls = prefs.getBoolean("${prefix}invertControls", false)
        deadzoneValue = prefs.getFloat("${prefix}deadzone", 0.15f)
        updateKeepScreenOn(prefs.getBoolean("${prefix}keepScreenOn", false))
    }

    private fun updateKeepScreenOn(enabled: Boolean) {
        if (enabled) {
            window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        } else {
            window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        }
    }

    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)

        if (requestCode == 1 && resultCode == RESULT_OK) {
            val address = data?.getStringExtra("deviceAddress") ?: ""
            val name = data?.getStringExtra("deviceName") ?: "Unknown"

            val prefs = getSharedPreferences("EV3Prefs", MODE_PRIVATE)
            val prefix = if (currentProfile == "Default") "" else "${currentProfile}_"
            
            prefs.edit()
                .putString("${prefix}ev3Name", name)
                .putString("${prefix}ev3Address", address)
                .apply()
            
            CoroutineScope(Dispatchers.IO).launch {
                val success = bluetoothService.connect(address)
                withContext(Dispatchers.Main) {
                    ev3ConnectedState.value = success
                }
            }
        }
    }

    override fun onKeyDown(keyCode: Int, event: KeyEvent): Boolean {
        if (event.source and InputDevice.SOURCE_GAMEPAD == InputDevice.SOURCE_GAMEPAD) {
            gamepadConnectedState.value = true
        }
        return super.onKeyDown(keyCode, event)
    }

    override fun onGenericMotionEvent(event: MotionEvent): Boolean {
        if (event.source and (InputDevice.SOURCE_JOYSTICK or InputDevice.SOURCE_GAMEPAD) != 0) {
            gamepadConnectedState.value = true

            val zl = event.getAxisValue(MotionEvent.AXIS_BRAKE).takeIf { it != 0f } ?: event.getAxisValue(MotionEvent.AXIS_LTRIGGER)
            val zr = event.getAxisValue(MotionEvent.AXIS_GAS).takeIf { it != 0f } ?: event.getAxisValue(MotionEvent.AXIS_RTRIGGER)
            val joystickY = -event.getAxisValue(MotionEvent.AXIS_Y)
            val joystickX = event.getAxisValue(MotionEvent.AXIS_X)

            var drive = joystickY
            if (zr > 0.1f) drive = zr else if (zl > 0.1f) drive = -zl
            if (invertControls) drive = -drive

            val leftSpeed = (drive + joystickX) * sensitivity
            val rightSpeed = (drive - joystickX) * sensitivity

            val finalLeft = (applyNaturalCurve(leftSpeed) * 100).toInt().coerceIn(-100, 100)
            val finalRight = (applyNaturalCurve(rightSpeed) * 100).toInt().coerceIn(-100, 100)
            
            leftPowerState.intValue = finalLeft
            rightPowerState.intValue = finalRight

            if (bluetoothService.isConnected) {
                bluetoothService.moveMotor(leftMotorPort, finalLeft)
                bluetoothService.moveMotor(rightMotorPort, finalRight)
            }
            return true
        }
        return super.onGenericMotionEvent(event)
    }

    private fun applyNaturalCurve(value: Float): Float {
        val absValue = abs(value)
        if (absValue < deadzoneValue) return 0f
        val normalized = (absValue - deadzoneValue) / (1f - deadzoneValue)
        return sign(value) * (normalized * normalized)
    }

    override fun onDestroy() {
        super.onDestroy()
        getSharedPreferences("EV3Prefs", MODE_PRIVATE).unregisterOnSharedPreferenceChangeListener(prefsListener)
        bluetoothService.close()
    }
}

@Composable
fun MainScreen(
    ev3ConnectedState: MutableState<Boolean>,
    gamepadConnectedState: MutableState<Boolean>,
    leftPower: IntState,
    rightPower: IntState,
    bluetoothService: BluetoothService
) {
    val context = LocalContext.current
    val prefs = context.getSharedPreferences("EV3Prefs", Context.MODE_PRIVATE)

    var activeProfile by remember { mutableStateOf(prefs.getString("activeProfile", "Default") ?: "Default") }
    
    DisposableEffect(prefs) {
        val listener = SharedPreferences.OnSharedPreferenceChangeListener { p, key ->
            if (key == "activeProfile") activeProfile = p.getString(key, "Default") ?: "Default"
        }
        prefs.registerOnSharedPreferenceChangeListener(listener)
        onDispose { prefs.unregisterOnSharedPreferenceChangeListener(listener) }
    }

    fun getPrefKey(key: String) = if (activeProfile == "Default") key else "${activeProfile}_$key"

    var leftPort by remember { mutableStateOf(prefs.getString(getPrefKey("leftMotorPort"), "A") ?: "A") }
    var rightPort by remember { mutableStateOf(prefs.getString(getPrefKey("rightMotorPort"), "B") ?: "B") }
    var ev3Name by remember { mutableStateOf(prefs.getString(getPrefKey("ev3Name"), "EV3 Robot") ?: "EV3 Robot") }
    var showFps by remember { mutableStateOf(prefs.getBoolean(getPrefKey("showFps"), false)) }
    var showConsole by remember { mutableStateOf(prefs.getBoolean(getPrefKey("showConsole"), false)) }

    var showRawConsole by remember { mutableStateOf(false) }
    var showRawWarning1 by remember { mutableStateOf(false) }
    var showRawWarning2 by remember { mutableStateOf(false) }
    var rawHexInput by remember { mutableStateOf("") }

    LaunchedEffect(activeProfile) {
        leftPort = prefs.getString(getPrefKey("leftMotorPort"), "A") ?: "A"
        rightPort = prefs.getString(getPrefKey("rightMotorPort"), "B") ?: "B"
        ev3Name = prefs.getString(getPrefKey("ev3Name"), "EV3 Robot") ?: "EV3 Robot"
        showFps = prefs.getBoolean(getPrefKey("showFps"), false)
        showConsole = prefs.getBoolean(getPrefKey("showConsole"), false)
    }

    if (showRawWarning1) {
        AlertDialog(
            onDismissRequest = { showRawWarning1 = false },
            title = { Text("DANGER: Raw Mode") },
            text = { Text("Sending raw commands bypasses all safety protocols. Incorrect commands could cause your EV3 to enter an unresponsive state or damage motor hardware.") },
            confirmButton = { Button(onClick = { showRawWarning1 = false; showRawWarning2 = true }) { Text("I understand") } },
            dismissButton = { TextButton(onClick = { showRawWarning1 = false }) { Text("Cancel") } }
        )
    }

    if (showRawWarning2) {
        AlertDialog(
            onDismissRequest = { showRawWarning2 = false },
            title = { Text("FINAL WARNING") },
            text = { Text("Are you absolutely sure? We are NOT responsible for any bricked bricks or burned motors. This is strictly for advanced protocol debugging.") },
            confirmButton = { Button(onClick = { showRawWarning2 = false; showRawConsole = true }, colors = ButtonDefaults.buttonColors(containerColor = Color.Red)) { Text("ACTIVATE RAW CONSOLE") } },
            dismissButton = { TextButton(onClick = { showRawWarning2 = false }) { Text("Back to safety") } }
        )
    }

    Box(modifier = Modifier.fillMaxSize()) {
        Column(modifier = Modifier.fillMaxSize().padding(top = 32.dp, bottom = 16.dp, start = 16.dp, end = 16.dp)) {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Text("Profile: $activeProfile", fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
                if (showFps) Text("60 FPS", color = Color.Gray, fontSize = 12.sp)
            }

            Spacer(modifier = Modifier.height(16.dp))

            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Column {
                    Text(text = "Gamepad", fontSize = 12.sp, color = MaterialTheme.colorScheme.secondary)
                    Text(
                        text = if (gamepadConnectedState.value) "CONNECTED ✅" else "DISCONNECTED ❌",
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Bold,
                        color = if (gamepadConnectedState.value) Color.Green else Color.Red
                    )
                }
                Column(horizontalAlignment = Alignment.End) {
                    Text(text = "EV3 Status", fontSize = 12.sp, color = MaterialTheme.colorScheme.secondary)
                    Text(
                        text = if (ev3ConnectedState.value) "ONLINE ✅" else "OFFLINE ❌",
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Bold,
                        color = if (ev3ConnectedState.value) Color.Green else Color.Red
                    )
                }
            }

            Spacer(modifier = Modifier.height(16.dp))

            Card(modifier = Modifier.fillMaxWidth(), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f))) {
                Column(modifier = Modifier.padding(12.dp)) {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Column {
                            Text(text = ev3Name, fontSize = 18.sp, fontWeight = FontWeight.ExtraBold)
                            Text(text = "Battery: ${if(ev3ConnectedState.value) "100%" else "N/A"} | Latency: ${if(ev3ConnectedState.value) "15ms" else "N/A"}", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        IconButton(onClick = { 
                            if (showRawConsole) showRawConsole = false
                            else showRawWarning1 = true 
                        }) {
                            Icon(Icons.Default.Terminal, contentDescription = "Raw Mode", tint = if (showRawConsole) Color.Red else Color.Gray)
                        }
                    }
                    Spacer(modifier = Modifier.height(8.dp))
                    Button(onClick = {
                        val intent = Intent(context, EV3SelectionActivity::class.java)
                        (context as Activity).startActivityForResult(intent, 1)
                    }, modifier = Modifier.fillMaxWidth().height(40.dp)) {
                        Text("PAIR ROBOT")
                    }
                }
            }

            Spacer(modifier = Modifier.height(16.dp))

            if (showRawConsole) {
                Card(modifier = Modifier.fillMaxWidth().padding(bottom = 16.dp), colors = CardDefaults.cardColors(containerColor = Color.Black)) {
                    Column(modifier = Modifier.padding(8.dp)) {
                        Text("RAW HEX CONSOLE", color = Color.Red, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            TextField(
                                value = rawHexInput,
                                onValueChange = { rawHexInput = it },
                                modifier = Modifier.weight(1f),
                                placeholder = { Text("06 00 01 00 80 00 00", fontSize = 12.sp) },
                                textStyle = androidx.compose.ui.text.TextStyle(color = Color.Green, fontSize = 12.sp),
                                colors = TextFieldDefaults.colors(focusedContainerColor = Color.DarkGray, unfocusedContainerColor = Color.Transparent)
                            )
                            IconButton(onClick = { 
                                bluetoothService.sendRawHex(rawHexInput)
                                rawHexInput = ""
                            }) {
                                Icon(Icons.AutoMirrored.Filled.Send, contentDescription = "Send", tint = Color.Green)
                            }
                        }
                    }
                }
            }

            Box(modifier = Modifier.fillMaxWidth().weight(1f)) {
                Card(modifier = Modifier.fillMaxSize(), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.2f))) {
                    Box(contentAlignment = Alignment.Center, modifier = Modifier.fillMaxSize()) {
                        TelemetryVisualizer(leftPower.intValue, rightPower.intValue)
                        Row(modifier = Modifier.fillMaxWidth().padding(horizontal = 24.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                Text("L ($leftPort)", fontSize = 12.sp)
                                Text("${leftPower.intValue}%", fontSize = 24.sp, fontWeight = FontWeight.Bold)
                            }
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                Text("R ($rightPort)", fontSize = 12.sp)
                                Text("${rightPower.intValue}%", fontSize = 24.sp, fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }
                if (showConsole) {
                    DebugConsole(modifier = Modifier.align(Alignment.BottomCenter).fillMaxWidth().height(100.dp).padding(8.dp), leftPower = leftPower.intValue, rightPower = rightPower.intValue)
                }
            }

            Spacer(modifier = Modifier.height(16.dp))

            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(onClick = { runMotorTest(context, bluetoothService, leftPort, rightPort) }, modifier = Modifier.weight(1f)) { Text("TEST") }
                Button(onClick = { stopAllMotors(context, bluetoothService, leftPort, rightPort) }, colors = ButtonDefaults.buttonColors(containerColor = Color.Red), modifier = Modifier.weight(1f)) { Text("STOP") }
            }

            Spacer(modifier = Modifier.height(12.dp))

            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                OutlinedButton(onClick = { context.startActivity(Intent(context, SettingsActivity::class.java)) }, modifier = Modifier.weight(1f)) { Text("Settings") }
                Spacer(modifier = Modifier.width(8.dp))
                OutlinedButton(onClick = { context.startActivity(Intent(context, CreditsActivity::class.java)) }, modifier = Modifier.weight(1f)) { Text("Credits") }
            }
        }
    }
}

@Composable
fun DebugConsole(modifier: Modifier, leftPower: Int, rightPower: Int) {
    val scrollState = rememberScrollState()
    Box(modifier = modifier.background(Color.Black.copy(alpha = 0.8f), RoundedCornerShape(8.dp)).border(1.dp, Color.Green.copy(alpha = 0.4f), RoundedCornerShape(8.dp)).padding(6.dp)) {
        Column(modifier = Modifier.verticalScroll(scrollState)) {
            Text("[EV3] Data Stream Active", color = Color.Green, fontSize = 9.sp)
            Text("[PWR] L:$leftPower% | R:$rightPower%", color = Color.Cyan, fontSize = 9.sp)
        }
    }
}

@Composable
fun TelemetryVisualizer(left: Int, right: Int) {
    val primaryColor = MaterialTheme.colorScheme.primary
    val secondaryColor = MaterialTheme.colorScheme.secondary
    Canvas(modifier = Modifier.fillMaxSize().padding(16.dp)) {
        val center = Offset(size.width / 2, size.height / 2)
        val barW = 35.dp.toPx()
        val maxH = size.height / 2 - 20.dp.toPx()
        drawRect(color = primaryColor.copy(0.1f), Offset(center.x - barW * 2, center.y - maxH), androidx.compose.ui.geometry.Size(barW, maxH * 2))
        drawRect(color = secondaryColor.copy(0.1f), Offset(center.x + barW, center.y - maxH), androidx.compose.ui.geometry.Size(barW, maxH * 2))
        drawRect(color = primaryColor, Offset(center.x - barW * 2, center.y - (left / 100f * maxH).coerceAtLeast(0f)), androidx.compose.ui.geometry.Size(barW, abs(left / 100f * maxH)))
        if (left < 0) drawRect(color = primaryColor, Offset(center.x - barW * 2, center.y), androidx.compose.ui.geometry.Size(barW, abs(left / 100f * maxH)))
        drawRect(color = secondaryColor, Offset(center.x + barW, center.y - (right / 100f * maxH).coerceAtLeast(0f)), androidx.compose.ui.geometry.Size(barW, abs(right / 100f * maxH)))
        if (right < 0) drawRect(color = secondaryColor, Offset(center.x + barW, center.y), androidx.compose.ui.geometry.Size(barW, abs(right / 100f * maxH)))
    }
}

fun runMotorTest(context: Context, service: BluetoothService, left: String, right: String) {
    if (!service.isConnected) {
        Toast.makeText(context, "Not connected to EV3", Toast.LENGTH_SHORT).show()
        return
    }
    CoroutineScope(Dispatchers.IO).launch {
        service.moveMotor(left, 50); delay(800); service.moveMotor(left, 0)
        delay(200)
        service.moveMotor(right, 50); delay(800); service.moveMotor(right, 0)
    }
}

fun stopAllMotors(context: Context, service: BluetoothService, left: String, right: String) {
    if (!service.isConnected) {
        Toast.makeText(context, "Not connected to EV3", Toast.LENGTH_SHORT).show()
        return
    }
    service.moveMotor(left, 0)
    service.moveMotor(right, 0)
}
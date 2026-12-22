package com.johnnydev.ev3remotedev

import android.app.Activity
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat

class SettingsActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        
        // Immersive Mode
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
                    SettingsScreen(onThemeChange = { isDarkTheme = it })
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(onThemeChange: (Boolean) -> Unit) {
    val context = LocalContext.current
    val prefs = context.getSharedPreferences("EV3Prefs", ComponentActivity.MODE_PRIVATE)
    val scrollState = rememberScrollState()

    // Existing settings
    var leftMotor by remember { mutableStateOf(prefs.getString("leftMotorPort", "A") ?: "A") }
    var rightMotor by remember { mutableStateOf(prefs.getString("rightMotorPort", "B") ?: "B") }
    var isDarkTheme by remember { mutableStateOf(prefs.getBoolean("isDarkTheme", true)) }
    var joystickSensitivity by remember { mutableStateOf(prefs.getFloat("sensitivity", 1.0f)) }
    var invertControls by remember { mutableStateOf(prefs.getBoolean("invertControls", false)) }

    // New settings
    var deadzone by remember { mutableStateOf(prefs.getFloat("deadzone", 0.15f)) }
    var maxPower by remember { mutableStateOf(prefs.getInt("maxPower", 100)) }
    var hapticFeedback by remember { mutableStateOf(prefs.getBoolean("hapticFeedback", true)) }
    var autoConnect by remember { mutableStateOf(prefs.getBoolean("autoConnect", false)) }

    val motorPorts = listOf("A", "B", "C", "D")

    Column(modifier = Modifier
        .fillMaxSize()
        .padding(top = 48.dp, bottom = 16.dp, start = 16.dp, end = 16.dp)
        .verticalScroll(scrollState)
    ) {
        Text("Settings", style = MaterialTheme.typography.headlineMedium)

        Spacer(modifier = Modifier.height(24.dp))

        // Motor Selection
        Text("Motor Configuration", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
        Spacer(modifier = Modifier.height(8.dp))
        
        Text("Left Motor Port", style = MaterialTheme.typography.bodyMedium)
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceEvenly
        ) {
            motorPorts.forEach { port ->
                Row(verticalAlignment = Alignment.CenterVertically) {
                    RadioButton(selected = (leftMotor == port), onClick = { leftMotor = port })
                    Text(port)
                }
            }
        }

        Spacer(modifier = Modifier.height(8.dp))

        Text("Right Motor Port", style = MaterialTheme.typography.bodyMedium)
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceEvenly
        ) {
            motorPorts.forEach { port ->
                Row(verticalAlignment = Alignment.CenterVertically) {
                    RadioButton(selected = (rightMotor == port), onClick = { rightMotor = port })
                    Text(port)
                }
            }
        }

        Spacer(modifier = Modifier.height(16.dp))
        HorizontalDivider()
        Spacer(modifier = Modifier.height(16.dp))

        // Appearance
        Text("Appearance", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text("Dark Theme")
            Switch(checked = isDarkTheme, onCheckedChange = { 
                isDarkTheme = it
                onThemeChange(it)
            })
        }

        Spacer(modifier = Modifier.height(16.dp))
        HorizontalDivider()
        Spacer(modifier = Modifier.height(16.dp))

        // Control Settings
        Text("Control Settings", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
        
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text("Invert Joysticks")
            Switch(checked = invertControls, onCheckedChange = { invertControls = it })
        }

        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text("Haptic Feedback")
            Switch(checked = hapticFeedback, onCheckedChange = { hapticFeedback = it })
        }

        Spacer(modifier = Modifier.height(16.dp))

        Text("Joystick Sensitivity: ${"%.1f".format(joystickSensitivity)}")
        Slider(
            value = joystickSensitivity,
            onValueChange = { joystickSensitivity = it },
            valueRange = 0.5f..2.0f
        )

        Text("Deadzone: ${"%.2f".format(deadzone)}")
        Slider(
            value = deadzone,
            onValueChange = { deadzone = it },
            valueRange = 0.05f..0.4f
        )

        Text("Max Motor Power: $maxPower%")
        Slider(
            value = maxPower.toFloat(),
            onValueChange = { maxPower = it.toInt() },
            valueRange = 10f..100f
        )

        Spacer(modifier = Modifier.height(16.dp))
        HorizontalDivider()
        Spacer(modifier = Modifier.height(16.dp))

        // Connection Settings
        Text("Connection", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text("Auto-reconnect on startup")
            Switch(checked = autoConnect, onCheckedChange = { autoConnect = it })
        }

        Spacer(modifier = Modifier.height(32.dp))

        Button(
            onClick = {
                if (leftMotor == rightMotor) {
                    Toast.makeText(context, "Error: Left and Right motors cannot be on the same port!", Toast.LENGTH_LONG).show()
                } else {
                    prefs.edit().apply {
                        putString("leftMotorPort", leftMotor)
                        putString("rightMotorPort", rightMotor)
                        putBoolean("isDarkTheme", isDarkTheme)
                        putBoolean("invertControls", invertControls)
                        putBoolean("hapticFeedback", hapticFeedback)
                        putBoolean("autoConnect", autoConnect)
                        putFloat("sensitivity", joystickSensitivity)
                        putFloat("deadzone", deadzone)
                        putInt("maxPower", maxPower)
                        apply()
                    }
                    Toast.makeText(context, "Settings Saved!", Toast.LENGTH_SHORT).show()
                    (context as? Activity)?.finish()
                }
            },
            modifier = Modifier.fillMaxWidth()
        ) {
            Text("Save & Exit")
        }
        
        Spacer(modifier = Modifier.height(16.dp))
    }
}

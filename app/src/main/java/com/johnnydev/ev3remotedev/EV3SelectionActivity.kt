package com.johnnydev.ev3remotedev

import android.Manifest
import android.app.Activity
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothDevice
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.core.content.IntentCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat

class EV3SelectionActivity : ComponentActivity() {

    private val bluetoothAdapter: BluetoothAdapter? by lazy {
        BluetoothAdapter.getDefaultAdapter()
    }

    private var discoveredDevices = mutableStateListOf<BluetoothDevice>()
    private var isScanning by mutableStateOf(false)
    private var permissionsGranted by mutableStateOf(false)

    private val receiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            when (intent.action) {
                BluetoothDevice.ACTION_FOUND -> {
                    val device = IntentCompat.getParcelableExtra(intent, BluetoothDevice.EXTRA_DEVICE, BluetoothDevice::class.java)
                    device?.let {
                        if (!discoveredDevices.any { existing -> existing.address == it.address }) {
                            discoveredDevices.add(it)
                        }
                    }
                }
                BluetoothAdapter.ACTION_DISCOVERY_STARTED -> isScanning = true
                BluetoothAdapter.ACTION_DISCOVERY_FINISHED -> isScanning = false
            }
        }
    }

    private val requestPermissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { results ->
        permissionsGranted = results.values.all { it }
        if (permissionsGranted) {
            startDiscovery()
        } else {
            Toast.makeText(this, "Bluetooth & Location permissions required", Toast.LENGTH_LONG).show()
        }
    }

    private val enableBluetoothLauncher = registerForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { result ->
        if (result.resultCode == Activity.RESULT_OK) {
            startDiscovery()
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // Immersive Mode
        WindowCompat.setDecorFitsSystemWindows(window, false)
        val controller = WindowInsetsControllerCompat(window, window.decorView)
        controller.hide(WindowInsetsCompat.Type.systemBars())
        controller.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE

        checkPermissions()

        val filter = IntentFilter().apply {
            addAction(BluetoothDevice.ACTION_FOUND)
            addAction(BluetoothAdapter.ACTION_DISCOVERY_STARTED)
            addAction(BluetoothAdapter.ACTION_DISCOVERY_FINISHED)
        }
        registerReceiver(receiver, filter)

        setContent {
            val prefs = getSharedPreferences("EV3Prefs", MODE_PRIVATE)
            val isDarkTheme = prefs.getBoolean("isDarkTheme", true)
            
            MaterialTheme(colorScheme = if (isDarkTheme) darkColorScheme() else lightColorScheme()) {
                Surface(
                    modifier = Modifier.fillMaxSize(),
                    color = MaterialTheme.colorScheme.background
                ) {
                    if (!permissionsGranted) {
                        PermissionRequiredScreen { checkPermissions() }
                    } else if (bluetoothAdapter?.isEnabled == false) {
                        BluetoothDisabledScreen { enableBluetooth() }
                    } else {
                        EV3DiscoveryScreen(
                            devices = discoveredDevices,
                            isScanning = isScanning,
                            onScanClick = { startDiscovery() },
                            onDeviceClick = { device -> selectDevice(device) }
                        )
                    }
                }
            }
        }
    }

    private fun checkPermissions() {
        val permissions = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            arrayOf(
                Manifest.permission.BLUETOOTH_SCAN,
                Manifest.permission.BLUETOOTH_CONNECT,
                Manifest.permission.ACCESS_FINE_LOCATION
            )
        } else {
            arrayOf(
                Manifest.permission.BLUETOOTH,
                Manifest.permission.BLUETOOTH_ADMIN,
                Manifest.permission.ACCESS_FINE_LOCATION
            )
        }

        if (permissions.all { ContextCompat.checkSelfPermission(this, it) == PackageManager.PERMISSION_GRANTED }) {
            permissionsGranted = true
            startDiscovery()
        } else {
            requestPermissionLauncher.launch(permissions)
        }
    }

    private fun startDiscovery() {
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.ACCESS_FINE_LOCATION) != PackageManager.PERMISSION_GRANTED) {
            return
        }
        
        if (bluetoothAdapter?.isDiscovering == true) {
            bluetoothAdapter?.cancelDiscovery()
        }
        
        discoveredDevices.clear()
        // Add already paired devices first
        bluetoothAdapter?.bondedDevices?.let { discoveredDevices.addAll(it) }
        
        val success = bluetoothAdapter?.startDiscovery() ?: false
        if (!success) {
            Toast.makeText(this, "Failed to start discovery", Toast.LENGTH_SHORT).show()
        }
    }

    private fun enableBluetooth() {
        val enableBtIntent = Intent(BluetoothAdapter.ACTION_REQUEST_ENABLE)
        enableBluetoothLauncher.launch(enableBtIntent)
    }

    private fun selectDevice(device: BluetoothDevice) {
        try {
            val intent = Intent()
            intent.putExtra("deviceName", device.name ?: "Unknown")
            intent.putExtra("deviceAddress", device.address)
            setResult(Activity.RESULT_OK, intent)
            finish()
        } catch (e: SecurityException) {
            Toast.makeText(this, "Permission missing to get device name", Toast.LENGTH_SHORT).show()
        }
    }

    override fun onDestroy() {
        super.onDestroy()
        unregisterReceiver(receiver)
        if (bluetoothAdapter?.isDiscovering == true) {
            bluetoothAdapter?.cancelDiscovery()
        }
    }
}

@Composable
fun PermissionRequiredScreen(onGrant: () -> Unit) {
    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.padding(16.dp)) {
            Text("Permissions are needed to scan for EV3 devices.")
            Spacer(modifier = Modifier.height(16.dp))
            Button(onClick = onGrant) {
                Text("Grant Permissions")
            }
        }
    }
}

@Composable
fun BluetoothDisabledScreen(onEnable: () -> Unit) {
    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.padding(16.dp)) {
            Text("Bluetooth is disabled.")
            Spacer(modifier = Modifier.height(16.dp))
            Button(onClick = onEnable) {
                Text("Enable Bluetooth")
            }
        }
    }
}

@Composable
fun EV3DiscoveryScreen(
    devices: List<BluetoothDevice>,
    isScanning: Boolean,
    onScanClick: () -> Unit,
    onDeviceClick: (BluetoothDevice) -> Unit
) {
    Column(modifier = Modifier
        .fillMaxSize()
        .padding(top = 48.dp, bottom = 16.dp, start = 16.dp, end = 16.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(text = "Select EV3", style = MaterialTheme.typography.headlineMedium)
            if (isScanning) {
                CircularProgressIndicator(modifier = Modifier.size(24.dp))
            } else {
                Button(onClick = onScanClick) {
                    Text("Scan")
                }
            }
        }

        Spacer(modifier = Modifier.height(16.dp))

        LazyColumn {
            items(devices) { device ->
                var deviceName by remember { mutableStateOf("Unknown") }
                
                LaunchedEffect(device) {
                    try {
                        deviceName = device.name ?: "Unknown"
                    } catch (e: SecurityException) {
                        deviceName = "Name (Locked)"
                    }
                }

                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 4.dp)
                        .clickable { onDeviceClick(device) }
                ) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Text(text = deviceName, style = MaterialTheme.typography.bodyLarge)
                        Text(text = device.address, style = MaterialTheme.typography.bodySmall)
                    }
                }
            }
        }
    }
}
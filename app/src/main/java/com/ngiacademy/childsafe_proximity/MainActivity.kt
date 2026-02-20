package com.ngiacademy.childsafe_proximity

import android.Manifest
import android.bluetooth.*
import android.content.*
import android.content.pm.PackageManager
import android.media.AudioManager
import android.media.ToneGenerator
import android.os.Build
import android.os.Bundle
import android.util.Log
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        val permissions = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            arrayOf(
                Manifest.permission.BLUETOOTH_CONNECT,
                Manifest.permission.BLUETOOTH_SCAN
            )
        } else {
            arrayOf(
                Manifest.permission.ACCESS_FINE_LOCATION,
                Manifest.permission.BLUETOOTH,
                Manifest.permission.BLUETOOTH_ADMIN
            )
        }

        requestPermissions(permissions, 1)

        setContent {
            AppScreen(this)
        }
    }
}

@Composable
fun AppScreen(context: Context) {

    var selectedDevice by remember { mutableStateOf<BluetoothDevice?>(null) }

    if (selectedDevice == null) {
        DeviceListScreen(context) {
            selectedDevice = it
        }
    } else {
        StatusScreen(
            context = context,
            targetDevice = selectedDevice!!,
            onBack = { selectedDevice = null }
        )
    }
}

private fun playTone(isConnected: Boolean) {
    val toneGenerator = ToneGenerator(AudioManager.STREAM_ALARM, 100)

    if (isConnected) {
        // Short positive beep
        toneGenerator.startTone(ToneGenerator.TONE_PROP_BEEP, 300)
    } else {
        // Warning tone
        toneGenerator.startTone(ToneGenerator.TONE_CDMA_ALERT_CALL_GUARD, 700)
    }
}

@Composable
fun DeviceListScreen(context: Context, onDeviceSelected: (BluetoothDevice) -> Unit) {

    val bluetoothAdapter = BluetoothAdapter.getDefaultAdapter()
    val pairedDevices = try {
        bluetoothAdapter?.bondedDevices
    } catch (e: SecurityException) {
        emptySet()
    }

    val devices = pairedDevices?.toList() ?: emptyList()

    Column(modifier = Modifier.fillMaxSize().padding(16.dp)) {

        Text("Select Paired Device", style = MaterialTheme.typography.headlineMedium)

        Spacer(modifier = Modifier.height(16.dp))

        LazyColumn {
            items(devices) { device ->

                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 6.dp)
                        .clickable {
                            val prefs = context.getSharedPreferences("BT_PREFS", Context.MODE_PRIVATE)
                            prefs.edit().putString("TARGET_DEVICE_ADDRESS", device.address).apply()
                            onDeviceSelected(device)
                        }
                ) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Text(device.name ?: "Unknown Device")
                        Text(device.address, style = MaterialTheme.typography.bodySmall)
                    }
                }
            }
        }
    }
}

@Composable
fun StatusScreen(
    context: Context,
    targetDevice: BluetoothDevice,
    onBack: () -> Unit
) {

    var isConnected by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    var disconnectJob by remember { mutableStateOf<Job?>(null) }

    val deviceAddress = targetDevice.address

    // ✅ Initial state check (ONE TIME)
    LaunchedEffect(deviceAddress) {
        try {
            val method = targetDevice.javaClass.getMethod("isConnected")
            isConnected = method.invoke(targetDevice) as Boolean
            Log.d("BT_STATUS", "Initial state: $isConnected")
        } catch (e: Exception) {
            isConnected = false
        }
        playTone(isConnected)
    }

    // ✅ Local receiver (UI updates only)
    val localReceiver = remember {
        object : BroadcastReceiver() {
            override fun onReceive(ctx: Context?, intent: Intent?) {

                val action = intent?.getStringExtra("action")
                val address = intent?.getStringExtra("address")

                if (address != deviceAddress) return

                if (action == BluetoothDevice.ACTION_ACL_CONNECTED) {

                    disconnectJob?.cancel()
                    isConnected = true

                } else if (action == BluetoothDevice.ACTION_ACL_DISCONNECTED) {

                    // 5 second delay to avoid false alarm
                    disconnectJob?.cancel()
                    disconnectJob = scope.launch {
                        delay(5000)
                        isConnected = false
                    }
                }
                playTone(isConnected)
            }
        }
    }

    DisposableEffect(deviceAddress) {
        val filter = IntentFilter("com.ngiacademy.childsafe_proximity.DEVICE_EVENT")

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            context.registerReceiver(localReceiver, filter, Context.RECEIVER_NOT_EXPORTED)
        } else {
            context.registerReceiver(localReceiver, filter)
        }

        onDispose {
            try { context.unregisterReceiver(localReceiver) } catch (_: Exception) {}
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(24.dp)
    ) {

        Button(onClick = { onBack() }) {
            Text("← Back")
        }

        Spacer(modifier = Modifier.height(32.dp))

        Text(targetDevice.name ?: "Unknown", style = MaterialTheme.typography.headlineMedium)
        Text(deviceAddress, style = MaterialTheme.typography.bodySmall)

        Spacer(modifier = Modifier.height(40.dp))

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(120.dp)
                .background(
                    if (isConnected) Color(0xFFE8F5E9) else Color(0xFFFFEBEE),
                    RoundedCornerShape(16.dp)
                ),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = if (isConnected) "CONNECTED 🟢" else "DISCONNECTED 🔴",
                style = MaterialTheme.typography.headlineLarge,
                color = if (isConnected) Color(0xFF2E7D32) else Color(0xFFC62828)
            )
        }
    }
}

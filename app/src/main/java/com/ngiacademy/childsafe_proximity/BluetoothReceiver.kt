package com.ngiacademy.childsafe_proximity

import android.bluetooth.BluetoothDevice
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.media.AudioManager
import android.media.ToneGenerator
import android.os.Build
import android.util.Log

class BluetoothReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context?, intent: Intent?) {

        if (context == null || intent == null) return

        val action = intent.action ?: return

        if (action != BluetoothDevice.ACTION_ACL_CONNECTED &&
            action != BluetoothDevice.ACTION_ACL_DISCONNECTED) return

        val prefs = context.getSharedPreferences("BT_PREFS", Context.MODE_PRIVATE)
        val targetAddress = prefs.getString("TARGET_DEVICE_ADDRESS", null)

        val device: BluetoothDevice? =
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                intent.getParcelableExtra(BluetoothDevice.EXTRA_DEVICE, BluetoothDevice::class.java)
            } else {
                @Suppress("DEPRECATION")
                intent.getParcelableExtra(BluetoothDevice.EXTRA_DEVICE)
            }

        if (device == null || device.address != targetAddress) return

        Log.d("BT_MONITOR", "Event: $action")

        // 🔔 Play sound
        try {
            val tone = ToneGenerator(AudioManager.STREAM_MUSIC, 100)
            if (action == BluetoothDevice.ACTION_ACL_CONNECTED) {
                tone.startTone(ToneGenerator.TONE_PROP_BEEP, 300)
            } else {
                tone.startTone(ToneGenerator.TONE_PROP_NACK, 300)
            }
        } catch (_: Exception) {}

        // 📢 Send to UI
        val localIntent = Intent("com.ngiacademy.childsafe_proximity.DEVICE_EVENT")
        localIntent.putExtra("action", action)
        localIntent.putExtra("address", device.address)
        context.sendBroadcast(localIntent)
    }
}

package com.johnnydev.ev3remotedev

import android.annotation.SuppressLint
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothSocket
import android.content.Context
import android.util.Log
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.util.*

class BluetoothService {

    private var socket: BluetoothSocket? = null
    private var outputStream: OutputStream? = null
    private var inputStream: InputStream? = null
    private val uuid: UUID = UUID.fromString("00001101-0000-1000-8000-00805F9B34FB")

    private var sequenceNumber = 0
    private var packetCaptureStream: FileOutputStream? = null
    private var isPacketCaptureEnabled = false

    var isConnected = false
        private set

    @SuppressLint("MissingPermission")
    fun connect(address: String): Boolean {
        val adapter = BluetoothAdapter.getDefaultAdapter()
        if (adapter == null || address.isEmpty()) return false
        val device = adapter.getRemoteDevice(address)

        return try {
            socket = device.createRfcommSocketToServiceRecord(uuid)
            socket?.connect()
            outputStream = socket?.outputStream
            inputStream = socket?.inputStream
            isConnected = true
            Log.d("BTService", "Connected to $address")
            true
        } catch (e: IOException) {
            Log.e("BTService", "Connection failed", e)
            close()
            false
        }
    }

    fun setPacketCapture(context: Context, enabled: Boolean) {
        isPacketCaptureEnabled = enabled
        if (enabled && packetCaptureStream == null) {
            try {
                val file = File(context.getExternalFilesDir(null), "capture.bin")
                packetCaptureStream = FileOutputStream(file, true)
            } catch (e: IOException) {
                Log.e("BTService", "Failed to open capture stream", e)
            }
        } else if (!enabled) {
            try {
                packetCaptureStream?.close()
            } catch (e: IOException) {}
            packetCaptureStream = null
        }
    }

    private fun getNextSequence(): ByteArray {
        sequenceNumber = (sequenceNumber + 1) % 65535
        return byteArrayOf(
            (sequenceNumber and 0xFF).toByte(),
            ((sequenceNumber shr 8) and 0xFF).toByte()
        )
    }

    fun sendCommand(command: ByteArray) {
        if (outputStream == null) return
        try {
            val size = command.size
            val fullCommand = ByteArray(size + 2)
            fullCommand[0] = (size and 0xFF).toByte()
            fullCommand[1] = ((size shr 8) and 0xFF).toByte()
            System.arraycopy(command, 0, fullCommand, 2, size)
            
            outputStream?.write(fullCommand)
            outputStream?.flush()

            if (isPacketCaptureEnabled) {
                packetCaptureStream?.write(fullCommand)
            }
        } catch (e: IOException) {
            Log.e("BTService", "Failed to send command", e)
            isConnected = false
        }
    }

    fun sendRawHex(hex: String) {
        try {
            val cleanHex = hex.replace(" ", "").replace("0x", "")
            val bytes = ByteArray(cleanHex.length / 2)
            for (i in bytes.indices) {
                bytes[i] = cleanHex.substring(i * 2, i * 2 + 2).toInt(16).toByte()
            }
            sendCommand(bytes)
        } catch (e: Exception) {
            Log.e("BTService", "Invalid Hex: $hex")
        }
    }

    fun close() {
        try {
            socket?.close()
            packetCaptureStream?.close()
        } catch (e: IOException) {}
        socket = null
        outputStream = null
        inputStream = null
        packetCaptureStream = null
        isConnected = false
    }

    fun moveMotor(port: String, speed: Int) {
        val portByte: Byte = when (port.uppercase()) {
            "A" -> 0x01.toByte()
            "B" -> 0x02.toByte()
            "C" -> 0x04.toByte()
            "D" -> 0x08.toByte()
            "ALL" -> 0x0F.toByte()
            else -> 0x01.toByte()
        }
        
        val seq = getNextSequence()

        val command = if (speed == 0) {
            byteArrayOf(
                seq[0], seq[1],
                0x80.toByte(),
                0x00.toByte(), 0x00.toByte(),
                0xA3.toByte(), 0x00.toByte(), portByte, 0x01.toByte()
            )
        } else {
            byteArrayOf(
                seq[0], seq[1],
                0x80.toByte(),
                0x00.toByte(), 0x00.toByte(),
                0xA2.toByte(), 0x00.toByte(), portByte, 0x81.toByte(), speed.toByte(),
                0xA6.toByte(), 0x00.toByte(), portByte
            )
        }
        sendCommand(command)
    }

    fun stopMotors(ports: Byte) {
        val seq = getNextSequence()
        val command = byteArrayOf(
            seq[0], seq[1],
            0x80.toByte(),
            0x00.toByte(), 0x00.toByte(),
            0xA3.toByte(), 0x00.toByte(), ports, 0x01.toByte()
        )
        sendCommand(command)
    }
}
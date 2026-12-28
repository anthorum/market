// Copyright 2023 Google LLC
// Licensed under the Apache License, Version 2.0; see LICENSE.
//
// Changed for this app: from BtBench (github.com/google/bumble), files
// Packet.kt, SocketClient.kt, Connection.kt and Advertiser.kt. The packets are
// simpler, the calls wait for their answer, and the phones find each other by
// a mark in the advertisement instead of an address typed by hand.

package org.anthorum.bluetoothtest

import android.annotation.SuppressLint
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothGatt
import android.bluetooth.BluetoothGattCallback
import android.bluetooth.BluetoothProfile
import android.bluetooth.BluetoothSocket
import android.bluetooth.le.AdvertiseCallback
import android.bluetooth.le.AdvertiseData
import android.bluetooth.le.AdvertiseSettings
import android.bluetooth.le.ScanCallback
import android.bluetooth.le.ScanFilter
import android.bluetooth.le.ScanResult
import android.bluetooth.le.ScanSettings
import android.content.Context
import android.util.Log
import java.io.BufferedInputStream
import java.io.Closeable
import java.io.DataInputStream
import java.io.IOException
import java.nio.ByteBuffer
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

const val TAG = "BluetoothTest"

class Frame(val type: Char, val body: ByteArray) {
    fun ints(): ByteBuffer = ByteBuffer.wrap(body)
}

/** A connection of either kind that carries frames: type, length, body. */
class Link(private val socket: BluetoothSocket, private val gatt: BluetoothGatt? = null) : Closeable {
    private val input = DataInputStream(BufferedInputStream(socket.inputStream, 16384))
    private val output = socket.outputStream

    fun send(type: Char, body: ByteArray = ByteArray(0)) = synchronized(output) {
        if (type != 'D') Log.i(TAG, "send $type ${body.size}")
        output.write(ByteBuffer.allocate(5 + body.size).put(type.code.toByte()).putInt(body.size).put(body).array())
    }

    fun receive(): Frame {
        val type = input.readByte().toInt().toChar()
        val size = input.readInt()
        // Android ends a closed Low Energy channel with a few stray bytes.
        if (type !in 'A'..'Z') throw IOException("closed")
        if (size !in 0..65536) throw IOException("bad frame")
        val body = ByteArray(size).also { input.readFully(it) }
        if (type != 'D') Log.i(TAG, "got $type $size")
        return Frame(type, body)
    }

    fun expect(type: Char): Frame = receive().also {
        if (it.type != type) throw IOException("expected $type, got ${it.type}")
    }

    @SuppressLint("MissingPermission")
    override fun close() {
        runCatching { socket.close() }
        runCatching { gatt?.disconnect() }
        runCatching { gatt?.close() }
    }
}

/** What one phone calls out: who it is, where to connect, which round. */
class Mark(val id: Long, val port: Int, val round: Int) {
    fun bytes(): ByteArray = ByteBuffer.allocate(MAGIC.size + 7)
        .put(MAGIC).putInt(id.toInt()).putShort(port.toShort()).put(round.toByte()).array()

    companion object {
        // "AB" and the version of the language the two phones speak.
        val MAGIC = byteArrayOf(0x41, 0x42, 1)
        const val COMPANY = 0xFFFF // reserved for tests

        fun read(data: ByteArray?): Mark? {
            if (data == null || data.size < MAGIC.size + 7) return null
            if (!data.copyOf(MAGIC.size).contentEquals(MAGIC)) return null
            val rest = ByteBuffer.wrap(data, MAGIC.size, 7)
            return Mark(rest.getInt().toLong() and 0xFFFFFFFFL, rest.getShort().toInt() and 0xFFFF, rest.get().toInt())
        }
    }
}

@SuppressLint("MissingPermission")
class Advertiser(private val adapter: BluetoothAdapter) : AdvertiseCallback() {
    fun start(mark: Mark) {
        val settings = AdvertiseSettings.Builder()
            .setAdvertiseMode(AdvertiseSettings.ADVERTISE_MODE_LOW_LATENCY)
            .setTxPowerLevel(AdvertiseSettings.ADVERTISE_TX_POWER_HIGH)
            .setConnectable(true)
            .build()
        val data = AdvertiseData.Builder().addManufacturerData(Mark.COMPANY, mark.bytes()).build()
        adapter.bluetoothLeAdvertiser?.startAdvertising(settings, data, this)
    }

    fun stop() {
        runCatching { adapter.bluetoothLeAdvertiser?.stopAdvertising(this) }
    }

    override fun onStartFailure(errorCode: Int) {
        Log.w(TAG, "advertising failed: $errorCode")
    }
}

@SuppressLint("MissingPermission")
class Scanner(
    private val adapter: BluetoothAdapter,
    private val seen: (BluetoothDevice, Mark) -> Unit,
) : ScanCallback() {
    private val starts = ArrayDeque<Long>()

    /** Android silently ignores a sixth search within 30 seconds. */
    fun waitUntilAllowed() {
        while (starts.size >= 4) {
            val wait = starts.first() + 31_000 - now()
            if (wait > 0) Thread.sleep(wait)
            starts.removeFirst()
        }
    }

    fun start() {
        waitUntilAllowed()
        starts.addLast(now())
        // With a filter the search goes on when the screen is off.
        val filter = ScanFilter.Builder()
            .setManufacturerData(Mark.COMPANY, Mark.MAGIC, byteArrayOf(-1, -1, -1)).build()
        val settings = ScanSettings.Builder().setScanMode(ScanSettings.SCAN_MODE_LOW_LATENCY).build()
        adapter.bluetoothLeScanner?.startScan(listOf(filter), settings, this)
    }

    fun stop() {
        runCatching { adapter.bluetoothLeScanner?.stopScan(this) }
    }

    override fun onScanResult(callbackType: Int, result: ScanResult) {
        Mark.read(result.scanRecord?.getManufacturerSpecificData(Mark.COMPANY))?.let { seen(result.device, it) }
    }

    override fun onScanFailed(errorCode: Int) {
        Log.w(TAG, "search failed: $errorCode")
    }
}

/** The plain Low Energy connection under the channel: it asks for the fast radio mode. */
@SuppressLint("MissingPermission")
class Connection : BluetoothGattCallback() {
    private val answered = CountDownLatch(1)
    @Volatile private var connected = false
    @Volatile var fastRadio = false
        private set

    fun connect(context: Context, device: BluetoothDevice): BluetoothGatt {
        val gatt = device.connectGatt(
            context, false, this, BluetoothDevice.TRANSPORT_LE, BluetoothDevice.PHY_LE_2M_MASK
        ) ?: throw IOException("no connection")
        answered.await(12, TimeUnit.SECONDS)
        if (!connected) {
            gatt.disconnect()
            gatt.close()
            throw IOException("no connection")
        }
        gatt.requestConnectionPriority(BluetoothGatt.CONNECTION_PRIORITY_HIGH)
        gatt.setPreferredPhy(
            BluetoothDevice.PHY_LE_2M_MASK, BluetoothDevice.PHY_LE_2M_MASK, BluetoothDevice.PHY_OPTION_NO_PREFERRED
        )
        return gatt
    }

    override fun onConnectionStateChange(gatt: BluetoothGatt, status: Int, newState: Int) {
        connected = status == BluetoothGatt.GATT_SUCCESS && newState == BluetoothProfile.STATE_CONNECTED
        answered.countDown()
    }

    override fun onPhyUpdate(gatt: BluetoothGatt, txPhy: Int, rxPhy: Int, status: Int) {
        fastRadio = txPhy == BluetoothDevice.PHY_LE_2M && rxPhy == BluetoothDevice.PHY_LE_2M
    }
}

fun now(): Long = android.os.SystemClock.elapsedRealtime()

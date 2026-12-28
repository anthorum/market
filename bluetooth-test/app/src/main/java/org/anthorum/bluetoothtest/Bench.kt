package org.anthorum.bluetoothtest

import android.annotation.SuppressLint
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothServerSocket
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.Build
import android.os.PowerManager
import android.util.Log
import org.json.JSONObject
import java.io.Closeable
import java.io.IOException
import java.nio.ByteBuffer
import java.security.SecureRandom
import java.util.UUID
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.Executors
import java.util.concurrent.LinkedBlockingQueue
import java.util.concurrent.TimeUnit
import kotlin.concurrent.thread
import kotlin.random.Random

enum class Step(val text: String) {
    LOOKING("Looking for the other phone…\n\nPress Start on it too, and keep the phones next to each other."),
    FIND_LOW("Found the other phone.\n\nMeasuring how fast they find each other…"),
    FIND_CLASSIC("Looking for the other phone with classic Bluetooth…"),
    SEND_LOW("Sending a page and a picture with Low Energy…"),
    SEND_CLASSIC("Sending a page and a picture with classic Bluetooth…"),
    AGAIN("The connection broke.\n\nThe phones look for each other again…"),
    SCREENS_OFF("Now turn both screens off with the power button.\n\nBoth phones buzz when the test is done, after one or two minutes."),
    MEASURE_OFF("Measuring with the screens off…\n\nPlease leave both screens off until the phones buzz."),
}

enum class Problem(val text: String) {
    NOT_FOUND("The other phone was not found.\n\nCheck that this app is open on it, that you pressed Start on both, and that the phones lie next to each other."),
    LOST("The phones lost each other.\n\nMaybe the test was stopped on the other phone, or it went too far away."),
    BLUETOOTH_OFF("Bluetooth is off.\n\nTurn it on and try again."),
    NO_LOW_ENERGY("This phone cannot do this test: it has no Bluetooth Low Energy."),
    FAILED("The test did not work this time.\n\nTry again. If it happens twice, turn Bluetooth off and on."),
}

class Halt(val problem: Problem?) : Exception()

/**
 * One run of the test. Both phones do the same until they see each other; then
 * the one with the smaller number leads and the other one answers.
 */
@SuppressLint("MissingPermission")
class Bench(
    private val context: Context,
    private val adapter: BluetoothAdapter,
    private val onStep: (Step) -> Unit,
    private val onResult: (JSONObject) -> Unit,
) {
    private sealed interface Event
    private class Seen(val device: BluetoothDevice, val mark: Mark, val at: Long) : Event
    private class Incoming(val link: Link) : Event
    private class Broken(val problem: Problem?) : Event

    private val events = LinkedBlockingQueue<Event>()
    private val open = CopyOnWriteArrayList<Closeable>()
    private val clock = Executors.newSingleThreadScheduledExecutor()
    private val power = context.getSystemService(PowerManager::class.java)
    @Volatile private var halted: Halt? = null
    @Volatile private var worker: Thread? = null

    // A phone that cannot call out must be the one that connects: number 0.
    private val id: Long =
        if (adapter.bluetoothLeAdvertiser == null) 0 else (SecureRandom().nextInt().toLong() and 0xFFFFFFFFL).coerceAtLeast(1)
    private val advertiser = Advertiser(adapter)
    private val scanner = Scanner(adapter) { device, mark -> events.add(Seen(device, mark, now())) }
    private val noise = Random.nextBytes(CHUNK)
    private val result = JSONObject()
    private var port = 0

    /** Stops from any thread; null is the person's own Stop. */
    fun halt(problem: Problem?) {
        if (halted == null) halted = Halt(problem)
        events.add(Broken(problem))
        open.forEach { runCatching { it.close() } }
        worker?.interrupt()
    }

    /** Runs the whole test. Throws [Halt] when it ends early. */
    fun run() {
        worker = Thread.currentThread()
        try {
            if (halted != null) throw halted!!
            if (adapter.bluetoothLeScanner == null) throw Halt(Problem.NO_LOW_ENERGY)
            val low = adapter.listenUsingInsecureL2capChannel()
            port = low.psm
            accept(low) { events.add(Incoming(it)) }
            val classic = runCatching {
                adapter.listenUsingInsecureRfcommWithServiceRecord("BluetoothTest", SERVICE)
            }.getOrNull()
            // Data comes on this link while the first one stays open for the commands.
            if (classic != null) accept(classic) { link -> thread { runCatching { serve(link) } } }
            meet()
        } catch (error: Exception) {
            Log.w(TAG, "ended early", error)
            throw halted ?: error as? Halt ?: Halt(if (error is IOException) Problem.LOST else Problem.FAILED)
        } finally {
            worker = null
            advertiser.stop()
            scanner.stop()
            runCatching { adapter.cancelDiscovery() }
            open.forEach { runCatching { it.close() } }
            clock.shutdownNow()
        }
    }

    private fun accept(server: BluetoothServerSocket, use: (Link) -> Unit) {
        open += server
        thread {
            while (true) {
                val socket = try {
                    server.accept()
                } catch (_: IOException) {
                    break
                }
                use(Link(socket).also { open += it })
            }
        }
    }

    /** Closes [target] when [block] takes too long: a waiting call then fails. */
    private fun <T> within(ms: Long, target: Closeable, block: () -> T): T {
        val timer = clock.schedule({ target.close() }, ms, TimeUnit.MILLISECONDS)
        try {
            return block()
        } finally {
            timer.cancel(false)
        }
    }

    private fun next(until: Long): Event? {
        val event = events.poll((until - now()).coerceAtLeast(0), TimeUnit.MILLISECONDS)
        if (event is Broken) throw Halt(event.problem)
        return event
    }

    private fun meet() {
        onStep(Step.LOOKING)
        val until = now() + LOOK_MS
        advertiser.start(Mark(id, port, 0))
        scanner.start()
        while (true) {
            when (val event = next(until) ?: throw Halt(Problem.NOT_FOUND)) {
                is Incoming -> {
                    scanner.stop()
                    return follow(event.link)
                }
                is Seen -> if (event.mark.id > id) {
                    scanner.stop()
                    val link = try {
                        connectLow(event.device, event.mark)
                    } catch (error: IOException) {
                        Log.w(TAG, "first connection", error)
                        null
                    }
                    if (link != null) {
                        advertiser.stop()
                        return Leader(link, event.mark.id).run()
                    }
                    events.clear()
                    halted?.let { throw it }
                    scanner.start()
                }
                is Broken -> throw Halt(event.problem)
            }
        }
    }

    // The phone that answers.

    private enum class End { AGAIN, BROKEN, DONE }

    private fun follow(first: Link) {
        var link = first
        while (true) {
            advertiser.stop()
            val end = try {
                serve(link)
            } catch (error: IOException) {
                halted?.let { throw it }
                Log.w(TAG, "connection broke", error)
                onStep(Step.AGAIN)
                link.close()
                advertiser.start(Mark(id, port, 0))
                End.BROKEN
            }
            if (end == End.DONE) return
            val until = now() + if (end == End.BROKEN) RECOVER_MS + 20_000 else REFIND_MS + 30_000
            while (true) {
                val event = next(until) ?: throw Halt(Problem.LOST)
                if (event is Incoming) {
                    link = event.link
                    break
                }
            }
        }
    }

    private fun serve(link: Link): End {
        val counter = Counter(link)
        while (true) {
            val frame = link.receive()
            when (frame.type) {
                HELLO -> link.send(HELLO, about())
                STEP -> onStep(Step.entries[frame.body[0].toInt()])
                DATA, END -> counter.take(frame)
                PULL -> frame.ints().let { stream(link, it.getInt(), it.getInt().toLong()) }
                SCREEN -> link.send(SCREEN, byteArrayOf(if (power.isInteractive) 1 else 0))
                RESULT -> onResult(JSONObject(String(frame.body)))
                AGAIN -> {
                    link.close()
                    advertiser.start(Mark(id, port, frame.body[0].toInt()))
                    return End.AGAIN
                }
                DONE -> {
                    runCatching { link.send(DONE) }
                    return End.DONE
                }
                else -> throw IOException("unknown frame ${frame.type}")
            }
        }
    }

    private fun about(): ByteArray = JSONObject()
        .put("phone", "${Build.MANUFACTURER} ${Build.MODEL} (Android ${Build.VERSION.RELEASE})")
        // The name goes only to the other phone, to know it in the classic search.
        .put("name", adapter.name ?: "")
        .put("visible", adapter.scanMode == BluetoothAdapter.SCAN_MODE_CONNECTABLE_DISCOVERABLE)
        .toString().toByteArray()

    /** The receiving side: says every few pieces, and at the end, how much has come. */
    private class Counter(private val link: Link) {
        private var total = 0
        private var said = 0

        /** The whole size at the end of the data, null before. */
        fun take(frame: Frame): Int? {
            total += frame.body.size
            val end = frame.type == END
            if (end || total - said >= WINDOW / 4) {
                link.send(if (end) ACK else SO_FAR, ByteBuffer.allocate(4).putInt(total).array())
                said = total
            }
            if (!end) return null
            return total.also {
                total = 0
                said = 0
            }
        }
    }

    /**
     * Sends until [size] or [capMs] is reached and returns what arrived. Android
     * takes a whole megabyte at once into its own buffers; so only a [WINDOW]
     * is on its way, or the time limit would say nothing about the radio.
     */
    private fun stream(link: Link, size: Int, capMs: Long): Int {
        val end = now() + capMs
        var sent = 0
        var arrived = 0
        while (sent < size && now() < end) {
            val part = minOf(size - sent, CHUNK)
            link.send(DATA, if (part == CHUNK) noise else noise.copyOf(part))
            sent += part
            while (sent - arrived >= WINDOW) arrived = link.expect(SO_FAR).ints().getInt()
        }
        link.send(END)
        while (true) {
            val frame = link.receive()
            if (frame.type == ACK) return frame.ints().getInt()
            if (frame.type != SO_FAR) throw IOException("expected the end, got ${frame.type}")
        }
    }

    // Connections.

    private fun connectLow(device: BluetoothDevice, mark: Mark): Link {
        var last: IOException? = null
        repeat(3) { attempt ->
            halted?.let { throw it }
            if (attempt > 0) Thread.sleep(500)
            try {
                val connection = Connection()
                val gatt = connection.connect(context, device)
                val socket = device.createInsecureL2capChannel(mark.port)
                val link = Link(socket, gatt).also { open += it }
                try {
                    within(12_000, link) { socket.connect() }
                } catch (error: IOException) {
                    link.close()
                    throw error
                }
                lowConnection = connection
                return link
            } catch (error: IOException) {
                Log.w(TAG, "Low Energy connection", error)
                last = error
            }
        }
        throw last!!
    }

    private var lowConnection: Connection? = null

    private fun connectClassic(device: BluetoothDevice): Link {
        var last: IOException? = null
        repeat(2) {
            halted?.let { throw it }
            val socket = device.createInsecureRfcommSocketToServiceRecord(SERVICE)
            try {
                within(20_000, socket) { socket.connect() }
                return Link(socket).also { open += it }
            } catch (error: IOException) {
                Log.w(TAG, "classic connection", error)
                runCatching { socket.close() }
                last = error
            }
        }
        throw last!!
    }

    /** The classic search reports phones by name; the other phone told us its own. */
    private fun findClassic(name: String): BluetoothDevice? {
        val found = LinkedBlockingQueue<BluetoothDevice>()
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(context: Context, intent: Intent) {
                if (intent.action == BluetoothAdapter.ACTION_DISCOVERY_FINISHED) {
                    adapter.startDiscovery()
                    return
                }
                @Suppress("DEPRECATION")
                val device = intent.getParcelableExtra<BluetoothDevice>(BluetoothDevice.EXTRA_DEVICE) ?: return
                val called = intent.getStringExtra(BluetoothDevice.EXTRA_NAME) ?: device.name
                if (called == name && device.type != BluetoothDevice.DEVICE_TYPE_LE) found.add(device)
            }
        }
        val filter = IntentFilter(BluetoothDevice.ACTION_FOUND).apply {
            addAction(BluetoothDevice.ACTION_NAME_CHANGED)
            addAction(BluetoothAdapter.ACTION_DISCOVERY_FINISHED)
        }
        // The Bluetooth part of Android is not "the system" here, so exported.
        if (Build.VERSION.SDK_INT >= 33) {
            context.registerReceiver(receiver, filter, Context.RECEIVER_EXPORTED)
        } else {
            context.registerReceiver(receiver, filter)
        }
        try {
            adapter.startDiscovery()
            return found.poll(40, TimeUnit.SECONDS)
        } finally {
            context.unregisterReceiver(receiver)
            adapter.cancelDiscovery()
        }
    }

    // The phone that leads.

    private inner class Leader(private var link: Link, private val other: Long) {
        private var round = 0
        private var classicDevice: BluetoothDevice? = null

        fun run() {
            val on = JSONObject()
            link.send(HELLO)
            val peer = JSONObject(String(within(20_000, link) { link.expect(HELLO) }.body))
            result.put("first", JSONObject(String(about())).getString("phone"))
            result.put("second", peer.getString("phone"))
            result.put("on", on)

            step(Step.FIND_LOW)
            findLow(on, 3)
            publish()

            step(Step.FIND_CLASSIC)
            if (!peer.getBoolean("visible") || peer.getString("name").isEmpty()) {
                on.put("classicNote", "Not measured: the other phone was not allowed to be visible.")
            } else {
                val start = now()
                val device = findClassic(peer.getString("name"))
                if (device == null) {
                    on.put("classicNote", "Not measured: the classic search did not find the other phone in 40 seconds.")
                } else {
                    on.put("classicFind", now() - start)
                    classicDevice = device
                }
            }
            publish()

            step(Step.SEND_LOW)
            sendLow(on)
            on.put("fastRadio", lowConnection?.fastRadio == true)
            publish()
            if (classicDevice != null) {
                step(Step.SEND_CLASSIC)
                classic(on)
                publish()
            }

            step(Step.SCREENS_OFF)
            if (!waitForScreens()) {
                result.put("offNote", "Screens off: not measured, the screens stayed on.")
            } else {
                measureOff()
            }
            finish()
        }

        private fun step(step: Step) {
            onStep(step)
            link.send(STEP, byteArrayOf(step.ordinal.toByte()))
        }

        /** Both phones keep what is known so far, should the rest fail. */
        private fun publish() {
            onResult(JSONObject(result.toString()))
            link.send(RESULT, result.toString().toByteArray())
        }

        private fun finish() {
            onResult(JSONObject(result.toString()))
            // The numbers are ours already: a lost goodbye changes nothing.
            runCatching {
                publish()
                link.send(DONE)
                within(5_000, link) { link.expect(DONE) }
            }
            halted?.let { throw it }
        }

        private fun measureOff() {
            val off = JSONObject()
            result.put("off", off)
            try {
                step(Step.MEASURE_OFF)
                Thread.sleep(5_000)
                findLow(off, 3)
                sendLow(off)
                if (classicDevice != null) classic(off)
                if (!screensOff()) {
                    result.put("offNote", "A screen came on during the part with the screens off.")
                }
            } catch (error: IOException) {
                halted?.let { throw it }
                Log.w(TAG, "screens off", error)
                result.put("offNote", "With the screens off the phones lost each other before the end.")
            }
        }

        private fun screensOff(): Boolean {
            link.send(SCREEN)
            val otherOn = within(20_000, link) { link.expect(SCREEN) }.body[0].toInt() == 1
            return !otherOn && !power.isInteractive
        }

        private fun waitForScreens(): Boolean {
            val until = now() + SCREENS_MS
            while (now() < until) {
                if (screensOff()) return true
                Thread.sleep(1_000)
            }
            return false
        }

        /** The phones part and find each other again, [times] times. */
        private fun findLow(part: JSONObject, times: Int) {
            val finds = mutableListOf<Long>()
            val connects = mutableListOf<Long>()
            repeat(times) {
                scanner.waitUntilAllowed()
                round++
                link.send(AGAIN, byteArrayOf(round.toByte()))
                // The other phone closes when it is ready to be found.
                runCatching { within(5_000, link) { link.receive() } }
                link.close()
                halted?.let { throw it }
                Thread.sleep(500)
                events.removeIf { it is Seen }
                val start = now()
                scanner.start()
                val seen = try {
                    waitFor(start + REFIND_MS, round)
                } finally {
                    scanner.stop()
                }
                if (seen == null) {
                    part.put("lowMissing", true)
                    throw IOException("not found again")
                }
                finds += seen.at - start
                val connecting = now()
                link = connectLow(seen.device, seen.mark)
                connects += now() - connecting
            }
            part.put("lowFind", finds.sorted()[times / 2])
            part.put("lowConnect", connects.sorted()[times / 2])
        }

        private fun waitFor(until: Long, round: Int): Seen? {
            while (true) {
                val event = next(until) ?: return null
                if (event is Seen && event.mark.id == other && event.mark.round == round) return event
            }
        }

        private fun classic(part: JSONObject) {
            val start = now()
            val data = try {
                connectClassic(classicDevice!!)
            } catch (error: IOException) {
                halted?.let { throw it }
                Log.w(TAG, "classic", error)
                if (part === result.getJSONObject("on")) {
                    part.put("classicNote", "Not measured: found the other phone, but could not connect.")
                    classicDevice = null
                }
                return
            }
            part.put("classicConnect", now() - start)
            try {
                data.use { send(it, part, "classic") }
            } catch (error: IOException) {
                // What was measured stays, and the commands have their own link.
                halted?.let { throw it }
                Log.w(TAG, "classic data", error)
            }
        }

        private fun sendLow(part: JSONObject) {
            try {
                send(link, part, "low")
            } catch (error: IOException) {
                halted?.let { throw it }
                Log.w(TAG, "Low Energy data", error)
                onStep(Step.AGAIN)
                link.close()
                events.removeIf { it is Seen }
                scanner.start()
                val seen = try {
                    waitFor(now() + RECOVER_MS, 0)
                } finally {
                    scanner.stop()
                } ?: throw error
                link = connectLow(seen.device, seen.mark)
            }
        }

        /** A page five times, then a picture in both directions, ten seconds at most each. */
        private fun send(over: Link, part: JSONObject, kind: String) {
            val pages = List(5) { push(over, PAGE_BYTES, 20_000).second }
            part.put("${kind}Page", pages.sorted()[2])
            val there = push(over, PICTURE_BYTES / 2, 10_000)
            part.put("${kind}Rate", rate(there.first, there.second))
            val back = pull(over, PICTURE_BYTES / 2, 10_000)
            part.put("${kind}Rate", rate(there.first + back.first, there.second + back.second))
        }

        private fun rate(bytes: Int, ms: Long) = bytes * 8_000.0 / ms.coerceAtLeast(1)

        private fun push(over: Link, size: Int, capMs: Long): Pair<Int, Long> = within(capMs + 40_000, over) {
            val start = now()
            val arrived = stream(over, size, capMs)
            arrived to now() - start
        }

        private fun pull(over: Link, size: Int, capMs: Long): Pair<Int, Long> = within(capMs + 40_000, over) {
            val start = now()
            over.send(PULL, ByteBuffer.allocate(8).putInt(size).putInt(capMs.toInt()).array())
            val counter = Counter(over)
            var total: Int? = null
            while (total == null) total = counter.take(over.receive())
            total to now() - start
        }
    }

    private companion object {
        val SERVICE: UUID = UUID.fromString("6b0f3a52-8a1e-4c0b-9b7d-2f6f2a51c1d4")
        const val CHUNK = 4_000
        const val WINDOW = 32_000
        const val LOOK_MS = 120_000L
        const val REFIND_MS = 60_000L
        const val RECOVER_MS = 40_000L
        const val SCREENS_MS = 120_000L

        const val HELLO = 'H'
        const val STEP = 'S'
        const val DATA = 'D'
        const val END = 'E'
        const val ACK = 'A'
        const val SO_FAR = 'K'
        const val PULL = 'P'
        const val SCREEN = 'Q'
        const val RESULT = 'F'
        const val AGAIN = 'R'
        const val DONE = 'X'
    }
}

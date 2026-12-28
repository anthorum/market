package org.anthorum.bluetoothtest

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.PowerManager
import android.os.VibrationEffect
import android.os.Vibrator
import org.json.JSONObject
import kotlin.concurrent.thread

/** What the screen shows. The service writes it, the activity reads it. */
object Live {
    var step: Step? = null
    var problem: Problem? = null
    var result: JSONObject? = null
    var changed: (() -> Unit)? = null
    private val main = Handler(Looper.getMainLooper())

    fun update(change: Live.() -> Unit) {
        main.post {
            change()
            changed?.invoke()
        }
    }
}

/** Keeps the test alive while the screen is off. */
class TestService : Service() {
    private var bench: Bench? = null
    private lateinit var awake: PowerManager.WakeLock

    private val bluetoothOff = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            val state = intent.getIntExtra(BluetoothAdapter.EXTRA_STATE, -1)
            if (state == BluetoothAdapter.STATE_TURNING_OFF || state == BluetoothAdapter.STATE_OFF) {
                bench?.halt(Problem.BLUETOOTH_OFF)
            }
        }
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        awake = getSystemService(PowerManager::class.java).newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "bluetoothtest:run")
        val filter = IntentFilter(BluetoothAdapter.ACTION_STATE_CHANGED)
        if (Build.VERSION.SDK_INT >= 33) {
            registerReceiver(bluetoothOff, filter, Context.RECEIVER_EXPORTED)
        } else {
            registerReceiver(bluetoothOff, filter)
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == STOP) {
            bench?.halt(null) ?: stopSelf()
            return START_NOT_STICKY
        }
        // Android 10 and 11 count a Bluetooth search as using the location.
        val type = if (Build.VERSION.SDK_INT >= 31) {
            ServiceInfo.FOREGROUND_SERVICE_TYPE_CONNECTED_DEVICE
        } else {
            ServiceInfo.FOREGROUND_SERVICE_TYPE_CONNECTED_DEVICE or ServiceInfo.FOREGROUND_SERVICE_TYPE_LOCATION
        }
        startForeground(1, notification(), type)
        if (bench == null) begin()
        return START_NOT_STICKY
    }

    private fun begin() {
        awake.acquire(15 * 60_000L)
        val adapter = getSystemService(BluetoothManager::class.java).adapter
        val run = Bench(
            this, adapter,
            onStep = { step ->
                if (step == Step.SCREENS_OFF) buzz()
                Live.update { this.step = step }
            },
            onResult = { result -> Live.update { this.result = result } },
        )
        bench = run
        Live.update {
            step = Step.LOOKING
            problem = null
            result = null
        }
        thread(name = "bench") {
            var problem: Problem? = null
            try {
                run.run()
                buzz()
            } catch (halt: Halt) {
                problem = halt.problem
                if (problem != null) buzz()
            }
            Live.update {
                step = null
                this.problem = problem
            }
            stopSelf()
        }
    }

    override fun onDestroy() {
        bench?.halt(null)
        unregisterReceiver(bluetoothOff)
        if (awake.isHeld) awake.release()
        super.onDestroy()
    }

    /** Swiped away from the recent apps: nobody waits for the result. */
    override fun onTaskRemoved(rootIntent: Intent?) {
        bench?.halt(null)
    }

    private fun buzz() {
        getSystemService(Vibrator::class.java).vibrate(VibrationEffect.createWaveform(longArrayOf(0, 400, 200, 400), -1))
    }

    private fun notification(): Notification {
        getSystemService(NotificationManager::class.java).createNotificationChannel(
            NotificationChannel("run", "Test is running", NotificationManager.IMPORTANCE_LOW)
        )
        val back = PendingIntent.getActivity(this, 0, Intent(this, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE)
        return Notification.Builder(this, "run")
            .setSmallIcon(R.drawable.ic_mark)
            .setContentTitle("Bluetooth test is running")
            .setContentIntent(back)
            .build()
    }

    companion object {
        const val STOP = "stop"
    }
}

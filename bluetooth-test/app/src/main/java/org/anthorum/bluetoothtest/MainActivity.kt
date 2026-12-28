package org.anthorum.bluetoothtest

import android.Manifest
import android.app.Activity
import android.app.AlertDialog
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothManager
import android.content.ActivityNotFoundException
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Typeface
import android.location.LocationManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.view.Gravity
import android.view.View
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.view.ViewGroup.LayoutParams.WRAP_CONTENT
import android.view.WindowManager
import android.widget.Button
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.ScrollView
import android.widget.TextView

/** One screen: start, what happens now, and the result. */
class MainActivity : Activity() {
    private lateinit var page: LinearLayout

    /** A refusal before the test starts, with the button that helps. */
    private var refusal: Refusal? = null

    private class Refusal(val text: String, val button: String? = null, val action: (() -> Unit)? = null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        page = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(24), dp(24), dp(24), dp(24))
        }
        setContentView(ScrollView(this).apply {
            isFillViewport = true
            addView(page, MATCH_PARENT, WRAP_CONTENT)
        })
    }

    override fun onStart() {
        super.onStart()
        Live.changed = ::show
        show()
    }

    override fun onStop() {
        Live.changed = null
        super.onStop()
    }

    private fun show() {
        page.removeAllViews()
        val step = Live.step
        val problem = Live.problem
        val result = Live.result
        val refused = refusal
        // The person turns the screen off when asked, not the phone by itself.
        if (step != null) {
            window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        } else {
            window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        }
        when {
            step != null -> {
                val steps = Step.entries - Step.AGAIN
                if (step in steps) text("Step ${steps.indexOf(step) + 1} of ${steps.size}", 14f)
                text(step.text, 22f)
                page.addView(ProgressBar(this), LinearLayout.LayoutParams(WRAP_CONTENT, WRAP_CONTENT).apply {
                    gravity = Gravity.CENTER_HORIZONTAL
                    topMargin = dp(16)
                    bottomMargin = dp(16)
                })
                button("Stop") { startService(Intent(this, TestService::class.java).setAction(TestService.STOP)) }
            }
            refused != null -> {
                text(refused.text, 20f)
                if (refused.button != null) button(refused.button) { refused.action?.invoke() }
                button("Try again", ::start)
            }
            result != null -> {
                val report = Report(result)
                text(if (problem == null) "Done" else "Stopped early", 14f)
                text(report.verdict(), 22f)
                if (problem != null) text(problem.text, 16f)
                button("Share result") {
                    val send = Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, report.share())
                    startActivity(Intent.createChooser(send, "Share result"))
                }
                report.sections().forEach { (head, body) ->
                    text(head, 16f, bold = true)
                    text(body, 16f)
                }
                button("Test again", ::start)
            }
            problem != null -> {
                text(problem.text, 20f)
                button("Try again", ::start)
            }
            else -> {
                text("How fast is Bluetooth between two phones?", 24f)
                text(
                    "1. Open this app on both phones and put them next to each other.\n\n" +
                        "2. Press Start on both.\n\n" +
                        "3. Answer Allow to each question.\n\n" +
                        "4. After about two minutes the phones buzz and ask you to turn both screens off. They buzz again when it is done.",
                    18f,
                )
                button("Start", ::start)
                text("The app has no internet access and reads nothing on your phone. It sends made-up data to the other phone.", 14f)
                button("About") {
                    AlertDialog.Builder(this).setMessage(ABOUT).setPositiveButton("OK", null).show()
                }
            }
        }
    }

    private fun text(value: String, size: Float, bold: Boolean = false) {
        page.addView(TextView(this).apply {
            text = value
            textSize = size
            if (bold) typeface = Typeface.DEFAULT_BOLD
            setTextIsSelectable(false)
        }, LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT).apply { bottomMargin = dp(if (bold) 4 else 16) })
    }

    private fun button(label: String, action: () -> Unit) {
        page.addView(Button(this).apply {
            text = label
            isAllCaps = false
            textSize = 18f
            minHeight = dp(56)
            setOnClickListener { action() }
        }, LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT).apply { bottomMargin = dp(12) })
    }

    private fun dp(value: Int) = (value * resources.displayMetrics.density).toInt()

    // From Start to a running test: permissions, then Bluetooth and being visible.

    private val wanted: Array<String> = if (Build.VERSION.SDK_INT >= 31) {
        arrayOf(
            Manifest.permission.BLUETOOTH_SCAN,
            Manifest.permission.BLUETOOTH_ADVERTISE,
            Manifest.permission.BLUETOOTH_CONNECT,
        )
    } else {
        arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION)
    }

    private fun allowed() = wanted.all { checkSelfPermission(it) == PackageManager.PERMISSION_GRANTED }

    private fun adapter(): BluetoothAdapter? = getSystemService(BluetoothManager::class.java)?.adapter

    private fun refuse(text: String, button: String? = null, action: (() -> Unit)? = null) {
        refusal = Refusal(text, button, action)
        show()
    }

    private fun start() {
        refusal = null
        when {
            adapter() == null -> refuse("This phone has no Bluetooth.")
            !allowed() -> requestPermissions(wanted, 1)
            else -> askVisible()
        }
    }

    override fun onRequestPermissionsResult(code: Int, permissions: Array<String>, results: IntArray) {
        if (allowed()) return askVisible()
        val name = if (Build.VERSION.SDK_INT >= 31) "Nearby devices" else "Location"
        refuse(
            "Without the permission \"$name\" the phones cannot find each other.\n\n" +
                "Press Try again and choose Allow. If no question appears, open the settings and allow it under Permissions.",
            "Open settings",
        ) {
            startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", packageName, null)))
        }
    }

    @Suppress("DEPRECATION")
    private fun askVisible() {
        if (Build.VERSION.SDK_INT < 31 && !getSystemService(LocationManager::class.java).isLocationEnabled) {
            return refuse(
                "Turn Location on. This version of Android needs it for any Bluetooth search; the app does not read where you are.",
                "Open settings",
            ) { startActivity(Intent(Settings.ACTION_LOCATION_SOURCE_SETTINGS)) }
        }
        // One question that also turns Bluetooth on.
        val ask = Intent(BluetoothAdapter.ACTION_REQUEST_DISCOVERABLE)
            .putExtra(BluetoothAdapter.EXTRA_DISCOVERABLE_DURATION, 600)
        try {
            startActivityForResult(ask, 2)
        } catch (_: ActivityNotFoundException) {
            launch()
        }
    }

    @Deprecated("Deprecated in Java")
    override fun onActivityResult(code: Int, result: Int, data: Intent?) {
        if (code == 2) launch()
    }

    /** "Deny" leaves only classic Bluetooth out, unless Bluetooth itself is off. */
    private fun launch() {
        if (adapter()?.isEnabled != true) {
            return refuse("Bluetooth is off. Press Try again and choose Allow.")
        }
        startForegroundService(Intent(this, TestService::class.java))
    }

    private companion object {
        const val ABOUT = "Bluetooth test 1\n\n" +
            "Parts of this app come from BtBench, a part of Bumble. Copyright 2023 Google LLC. " +
            "Licensed under the Apache License, Version 2.0:\nhttps://www.apache.org/licenses/LICENSE-2.0\n\n" +
            "The parts were changed. They come without warranty."
    }
}

package org.anthorum.bluetoothtest

import org.json.JSONObject
import java.util.Locale

const val PAGE_BYTES = 3_000
const val PICTURE_BYTES = 2_000_000

/** Every text of a result. The same numbers give the same words on both phones. */
class Report(private val data: JSONObject) {
    private val on = data.optJSONObject("on") ?: JSONObject()
    private val off = data.optJSONObject("off")

    private fun JSONObject.number(key: String): Double? = if (has(key)) getDouble(key) else null

    private fun seconds(ms: Double?): String = when {
        ms == null -> "not measured"
        ms < 1_000 -> String.format(Locale.ENGLISH, "%.2f s", ms / 1_000)
        ms < 20_000 -> String.format(Locale.ENGLISH, "%.1f s", ms / 1_000)
        else -> String.format(Locale.ENGLISH, "%.0f s", ms / 1_000)
    }

    private fun picture(rate: Double?): String =
        if (rate == null || rate <= 0) "not measured" else seconds(PICTURE_BYTES * 8 / rate * 1_000)

    private fun speed(rate: Double?): String = if (rate == null) "" else ", ${(rate / 1_000).toInt()} kbit/s"

    fun verdict(): String {
        val low = on.number("lowRate") ?: off?.number("lowRate")
        val classic = on.number("classicRate") ?: off?.number("classicRate")
        return when {
            low == null && classic == null -> "The phones found each other, but the test stopped before a speed was measured."
            classic == null -> "Low Energy works: a picture takes about ${picture(low)}. Classic was not measured."
            low == null -> "Classic works: a picture takes about ${picture(classic)}. Low Energy was not measured."
            classic >= low * 1.15 ->
                "Classic is ${times(classic / low)} faster: a picture takes about ${picture(classic)} instead of ${picture(low)}."
            low >= classic * 1.15 ->
                "Low Energy is ${times(low / classic)} faster: a picture takes about ${picture(low)} instead of ${picture(classic)}."
            else -> "Both kinds are about equally fast: a picture takes about ${picture(classic)}."
        }
    }

    private fun times(ratio: Double) = String.format(Locale.ENGLISH, "%.1f times", ratio)

    private fun rows(part: JSONObject, kind: String): String = listOf(
        "Find the other phone: " +
            if (part.optBoolean("${kind}Missing")) "not found" else seconds(part.number("${kind}Find")),
        "Connect: ${seconds(part.number("${kind}Connect"))}",
        "A page of text: ${seconds(part.number("${kind}Page"))}",
        "A picture (2 MB): ${picture(part.number("${kind}Rate"))}${speed(part.number("${kind}Rate"))}",
    ).joinToString("\n")

    /** Heading and lines, for the screen. */
    fun sections(): List<Pair<String, String>> = buildList {
        add("Low Energy, screens on" to rows(on, "low"))
        add("Classic, screens on" to if (on.has("classicNote")) on.getString("classicNote") else rows(on, "classic"))
        if (off == null) {
            add("Screens off" to data.optString("offNote", "Not measured."))
        } else {
            add("Low Energy, screens off" to rows(off, "low"))
            if (on.has("classicNote")) return@buildList
            // Classic needs its search only once: the address stays the same.
            add("Classic, screens off" to rows(off, "classic").substringAfter("\n"))
            if (data.has("offNote")) add("Note" to data.getString("offNote"))
        }
    }

    fun share(): String {
        fun kind(part: JSONObject, kind: String, name: String) =
            "$name: " + rows(part, kind).lines().joinToString("; ") { it.replaceFirstChar(Char::lowercase) }
        val parts = mutableListOf(
            "Bluetooth test 1 · ${data.optString("first")} + ${data.optString("second")}",
            verdict(),
            kind(on, "low", "Low Energy") + if (on.optBoolean("fastRadio")) "; fast radio" else "",
        )
        parts += if (on.has("classicNote")) "Classic: ${on.getString("classicNote")}" else kind(on, "classic", "Classic")
        if (off != null) {
            parts += kind(off, "low", "Screens off, Low Energy")
            if (!on.has("classicNote")) parts += kind(off, "classic", "Screens off, Classic")
        }
        if (data.has("offNote")) parts += data.getString("offNote")
        return parts.joinToString(" · ")
    }
}

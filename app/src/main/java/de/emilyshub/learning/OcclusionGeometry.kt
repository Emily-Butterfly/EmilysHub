package de.emilyshub.learning

import org.json.JSONArray
import org.json.JSONObject
import java.io.Serializable
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

/**
 * A single relative occlusion rectangle on a **Lernbild** (#214), stored in normalized image coordinates (`0f..1f`).
 * Multiple rectangles sharing the same [group] (e.g. `"o1"`) belong to one grouped **Teilfrage**.
 */
data class OcclusionRect(
    val id: String,
    val x: Float,
    val y: Float,
    val w: Float,
    val h: Float,
    val group: String,
    val label: String = "",
) : Serializable

/**
 * Pure geometry and JSON serialization for image occlusion rectangles on **Lernbilder** (#214).
 */
object OcclusionGeometry {
    /** Minimum relative width/height of a drawn rectangle to filter out accidental micro-taps. */
    const val MIN_SIZE = 0.02f

    /** Maximum number of rectangles per card. */
    const val MAX_RECTS = 40

    /**
     * Normalizes a finger drag from ([x1], [y1]) to ([x2], [y2]) into clamped `0..1` coordinates,
     * returning null if either dimension is smaller than [MIN_SIZE].
     */
    fun normalize(
        x1: Float,
        y1: Float,
        x2: Float,
        y2: Float,
        id: String,
        group: String,
        label: String = "",
    ): OcclusionRect? {
        val left = min(x1, x2).coerceIn(0f, 1f)
        val right = max(x1, x2).coerceIn(0f, 1f)
        val top = min(y1, y2).coerceIn(0f, 1f)
        val bottom = max(y1, y2).coerceIn(0f, 1f)
        val w = right - left
        val h = bottom - top
        if (w < MIN_SIZE || h < MIN_SIZE) return null
        return OcclusionRect(
            id = id,
            x = left,
            y = top,
            w = w,
            h = h,
            group = group,
            label = label.trim(),
        )
    }

    /** Distinct **Teilfrage** group keys (e.g. `"o1"`, `"o2"`) in order of first appearance. */
    fun groups(rects: List<OcclusionRect>): List<String> =
        rects.map { it.group }.filter { it.isNotBlank() }.distinct()

    /** Next unused group key (`"o1"`, `"o2"`, ...) based on the highest numeric suffix present. */
    fun nextGroupKey(rects: List<OcclusionRect>): String {
        val maxNum = rects.mapNotNull { rect ->
            GROUP_REGEX.matchEntire(rect.group)?.groupValues?.get(1)?.toIntOrNull()
        }.maxOrNull() ?: 0
        return "o${maxNum + 1}"
    }

    /** Next unique rectangle id (`"r1"`, `"r2"`, ...) based on existing ids. */
    fun nextRectId(rects: List<OcclusionRect>): String {
        val maxNum = rects.mapNotNull { rect ->
            RECT_ID_REGEX.matchEntire(rect.id)?.groupValues?.get(1)?.toIntOrNull()
        }.maxOrNull() ?: 0
        return "r${maxNum + 1}"
    }

    /** Serializes [rects] to a compact JSON array string, or `""` when empty. */
    fun encode(rects: List<OcclusionRect>): String {
        if (rects.isEmpty()) return ""
        val array = JSONArray()
        for (rect in rects) {
            val obj = JSONObject()
                .put("id", rect.id)
                .put("x", rect.x.toDouble())
                .put("y", rect.y.toDouble())
                .put("w", rect.w.toDouble())
                .put("h", rect.h.toDouble())
                .put("group", rect.group)
            if (rect.label.isNotBlank()) obj.put("label", rect.label)
            array.put(obj)
        }
        return array.toString()
    }

    /** Parses a JSON array of occlusion rectangles; returns empty list on null, blank, or malformed JSON. */
    fun decode(json: String?): List<OcclusionRect> {
        if (json.isNullOrBlank()) return emptyList()
        return runCatching {
            val array = JSONArray(json)
            buildList(array.length()) {
                for (i in 0 until array.length()) {
                    val obj = array.optJSONObject(i) ?: continue
                    val id = obj.optString("id").ifBlank { "r${i + 1}" }
                    val group = obj.optString("group").ifBlank { "o${i + 1}" }
                    val x = obj.optDouble("x", Double.NaN).toFloat()
                    val y = obj.optDouble("y", Double.NaN).toFloat()
                    val w = obj.optDouble("w", Double.NaN).toFloat()
                    val h = obj.optDouble("h", Double.NaN).toFloat()
                    if (x.isNaN() || y.isNaN() || w.isNaN() || h.isNaN()) continue
                    val cx = x.coerceIn(0f, 1f)
                    val cy = y.coerceIn(0f, 1f)
                    val cw = abs(w).coerceAtMost(1f - cx)
                    val ch = abs(h).coerceAtMost(1f - cy)
                    if (cw < MIN_SIZE || ch < MIN_SIZE) continue
                    val label = obj.optString("label", "").trim()
                    add(OcclusionRect(id = id, x = cx, y = cy, w = cw, h = ch, group = group, label = label))
                }
            }
        }.getOrDefault(emptyList())
    }

    private val GROUP_REGEX = Regex("o(\\d+)")
    private val RECT_ID_REGEX = Regex("r(\\d+)")
}

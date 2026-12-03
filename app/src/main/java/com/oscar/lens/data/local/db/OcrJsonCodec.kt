package com.oscar.lens.data.local.db

import com.oscar.lens.domain.model.OcrLine
import org.json.JSONArray
import org.json.JSONObject

object OcrJsonCodec {

    fun encodeLines(lines: List<OcrLine>): String {
        val arr = JSONArray()
        lines.forEach { line ->
            val obj = JSONObject()
            obj.put("t", line.text)
            obj.put("l", line.left.toDouble())
            obj.put("top", line.top.toDouble())
            obj.put("r", line.right.toDouble())
            obj.put("b", line.bottom.toDouble())
            arr.put(obj)
        }
        return arr.toString()
    }

    fun decodeLines(json: String?): List<OcrLine> {
        if (json.isNullOrBlank()) return emptyList()
        return runCatching {
            val arr = JSONArray(json)
            buildList(arr.length()) {
                for (i in 0 until arr.length()) {
                    val obj = arr.getJSONObject(i)
                    val text = obj.optString("t", "")
                    if (text.isNotBlank()) {
                        add(
                            OcrLine(
                                text = text,
                                left = obj.optDouble("l", 0.0).toFloat().coerceIn(0f, 1f),
                                top = obj.optDouble("top", 0.0).toFloat().coerceIn(0f, 1f),
                                right = obj.optDouble("r", 0.0).toFloat().coerceIn(0f, 1f),
                                bottom = obj.optDouble("b", 0.0).toFloat().coerceIn(0f, 1f),
                            ),
                        )
                    }
                }
            }
        }.getOrDefault(emptyList())
    }
}

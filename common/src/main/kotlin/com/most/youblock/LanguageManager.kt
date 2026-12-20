package com.most.youblock

import android.content.Context

object LanguageManager {
    private val strings = mutableMapOf<String, String>()

    fun load(context: Context, lang: String = "ru") {
        strings.clear()
        try {
            val inputStream = context.assets.open("language/$lang.txt")
            val lines = inputStream.bufferedReader().readLines()
            for (line in lines) {
                if (line.isNotBlank() && !line.startsWith("#")) {
                    val parts = line.split("=", limit = 2)
                    if (parts.size == 2) {
                        strings[parts[0].trim()] = parts[1].trim()
                    }
                }
            }
        } catch (e: Exception) {
            e.printStackTrace()
        }
    }

    fun get(key: String): String {
        return strings[key] ?: key
    }
}
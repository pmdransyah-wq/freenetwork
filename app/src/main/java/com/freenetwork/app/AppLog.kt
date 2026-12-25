package com.freenetwork.app

import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

object AppLog {
    private val lines = ArrayDeque<String>()

    @Synchronized
    fun add(message: String) {
        lines.addLast("${SimpleDateFormat("HH:mm:ss", Locale.US).format(Date())}  $message")
        if (lines.size > 200) lines.removeFirst()
    }

    @Synchronized fun snapshot(): List<String> = lines.toList()
    @Synchronized fun clear() = lines.clear()
}

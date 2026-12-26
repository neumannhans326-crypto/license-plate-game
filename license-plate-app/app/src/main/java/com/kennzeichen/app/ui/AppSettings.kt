package com.kennzeichen.app.ui

import android.content.Context

/** Switches of the settings screen, all on by default. The look (day or night) belongs to the theme. */
object AppSettings {
    private const val VIBRATION = "vibration"
    private const val CONFETTI = "confetti"

    private fun prefs(context: Context) = context.getSharedPreferences("settings", Context.MODE_PRIVATE)

    fun vibration(context: Context) = prefs(context).getBoolean(VIBRATION, true)

    fun setVibration(context: Context, on: Boolean) = prefs(context).edit().putBoolean(VIBRATION, on).apply()

    fun confetti(context: Context) = prefs(context).getBoolean(CONFETTI, true)

    fun setConfetti(context: Context, on: Boolean) = prefs(context).edit().putBoolean(CONFETTI, on).apply()
}

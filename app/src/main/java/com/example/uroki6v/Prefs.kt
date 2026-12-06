package com.example.uroki6v

import android.content.Context

object Prefs {
    private fun sp(ctx: Context) = ctx.getSharedPreferences("uroki", Context.MODE_PRIVATE)

    fun notifyEnabled(ctx: Context): Boolean = sp(ctx).getBoolean("notify", true)

    fun setNotifyEnabled(ctx: Context, value: Boolean) {
        sp(ctx).edit().putBoolean("notify", value).apply()
    }
}

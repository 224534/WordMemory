package com.sunnyweather.wordmemory

import android.annotation.SuppressLint
import android.app.Application
import android.content.Context
import android.content.SharedPreferences
import androidx.room.PrimaryKey
import com.sunnyweather.wordmemory.logic.Repository
import kotlin.math.max

class MyApplication : Application() {

    @SuppressLint("StaticFieldLeak")
    companion object {
        private val PREF = "word_memory_pref"

        lateinit var context: Context
        var isInitialized = false
        lateinit var sharedPreferences: SharedPreferences

    }

    override fun onCreate() {
        super.onCreate()
        context = applicationContext
        sharedPreferences = getSharedPreferences(PREF, MODE_PRIVATE)

    }

}
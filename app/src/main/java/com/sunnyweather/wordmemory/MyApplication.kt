package com.sunnyweather.wordmemory

import android.annotation.SuppressLint
import android.app.Application
import android.content.Context

class MyApplication : Application() {

    @SuppressLint("StaticFieldLeak")
    companion object {

        lateinit var context: Context
        var lastToastTimeList = MutableList(10) { 0L }

    }

    override fun onCreate() {
        super.onCreate()
        context = applicationContext
//        sharedPreferences = getSharedPreferences(PREF, MODE_PRIVATE)

    }

}
package com.sunnyweather.wordmemory

import android.annotation.SuppressLint
import android.app.Application
import android.content.Context
import android.content.SharedPreferences
import androidx.collection.mutableLongListOf
import androidx.room.PrimaryKey
import com.sunnyweather.wordmemory.logic.Repository
import kotlin.math.max

class MyApplication : Application() {

    @SuppressLint("StaticFieldLeak")
    companion object {
//        private val PREF = "word_memory_pref"
        const val NO_LAST_TAG = 1 // “没有上一个了”
        const val NO_NEXT_TAG = 2 // “没有下一个了”
        const val INPUT_RIGHT_PLACE_TAG = 3 // “请输入正确的位置”
        const val TO_BOOK_ADD_TAG = 4 // “请前往单词本添加”
        const val CHECK_FORMAT_TAG = 5 // “请检查输入格式”

        lateinit var context: Context
//        lateinit var sharedPreferences: SharedPreferences
        var lastToastTimeList = MutableList(10) { 0L }

        // 根目录id（注意为Long类型）
        const val ROOT = 0L

        //
        const val BOOK_NOT_ENOUGH = -2L

    }

    override fun onCreate() {
        super.onCreate()
        context = applicationContext
//        sharedPreferences = getSharedPreferences(PREF, MODE_PRIVATE)

    }

}
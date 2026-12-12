package com.sunnyweather.wordmemory.logic.dao

import androidx.room.ProvidedTypeConverter
import androidx.room.TypeConverter
import com.google.gson.Gson
import com.google.gson.reflect.TypeToken
import com.sunnyweather.wordmemory.logic.model.Word

@ProvidedTypeConverter
class WordsListConverters {

    @TypeConverter
    fun fromWordList(words: MutableList<Word>) : String {
        return Gson().toJson(words)
    }

    @TypeConverter
    fun toWordList(value: String) : MutableList<Word> {
        val type = object : TypeToken<MutableList<Word>>() {}.type
        return Gson().fromJson<MutableList<Word>>(value, type)
    }

}
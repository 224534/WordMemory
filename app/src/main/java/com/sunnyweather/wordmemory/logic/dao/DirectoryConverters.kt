package com.sunnyweather.wordmemory.logic.dao

import androidx.room.ProvidedTypeConverter
import androidx.room.TypeConverter
import com.google.gson.Gson
import com.google.gson.reflect.TypeToken
import com.sunnyweather.wordmemory.logic.model.File

@ProvidedTypeConverter
class DirectoryConverters {

    @TypeConverter
    fun fromFilesList(files: MutableList<File>) : String {
        return Gson().toJson(files)
    }

    @TypeConverter
    fun toFilesList(value: String) : MutableList<File>? {
        val type = object : TypeToken<MutableList<File>>() {}.type
        return Gson().fromJson<MutableList<File>>(value, type)
    }

}
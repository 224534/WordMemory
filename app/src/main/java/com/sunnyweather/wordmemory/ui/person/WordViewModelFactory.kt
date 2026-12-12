package com.sunnyweather.wordmemory.ui.person

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider

class WordViewModelFactory(
    private val bookId: Long,
    private val bookName: String,
    private val likeOrNot: Boolean
) : ViewModelProvider.Factory {

    override fun <T : ViewModel> create(modelClass: Class<T>): T {
        return WordViewModel(bookId, bookName, likeOrNot) as T
    }
}
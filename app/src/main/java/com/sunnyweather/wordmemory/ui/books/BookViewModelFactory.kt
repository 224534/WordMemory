package com.sunnyweather.wordmemory.ui.books

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider

class BookViewModelFactory(
    private val bookId: Long,
    private val name: String,
    private val like: Boolean,
) : ViewModelProvider.Factory {
    @Suppress("UNCHECKED_CAST")
    override fun <T : ViewModel> create(modelClass: Class<T>): T {
        return BookViewModel(bookId, name, like) as T
    }
}
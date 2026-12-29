package com.sunnyweather.wordmemory.ui.books

import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.recyclerview.widget.DiffUtil
import androidx.recyclerview.widget.ListAdapter
import androidx.recyclerview.widget.RecyclerView
import com.sunnyweather.wordmemory.databinding.BookItemBinding
import com.sunnyweather.wordmemory.logic.model.Book

class BookAdapter(
    private val onDeleteClick : (Long) -> Unit,
    private val onSetClick : (Book) -> Unit,
    private val onOpenClick : (Book) -> Unit,
    private val onItemClick : (Book) -> Unit,
) : ListAdapter<Book, BookAdapter.ViewHolder>(Diff) {

    companion object {
        private val Diff = object : DiffUtil.ItemCallback<Book>() {

            override fun areItemsTheSame(oldItem: Book, newItem: Book) = oldItem.id == newItem.id

            override fun areContentsTheSame(oldItem: Book, newItem: Book) = oldItem == newItem
        }
    }

    inner class ViewHolder(val binding: BookItemBinding): RecyclerView.ViewHolder(binding.root) {
        fun bind(book: Book) = with(binding) {
            bookName.text = book.name
            bookDeleteBtn.setOnClickListener { onDeleteClick(book.id) }
            bookSetBtn.setOnClickListener { onSetClick(book) }
            itemView.setOnClickListener { onItemClick(book) }
            if(book.isFile) {
                open.visibility = View.VISIBLE
                open.setOnClickListener { onOpenClick(book) }
            }
            else {
                open.visibility = View.GONE
            }
            // 只有文件才允许在首页打开，否则打开按键必须清除
        }
    }

    override fun onCreateViewHolder(
        parent: ViewGroup,
        viewType: Int
    ): ViewHolder {
        val binding = BookItemBinding.inflate(LayoutInflater.from(parent.context), parent, false)
        // 这个方式得到的是绑定器本身，不仅有视图，还有内部的控件的引用
        return ViewHolder(binding)
    }

    override fun onBindViewHolder(
        holder: ViewHolder,
        position: Int
    ) {
        holder.bind(getItem(position))
        // 使用回调函数处理改变逻辑
    }

//    fun updateBooks(updatedBooks: MutableList<Book>, searchMessage: String = "") {
//        books.clear()
//        if(searchMessage.isNotEmpty()) {
//            books.addAll(updatedBooks.filter { it.name.contains(searchMessage, ignoreCase = true) })
//        }
//        else books.addAll(updatedBooks)
//        notifyDataSetChanged()
//    }
}
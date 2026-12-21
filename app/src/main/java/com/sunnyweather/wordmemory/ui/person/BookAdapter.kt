package com.sunnyweather.wordmemory.ui.person

import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.Button
import android.widget.TextView
import androidx.recyclerview.widget.RecyclerView
import com.sunnyweather.wordmemory.R
import com.sunnyweather.wordmemory.logic.model.Book

class BookAdapter(
    private val onDeleteClick : (Long) -> Unit,
    private val onSetClick : (Book) -> Unit,
    private val onOpenClick : (Book) -> Unit,
    private val onItemClick : (Book) -> Unit,
) : //源list直接来自viewModel中，因此在设置完，检测到改变后，直接刷新即可
    RecyclerView.Adapter<BookAdapter.ViewHolder>() {

    private val books : MutableList<Book> = mutableListOf()

    class ViewHolder(view: View): RecyclerView.ViewHolder(view) {
        val bookName = view.findViewById<TextView>(R.id.bookName)
        val bookDeleteBtn = view.findViewById<Button>(R.id.bookDeleteBtn)
        val bookSetBtn = view.findViewById<Button>(R.id.bookSetBtn)
        val open = view.findViewById<Button>(R.id.open)
    }

    override fun onCreateViewHolder(
        parent: ViewGroup,
        viewType: Int
    ): ViewHolder {
        val view = LayoutInflater.from(parent.context).inflate(R.layout.book_item, parent, false)
        return ViewHolder(view)
    }

    override fun onBindViewHolder(
        holder: ViewHolder,
        position: Int
    ) {
        val book = books[position]

        holder.apply {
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
        // 使用回调函数处理改变逻辑

    }

    override fun getItemCount() = books.size

    fun updateBooks(updatedBooks: MutableList<Book>, searchMessage: String = "") {
        books.clear()
        if(searchMessage.isNotEmpty()) {
            books.addAll(updatedBooks.filter { it.name.contains(searchMessage, ignoreCase = true) })
        }
        else books.addAll(updatedBooks)
        notifyDataSetChanged()
    }
}
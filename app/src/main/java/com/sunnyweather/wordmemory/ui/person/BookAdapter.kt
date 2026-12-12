package com.sunnyweather.wordmemory.ui.person

import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.Button
import android.widget.TextView
import androidx.recyclerview.widget.RecyclerView
import com.sunnyweather.wordmemory.R
import com.sunnyweather.wordmemory.logic.model.Book
import com.sunnyweather.wordmemory.logic.model.File

class BookAdapter(
    private val onDeleteClick : (Long) -> Unit,
    private val onSetClick : (File) -> Unit,
    private val onOpenClick : (File) -> Unit,
    private val onItemClick : (File) -> Unit,
) : //源list直接来自viewModel中，因此在设置完，检测到改变后，直接刷新即可
    RecyclerView.Adapter<BookAdapter.ViewHolder>() {

    private var books : MutableList<File> = mutableListOf()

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

    fun updateBooks(updatedBooks: MutableList<File>, searchMessage: String) {
        books = (if(searchMessage.isNotEmpty()) {
            updatedBooks.filter { it.name.contains(searchMessage, ignoreCase = true) }
        }
        else updatedBooks).toMutableList()
        notifyDataSetChanged()
    }


    /*val holder =  ViewHolder(view)
    holder.apply {
        bookDeleteBtn.setOnClickListener {
            AlertDialog.Builder(context).apply {
                setMessage("删除这个文件？")
                setCancelable(true)
                setPositiveButton("确定") { dialog, which ->
                    val book = books[adapterPosition]
                    viewModel.deleteBookItem(book)
                }
                setNegativeButton("取消") { dialog, which -> }
                show()
            }
        }
        bookSetBtn.setOnClickListener {
            val book = books[adapterPosition]
            val intent = Intent(context, BookDialogActivity::class.java)
            intent.putExtra("book_name", book.name)
            intent.putExtra("book_id", book.id)
            intent.putExtra("position", adapterPosition)
            context.setResultLauncher.launch(intent)
            //更改数据在onResult部分
        }
        itemView.setOnClickListener {
            val book = books[adapterPosition]
            val intent = Intent(context, WordActivity::class.java)
            intent.putExtra("book_id", book.id)
            intent.putExtra("book_name", book.name)
            intent.putExtra("like_or_not", viewModel.likeOrNot)
            context.startActivity(intent)
        }
        open.setOnClickListener {
            val book = books[adapterPosition]
            Log.d("BookAdapter", "open is click")
            val intent = Intent(context, MainActivity::class.java)
            intent.putExtra("book_id", book.id)
            intent.putExtra("like_or_not", viewModel.likeOrNot)
            intent.flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK //清楚所有其他页面
            context.startActivity(intent)
            context.finish()
        }
    }
    return holder*/

}
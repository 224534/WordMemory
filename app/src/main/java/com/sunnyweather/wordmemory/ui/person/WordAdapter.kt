package com.sunnyweather.wordmemory.ui.person

import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.Button
import android.widget.TextView
import androidx.recyclerview.widget.RecyclerView
import com.sunnyweather.wordmemory.R
import com.sunnyweather.wordmemory.logic.model.Word

class WordAdapter(
    private val like: Boolean = false,
    private val onDeleteClick: (Long) -> Unit,
    private val onLikeClick: (Long, Boolean) -> Unit,
    private val onSetClick: (Word) -> Unit
) :
    RecyclerView.Adapter<WordAdapter.ViewHolder>() {

    private var words = mutableListOf<Word>()

    inner class ViewHolder(view: View) : RecyclerView.ViewHolder(view) {
        val wordText = view.findViewById<TextView>(R.id.wordText)
        val translateText = view.findViewById<TextView>(R.id.translateText)
        val wordDeleteBtn = view.findViewById<Button>(R.id.wordDeleteBtn)
        val likeBtn = view.findViewById<Button>(R.id.likeBtn)
        val wordSetBtn = view.findViewById<Button>(R.id.wordSetBtn)
    }

    override fun onCreateViewHolder(
        parent: ViewGroup,
        viewType: Int
    ): ViewHolder {
        val view = LayoutInflater.from(parent.context).inflate(R.layout.word_item, parent, false)
        return ViewHolder(view)
    }

    override fun onBindViewHolder(
        holder: ViewHolder,
        position: Int
    ) {
        val word = words[position]
        holder.apply {
            wordText.text = word.word
            translateText.text = word.translate
            if(word.isLiked) {
                likeBtn.setBackgroundResource(R.drawable.liked)
            }
            else likeBtn.setBackgroundResource(R.drawable.like)

            wordDeleteBtn.setOnClickListener { onDeleteClick(word.id) }
            likeBtn.setOnClickListener { onLikeClick(word.id, word.isLiked) }
            wordSetBtn.setOnClickListener { onSetClick(word) }
        }
    }

    override fun getItemCount() = words.size

    fun updateWords(newWords: MutableList<Word>, searchMessage: String) { //由于外面只会传入总体数据，因此主构造函数中筛一遍，这里还要筛一遍
        if(like) {
            newWords.retainAll { it.isLiked } // 没有收藏，直接赋值
        }
        if(searchMessage.isNotEmpty()) {
            newWords.retainAll { // 如果搜索非空，表示有搜索值，只保留搜索到的部分
                it.word.contains(searchMessage, ignoreCase = true) || it.translate.contains(searchMessage, ignoreCase = true)
            }
        }
        words = newWords
        notifyDataSetChanged()
    }
}


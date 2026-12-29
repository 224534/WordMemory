package com.sunnyweather.wordmemory.ui.words

import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.Button
import android.widget.TextView
import androidx.recyclerview.widget.DiffUtil
import androidx.recyclerview.widget.ListAdapter
import androidx.recyclerview.widget.RecyclerView
import com.sunnyweather.wordmemory.R
import com.sunnyweather.wordmemory.databinding.ActivityBookBinding
import com.sunnyweather.wordmemory.databinding.BookItemBinding
import com.sunnyweather.wordmemory.databinding.WordItemBinding
import com.sunnyweather.wordmemory.logic.model.Word

class WordAdapter(
    private val onDeleteClick: (Long) -> Unit,
    private val onLikeClick: (Long, Boolean) -> Unit,
    private val onSetClick: (Word) -> Unit
) : ListAdapter<Word, WordAdapter.ViewHolder>(Diff){
    // 注意，这种方法本质上还是使用recyclerView，只是通过内部集成的diffUtil来优化界面渲染

    companion object {
        // 使用全局私有变量，能够让Diff只在打开时初始化，不会在每次打开一个页面都初始化一次
        private val Diff = object : DiffUtil.ItemCallback<Word>() {
            override fun areItemsTheSame(oldItem: Word, newItem: Word) = oldItem.id == newItem.id

            override fun areContentsTheSame(oldItem: Word, newItem: Word) = oldItem == newItem
        }
    }

    inner class ViewHolder(val binding: WordItemBinding) : RecyclerView.ViewHolder(binding.root) {
        fun bind(word: Word) = with(binding) {
            wordText.text = word.word
            translateText.text = word.translate
            if(word.like) {
                likeBtn.setBackgroundResource(R.drawable.liked)
            }
            else likeBtn.setBackgroundResource(R.drawable.like)

            wordDeleteBtn.setOnClickListener { onDeleteClick(word.id) }
            likeBtn.setOnClickListener { onLikeClick(word.id, word.like) }
            wordSetBtn.setOnClickListener { onSetClick(word) }
        }
    }

    override fun onCreateViewHolder(
        parent: ViewGroup,
        viewType: Int
    ): ViewHolder {
        val binding = WordItemBinding.inflate(LayoutInflater.from(parent.context), parent, false)
        return ViewHolder(binding)
    }

    override fun onBindViewHolder(
        holder: ViewHolder,
        position: Int
    ) {
        holder.bind(getItem(position))
    }

//    fun updateWords(newWords: MutableList<Word>, searchMessage: String = "") {
//        // 收藏的筛选在load中实现，这里只做筛选
//        words.clear()
//        if(searchMessage.isNotEmpty()) {
//            words.addAll(newWords.filter { // 如果搜索非空，表示有搜索值，只保留搜索到的部分
//                it.word.contains(searchMessage, ignoreCase = true) || it.translate.contains(searchMessage, ignoreCase = true)
//            })
//        }
//        else words.addAll(newWords)
//        notifyDataSetChanged()
//    }
}


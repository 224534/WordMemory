package com.sunnyweather.wordmemory.ui.words

import android.content.Intent
import android.os.Bundle
import android.widget.Button
import android.widget.EditText
import androidx.activity.enableEdgeToEdge
import androidx.appcompat.app.AppCompatActivity
import com.sunnyweather.wordmemory.IntentKeys
import com.sunnyweather.wordmemory.NodeIds
import com.sunnyweather.wordmemory.R

class WordDialogActivity : AppCompatActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContentView(R.layout.activity_word_dialog)
        val wordEdit = findViewById<EditText>(R.id.wordEdit)
        val translateEdit = findViewById<EditText>(R.id.translateEdit)
        val cancel = findViewById<Button>(R.id.cancel)
        val finish = findViewById<Button>(R.id.finish)
        val word = intent.getStringExtra(IntentKeys.WORD)
        val translate = intent.getStringExtra(IntentKeys.TRANSLATE)
        val like = intent.getBooleanExtra(IntentKeys.LIKE, false)
        val id = intent.getLongExtra(IntentKeys.WORD_ID, NodeIds.WORD_ID_NOT_SET)
        wordEdit.setText(word)
        translateEdit.setText(translate)
        // 如果是新增的，则这两个都为空，不会设置
        cancel.setOnClickListener {
            finish()
        }
        finish.setOnClickListener {
            val word = wordEdit.text.toString().trim()
            val translate = translateEdit.text.toString().trim()
            val intent = Intent()
            intent.putExtra(IntentKeys.WORD, word)
            intent.putExtra(IntentKeys.LIKE, like)
            intent.putExtra(IntentKeys.TRANSLATE, translate)
            if(id != NodeIds.WORD_ID_NOT_SET) intent.putExtra(IntentKeys.WORD_ID, id)
            // 如果为-2，表示为新增的，不需要设置主键
            setResult(RESULT_OK, intent)
            finish()
        }
    }
}
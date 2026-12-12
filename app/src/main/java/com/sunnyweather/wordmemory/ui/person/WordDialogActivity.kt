package com.sunnyweather.wordmemory.ui.person

import android.content.Intent
import android.os.Bundle
import android.widget.Button
import android.widget.EditText
import androidx.activity.enableEdgeToEdge
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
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
        val word = intent.getStringExtra("word")
        val translate = intent.getStringExtra("translate")
        val like = intent.getBooleanExtra("like_or_not", false)
        val id = intent.getLongExtra("id", -1L)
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
            intent.putExtra("word", word)
            intent.putExtra("like_or_not", like)
            intent.putExtra("translate", translate)
            if(id != -1L) intent.putExtra("id", id)
            // 如果为-1，表示为新增的，不需要设置主键
            setResult(RESULT_OK, intent)
            finish()
        }
    }
}
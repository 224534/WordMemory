package com.sunnyweather.wordmemory.ui.person

import android.content.Intent
import android.os.Bundle
import android.view.View
import android.widget.Button
import android.widget.EditText
import android.widget.RadioGroup
import androidx.activity.enableEdgeToEdge
import androidx.appcompat.app.AppCompatActivity
import com.sunnyweather.wordmemory.MyApplication
import com.sunnyweather.wordmemory.R

class BookDialogActivity : AppCompatActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContentView(R.layout.activity_book_dialog)
        val bookName = intent.getStringExtra("book_name") ?: ""
        val bookId = intent.getLongExtra("book_id", MyApplication.BOOK_NOT_ENOUGH) // 默认为-2
        val bookEdit = findViewById<EditText>(R.id.bookEdit)
        val cancel = findViewById<Button>(R.id.cancel)
        val finish = findViewById<Button>(R.id.finish)
        val radioGroup = findViewById<RadioGroup>(R.id.radioGroup)
        radioGroup.check(R.id.file) // 默认选择文件
        if (bookId != MyApplication.BOOK_NOT_ENOUGH) // 不是 -2，说明已经分配，不需要
            radioGroup.visibility = View.INVISIBLE
        if(bookName.isNotEmpty()) { // 只有非空才需要设置，如果是新建，自然不会有名字
            bookEdit.setText(bookName)
        }
        cancel.setOnClickListener {
            finish() //直接退出
        }
        finish.setOnClickListener {
            val bookName = bookEdit.text.toString().trim()
            val check = radioGroup.checkedRadioButtonId
            val intent = Intent()
            intent.putExtra("book_name", bookName)
            intent.putExtra("is_file", check == R.id.file)
            // 如果选择的是文件就是文件，否则就是目录
            // 如果是修改，根本不会读这个字段，随便设置都可以
            if(bookId != MyApplication.BOOK_NOT_ENOUGH) intent.putExtra("book_id", bookId)
            // 只有在读取到bookId，即是修改而不是新增时，才需要放入返回
            setResult(RESULT_OK, intent)
            finish()
        }
    }
}
package com.sunnyweather.wordmemory.ui

import android.content.Intent
import android.os.Bundle
import android.view.MenuItem
import android.view.View
import android.widget.Button
import android.widget.EditText
import android.widget.ImageView
import androidx.activity.enableEdgeToEdge
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.appcompat.widget.Toolbar
import com.sunnyweather.wordmemory.IntentKeys
import com.sunnyweather.wordmemory.R
import com.sunnyweather.wordmemory.Toast
import com.sunnyweather.wordmemory.databinding.ActivityImportBinding
import com.sunnyweather.wordmemory.makeToast

class ImportActivity : AppCompatActivity() {

    private var deleteAll = false

    private val binding by lazy {
        ActivityImportBinding.inflate(layoutInflater)
    }

    private val SEPARATOR_REGEX = Regex("[:：∶﹕]")

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        setContentView(binding.root)

        setSupportActionBar(binding.toolBar)
        supportActionBar?.let {
            it.title = "批量导入"
            it.setDisplayHomeAsUpEnabled(true)
        }
        val resourceId1 = resources.getIdentifier("status_bar_height", "dimen", "android")
        val resourceId2 = resources.getIdentifier("navigation_bar_height", "dimen", "android")
        val statusBarHeight = resources.getDimensionPixelSize(resourceId1)
        val navigationBarHeight = resources.getDimensionPixelSize(resourceId2)
        val layoutParams = binding.topMargin.layoutParams
        layoutParams.height = statusBarHeight - 20
        binding.topMargin.layoutParams = layoutParams
        val params = binding.bottomMargin.layoutParams
        params.height = navigationBarHeight
        binding.bottomMargin.layoutParams = params

        binding.finish.setOnClickListener {
            val input = binding.importEdit.text.toString().trimEnd() //去除尾部空格换行
                .replace(SEPARATOR_REGEX, "\n")
                .replace("\r\n", "\n")
                .replace("\r", "\n")
            if(input.count{it == '\n' } % 2 == 0) { //去掉末尾换行后换行为偶数，说明总行数为奇数，输入格式错误
                "输入格式错误，请检查输入格式".makeToast(tag = Toast.CHECK_FORMAT_TAG)
            }
            else {
                val intent = Intent()
                intent.putExtra(IntentKeys.IMPORT_TEXT, input)
                intent.putExtra(IntentKeys.DELETE_ALL, deleteAll)
                setResult(RESULT_OK, intent)
                finish()
            }
        }

        binding.export.setOnClickListener {
            if(binding.importEdit.text.isNotEmpty()) {
                AlertDialog.Builder(this).apply {
                    setTitle("确定要导入原数据吗")
                    setMessage("这将会覆盖所有已输入的内容")
                    setCancelable(true)
                    setNegativeButton ("取消") { _, _ -> }
                    setPositiveButton ("确定") { _, _ ->
                        supportActionBar?.title = "批量修改"
                        val textNow = intent.getStringExtra(IntentKeys.TEXT_NOW) ?: ""
                        binding.importEdit.setText(textNow)
                        binding.importEdit.setSelection(textNow.length)
                        binding.export.visibility = View.INVISIBLE
                        deleteAll = true //全部导入后就要删去，删去操作应在点击finish后
                    }
                    show()
                }
            }
            else {
                supportActionBar?.title = "批量修改"
                val textNow = intent.getStringExtra(IntentKeys.TEXT_NOW) ?: ""
                binding.importEdit.setText(textNow)
                binding.importEdit.setSelection(textNow.length)
                binding.export.visibility = View.INVISIBLE
                deleteAll = true //全部导入后就要删去，删去操作应在点击finish后
            }
        }

    }

    override fun onOptionsItemSelected(item: MenuItem): Boolean {
        when(item.itemId) {
            android.R.id.home -> {
                if(binding.importEdit.text.isNotEmpty()) { //有输入才确定
                    AlertDialog.Builder(this).apply {
                        setTitle("确定要退出吗")
                        setMessage("这将会删除所有已输入的内容")
                        setCancelable(true)
                        setPositiveButton("确定") { _, _ ->
                            finish()
                        }
                        setNegativeButton("取消") { _, _ ->}
                        show()
                    }
                }
                else finish()
            }
        }
        return super.onOptionsItemSelected(item)
    }
}
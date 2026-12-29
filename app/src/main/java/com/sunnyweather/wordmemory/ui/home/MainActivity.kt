package com.sunnyweather.wordmemory.ui.home

import android.annotation.SuppressLint
import android.content.Intent
import android.graphics.Bitmap
import android.os.Bundle
import android.view.Menu
import android.view.MenuItem
import android.view.View
import android.widget.Button
import android.widget.EditText
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.ViewSwitcher
import androidx.activity.enableEdgeToEdge
import androidx.appcompat.app.AppCompatActivity
import androidx.appcompat.widget.Toolbar
import androidx.core.content.ContextCompat
import androidx.core.view.GravityCompat
import androidx.drawerlayout.widget.DrawerLayout
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.lifecycleScope
import com.bumptech.glide.Glide
import com.google.android.material.navigation.NavigationView
import com.sunnyweather.wordmemory.IntentKeys
import com.sunnyweather.wordmemory.NodeIds
import com.sunnyweather.wordmemory.R
import com.sunnyweather.wordmemory.Toast
import com.sunnyweather.wordmemory.applyEdgeToEdgeInsets
import com.sunnyweather.wordmemory.databinding.ActivityMainBinding
import com.sunnyweather.wordmemory.databinding.NavHeaderBinding
import com.sunnyweather.wordmemory.getBitmapFromUri
import com.sunnyweather.wordmemory.getResultLauncher
import com.sunnyweather.wordmemory.logic.ImageStoreManager
import com.sunnyweather.wordmemory.logic.Repository
import com.sunnyweather.wordmemory.makeToast
import com.sunnyweather.wordmemory.ui.books.BookActivity
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class MainActivity : AppCompatActivity() {

    private val viewModel by lazy {
        ViewModelProvider(this)[MainViewModel::class.java]
    }

    private val binding by lazy {
        ActivityMainBinding.inflate(layoutInflater)
        // ActivityMainBinding 中就已经包含全部的xml中的布局文件，这里做inflate是为了创建view视图，并绑定在 binding 中
    }

    private val navHeaderBinding by lazy {
        NavHeaderBinding.bind(binding.navView.getHeaderView(0))
        // 这里有点不一样，bind是将一个已经创建好的视图，绑定一个视图后，将其属性分配给 NavHeaderBinding 中
    }

    companion object {
        const val MODE_MEMORY = 1 // 0表示背诵，1表示默写
        const val MODE_RANDOM = 2 // 0表示顺序，1表示随机
        const val MODE_LIKE = 4 // 0表示非收藏，1表示收藏
    }
    //使用二进制数码表示模式状态

    private val imageName = "header_image"

    @SuppressLint("ClickableViewAccessibility", "InternalInsetResource")
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContentView(binding.root)
        // 记得这里必须换成binding中的根布局，否则绑定将与实际看到的不是同一个视图
        // binding.root相当于layout的view视图

        // 先加载重要的UI
        loadMainUI()

        // 然后再加载不重要的UI以及无法即可看到的数据
        loadSubMainUIAndData()

    }

    // 在这里实现加载主要UI，即立刻可以被看到的UI
    fun loadMainUI() = with(binding) {
        // 加载状态栏
        setSupportActionBar(toolBar)
        supportActionBar?.let {
            it.setDisplayHomeAsUpEnabled(true)
            it.setHomeAsUpIndicator(R.drawable.ic_home)
        }

        // 主界面UI，将无用的按钮之类的设置为不可见,并调整上下高度
        last.visibility = View.INVISIBLE
        next.visibility = View.INVISIBLE
        first.visibility = View.INVISIBLE
        finish.visibility = View.INVISIBLE
        placeLayout.visibility = View.INVISIBLE
        val resourceId = resources.getIdentifier("status_bar_height", "dimen", "android")
        val statusBarHeight = resources.getDimensionPixelSize(resourceId)
        val layoutParams = topMargin.layoutParams
        layoutParams.height = statusBarHeight - 20
        topMargin.layoutParams = layoutParams
//        binding.root.applyEdgeToEdgeInsets()
        // 替代原来的偏移

        viewModel.bookId = intent.getLongExtra(IntentKeys.BOOK_ID, NodeIds.BOOK_ID_NOT_SET)
        if(viewModel.bookId == NodeIds.BOOK_ID_NOT_SET) {
            translate.text = "打开一个文件"
        }
        else {

            if(!viewModel.isInitialized) {

                // 加载viewModel中的数据
                val like = intent.getBooleanExtra(IntentKeys.LIKE, false)
                if(like) viewModel.mode = viewModel.mode xor MODE_LIKE
                // 只在首次加载时设置收藏

                viewModel.bookName = intent.getStringExtra(IntentKeys.BOOK_NAME) ?: ""

                lifecycleScope.launch {
                    viewModel.loadWordsList()
                    // 注意，此时这里已经改成挂起函数，可以保证顺序执行
                    viewModel.isInitialized = true
                    // 加载完数据后在设置成已初始化

                    if(viewModel.words.isNotEmpty()) {
                        viewModel.setWordsShow()
                        // 先设置待展示的单词
                        setMainText()
                        last.visibility = View.VISIBLE
                        next.visibility = View.VISIBLE
                        first.visibility = View.VISIBLE
                        placeLayout.visibility = View.VISIBLE
                        wordEdit.isSaveEnabled = true //重建时恢复可保存状态
                    }
                    else translate.text = "这里需要你的单词"
                }
            }
            setTitle()

        }
    }

    fun loadSubMainUIAndData() = with(binding) {
        // 在这里实现加载次要UI，即不会立刻被看到的UI，以及与UI无关的数据
        val headImageResultLauncher = getResultLauncher { data ->
            data.data?.let { uri ->
                Glide.with(this@MainActivity).load(uri).into(navHeaderBinding.headImage)
                lifecycleScope.launch(Dispatchers.IO) {
                    //加载完成后，使用IO线程储存，节约展示图片的时间
                    val bitmap = getBitmapFromUri(uri)
                    bitmap?.let {
                        ImageStoreManager.saveImage(this@MainActivity, bitmap, imageName)
                        tip.visibility = View.INVISIBLE
                    }
                }
            }
        }
        lifecycleScope.launch { //开启线程加载，节约进入程序的时间
            var headerImageRes: Bitmap? = null
            withContext(Dispatchers.IO) {
                headerImageRes = ImageStoreManager.loadImage(this@MainActivity, imageName)
            }

            if(headerImageRes != null) {
                Glide.with(this@MainActivity).load(headerImageRes).into(navHeaderBinding.headImage)
                tip.visibility = View.INVISIBLE //加载到图片就隐藏
            }
            else tip.visibility = View.VISIBLE //否则加载出来
        }

        navView.setNavigationItemSelectedListener { menuItem ->
            val intent = Intent(this@MainActivity, BookActivity::class.java)
            intent.putExtra(IntentKeys.BOOK_ID, NodeIds.ROOT)
            // 设置根目录为0号
            when(menuItem.itemId) {
                R.id.book -> {
                    intent.putExtra(IntentKeys.BOOK_NAME, "我的单词本")
                    intent.putExtra(IntentKeys.LIKE, false)
                }
                R.id.like -> {
                    intent.putExtra(IntentKeys.BOOK_NAME, "我的收藏")
                    intent.putExtra(IntentKeys.LIKE, true)
                }
            }
            startActivity(intent)
            true
        }
        navHeaderBinding.headImage.setOnClickListener {
            val intent = Intent(Intent.ACTION_OPEN_DOCUMENT)
            intent.addCategory(Intent.CATEGORY_OPENABLE)
            intent.type = "image/*"
            headImageResultLauncher.launch(intent)
        }
        // 导航栏小头像以及其他信息，可以稍后显示
    }

    // 重新设置展示单词本，表示切换模式
    fun resetWordsShow(resetMode: Int) {
        setTitle()
        if(resetMode == MODE_RANDOM) {
            // 只有当改变是否随机时，才需要重新设置展示单词表
            viewModel.setWordsShow()
        }
        setMainText()
        // 只有这两个操作内的变量受到模式影响，其他例如words，bookName等不会受到模式影响
    }

    // 设置真正显示的模式信息，以及相关的一系列按钮操作，并设置第一个显示的单词
    // 展示的单词列表在调用这个之前就应该设置好
    fun setMainText() = with(binding) {
        if(viewModel.wordsShow.isEmpty()) {
            // 展示前的检查
            return
        }

        setModeText()
        setItemText(viewModel.positionNow)
        listSize.text = "${viewModel.wordsShow.size}"

        if(viewModel.mode and MODE_MEMORY == 0) { //背诵模式
            viewSwitcher.displayedChild = 0 //背诵模式不可见输入
            finish.visibility = View.INVISIBLE //也不应该有完成
            tip.visibility = View.INVISIBLE //也不该有提示
        }
        else { //默写模式
            viewSwitcher.displayedChild = 1 //默写模式不可见原文
            finish.visibility = View.VISIBLE //应该有完成
            tip.visibility = View.VISIBLE //应该有提示
        }

        first.setOnClickListener {
            viewModel.positionNow = 0
            setItemText(viewModel.positionNow)
        }

        last.setOnClickListener {
            if(viewModel.positionNow == 0) { //已经是第一个
                "没有上一个了".makeToast(tag = Toast.NO_LAST_TAG)
            }
            else {
                viewModel.positionNow--
                setItemText(viewModel.positionNow)
            }
        }

        next.setOnClickListener {
            if(viewModel.positionNow == viewModel.wordsShow.size - 1) { //已经是最后一个
                "没有下一个了".makeToast(tag = Toast.NO_NEXT_TAG)
            }
            else {
                viewModel.positionNow++
                setItemText(viewModel.positionNow)
            }
        }

        finish.setOnClickListener {
            val inputWord = wordEdit.text.toString().trim()
            if(inputWord == viewModel.wordsShow[viewModel.positionNow].word) {
                tip.setTextColor(ContextCompat.getColor(this@MainActivity, R.color.inputRight))
                tip.text = "正确！"
                saveInputAndTips(R.color.inputRight)
            }
            else {
                tip.setTextColor(ContextCompat.getColor(this@MainActivity, R.color.inputWrong))
                tip.text = "正确答案为：${viewModel.wordsShow[viewModel.positionNow].word}"
                saveInputAndTips(R.color.inputWrong)
            }
        }

        placeText.setOnClickListener {
            placeSwitcher.displayedChild = 0
            placeEdit.setText(placeText.text.toString())
            placeEdit.requestFocus()
            placeEdit.setSelection(placeEdit.text.length)
        }

        goTo.setOnClickListener {
            val placeText = placeEdit.text.toString()
            var place = placeText.toIntOrNull()
            if(place != null) {
                place -= 1 //适应数组
                if(place >= 0 && place < viewModel.wordsShow.size) {
                    viewModel.positionNow = place
                    setItemText(viewModel.positionNow)
                }
                else {
                    "请输入正确的位置".makeToast(tag = Toast.INPUT_RIGHT_PLACE_TAG)
                }
            }
            else {
                "请输入正确的位置".makeToast(tag = Toast.INPUT_RIGHT_PLACE_TAG)
            }
        }
    }

    // 设置模式信息，即显示在状态栏上的文字
    fun setModeText() {
        val builder = StringBuilder()
        builder.append("当前模式：")
        if(viewModel.mode and MODE_MEMORY == 0)
            builder.append("背诵")
        else
            builder.append("默写")
        builder.append("/")
        if(viewModel.mode and MODE_RANDOM == 0)
            builder.append("顺序")
        else
            builder.append("随机")
        binding.modeText.text = builder.toString()
    }

    fun setTitle() { // 设置标题栏
        val builder = StringBuilder()
        builder.append(viewModel.bookName)
        if(viewModel.mode and MODE_LIKE != 0) { //判断是否为收藏
            builder.append("（收藏）")
        }
        viewModel.title = builder.toString()

        supportActionBar?.title = viewModel.title
    }

    // 设置单个单词的文字信息
    @SuppressLint("SetTextI18n")
    fun setItemText(position: Int) = with(binding) {
        translate.text = viewModel.wordsShow[position].translate
        placeSwitcher.displayedChild = 1
        placeText.text = "${position + 1}"
        if(viewModel.mode and MODE_MEMORY == 0) {
            setTextToMemory(position)
        }
        else setTextToWrite(position)
    }

    fun setTextToMemory(position: Int) {
        binding.word.text = viewModel.wordsShow[position].word
    }

    fun setTextToWrite(position: Int) = with(binding) {
        wordEdit.setText(viewModel.inputWords[position])
        wordEdit.setSelection(wordEdit.text.length)
        tip.text = viewModel.tips[position].tip
        if(viewModel.tips[position].tip.isNotEmpty()) {
            tip.setTextColor(ContextCompat.getColor(this@MainActivity, viewModel.tips[position].color))
        }
    }

    fun saveInputAndTips(color: Int = -1) = with(binding) {
        if(viewModel.mode and MODE_MEMORY != 0) {
            viewModel.inputWords[viewModel.positionNow] = wordEdit.text.toString().trim()
            viewModel.tips[viewModel.positionNow].tip = tip.text.toString()
            if(color != -1) viewModel.tips[viewModel.positionNow].color = color
        }
    }

    override fun onStart() {
        super.onStart()
        if(viewModel.bookId != NodeIds.BOOK_ID_NOT_SET) { // 只有在已经打开的时候才会判定
            lifecycleScope.launch {
                val isExist = Repository.checkBookExist(viewModel.bookId)
                if(!isExist) {
                    viewModel.clearAll()
                    // 防止内存泄露，清除全部信息
                    intent.removeExtra(IntentKeys.BOOK_ID)
                    recreate()
                }
            }
        }
    }

    override fun onCreateOptionsMenu(menu: Menu?): Boolean {
        menuInflater.inflate(R.menu.main_menu, menu)
        if(menu != null) {
            val memoryOrNot = menu.findItem(R.id.memoryOrNot)
            val randomOrNot = menu.findItem(R.id.randomOrNot)
            if(viewModel.bookId != NodeIds.BOOK_ID_NOT_SET) {
                if(viewModel.mode and MODE_MEMORY == 0)
                    memoryOrNot.title = "切换为默写模式"
                else
                    memoryOrNot.title = "切换为背诵模式"
                if(viewModel.mode and MODE_RANDOM == 0)
                    randomOrNot.title = "切换为随机模式"
                else
                    randomOrNot.title = "切换为顺序模式"
            }
        }
        return true
    }

    override fun onOptionsItemSelected(item: MenuItem): Boolean {
        when(item.itemId) {
            android.R.id.home -> {
                binding.drawerLayout.openDrawer(GravityCompat.START)
            }
            R.id.memoryOrNot -> { //切换是否背诵
                if(viewModel.bookId != NodeIds.BOOK_ID_NOT_SET) {
                    binding.wordEdit.isSaveEnabled = false //暂时去除可保存状态
                    viewModel.mode = viewModel.mode xor MODE_MEMORY
                    viewModel.clearChangeable()
                    viewModel.clearEdit = true

                    invalidateOptionsMenu()
                    // 刷新菜单显示
                    resetWordsShow(MODE_MEMORY)
                }
            }
            R.id.randomOrNot -> { //切换是否随机
                if(viewModel.bookId != NodeIds.BOOK_ID_NOT_SET) {
                    binding.wordEdit.isSaveEnabled = false //暂时去除可保存状态
                    viewModel.mode = viewModel.mode xor MODE_RANDOM
                    viewModel.clearChangeable()
                    viewModel.clearEdit = true

                    invalidateOptionsMenu()
                    // 刷新菜单显示
                    resetWordsShow(MODE_RANDOM)
                }
            }
        }
        return true
    }

    @Deprecated("This method has been deprecated in favor of using the\n      {@link OnBackPressedDispatcher} via {@link #getOnBackPressedDispatcher()}.\n      The OnBackPressedDispatcher controls how back button events are dispatched\n      to one or more {@link OnBackPressedCallback} objects.")
    override fun onBackPressed() {
        if(binding.drawerLayout.isDrawerOpen(GravityCompat.START)) {
            binding.drawerLayout.closeDrawers()
        }
        else super.onBackPressed()
    }

}
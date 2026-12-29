package com.sunnyweather.wordmemory.ui.words

import android.content.Context
import android.content.Intent
import android.os.Looper
import android.widget.Button
import android.widget.EditText
import androidx.appcompat.app.AlertDialog
import androidx.recyclerview.widget.RecyclerView
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import com.sunnyweather.wordmemory.IntentKeys
import com.sunnyweather.wordmemory.MyApplication
import com.sunnyweather.wordmemory.R
import com.sunnyweather.wordmemory.TestDb
import com.sunnyweather.wordmemory.logic.Repository
import com.sunnyweather.wordmemory.ui.ImportActivity
import com.sunnyweather.wordmemory.waitForUi
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.SQLiteMode
import org.robolectric.shadows.ShadowDialog
import org.robolectric.shadows.ShadowToast

@RunWith(RobolectricTestRunner::class)
@SQLiteMode(SQLiteMode.Mode.NATIVE)
class WordActivityTest {

    private var bookId = 0L

    @Before
    fun setUp() {
        TestDb.reset()
        bookId = runBlocking { TestDb.insertBook(name = "单词本", isFile = true) }
        MyApplication.lastToastTimeList = MutableList(10) { 0L }
        ShadowToast.reset()
    }

    private fun launch(like: Boolean = false): ActivityScenario<WordActivity> {
        val intent = Intent(
            ApplicationProvider.getApplicationContext<Context>(),
            WordActivity::class.java
        ).apply {
            putExtra(IntentKeys.BOOK_ID, bookId)
            putExtra(IntentKeys.BOOK_NAME, "单词本")
            putExtra(IntentKeys.LIKE, like)
        }
        return ActivityScenario.launch(intent)
    }

    private fun WordActivity.adapter(): WordAdapter =
        findViewById<RecyclerView>(R.id.recyclerView).adapter as WordAdapter

    private fun WordActivity.bindFirst(): WordAdapter.ViewHolder {
        val adapter = adapter()
        val holder = adapter.onCreateViewHolder(
            findViewById<RecyclerView>(R.id.recyclerView),
            0
        )
        adapter.onBindViewHolder(holder, 0)
        return holder
    }

    @Test
    fun 启动后展示数据库中的单词列表() {
        runBlocking {
            TestDb.insertWord(bookId, "apple", "苹果")
            TestDb.insertWord(bookId, "banana", "香蕉")
        }

        launch().use { scenario ->
            scenario.onActivity { activity ->
                waitForUi(description = "列表加载完成") { activity.adapter().itemCount == 2 }
                val holder = activity.bindFirst()
                assertEquals("apple", holder.binding.wordText.text.toString())
                assertEquals("苹果", holder.binding.translateText.text.toString())
            }
        }
    }

    @Test
    fun 搜索按钮按关键词过滤列表并支持无结果() {
        runBlocking {
            TestDb.insertWord(bookId, "apple", "苹果")
            TestDb.insertWord(bookId, "banana", "香蕉")
        }

        launch().use { scenario ->
            scenario.onActivity { activity ->
                waitForUi(description = "列表加载完成") { activity.adapter().itemCount == 2 }

                activity.findViewById<EditText>(R.id.searchEdit).setText("ban")
                activity.findViewById<Button>(R.id.searchBtn).performClick()

                waitForUi(description = "搜索过滤完成") { activity.adapter().itemCount == 1 }
                assertEquals(
                    "banana",
                    activity.bindFirst().binding.wordText.text.toString()
                )

                activity.findViewById<EditText>(R.id.searchEdit).setText("not-exist")
                activity.findViewById<Button>(R.id.searchBtn).performClick()

                waitForUi(description = "无结果列表更新") { activity.adapter().itemCount == 0 }
            }
        }
    }

    @Test
    fun 点击收藏按钮会把收藏状态写入数据库() {
        val id = runBlocking {
            TestDb.insertWord(bookId, "apple", "苹果", like = false)
        }

        launch().use { scenario ->
            scenario.onActivity { activity ->
                waitForUi(description = "列表加载完成") { activity.adapter().itemCount == 1 }

                activity.bindFirst().binding.likeBtn.performClick()

                waitForUi(description = "收藏状态写入数据库") {
                    runBlocking { Repository.getWords(bookId, false).single().like }
                }
                assertTrue(
                    runBlocking { Repository.getWords(bookId, false).single { it.id == id }.like }
                )
            }
        }
    }

    @Test
    fun 点击删除按钮并确认后会从列表和数据库移除() {
        runBlocking {
            TestDb.insertWord(bookId, "apple", "苹果")
            TestDb.insertWord(bookId, "banana", "香蕉")
        }

        launch().use { scenario ->
            scenario.onActivity { activity ->
                waitForUi(description = "列表加载完成") { activity.adapter().itemCount == 2 }

                activity.bindFirst().binding.wordDeleteBtn.performClick()
                shadowOf(Looper.getMainLooper()).idle()

                val dialog = ShadowDialog.getLatestDialog() as AlertDialog
                dialog.getButton(android.content.DialogInterface.BUTTON_POSITIVE).performClick()

                waitForUi(description = "删除后列表更新") { activity.adapter().itemCount == 1 }
                waitForUi(description = "删除写入数据库") {
                    runBlocking { Repository.getWords(bookId, false).size == 1 }
                }
                assertEquals(
                    "banana",
                    runBlocking { Repository.getWords(bookId, false).single().word }
                )
            }
        }
    }

    @Test
    fun 收藏模式下隐藏批量导入按钮() {
        runBlocking {
            TestDb.insertWord(bookId, "apple", "苹果", like = true)
        }

        launch(like = true).use { scenario ->
            scenario.onActivity { activity ->
                waitForUi(description = "列表加载完成") { activity.adapter().itemCount == 1 }
                assertEquals(
                    android.view.View.GONE,
                    activity.findViewById<Button>(R.id.batchImport).visibility
                )
            }
        }
    }

    @Test
    fun 点击添加按钮会打开新建单词对话框() {
        launch().use { scenario ->
            scenario.onActivity { activity ->
                waitForUi(description = "列表加载完成") { activity.adapter().itemCount == 0 }

                activity.findViewById<Button>(R.id.addWord).performClick()
                shadowOf(Looper.getMainLooper()).idle()

                val started = shadowOf(activity).nextStartedActivity
                assertNotNull(started)
                assertEquals(
                    WordDialogActivity::class.java.name,
                    started.component?.className
                )
                assertEquals(false, started.getBooleanExtra(IntentKeys.LIKE, true))
            }
        }
    }

    @Test
    fun 点击批量导入会打开导入页并带入当前单词内容() {
        runBlocking {
            TestDb.insertWord(bookId, "apple", "苹果")
            TestDb.insertWord(bookId, "banana", "香蕉")
        }

        launch().use { scenario ->
            scenario.onActivity { activity ->
                waitForUi(description = "列表加载完成") { activity.adapter().itemCount == 2 }

                activity.findViewById<Button>(R.id.batchImport).performClick()
                shadowOf(Looper.getMainLooper()).idle()

                val started = shadowOf(activity).nextStartedActivity
                assertNotNull(started)
                assertEquals(
                    ImportActivity::class.java.name,
                    started.component?.className
                )
                val textNow = started.getStringExtra(IntentKeys.TEXT_NOW)
                assertEquals("苹果\napple\n香蕉\nbanana\n", textNow)
            }
        }
    }

    @Test
    fun 点击返回菜单会关闭页面() {
        launch().use { scenario ->
            scenario.onActivity { activity ->
                waitForUi(description = "列表加载完成") { activity.adapter().itemCount == 0 }

                activity.onOptionsItemSelected(
                    org.robolectric.fakes.RoboMenuItem(android.R.id.home)
                )
                assertTrue(activity.isFinishing)
            }
        }
    }
}

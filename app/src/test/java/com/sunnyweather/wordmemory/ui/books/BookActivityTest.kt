package com.sunnyweather.wordmemory.ui.books

import android.content.Context
import android.content.Intent
import android.os.Looper
import android.view.View
import android.widget.Button
import android.widget.EditText
import androidx.appcompat.app.AlertDialog
import androidx.recyclerview.widget.RecyclerView
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import com.sunnyweather.wordmemory.IntentKeys
import com.sunnyweather.wordmemory.MyApplication
import com.sunnyweather.wordmemory.NodeIds
import com.sunnyweather.wordmemory.R
import com.sunnyweather.wordmemory.TestDb
import com.sunnyweather.wordmemory.logic.Repository
import com.sunnyweather.wordmemory.ui.home.MainActivity
import com.sunnyweather.wordmemory.ui.words.WordActivity
import com.sunnyweather.wordmemory.waitForUi
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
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
class BookActivityTest {

    @Before
    fun setUp() {
        TestDb.reset()
        MyApplication.lastToastTimeList = MutableList(10) { 0L }
        ShadowToast.reset()
    }

    private fun launch(
        bookId: Long = NodeIds.ROOT,
        bookName: String = "我的单词本",
        like: Boolean = false
    ): ActivityScenario<BookActivity> {
        val intent = Intent(
            ApplicationProvider.getApplicationContext<Context>(),
            BookActivity::class.java
        ).apply {
            putExtra(IntentKeys.BOOK_ID, bookId)
            putExtra(IntentKeys.BOOK_NAME, bookName)
            putExtra(IntentKeys.LIKE, like)
        }
        return ActivityScenario.launch(intent)
    }

    private fun BookActivity.adapter(): BookAdapter =
        findViewById<RecyclerView>(R.id.recyclerView).adapter as BookAdapter

    private fun BookActivity.bind(position: Int): BookAdapter.ViewHolder {
        val adapter = adapter()
        val holder = adapter.onCreateViewHolder(
            findViewById<RecyclerView>(R.id.recyclerView),
            0
        )
        adapter.onBindViewHolder(holder, position)
        return holder
    }

    @Test
    fun 启动后展示目录项并区分文件与目录的打开按钮() {
        runBlocking {
            TestDb.insertBook(name = "目录A", isFile = false)
            TestDb.insertBook(name = "单词本B", isFile = true)
        }

        launch().use { scenario ->
            scenario.onActivity { activity ->
                waitForUi(description = "目录加载完成") { activity.adapter().itemCount == 2 }

                val folderHolder = activity.bind(0)
                val fileHolder = activity.bind(1)
                assertEquals("目录A", folderHolder.binding.bookName.text.toString())
                assertEquals(View.GONE, folderHolder.binding.open.visibility)
                assertEquals("单词本B", fileHolder.binding.bookName.text.toString())
                assertEquals(View.VISIBLE, fileHolder.binding.open.visibility)
            }
        }
    }

    @Test
    fun 搜索按钮按名称过滤目录项并支持无结果() {
        runBlocking {
            TestDb.insertBook(name = "目录A", isFile = false)
            TestDb.insertBook(name = "目录B", isFile = false)
            TestDb.insertBook(name = "单词本C", isFile = true)
        }

        launch().use { scenario ->
            scenario.onActivity { activity ->
                waitForUi(description = "目录加载完成") { activity.adapter().itemCount == 3 }

                activity.findViewById<EditText>(R.id.searchEdit).setText("目录")
                activity.findViewById<Button>(R.id.searchBtn).performClick()
                waitForUi(description = "搜索结果更新") { activity.adapter().itemCount == 2 }

                activity.findViewById<EditText>(R.id.searchEdit).setText("不存在")
                activity.findViewById<Button>(R.id.searchBtn).performClick()
                waitForUi(description = "无结果更新") { activity.adapter().itemCount == 0 }
            }
        }
    }

    @Test
    fun 点击文件条目会打开单词列表页并传递参数() {
        val fileId = runBlocking {
            TestDb.insertBook(name = "单词本B", isFile = true)
        }

        launch().use { scenario ->
            scenario.onActivity { activity ->
                waitForUi(description = "目录加载完成") { activity.adapter().itemCount == 1 }

                activity.bind(0).itemView.performClick()
                shadowOf(Looper.getMainLooper()).idle()

                val started = shadowOf(activity).nextStartedActivity
                assertNotNull(started)
                assertEquals(WordActivity::class.java.name, started.component?.className)
                assertEquals(fileId, started.getLongExtra(IntentKeys.BOOK_ID, NodeIds.BOOK_ID_NOT_SET))
                assertEquals("单词本B", started.getStringExtra(IntentKeys.BOOK_NAME))
                assertEquals(false, started.getBooleanExtra(IntentKeys.LIKE, true))
            }
        }
    }

    @Test
    fun 点击目录条目会继续打开下一层目录页() {
        val folderId = runBlocking {
            TestDb.insertBook(name = "目录A", isFile = false)
        }

        launch().use { scenario ->
            scenario.onActivity { activity ->
                waitForUi(description = "目录加载完成") { activity.adapter().itemCount == 1 }

                activity.bind(0).itemView.performClick()
                shadowOf(Looper.getMainLooper()).idle()

                val started = shadowOf(activity).nextStartedActivity
                assertNotNull(started)
                assertEquals(BookActivity::class.java.name, started.component?.className)
                assertEquals(folderId, started.getLongExtra(IntentKeys.BOOK_ID, NodeIds.BOOK_ID_NOT_SET))
                assertEquals("目录A", started.getStringExtra(IntentKeys.BOOK_NAME))
            }
        }
    }

    @Test
    fun 点击打开按钮会进入学习页并清空旧页面栈() {
        val fileId = runBlocking {
            TestDb.insertBook(name = "单词本B", isFile = true)
        }

        launch().use { scenario ->
            scenario.onActivity { activity ->
                waitForUi(description = "目录加载完成") { activity.adapter().itemCount == 1 }

                activity.bind(0).binding.open.performClick()
                shadowOf(Looper.getMainLooper()).idle()

                val started = shadowOf(activity).nextStartedActivity
                assertNotNull(started)
                assertEquals(MainActivity::class.java.name, started.component?.className)
                assertEquals(fileId, started.getLongExtra(IntentKeys.BOOK_ID, NodeIds.BOOK_ID_NOT_SET))
                assertEquals("单词本B", started.getStringExtra(IntentKeys.BOOK_NAME))
                assertTrue(started.flags and Intent.FLAG_ACTIVITY_CLEAR_TASK != 0)
                assertTrue(activity.isFinishing)
            }
        }
    }

    @Test
    fun 点击添加按钮会打开新建目录对话框() {
        launch().use { scenario ->
            scenario.onActivity { activity ->
                waitForUi(description = "目录加载完成") { activity.adapter().itemCount == 0 }

                activity.findViewById<Button>(R.id.addBook).performClick()
                shadowOf(Looper.getMainLooper()).idle()

                val started = shadowOf(activity).nextStartedActivity
                assertNotNull(started)
                assertEquals(
                    BookDialogActivity::class.java.name,
                    started.component?.className
                )
            }
        }
    }

    @Test
    fun 收藏模式下点击添加会提示并禁止新建() {
        launch(like = true).use { scenario ->
            scenario.onActivity { activity ->
                waitForUi(description = "目录加载完成") { activity.adapter().itemCount == 0 }

                activity.findViewById<Button>(R.id.addBook).performClick()
                shadowOf(Looper.getMainLooper()).idle()

                assertNull(shadowOf(activity).nextStartedActivity)
                assertEquals("请前往单词本添加", ShadowToast.getTextOfLatestToast())
            }
        }
    }

    @Test
    fun 点击改名按钮会打开编辑对话框并携带原信息() {
        val fileId = runBlocking {
            TestDb.insertBook(name = "旧名字", isFile = true)
        }

        launch().use { scenario ->
            scenario.onActivity { activity ->
                waitForUi(description = "目录加载完成") { activity.adapter().itemCount == 1 }

                activity.bind(0).binding.bookSetBtn.performClick()
                shadowOf(Looper.getMainLooper()).idle()

                val started = shadowOf(activity).nextStartedActivity
                assertNotNull(started)
                assertEquals(
                    BookDialogActivity::class.java.name,
                    started.component?.className
                )
                assertEquals(fileId, started.getLongExtra(IntentKeys.BOOK_ID, NodeIds.BOOK_ID_NOT_SET))
                assertEquals("旧名字", started.getStringExtra(IntentKeys.BOOK_NAME))
            }
        }
    }

    @Test
    fun 点击删除按钮并确认后会从列表和数据库移除() {
        runBlocking {
            TestDb.insertBook(name = "待删除", isFile = false)
            TestDb.insertBook(name = "保留", isFile = true)
        }

        launch().use { scenario ->
            scenario.onActivity { activity ->
                waitForUi(description = "目录加载完成") { activity.adapter().itemCount == 2 }

                activity.bind(0).binding.bookDeleteBtn.performClick()
                shadowOf(Looper.getMainLooper()).idle()

                val dialog = ShadowDialog.getLatestDialog() as AlertDialog
                dialog.getButton(android.content.DialogInterface.BUTTON_POSITIVE).performClick()

                waitForUi(description = "删除后列表更新") { activity.adapter().itemCount == 1 }
                waitForUi(description = "删除写入数据库") {
                    runBlocking { Repository.getBooksFromDir(NodeIds.ROOT).size == 1 }
                }
                assertEquals(
                    "保留",
                    runBlocking { Repository.getBooksFromDir(NodeIds.ROOT).single().name }
                )
            }
        }
    }

    @Test
    fun 点击返回菜单会关闭页面() {
        launch().use { scenario ->
            scenario.onActivity { activity ->
                waitForUi(description = "目录加载完成") { activity.adapter().itemCount == 0 }

                activity.onOptionsItemSelected(
                    org.robolectric.fakes.RoboMenuItem(android.R.id.home)
                )
                assertTrue(activity.isFinishing)
            }
        }
    }
}

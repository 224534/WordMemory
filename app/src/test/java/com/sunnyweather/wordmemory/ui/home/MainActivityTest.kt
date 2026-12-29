package com.sunnyweather.wordmemory.ui.home

import android.content.Context
import android.content.Intent
import android.os.Looper
import android.view.View
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.ViewSwitcher
import androidx.core.content.ContextCompat
import androidx.drawerlayout.widget.DrawerLayout
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import com.google.android.material.navigation.NavigationView
import com.sunnyweather.wordmemory.IntentKeys
import com.sunnyweather.wordmemory.MyApplication
import com.sunnyweather.wordmemory.NodeIds
import com.sunnyweather.wordmemory.R
import com.sunnyweather.wordmemory.TestDb
import com.sunnyweather.wordmemory.ui.books.BookActivity
import com.sunnyweather.wordmemory.waitForUi
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.SQLiteMode
import org.robolectric.fakes.RoboMenuItem
import org.robolectric.shadows.ShadowToast
import java.io.File

@RunWith(RobolectricTestRunner::class)
@SQLiteMode(SQLiteMode.Mode.NATIVE)
class MainActivityTest {

    private var bookId = 0L

    @Before
    fun setUp() {
        TestDb.reset()
        bookId = runBlocking { TestDb.insertBook(name = "四级词汇", isFile = true) }
        MyApplication.lastToastTimeList = MutableList(10) { 0L }
        ShadowToast.reset()
        val context = ApplicationProvider.getApplicationContext<Context>()
        File(File(context.filesDir, "app_images"), "header_image").delete()
    }

    private fun launch(
        bookId: Long? = this.bookId,
        bookName: String = "四级词汇",
        like: Boolean = false
    ): ActivityScenario<MainActivity> {
        val intent = Intent(
            ApplicationProvider.getApplicationContext<Context>(),
            MainActivity::class.java
        )
        if (bookId != null) {
            intent.putExtra(IntentKeys.BOOK_ID, bookId)
            intent.putExtra(IntentKeys.BOOK_NAME, bookName)
            intent.putExtra(IntentKeys.LIKE, like)
        }
        return ActivityScenario.launch(intent)
    }

    private fun MainActivity.waitLoaded() {
        waitForUi(description = "学习页单词加载完成") {
            findViewById<Button>(R.id.last).visibility == View.VISIBLE &&
                findViewById<TextView>(R.id.translate).text.isNotEmpty()
        }
    }

    private fun seedWords(vararg pairs: Pair<String, String>) {
        runBlocking {
            pairs.forEach { (word, translate) ->
                TestDb.insertWord(bookId, word, translate)
            }
        }
    }

    @Test
    fun 默认背诵模式展示第一个单词与模式信息() {
        seedWords("apple" to "苹果", "banana" to "香蕉")

        launch().use { scenario ->
            scenario.onActivity { activity ->
                activity.waitLoaded()

                assertEquals("apple", activity.findViewById<TextView>(R.id.word).text.toString())
                assertEquals("苹果", activity.findViewById<TextView>(R.id.translate).text.toString())
                assertEquals("2", activity.findViewById<TextView>(R.id.listSize).text.toString())
                assertEquals("1", activity.findViewById<TextView>(R.id.placeText).text.toString())
                assertEquals(
                    "当前模式：背诵/顺序",
                    activity.findViewById<TextView>(R.id.modeText).text.toString()
                )
                assertEquals(
                    View.INVISIBLE,
                    activity.findViewById<Button>(R.id.finish).visibility
                )
                assertEquals(
                    View.VISIBLE,
                    activity.findViewById<Button>(R.id.last).visibility
                )
                assertEquals(
                    View.VISIBLE,
                    activity.findViewById<Button>(R.id.next).visibility
                )
                assertEquals(
                    View.VISIBLE,
                    activity.findViewById<Button>(R.id.first).visibility
                )
            }
        }
    }

    @Test
    fun 抽屉头像提示与学习页提示互不干扰() {
        seedWords("apple" to "苹果")

        launch().use { scenario ->
            scenario.onActivity { activity ->
                activity.waitLoaded()
                // 等待头像加载协程完成；无头像时应显示 headerTip，且不能误改学习页 tip
                Thread.sleep(200)
                shadowOf(Looper.getMainLooper()).idle()

                val headerView = activity.findViewById<NavigationView>(R.id.navView).getHeaderView(0)
                val headerTip = headerView.findViewById<TextView>(R.id.headerTip)
                assertEquals(View.VISIBLE, headerTip.visibility)
                // 背诵模式下学习页 tip 应该保持不可见
                assertEquals(View.INVISIBLE, activity.findViewById<TextView>(R.id.tip).visibility)
            }
        }
    }

    @Test
    fun 上一个下一个回到第一个会更新当前单词与提示() {
        seedWords("apple" to "苹果", "banana" to "香蕉", "cat" to "猫")

        launch().use { scenario ->
            scenario.onActivity { activity ->
                activity.waitLoaded()

                activity.findViewById<Button>(R.id.next).performClick()
                assertEquals("2", activity.findViewById<TextView>(R.id.placeText).text.toString())
                assertEquals("banana", activity.findViewById<TextView>(R.id.word).text.toString())

                activity.findViewById<Button>(R.id.next).performClick()
                assertEquals("3", activity.findViewById<TextView>(R.id.placeText).text.toString())
                assertEquals("cat", activity.findViewById<TextView>(R.id.word).text.toString())

                activity.findViewById<Button>(R.id.next).performClick()
                assertEquals("没有下一个了", ShadowToast.getTextOfLatestToast())
                assertEquals("3", activity.findViewById<TextView>(R.id.placeText).text.toString())

                MyApplication.lastToastTimeList = MutableList(10) { 0L }
                ShadowToast.reset()
                activity.findViewById<Button>(R.id.last).performClick()
                assertEquals("2", activity.findViewById<TextView>(R.id.placeText).text.toString())
                assertEquals("banana", activity.findViewById<TextView>(R.id.word).text.toString())

                activity.findViewById<Button>(R.id.first).performClick()
                assertEquals("1", activity.findViewById<TextView>(R.id.placeText).text.toString())
                assertEquals("apple", activity.findViewById<TextView>(R.id.word).text.toString())

                MyApplication.lastToastTimeList = MutableList(10) { 0L }
                ShadowToast.reset()
                activity.findViewById<Button>(R.id.last).performClick()
                assertEquals("没有上一个了", ShadowToast.getTextOfLatestToast())
                assertEquals("1", activity.findViewById<TextView>(R.id.placeText).text.toString())
            }
        }
    }

    @Test
    fun 跳转位置支持有效输入并拦截越界与非数字输入() {
        seedWords("apple" to "苹果", "banana" to "香蕉")

        launch().use { scenario ->
            scenario.onActivity { activity ->
                activity.waitLoaded()

                activity.findViewById<TextView>(R.id.placeText).performClick()
                val placeSwitcher = activity.findViewById<ViewSwitcher>(R.id.placeSwitcher)
                assertEquals(0, placeSwitcher.displayedChild)

                activity.findViewById<EditText>(R.id.placeEdit).setText("2")
                activity.findViewById<Button>(R.id.goTo).performClick()
                assertEquals("2", activity.findViewById<TextView>(R.id.placeText).text.toString())
                assertEquals("banana", activity.findViewById<TextView>(R.id.word).text.toString())

                activity.findViewById<TextView>(R.id.placeText).performClick()
                activity.findViewById<EditText>(R.id.placeEdit).setText("9")
                activity.findViewById<Button>(R.id.goTo).performClick()
                assertEquals("请输入正确的位置", ShadowToast.getTextOfLatestToast())

                MyApplication.lastToastTimeList = MutableList(10) { 0L }
                ShadowToast.reset()
                activity.findViewById<TextView>(R.id.placeText).performClick()
                activity.findViewById<EditText>(R.id.placeEdit).setText("abc")
                activity.findViewById<Button>(R.id.goTo).performClick()
                assertEquals("请输入正确的位置", ShadowToast.getTextOfLatestToast())
            }
        }
    }

    @Test
    fun 切换默写模式后完成按钮会判断正确与错误答案() {
        seedWords("apple" to "苹果")

        launch().use { scenario ->
            scenario.onActivity { activity ->
                activity.waitLoaded()

                activity.onOptionsItemSelected(RoboMenuItem(R.id.memoryOrNot))
                waitForUi(description = "切换到默写模式") {
                    activity.findViewById<Button>(R.id.finish).visibility == View.VISIBLE &&
                        activity.findViewById<ViewSwitcher>(R.id.viewSwitcher).displayedChild == 1
                }
                assertEquals(
                    "当前模式：默写/顺序",
                    activity.findViewById<TextView>(R.id.modeText).text.toString()
                )
                assertEquals(View.VISIBLE, activity.findViewById<TextView>(R.id.tip).visibility)

                val wordEdit = activity.findViewById<EditText>(R.id.wordEdit)
                val tip = activity.findViewById<TextView>(R.id.tip)
                val finish = activity.findViewById<Button>(R.id.finish)

                wordEdit.setText("wrong")
                finish.performClick()
                assertEquals("正确答案为：apple", tip.text.toString())
                assertEquals(
                    ContextCompat.getColor(activity, R.color.inputWrong),
                    tip.currentTextColor
                )

                wordEdit.setText("apple")
                finish.performClick()
                assertEquals("正确！", tip.text.toString())
                assertEquals(
                    ContextCompat.getColor(activity, R.color.inputRight),
                    tip.currentTextColor
                )
            }
        }
    }

    @Test
    fun 切换随机模式会更新模式文案并保留单词数量() {
        seedWords(
            "a" to "甲",
            "b" to "乙",
            "c" to "丙",
            "d" to "丁"
        )

        launch().use { scenario ->
            scenario.onActivity { activity ->
                activity.waitLoaded()

                activity.onOptionsItemSelected(RoboMenuItem(R.id.randomOrNot))
                waitForUi(description = "切换到随机模式") {
                    activity.findViewById<TextView>(R.id.modeText).text.toString() ==
                        "当前模式：背诵/随机"
                }

                assertEquals("4", activity.findViewById<TextView>(R.id.listSize).text.toString())
                assertTrue(activity.findViewById<TextView>(R.id.word).text.isNotEmpty())
                assertEquals("1", activity.findViewById<TextView>(R.id.placeText).text.toString())
            }
        }
    }

    @Test
    fun 未传入单词本时显示打开文件提示且隐藏操作按钮() {
        launch(bookId = null).use { scenario ->
            scenario.onActivity { activity ->
                assertEquals(
                    "打开一个文件",
                    activity.findViewById<TextView>(R.id.translate).text.toString()
                )
                assertEquals(View.INVISIBLE, activity.findViewById<Button>(R.id.last).visibility)
                assertEquals(View.INVISIBLE, activity.findViewById<Button>(R.id.next).visibility)
                assertEquals(View.INVISIBLE, activity.findViewById<Button>(R.id.first).visibility)
                assertEquals(View.INVISIBLE, activity.findViewById<Button>(R.id.finish).visibility)
                assertEquals(
                    View.INVISIBLE,
                    activity.findViewById<LinearLayout>(R.id.placeLayout).visibility
                )
            }
        }
    }

    @Test
    fun 抽屉菜单可跳转到我的单词本与我的收藏() {
        launch(bookId = null).use { scenario ->
            scenario.onActivity { activity ->
                val navView = activity.findViewById<NavigationView>(R.id.navView)
                navView.menu.performIdentifierAction(R.id.book, 0)
                shadowOf(Looper.getMainLooper()).idle()

                val bookIntent = shadowOf(activity).nextStartedActivity
                assertNotNull(bookIntent)
                assertEquals(BookActivity::class.java.name, bookIntent.component?.className)
                assertEquals(NodeIds.ROOT, bookIntent.getLongExtra(IntentKeys.BOOK_ID, -1L))
                assertEquals("我的单词本", bookIntent.getStringExtra(IntentKeys.BOOK_NAME))
                assertFalse(bookIntent.getBooleanExtra(IntentKeys.LIKE, true))

                navView.menu.performIdentifierAction(R.id.like, 0)
                shadowOf(Looper.getMainLooper()).idle()

                val likeIntent = shadowOf(activity).nextStartedActivity
                assertNotNull(likeIntent)
                assertEquals(BookActivity::class.java.name, likeIntent.component?.className)
                assertEquals("我的收藏", likeIntent.getStringExtra(IntentKeys.BOOK_NAME))
                assertTrue(likeIntent.getBooleanExtra(IntentKeys.LIKE, false))
            }
        }
    }
}

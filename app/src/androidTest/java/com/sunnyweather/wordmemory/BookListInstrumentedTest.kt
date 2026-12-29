package com.sunnyweather.wordmemory

import android.content.Context
import android.content.Intent
import androidx.recyclerview.widget.RecyclerView
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import androidx.test.espresso.Espresso.onView
import androidx.test.espresso.action.ViewActions.click
import androidx.test.espresso.action.ViewActions.closeSoftKeyboard
import androidx.test.espresso.action.ViewActions.replaceText
import androidx.test.espresso.assertion.ViewAssertions.doesNotExist
import androidx.test.espresso.assertion.ViewAssertions.matches
import androidx.test.espresso.matcher.ViewMatchers.isDisplayed
import androidx.test.espresso.matcher.ViewMatchers.withId
import androidx.test.espresso.matcher.ViewMatchers.withText
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.sunnyweather.wordmemory.ui.books.BookActivity
import com.sunnyweather.wordmemory.ui.words.WordActivity
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class BookListInstrumentedTest {

    @Before
    fun setUp() {
        AndroidTestDb.reset()
    }

    private fun launchBooks(
        bookId: Long = NodeIds.ROOT,
        bookName: String = "我的单词本",
        like: Boolean = false
    ): ActivityScenario<BookActivity> {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val intent = Intent(context, BookActivity::class.java).apply {
            putExtra(IntentKeys.BOOK_ID, bookId)
            putExtra(IntentKeys.BOOK_NAME, bookName)
            putExtra(IntentKeys.LIKE, like)
        }
        return ActivityScenario.launch(intent)
    }

    private fun waitAdapterCount(scenario: ActivityScenario<BookActivity>, expected: Int) {
        waitForActivityState(scenario, description = "目录列表数量为 $expected") { activity ->
            (activity.findViewById<RecyclerView>(R.id.recyclerView).adapter)?.itemCount == expected
        }
    }

    @Test
    fun 目录展示搜索并进入单词本() {
        val folderId = AndroidTestDb.insertBook(name = "目录A", isFile = false)
        val fileId = AndroidTestDb.insertBook(name = "单词本B", isFile = true)
        AndroidTestDb.insertWord(fileId, "apple", "苹果")

        launchBooks().use { scenario ->
            waitAdapterCount(scenario, 2)
            onView(withText("目录A")).check(matches(isDisplayed()))
            onView(withText("单词本B")).check(matches(isDisplayed()))

            onView(withId(R.id.searchEdit)).perform(replaceText("目录"), closeSoftKeyboard())
            onView(withId(R.id.searchBtn)).perform(click())
            waitAdapterCount(scenario, 1)
            onView(withText("目录A")).check(matches(isDisplayed()))
            onView(withText("单词本B")).check(doesNotExist())

            onView(withId(R.id.searchEdit)).perform(replaceText(""), closeSoftKeyboard())
            onView(withId(R.id.searchBtn)).perform(click())
            waitAdapterCount(scenario, 2)

            // 第 0 项是目录A，第 1 项是单词本B，点击文件项进入 WordActivity
            onView(withId(R.id.recyclerView)).perform(clickRecyclerItem(1))
            onView(withId(R.id.recyclerView)).check(matches(isDisplayed()))
            onView(withText("apple")).check(matches(isDisplayed()))
            assertEquals(1, AndroidTestDb.wordCount(fileId))
        }
    }

    @Test
    fun 新建单词本对话框流程() {
        launchBooks().use { scenario ->
            waitAdapterCount(scenario, 0)

            onView(withId(R.id.addBook)).perform(click())
            onView(withId(R.id.bookEdit)).perform(replaceText("新单词本"), closeSoftKeyboard())
            onView(withId(R.id.finish)).perform(click())

            waitAdapterCount(scenario, 1)
            onView(withText("新单词本")).check(matches(isDisplayed()))
            assertEquals(1, AndroidTestDb.bookCount())
        }
    }

    @Test
    fun 从单词本打开学习页() {
        val fileId = AndroidTestDb.insertBook(name = "单词本B", isFile = true)
        AndroidTestDb.insertWord(fileId, "apple", "苹果")

        launchBooks().use { scenario ->
            waitAdapterCount(scenario, 1)

            onView(withId(R.id.recyclerView))
                .perform(clickRecyclerItemChild(0, R.id.open))

            // 打开后 MainActivity 清空任务栈并异步加载单词，等待释义显示
            waitForDisplayedText("苹果")
        }
    }
}

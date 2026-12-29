package com.sunnyweather.wordmemory

import android.content.Context
import android.content.Intent
import android.view.View
import androidx.recyclerview.widget.RecyclerView
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import androidx.test.espresso.Espresso.onView
import androidx.test.espresso.action.ViewActions.click
import androidx.test.espresso.action.ViewActions.closeSoftKeyboard
import androidx.test.espresso.action.ViewActions.replaceText
import androidx.test.espresso.assertion.ViewAssertions.doesNotExist
import androidx.test.espresso.assertion.ViewAssertions.matches
import androidx.test.espresso.matcher.RootMatchers.isDialog
import androidx.test.espresso.matcher.ViewMatchers.isDisplayed
import androidx.test.espresso.matcher.ViewMatchers.withId
import androidx.test.espresso.matcher.ViewMatchers.withText
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.sunnyweather.wordmemory.ui.words.WordActivity
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class WordListInstrumentedTest {

    private var bookId = 0L

    @Before
    fun setUp() {
        AndroidTestDb.reset()
        bookId = AndroidTestDb.insertBook(name = "单词本", isFile = true)
    }

    private fun launchWords(): ActivityScenario<WordActivity> {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val intent = Intent(context, WordActivity::class.java).apply {
            putExtra(IntentKeys.BOOK_ID, bookId)
            putExtra(IntentKeys.BOOK_NAME, "单词本")
            putExtra(IntentKeys.LIKE, false)
        }
        return ActivityScenario.launch(intent)
    }

    private fun waitAdapterCount(scenario: ActivityScenario<WordActivity>, expected: Int) {
        waitForActivityState(scenario, description = "单词列表数量为 $expected") { activity ->
            (activity.findViewById<RecyclerView>(R.id.recyclerView).adapter)?.itemCount == expected
        }
    }

    @Test
    fun 列表展示搜索与添加单词流程() {
        AndroidTestDb.insertWord(bookId, "apple", "苹果")
        AndroidTestDb.insertWord(bookId, "banana", "香蕉")

        launchWords().use { scenario ->
            waitAdapterCount(scenario, 2)
            onView(withText("apple")).check(matches(isDisplayed()))
            onView(withText("banana")).check(matches(isDisplayed()))

            onView(withId(R.id.searchEdit)).perform(replaceText("ban"), closeSoftKeyboard())
            onView(withId(R.id.searchBtn)).perform(click())
            waitAdapterCount(scenario, 1)
            onView(withText("banana")).check(matches(isDisplayed()))
            onView(withText("apple")).check(doesNotExist())

            onView(withId(R.id.searchEdit)).perform(replaceText(""), closeSoftKeyboard())
            onView(withId(R.id.searchBtn)).perform(click())
            waitAdapterCount(scenario, 2)

            onView(withId(R.id.addWord)).perform(click())
            onView(withId(R.id.wordEdit)).perform(replaceText("cherry"), closeSoftKeyboard())
            onView(withId(R.id.translateEdit)).perform(replaceText("樱桃"), closeSoftKeyboard())
            onView(withId(R.id.finish)).perform(click())

            waitAdapterCount(scenario, 3)
            onView(withText("cherry")).check(matches(isDisplayed()))
            onView(withText("樱桃")).check(matches(isDisplayed()))
            assertEquals(3, AndroidTestDb.wordCount(bookId))
        }
    }

    @Test
    fun 点击收藏按钮写入收藏状态() {
        AndroidTestDb.insertWord(bookId, "apple", "苹果")

        launchWords().use { scenario ->
            waitAdapterCount(scenario, 1)

            onView(withId(R.id.recyclerView))
                .perform(clickRecyclerItemChild(0, R.id.likeBtn))

            waitForCondition(description = "收藏状态写入数据库") {
                AndroidTestDb.wordCount(bookId) == 1 &&
                    runCatching {
                        kotlinx.coroutines.runBlocking {
                            AndroidTestDb.db().wordsDao().getLikedWordsFromBook(bookId).size == 1
                        }
                    }.getOrDefault(false)
            }
        }
    }

    @Test
    fun 删除单词并确认后从列表移除() {
        AndroidTestDb.insertWord(bookId, "apple", "苹果")
        AndroidTestDb.insertWord(bookId, "banana", "香蕉")

        launchWords().use { scenario ->
            waitAdapterCount(scenario, 2)

            onView(withId(R.id.recyclerView))
                .perform(clickRecyclerItemChild(0, R.id.wordDeleteBtn))
            waitForDialogText("确定")
            onView(withText("确定")).inRoot(isDialog()).perform(click())

            waitAdapterCount(scenario, 1)
            onView(withText("apple")).check(doesNotExist())
            onView(withText("banana")).check(matches(isDisplayed()))
            waitForCondition(description = "删除写入数据库") {
                AndroidTestDb.wordCount(bookId) == 1
            }
        }
    }

    @Test
    fun 批量导入流程() {
        launchWords().use { scenario ->
            waitAdapterCount(scenario, 0)

            onView(withId(R.id.batchImport)).perform(click())
            onView(withId(R.id.importEdit)).perform(
                replaceText("苹果\napple"),
                closeSoftKeyboard()
            )
            onView(withId(R.id.finish)).perform(click())

            waitAdapterCount(scenario, 1)
            onView(withText("apple")).check(matches(isDisplayed()))
            onView(withText("苹果")).check(matches(isDisplayed()))
            assertEquals(1, AndroidTestDb.wordCount(bookId))
        }
    }
}

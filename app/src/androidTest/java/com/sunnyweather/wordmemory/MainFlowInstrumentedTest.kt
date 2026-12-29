package com.sunnyweather.wordmemory

import android.content.Context
import android.content.Intent
import android.view.View
import android.widget.Button
import android.widget.TextView
import android.widget.ViewSwitcher
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import androidx.test.espresso.Espresso.onView
import androidx.test.espresso.Espresso.openActionBarOverflowOrOptionsMenu
import androidx.test.espresso.action.ViewActions.click
import androidx.test.espresso.action.ViewActions.closeSoftKeyboard
import androidx.test.espresso.action.ViewActions.replaceText
import androidx.test.espresso.assertion.ViewAssertions.matches
import androidx.test.espresso.matcher.ViewMatchers.isDisplayed
import androidx.test.espresso.matcher.ViewMatchers.withId
import androidx.test.espresso.matcher.ViewMatchers.withText
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.sunnyweather.wordmemory.ui.home.MainActivity
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class MainFlowInstrumentedTest {

    private var bookId = 0L

    @Before
    fun setUp() {
        AndroidTestDb.reset()
        bookId = AndroidTestDb.insertBook(name = "四级词汇", isFile = true)
        AndroidTestDb.insertWord(bookId, "apple", "苹果")
        AndroidTestDb.insertWord(bookId, "banana", "香蕉")
    }

    private fun launchMain(): ActivityScenario<MainActivity> {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val intent = Intent(context, MainActivity::class.java).apply {
            putExtra(IntentKeys.BOOK_ID, bookId)
            putExtra(IntentKeys.BOOK_NAME, "四级词汇")
            putExtra(IntentKeys.LIKE, false)
        }
        return ActivityScenario.launch(intent)
    }

    private fun waitLoaded(scenario: ActivityScenario<MainActivity>) {
        waitForActivityState(scenario, description = "学习页加载完成") { activity ->
            activity.findViewById<Button>(R.id.last).visibility == View.VISIBLE &&
                activity.findViewById<TextView>(R.id.translate).text.toString() == "苹果"
        }
    }

    @Test
    fun 背诵模式切换默写并完成判题() {
        launchMain().use { scenario ->
            waitLoaded(scenario)

            onView(withId(R.id.word)).check(matches(withText("apple")))
            onView(withId(R.id.translate)).check(matches(withText("苹果")))
            onView(withId(R.id.modeText)).check(matches(withText("当前模式：背诵/顺序")))

            openActionBarOverflowOrOptionsMenu(ApplicationProvider.getApplicationContext())
            onView(withText("切换为默写模式")).perform(click())

            waitForActivityState(scenario, description = "切换到默写模式") { activity ->
                activity.findViewById<Button>(R.id.finish).visibility == View.VISIBLE &&
                    activity.findViewById<ViewSwitcher>(R.id.viewSwitcher).displayedChild == 1
            }

            onView(withId(R.id.wordEdit)).perform(replaceText("wrong"), closeSoftKeyboard())
            onView(withId(R.id.finish)).perform(click())
            onView(withId(R.id.tip)).check(matches(withText("正确答案为：apple")))

            onView(withId(R.id.wordEdit)).perform(replaceText("apple"), closeSoftKeyboard())
            onView(withId(R.id.finish)).perform(click())
            onView(withId(R.id.tip)).check(matches(withText("正确！")))
        }
    }

    @Test
    fun 上下翻页与跳转位置() {
        AndroidTestDb.insertWord(bookId, "cat", "猫")
        launchMain().use { scenario ->
            waitLoaded(scenario)

            onView(withId(R.id.next)).perform(click())
            onView(withId(R.id.word)).check(matches(withText("banana")))
            onView(withId(R.id.placeText)).check(matches(withText("2")))

            onView(withId(R.id.last)).perform(click())
            onView(withId(R.id.word)).check(matches(withText("apple")))

            onView(withId(R.id.next)).perform(click())
            onView(withId(R.id.next)).perform(click())
            onView(withId(R.id.word)).check(matches(withText("cat")))
            onView(withId(R.id.placeText)).check(matches(withText("3")))

            onView(withId(R.id.placeText)).perform(click())
            onView(withId(R.id.placeEdit)).perform(replaceText("2"), closeSoftKeyboard())
            onView(withId(R.id.goTo)).perform(click())
            onView(withId(R.id.placeText)).check(matches(withText("2")))
            onView(withId(R.id.word)).check(matches(withText("banana")))
        }
    }

    @Test
    fun 未打开单词本时显示引导提示() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        ActivityScenario.launch<MainActivity>(
            Intent(context, MainActivity::class.java)
        ).use { scenario ->
            waitForActivityState(scenario, description = "显示打开文件提示") { activity ->
                activity.findViewById<TextView>(R.id.translate).text.toString() == "打开一个文件"
            }
            onView(withId(R.id.translate)).check(matches(withText("打开一个文件")))
            onView(withId(R.id.translate)).check(matches(isDisplayed()))
        }
    }
}

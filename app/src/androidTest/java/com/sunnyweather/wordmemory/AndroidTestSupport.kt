package com.sunnyweather.wordmemory

import android.app.Activity
import android.content.Context
import android.view.View
import androidx.recyclerview.widget.RecyclerView
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import androidx.test.espresso.Espresso.onView
import androidx.test.espresso.UiController
import androidx.test.espresso.ViewAction
import androidx.test.espresso.assertion.ViewAssertions.matches
import androidx.test.espresso.matcher.RootMatchers.isDialog
import androidx.test.espresso.matcher.ViewMatchers.isAssignableFrom
import androidx.test.espresso.matcher.ViewMatchers.isDisplayed
import androidx.test.espresso.matcher.ViewMatchers.withText
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.runner.lifecycle.ActivityLifecycleMonitorRegistry
import androidx.test.runner.lifecycle.Stage
import com.sunnyweather.wordmemory.logic.AppDatabase
import com.sunnyweather.wordmemory.logic.model.Book
import com.sunnyweather.wordmemory.logic.model.Word
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import org.hamcrest.Matcher
import java.io.File

/**
 * 仪器测试辅助工具：复用应用数据库并清理业务数据，保留根节点。
 */
object AndroidTestDb {

    fun context(): Context = ApplicationProvider.getApplicationContext()

    fun reset() {
        finishAllActivities()
        val context = context()
        MyApplication.lastToastTimeList = MutableList(10) { 0L }
        File(File(context.filesDir, "app_images"), "header_image").delete()
        val db = AppDatabase.getDatabase(context)
        runBlocking {
            withContext(Dispatchers.IO) {
                db.openHelper.writableDatabase.execSQL("delete from words")
                db.openHelper.writableDatabase.execSQL("delete from books where id != 0")
            }
        }
    }

    fun db(): AppDatabase = AppDatabase.getDatabase(context())

    fun insertBook(
        name: String,
        isFile: Boolean,
        parentId: Long = NodeIds.ROOT
    ): Long = runBlocking {
        db().booksDao().insertBook(Book(0, parentId, name, isFile))
    }

    fun insertWord(
        ownerId: Long,
        word: String,
        translate: String,
        like: Boolean = false
    ): Long = runBlocking {
        db().wordsDao().insertWord(Word(0, ownerId, word, translate, like))
    }

    fun wordCount(ownerId: Long): Int = runBlocking {
        db().wordsDao().getWordsFromBook(ownerId).size
    }

    fun bookCount(parentId: Long = NodeIds.ROOT): Int = runBlocking {
        db().booksDao().getBooksFromDir(parentId).size
    }

    fun finishAllActivities() {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        instrumentation.runOnMainSync {
            val resumed = ActivityLifecycleMonitorRegistry.getInstance()
                .getActivitiesInStage(Stage.RESUMED)
            resumed.forEach { it.finish() }
        }
        instrumentation.waitForIdleSync()
    }
}

fun <T : Activity> waitForActivityState(
    scenario: ActivityScenario<T>,
    timeoutMs: Long = 5_000,
    description: String,
    condition: (T) -> Boolean
) {
    val deadline = System.currentTimeMillis() + timeoutMs
    var lastError: Throwable? = null
    while (System.currentTimeMillis() < deadline) {
        var satisfied = false
        val ok = runCatching {
            scenario.onActivity { activity ->
                satisfied = runCatching { condition(activity) }
                    .onFailure { lastError = it }
                    .getOrDefault(false)
            }
        }.isSuccess
        if (ok && satisfied) return
        Thread.sleep(50)
    }
    val reason = lastError?.let { "，原因：${it.message}" } ?: ""
    throw AssertionError("等待超时：$description$reason")
}

fun waitForCondition(
    timeoutMs: Long = 5_000,
    description: String,
    condition: () -> Boolean
) {
    val deadline = System.currentTimeMillis() + timeoutMs
    while (System.currentTimeMillis() < deadline) {
        if (runCatching(condition).getOrDefault(false)) return
        Thread.sleep(50)
    }
    if (!runCatching(condition).getOrDefault(false)) {
        throw AssertionError("等待超时：$description")
    }
}

/**
 * 反复尝试用 Espresso 查找并断言文本控件已显示，用于等待跨 Activity 的异步加载。
 */
fun waitForDisplayedText(text: String, timeoutMs: Long = 5_000) {
    val deadline = System.currentTimeMillis() + timeoutMs
    var lastError: Throwable? = null
    while (System.currentTimeMillis() < deadline) {
        val ok = runCatching {
            onView(withText(text)).check(matches(isDisplayed()))
        }.onFailure { lastError = it }.isSuccess
        if (ok) return
        Thread.sleep(100)
    }
    throw AssertionError("等待文本显示超时：$text", lastError)
}

/**
 * 等待对话框中的文本控件出现。
 */
fun waitForDialogText(text: String, timeoutMs: Long = 5_000) {
    val deadline = System.currentTimeMillis() + timeoutMs
    var lastError: Throwable? = null
    while (System.currentTimeMillis() < deadline) {
        val ok = runCatching {
            onView(withText(text)).inRoot(isDialog()).check(matches(isDisplayed()))
        }.onFailure { lastError = it }.isSuccess
        if (ok) return
        Thread.sleep(100)
    }
    throw AssertionError("等待对话框文本超时：$text", lastError)
}

fun clickRecyclerItem(position: Int): ViewAction = object : ViewAction {
    override fun getConstraints(): Matcher<View> = isAssignableFrom(RecyclerView::class.java)

    override fun getDescription(): String = "点击 RecyclerView 第 $position 项"

    override fun perform(uiController: UiController, view: View) {
        val recyclerView = view as RecyclerView
        recyclerView.scrollToPosition(position)
        uiController.loopMainThreadUntilIdle()
        val holder = recyclerView.findViewHolderForAdapterPosition(position)
            ?: throw AssertionError("未找到 RecyclerView 第 $position 项")
        holder.itemView.performClick()
        uiController.loopMainThreadUntilIdle()
    }
}

fun clickRecyclerItemChild(position: Int, childId: Int): ViewAction = object : ViewAction {
    override fun getConstraints(): Matcher<View> = isAssignableFrom(RecyclerView::class.java)

    override fun getDescription(): String = "点击 RecyclerView 第 $position 项的控件 $childId"

    override fun perform(uiController: UiController, view: View) {
        val recyclerView = view as RecyclerView
        recyclerView.scrollToPosition(position)
        uiController.loopMainThreadUntilIdle()
        val holder = recyclerView.findViewHolderForAdapterPosition(position)
            ?: throw AssertionError("未找到 RecyclerView 第 $position 项")
        val child = holder.itemView.findViewById<View>(childId)
            ?: throw AssertionError("列表项中未找到控件 $childId")
        child.performClick()
        uiController.loopMainThreadUntilIdle()
    }
}

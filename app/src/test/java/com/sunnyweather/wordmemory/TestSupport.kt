package com.sunnyweather.wordmemory

import android.content.Context
import android.os.Looper
import androidx.lifecycle.LiveData
import androidx.recyclerview.widget.ListAdapter
import androidx.test.core.app.ApplicationProvider
import com.sunnyweather.wordmemory.logic.AppDatabase
import com.sunnyweather.wordmemory.logic.model.Book
import com.sunnyweather.wordmemory.logic.model.Word
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import org.junit.Assert.assertEquals
import org.robolectric.Shadows.shadowOf

/**
 * 测试用数据库辅助工具。
 *
 * 当前生产代码中的 Repository 是单例 object，并直接持有 AppDatabase 的 DAO，
 * 因此这里不清空 AppDatabase 单例，而是复用同一个数据库并在每个测试前清空表，
 * 避免破坏 Repository 中已经缓存的 DAO 引用。
 */
object TestDb {

    fun reset() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        MyApplication.context = context
        val db = AppDatabase.getDatabase(context)
        runBlocking {
            withContext(Dispatchers.IO) {
                // 根节点 parentId = -1，受自引用外键约束影响，不能先删后插；
                // 因此只清空业务数据，保留建库时由 RootCallBack 写入的根节点。
                db.openHelper.writableDatabase.execSQL("delete from words")
                db.openHelper.writableDatabase.execSQL("delete from books where id != 0")
            }
        }
    }

    fun db(): AppDatabase =
        AppDatabase.getDatabase(ApplicationProvider.getApplicationContext())

    suspend fun insertBook(
        parentId: Long = NodeIds.ROOT,
        name: String,
        isFile: Boolean
    ): Long = db().booksDao().insertBook(Book(0, parentId, name, isFile))

    suspend fun insertWord(
        ownerId: Long,
        word: String,
        translate: String,
        like: Boolean = false
    ): Long = db().wordsDao().insertWord(Word(0, ownerId, word, translate, like))
}

fun waitUntil(
    timeoutMs: Long = 3_000,
    description: String = "条件成立",
    condition: () -> Boolean
) {
    val deadline = System.currentTimeMillis() + timeoutMs
    while (System.currentTimeMillis() < deadline) {
        if (runCatching(condition).getOrDefault(false)) return
        Thread.sleep(10)
    }
    if (!runCatching(condition).getOrDefault(false)) {
        throw AssertionError("等待超时：$description")
    }
}

fun <T> LiveData<T>.awaitValue(
    timeoutMs: Long = 3_000,
    description: String = "LiveData 更新",
    predicate: (T) -> Boolean = { true }
): T {
    val deadline = System.currentTimeMillis() + timeoutMs
    while (System.currentTimeMillis() < deadline) {
        val current = value
        if (current != null && predicate(current)) return current
        Thread.sleep(10)
    }
    throw AssertionError("等待超时：$description")
}

/**
 * 等待 StateFlow 的值满足条件。
 * Room Flow 的收集与 stateIn 的状态更新都需要主线程消息循环推进，
 * 因此这里每轮都先 idle 主线程再读取 value。
 */
fun <T> StateFlow<T>.awaitValue(
    timeoutMs: Long = 3_000,
    description: String = "StateFlow 更新",
    predicate: (T) -> Boolean = { true }
): T {
    val deadline = System.currentTimeMillis() + timeoutMs
    while (System.currentTimeMillis() < deadline) {
        shadowOf(Looper.getMainLooper()).idle()
        val current = value
        if (predicate(current)) return current
        Thread.sleep(10)
    }
    shadowOf(Looper.getMainLooper()).idle()
    if (!predicate(value)) throw AssertionError("等待超时：$description")
    return value
}

/**
 * 等待主线程任务与界面状态满足条件，适用于 Robolectric Activity 测试。
 */
fun waitForUi(
    timeoutMs: Long = 5_000,
    description: String = "界面状态满足条件",
    condition: () -> Boolean
) {
    val deadline = System.currentTimeMillis() + timeoutMs
    while (System.currentTimeMillis() < deadline) {
        shadowOf(Looper.getMainLooper()).idle()
        if (runCatching(condition).getOrDefault(false)) return
        Thread.sleep(10)
    }
    shadowOf(Looper.getMainLooper()).idle()
    if (!runCatching(condition).getOrDefault(false)) {
        throw AssertionError("等待超时：$description")
    }
}

/**
 * 提交 ListAdapter 数据并等待 DiffUtil 与主线程回调完成。
 */
fun <T> ListAdapter<T, *>.submitAndWait(
    list: List<T>,
    timeoutMs: Long = 3_000
) {
    val latch = java.util.concurrent.CountDownLatch(1)
    submitList(list) { latch.countDown() }
    val deadline = System.currentTimeMillis() + timeoutMs
    while (latch.count > 0 && System.currentTimeMillis() < deadline) {
        shadowOf(Looper.getMainLooper()).idle()
        Thread.sleep(10)
    }
    shadowOf(Looper.getMainLooper()).idle()
    assertEquals("submitList 未在限定时间内完成", 0, latch.count)
}

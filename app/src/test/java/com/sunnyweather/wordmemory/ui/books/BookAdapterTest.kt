package com.sunnyweather.wordmemory.ui.books

import android.content.Context
import android.view.ContextThemeWrapper
import android.view.View
import android.widget.FrameLayout
import androidx.test.core.app.ApplicationProvider
import com.sunnyweather.wordmemory.R
import com.sunnyweather.wordmemory.logic.model.Book
import com.sunnyweather.wordmemory.submitAndWait
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class BookAdapterTest {

    private lateinit var parent: FrameLayout
    private var deletedId: Long? = null
    private var renamedBook: Book? = null
    private var openedBook: Book? = null
    private var clickedBook: Book? = null

    @Before
    fun setUp() {
        val context = ContextThemeWrapper(
            ApplicationProvider.getApplicationContext<Context>(),
            R.style.Theme_WordMemory
        )
        parent = FrameLayout(context)
    }

    private fun createAdapter() = BookAdapter(
        onDeleteClick = { deletedId = it },
        onSetClick = { renamedBook = it },
        onOpenClick = { openedBook = it },
        onItemClick = { clickedBook = it }
    )

    private fun bind(adapter: BookAdapter, position: Int = 0): BookAdapter.ViewHolder {
        val holder = adapter.onCreateViewHolder(parent, 0)
        adapter.onBindViewHolder(holder, position)
        return holder
    }

    private fun book(
        id: Long = 1L,
        name: String = "目录",
        isFile: Boolean = false
    ) = Book(id, 0L, name, isFile)

    @Test
    fun 绑定后显示名称() {
        val adapter = createAdapter()
        adapter.submitAndWait(listOf(book(name = "四级词汇")))

        val holder = bind(adapter)

        assertEquals("四级词汇", holder.binding.bookName.text.toString())
    }

    @Test
    fun 文件项显示打开按钮而目录项隐藏打开按钮() {
        val adapter = createAdapter()
        adapter.submitAndWait(
            listOf(
                book(id = 1, name = "目录", isFile = false),
                book(id = 2, name = "单词本", isFile = true)
            )
        )

        val folderHolder = bind(adapter, 0)
        val fileHolder = bind(adapter, 1)

        assertEquals(View.GONE, folderHolder.binding.open.visibility)
        assertEquals(View.VISIBLE, fileHolder.binding.open.visibility)
    }

    @Test
    fun 点击条目与操作按钮分别回调正确对象() {
        val adapter = createAdapter()
        val file = book(id = 5, name = "单词本", isFile = true)
        adapter.submitAndWait(listOf(file))
        val holder = bind(adapter)

        holder.itemView.performClick()
        holder.binding.open.performClick()
        holder.binding.bookDeleteBtn.performClick()
        holder.binding.bookSetBtn.performClick()

        assertEquals(file, clickedBook)
        assertEquals(file, openedBook)
        assertEquals(5L, deletedId)
        assertEquals(file, renamedBook)
    }

    @Test
    fun 点击目录项不会触发打开按钮回调() {
        val adapter = createAdapter()
        val folder = book(id = 3, name = "目录", isFile = false)
        adapter.submitAndWait(listOf(folder))
        val holder = bind(adapter)

        holder.itemView.performClick()

        assertEquals(folder, clickedBook)
        assertEquals(null, openedBook)
    }

    @Test
    fun 提交新列表后条目数量与内容随Diff更新() {
        val adapter = createAdapter()
        adapter.submitAndWait(
            listOf(
                book(id = 1, name = "目录A"),
                book(id = 2, name = "目录B")
            )
        )
        assertEquals(2, adapter.itemCount)

        adapter.submitAndWait(listOf(book(id = 1, name = "目录A-改名")))
        assertEquals(1, adapter.itemCount)
        assertEquals("目录A-改名", bind(adapter).binding.bookName.text.toString())
    }

    @Test
    fun 提交空列表后条目数为零() {
        val adapter = createAdapter()
        adapter.submitAndWait(listOf(book()))

        adapter.submitAndWait(emptyList())

        assertEquals(0, adapter.itemCount)
    }
}

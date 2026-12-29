package com.sunnyweather.wordmemory.ui.words

import android.content.Context
import android.view.ContextThemeWrapper
import android.widget.FrameLayout
import androidx.test.core.app.ApplicationProvider
import com.sunnyweather.wordmemory.R
import com.sunnyweather.wordmemory.logic.model.Word
import com.sunnyweather.wordmemory.submitAndWait
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf

@RunWith(RobolectricTestRunner::class)
class WordAdapterTest {

    private lateinit var parent: FrameLayout
    private var deletedId: Long? = null
    private var likedPair: Pair<Long, Boolean>? = null
    private var editedWord: Word? = null

    @Before
    fun setUp() {
        val context = ContextThemeWrapper(
            ApplicationProvider.getApplicationContext<Context>(),
            R.style.Theme_WordMemory
        )
        parent = FrameLayout(context)
    }

    private fun createAdapter() = WordAdapter(
        onDeleteClick = { deletedId = it },
        onLikeClick = { id, like -> likedPair = id to like },
        onSetClick = { editedWord = it }
    )

    private fun bind(adapter: WordAdapter, position: Int = 0): WordAdapter.ViewHolder {
        val holder = adapter.onCreateViewHolder(parent, 0)
        adapter.onBindViewHolder(holder, position)
        return holder
    }

    private fun word(
        id: Long = 1L,
        text: String = "apple",
        translate: String = "苹果",
        like: Boolean = false
    ) = Word(id, 10L, text, translate, like)

    @Test
    fun 绑定后显示单词与翻译() {
        val adapter = createAdapter()
        adapter.submitAndWait(listOf(word()))

        val holder = bind(adapter)

        assertEquals("apple", holder.binding.wordText.text.toString())
        assertEquals("苹果", holder.binding.translateText.text.toString())
    }

    @Test
    fun 收藏与未收藏使用不同图标资源() {
        val adapter = createAdapter()
        adapter.submitAndWait(listOf(word(like = false)))
        val unlikedHolder = bind(adapter)
        val unlikedRes = shadowOf(unlikedHolder.binding.likeBtn.background).createdFromResId

        adapter.submitAndWait(listOf(word(like = true)))
        val likedHolder = bind(adapter)
        val likedRes = shadowOf(likedHolder.binding.likeBtn.background).createdFromResId

        assertEquals(R.drawable.like, unlikedRes)
        assertEquals(R.drawable.liked, likedRes)
        assertNotNull(likedHolder.binding.likeBtn.background)
    }

    @Test
    fun 点击收藏删除编辑按钮分别回调正确参数() {
        val adapter = createAdapter()
        val target = word(id = 7L, like = true)
        adapter.submitAndWait(listOf(target))
        val holder = bind(adapter)

        holder.binding.likeBtn.performClick()
        holder.binding.wordDeleteBtn.performClick()
        holder.binding.wordSetBtn.performClick()

        assertEquals(7L to true, likedPair)
        assertEquals(7L, deletedId)
        assertEquals(target, editedWord)
    }

    @Test
    fun 提交新列表后条目数量与内容随Diff更新() {
        val adapter = createAdapter()
        adapter.submitAndWait(
            listOf(
                word(id = 1, text = "apple"),
                word(id = 2, text = "banana")
            )
        )
        assertEquals(2, adapter.itemCount)

        adapter.submitAndWait(listOf(word(id = 1, text = "apple2", translate = "苹果2")))
        assertEquals(1, adapter.itemCount)
        assertEquals("apple2", bind(adapter).binding.wordText.text.toString())
    }

    @Test
    fun 提交空列表后条目数为零() {
        val adapter = createAdapter()
        adapter.submitAndWait(listOf(word()))

        adapter.submitAndWait(emptyList())

        assertEquals(0, adapter.itemCount)
    }
}

package com.sunnyweather.wordmemory.ui.words

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.widget.Button
import android.widget.EditText
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import com.sunnyweather.wordmemory.IntentKeys
import com.sunnyweather.wordmemory.NodeIds
import com.sunnyweather.wordmemory.R
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf

@RunWith(RobolectricTestRunner::class)
class WordDialogActivityTest {

    private fun launch(
        word: String? = null,
        translate: String? = null,
        like: Boolean? = null,
        id: Long? = null
    ): ActivityScenario<WordDialogActivity> {
        val intent = Intent(
            ApplicationProvider.getApplicationContext<Context>(),
            WordDialogActivity::class.java
        )
        word?.let { intent.putExtra(IntentKeys.WORD, it) }
        translate?.let { intent.putExtra(IntentKeys.TRANSLATE, it) }
        like?.let { intent.putExtra(IntentKeys.LIKE, it) }
        id?.let { intent.putExtra(IntentKeys.WORD_ID, it) }
        return ActivityScenario.launch(intent)
    }

    @Test
    fun 新建时输入内容并完成会返回单词翻译和收藏状态() {
        launch().onActivity { activity ->
            val wordEdit = activity.findViewById<EditText>(R.id.wordEdit)
            val translateEdit = activity.findViewById<EditText>(R.id.translateEdit)
            val finish = activity.findViewById<Button>(R.id.finish)

            assertTrue(wordEdit.text.isEmpty())
            assertTrue(translateEdit.text.isEmpty())

            wordEdit.setText("  apple  ")
            translateEdit.setText("  苹果  ")
            finish.performClick()

            val result = shadowOf(activity).resultIntent
            assertNotNull(result)
            assertEquals(Activity.RESULT_OK, shadowOf(activity).resultCode)
            assertEquals("apple", result!!.getStringExtra(IntentKeys.WORD))
            assertEquals("苹果", result.getStringExtra(IntentKeys.TRANSLATE))
            assertFalse(result.getBooleanExtra(IntentKeys.LIKE, true))
            assertFalse(result.hasExtra(IntentKeys.WORD_ID))
            assertTrue(activity.isFinishing)
        }
    }

    @Test
    fun 新建时传入收藏状态会原样回传() {
        launch(like = true).onActivity { activity ->
            activity.findViewById<EditText>(R.id.wordEdit).setText("apple")
            activity.findViewById<EditText>(R.id.translateEdit).setText("苹果")
            activity.findViewById<Button>(R.id.finish).performClick()

            val result = shadowOf(activity).resultIntent
            assertNotNull(result)
            assertTrue(result!!.getBooleanExtra(IntentKeys.LIKE, false))
        }
    }

    @Test
    fun 编辑时预填原有内容并在结果中回传单词id() {
        launch(word = "banana", translate = "香蕉", like = true, id = 42L)
            .onActivity { activity ->
                val wordEdit = activity.findViewById<EditText>(R.id.wordEdit)
                val translateEdit = activity.findViewById<EditText>(R.id.translateEdit)
                assertEquals("banana", wordEdit.text.toString())
                assertEquals("香蕉", translateEdit.text.toString())

                wordEdit.setText("banana2")
                translateEdit.setText("香蕉2")
                activity.findViewById<Button>(R.id.finish).performClick()

                val result = shadowOf(activity).resultIntent
                assertNotNull(result)
                assertEquals(42L, result!!.getLongExtra(IntentKeys.WORD_ID, NodeIds.WORD_ID_NOT_SET))
                assertEquals("banana2", result.getStringExtra(IntentKeys.WORD))
                assertEquals("香蕉2", result.getStringExtra(IntentKeys.TRANSLATE))
                assertTrue(result.getBooleanExtra(IntentKeys.LIKE, false))
            }
    }

    @Test
    fun 点击取消会关闭页面且不返回结果() {
        launch(word = "apple", translate = "苹果", id = 1L).onActivity { activity ->
            activity.findViewById<Button>(R.id.cancel).performClick()

            assertTrue(activity.isFinishing)
            assertNull(shadowOf(activity).resultIntent)
        }
    }
}

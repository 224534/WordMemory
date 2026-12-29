package com.sunnyweather.wordmemory.ui.books

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.view.View
import android.widget.Button
import android.widget.EditText
import android.widget.RadioGroup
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
class BookDialogActivityTest {

    private fun launch(
        bookName: String? = null,
        bookId: Long? = null
    ): ActivityScenario<BookDialogActivity> {
        val intent = Intent(
            ApplicationProvider.getApplicationContext<Context>(),
            BookDialogActivity::class.java
        )
        bookName?.let { intent.putExtra(IntentKeys.BOOK_NAME, it) }
        bookId?.let { intent.putExtra(IntentKeys.BOOK_ID, it) }
        return ActivityScenario.launch(intent)
    }

    @Test
    fun 新建时默认创建单词本并返回名称与类型() {
        launch().onActivity { activity ->
            val radioGroup = activity.findViewById<RadioGroup>(R.id.radioGroup)
            val bookEdit = activity.findViewById<EditText>(R.id.bookEdit)
            val finish = activity.findViewById<Button>(R.id.finish)

            assertEquals(R.id.file, radioGroup.checkedRadioButtonId)
            assertEquals(View.VISIBLE, radioGroup.visibility)
            assertTrue(bookEdit.text.isEmpty())

            bookEdit.setText("  四级词汇  ")
            finish.performClick()

            val result = shadowOf(activity).resultIntent
            assertNotNull(result)
            assertEquals(Activity.RESULT_OK, shadowOf(activity).resultCode)
            assertEquals("四级词汇", result!!.getStringExtra(IntentKeys.BOOK_NAME))
            assertTrue(result.getBooleanExtra(IntentKeys.IS_FILE, false))
            assertFalse(result.hasExtra(IntentKeys.BOOK_ID))
            assertTrue(activity.isFinishing)
        }
    }

    @Test
    fun 新建时选择目录会返回非文件类型() {
        launch().onActivity { activity ->
            activity.findViewById<RadioGroup>(R.id.radioGroup).check(R.id.dir)
            activity.findViewById<EditText>(R.id.bookEdit).setText("分类目录")
            activity.findViewById<Button>(R.id.finish).performClick()

            val result = shadowOf(activity).resultIntent
            assertNotNull(result)
            assertEquals("分类目录", result!!.getStringExtra(IntentKeys.BOOK_NAME))
            assertFalse(result.getBooleanExtra(IntentKeys.IS_FILE, true))
        }
    }

    @Test
    fun 编辑时预填名称隐藏类型选择并回传bookId() {
        launch(bookName = "旧名字", bookId = 10L).onActivity { activity ->
            val radioGroup = activity.findViewById<RadioGroup>(R.id.radioGroup)
            val bookEdit = activity.findViewById<EditText>(R.id.bookEdit)

            assertEquals("旧名字", bookEdit.text.toString())
            assertEquals(View.INVISIBLE, radioGroup.visibility)

            bookEdit.setText("新名字")
            activity.findViewById<Button>(R.id.finish).performClick()

            val result = shadowOf(activity).resultIntent
            assertNotNull(result)
            assertEquals("新名字", result!!.getStringExtra(IntentKeys.BOOK_NAME))
            assertEquals(10L, result.getLongExtra(IntentKeys.BOOK_ID, NodeIds.BOOK_ID_NOT_SET))
        }
    }

    @Test
    fun 点击取消会关闭页面且不返回结果() {
        launch(bookName = "旧名字", bookId = 10L).onActivity { activity ->
            activity.findViewById<Button>(R.id.cancel).performClick()

            assertTrue(activity.isFinishing)
            assertNull(shadowOf(activity).resultIntent)
        }
    }
}

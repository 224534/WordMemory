package com.sunnyweather.wordmemory.ui.person

import android.content.Intent
import android.widget.Button
import android.widget.EditText
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import com.sunnyweather.wordmemory.IntentKeys
import com.sunnyweather.wordmemory.MyApplication
import com.sunnyweather.wordmemory.R
import com.sunnyweather.wordmemory.ui.ImportActivity
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.shadows.ShadowToast

/**
 * 覆盖 ImportActivity 的输入规范化与格式校验：
 * 冒号转换行、\r\n 归一化、奇数行通过、偶数行报错。
 */
@RunWith(RobolectricTestRunner::class)
class ImportActivityTest {

    @Before
    fun resetToastThrottle() {
        // makeToast 带 2 秒去重，测试之间必须重置，否则拿不到新的 Toast
        MyApplication.lastToastTimeList = MutableList(10) { 0L }
        ShadowToast.reset()
    }

    private fun launch(textNow: String? = null): ActivityScenario<ImportActivity> {
        val intent = Intent(
            ApplicationProvider.getApplicationContext(),
            ImportActivity::class.java
        )
        if (textNow != null) intent.putExtra(IntentKeys.TEXT_NOW, textNow)
        return ActivityScenario.launch(intent)
    }

    private fun ImportActivity.input() = findViewById<EditText>(R.id.importEdit)
    private fun ImportActivity.clickFinish() = findViewById<Button>(R.id.finish).performClick()
    private fun ImportActivity.clickExport() = findViewById<Button>(R.id.export).performClick()

    @Test
    fun 中文冒号会被转换成换行() {
        launch().onActivity { activity ->
            activity.input().setText("apple：苹果")

            activity.clickFinish()

            val result = shadowOf(activity).resultIntent
            assertNotNull(result)
            assertEquals("apple\n苹果", result!!.getStringExtra(IntentKeys.IMPORT_TEXT))
            assertFalse(result.getBooleanExtra(IntentKeys.DELETE_ALL, true))
            assertTrue(activity.isFinishing)
        }
    }

    @Test
    fun 英文冒号与其它冒号变体同样转换成换行() {
        launch().onActivity { activity ->
            activity.input().setText("a:b∶c﹕d")

            activity.clickFinish()

            assertEquals(
                "a\nb\nc\nd",
                shadowOf(activity).resultIntent?.getStringExtra(IntentKeys.IMPORT_TEXT)
            )
        }
    }

    @Test
    fun 回车换行与单独回车都归一化为换行() {
        launch().onActivity { activity ->
            activity.input().setText("apple\r\n苹果")
            activity.clickFinish()
            assertEquals(
                "apple\n苹果",
                shadowOf(activity).resultIntent?.getStringExtra(IntentKeys.IMPORT_TEXT)
            )
        }

        launch().onActivity { activity ->
            activity.input().setText("banana\r香蕉")
            activity.clickFinish()
            assertEquals(
                "banana\n香蕉",
                shadowOf(activity).resultIntent?.getStringExtra(IntentKeys.IMPORT_TEXT)
            )
        }
    }

    @Test
    fun 尾部空白与空行会被裁剪() {
        launch().onActivity { activity ->
            activity.input().setText("apple：苹果  \n\n")

            activity.clickFinish()

            assertEquals(
                "apple\n苹果",
                shadowOf(activity).resultIntent?.getStringExtra(IntentKeys.IMPORT_TEXT)
            )
        }
    }

    @Test
    fun 换行数为偶数时提示格式错误且不返回结果() {
        launch().onActivity { activity ->
            activity.input().setText("apple：苹果\nbanana")

            activity.clickFinish()

            assertFalse(activity.isFinishing)
            assertNull(shadowOf(activity).resultIntent)
            val toast = ShadowToast.getTextOfLatestToast()
            assertNotNull(toast)
            assertTrue(toast!!.contains("输入格式错误"))
        }
    }

    @Test
    fun 单行输入也算格式错误() {
        launch().onActivity { activity ->
            activity.input().setText("apple")

            activity.clickFinish()

            assertFalse(activity.isFinishing)
            assertNull(shadowOf(activity).resultIntent)
            assertNotNull(ShadowToast.getTextOfLatestToast())
        }
    }

    @Test
    fun 点击批量修改会带入原有数据并要求整体替换() {
        launch("a\nb").onActivity { activity ->
            activity.clickExport()

            assertEquals("a\nb", activity.input().text.toString())

            activity.clickFinish()

            val result = shadowOf(activity).resultIntent
            assertNotNull(result)
            assertEquals("a\nb", result!!.getStringExtra(IntentKeys.IMPORT_TEXT))
            assertTrue(result.getBooleanExtra(IntentKeys.DELETE_ALL, false))
        }
    }
}

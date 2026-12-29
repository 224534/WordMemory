package com.sunnyweather.wordmemory

import android.content.Context
import android.view.View
import androidx.core.graphics.Insets
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.shadows.ShadowToast

@RunWith(RobolectricTestRunner::class)
class ExtensionsTest {

    @Before
    fun setUp() {
        MyApplication.lastToastTimeList = MutableList(10) { 0L }
        ShadowToast.reset()
    }

    @Test
    fun 相同tag在两秒内只显示一次Toast() {
        "第一次".makeToast(tag = Toast.NO_LAST_TAG)
        assertEquals("第一次", ShadowToast.getTextOfLatestToast())

        ShadowToast.reset()
        "第二次".makeToast(tag = Toast.NO_LAST_TAG)

        assertNull(ShadowToast.getTextOfLatestToast())
    }

    @Test
    fun 不同tag不受彼此节流影响() {
        "第一个".makeToast(tag = Toast.NO_LAST_TAG)
        "第二个".makeToast(tag = Toast.NO_NEXT_TAG)

        assertEquals("第二个", ShadowToast.getTextOfLatestToast())
    }

    @Test
    fun 超过两秒后相同tag可以再次显示Toast() {
        "第一次".makeToast(tag = Toast.NO_LAST_TAG)
        MyApplication.lastToastTimeList[Toast.NO_LAST_TAG] =
            System.currentTimeMillis() - 2_001L

        "第二次".makeToast(tag = Toast.NO_LAST_TAG)

        assertEquals("第二次", ShadowToast.getTextOfLatestToast())
    }

    @Test
    fun tag为零时不进行节流() {
        "第一次".makeToast(tag = 0)
        "第二次".makeToast(tag = 0)

        assertEquals(2, ShadowToast.shownToastCount())
        assertEquals("第二次", ShadowToast.getTextOfLatestToast())
    }

    @Test
    fun applyEdgeToEdgeInsets会按系统栏设置上下padding() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val view = View(context)
        view.applyEdgeToEdgeInsets()
        val insets = WindowInsetsCompat.Builder()
            .setInsets(WindowInsetsCompat.Type.systemBars(), Insets.of(0, 50, 0, 30))
            .build()

        ViewCompat.dispatchApplyWindowInsets(view, insets)

        assertEquals(50, view.paddingTop)
        assertEquals(30, view.paddingBottom)
    }
}

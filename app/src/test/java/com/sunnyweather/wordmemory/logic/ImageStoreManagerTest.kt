package com.sunnyweather.wordmemory.logic

import android.content.Context
import android.graphics.Bitmap
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.GraphicsMode
import java.io.File

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class ImageStoreManagerTest {

    private val context: Context
        get() = ApplicationProvider.getApplicationContext()

    @Test
    fun 保存图片后可以重新读取() {
        val bitmap = Bitmap.createBitmap(8, 6, Bitmap.Config.ARGB_8888)

        val saved = ImageStoreManager.saveImage(context, bitmap, "test_image")

        assertTrue(saved)
        val loaded = ImageStoreManager.loadImage(context, "test_image")
        assertNotNull(loaded)
        assertEquals(8, loaded!!.width)
        assertEquals(6, loaded.height)
    }

    @Test
    fun 读取不存在的图片返回空() {
        assertNull(ImageStoreManager.loadImage(context, "not_exists"))
    }

    @Test
    fun 读取损坏的图片文件返回空() {
        val dir = File(context.filesDir, "app_images")
        dir.mkdirs()
        File(dir, "broken_image").writeBytes("not an image".toByteArray())

        assertNull(ImageStoreManager.loadImage(context, "broken_image"))
    }
}

package com.sunnyweather.wordmemory

import android.app.Activity.RESULT_OK
import android.content.Intent
import android.graphics.BitmapFactory
import android.net.Uri
import android.view.View
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.result.ActivityResult
import androidx.activity.result.ActivityResultLauncher
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.updatePadding

fun String.makeToast(duration: Int = Toast.LENGTH_SHORT, tag: Int) {
    // 传入tag，方便管理
    // 如果tag为0，表示不用管理
    // 为防止忘记输入，不设置默认值
    if((tag != 0) && (System.currentTimeMillis() - MyApplication.lastToastTimeList[tag] <= 2000)) return
    // 2秒之内只显示1次

    MyApplication.lastToastTimeList[tag] = System.currentTimeMillis() // 更新显示时间
    // 即使是0也没关系，反正不会检查0
    Toast.makeText(MyApplication.context, this, duration).show()
}

fun ComponentActivity.getResultLauncher(block: ActivityResult.(data: Intent) -> Unit) : ActivityResultLauncher<Intent> {
    return registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        if(result.resultCode == RESULT_OK && result.data != null) {
            result.block(result.data!!)
        }
    }
} //封装监听器

fun getBitmapFromUri(uri: Uri) = MyApplication.context.contentResolver.openFileDescriptor(uri, "r")?.use {
    BitmapFactory.decodeFileDescriptor(it.fileDescriptor)
}

fun View.applyEdgeToEdgeInsets() {
    ViewCompat.setOnApplyWindowInsetsListener(this) { view, insets ->
        val bars = insets.getInsets(WindowInsetsCompat.Type.systemBars())
//        val ime = insets.getInsets(WindowInsetsCompat.Type.ime())
        view.updatePadding(
            top = bars.top,
//            bottom = maxOf(bars.bottom, ime.bottom)
            bottom = bars.bottom // 这里不需要键盘移动，因此修改为只有bottom
        )
        insets
    }
}
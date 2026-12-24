package dev.sudopy.signalmap.ui

import android.app.Activity
import android.graphics.Bitmap
import android.os.Handler
import android.os.Looper
import android.view.PixelCopy
import org.junit.Assert.assertEquals
import org.robolectric.Shadows.shadowOf

/** What the window shows. Robolectric's own screenshot call needs Java 21, and the checks on GitHub run on 17. */
internal fun Activity.windowPicture(): Bitmap {
    val picture = Bitmap.createBitmap(window.decorView.width, window.decorView.height, Bitmap.Config.ARGB_8888)
    var result: Int? = null
    PixelCopy.request(window, picture, { result = it }, Handler(Looper.getMainLooper()))
    shadowOf(Looper.getMainLooper()).idle()
    assertEquals(PixelCopy.SUCCESS, result)
    return picture
}

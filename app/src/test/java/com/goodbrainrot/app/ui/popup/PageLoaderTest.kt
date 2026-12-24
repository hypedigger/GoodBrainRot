package com.goodbrainrot.app.ui.popup

import android.graphics.Bitmap
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicReference
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PageLoaderTest {
    /** Plus de mémoire pendant qu'une page se prépare : l'appli continue, et la page est retentée. */
    @Test fun `running out of memory does not stop the app, the page is tried again`() {
        val crash = AtomicReference<Throwable?>(); val before = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { _, e -> crash.set(e) }
        try {
            val tex = PageTex(Bitmap::class.java.getDeclaredConstructor().apply { isAccessible = true }.newInstance())
            val tries = CountDownLatch(2)
            val loader = PageLoader(PopBook(1, 0, tex, tex, quietEvents(true)), 1) { _, _ -> tries.countDown(); throw OutOfMemoryError("test") }
            loader.around(1) { 0 }
            assertTrue("tried again", tries.await(10, TimeUnit.SECONDS))
            loader.close(); Thread.sleep(900)
            assertNull(crash.get())
        } finally { Thread.setDefaultUncaughtExceptionHandler(before) }
    }
}

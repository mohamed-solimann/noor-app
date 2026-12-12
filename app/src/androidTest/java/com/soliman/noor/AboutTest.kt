package com.soliman.noor

import android.content.Intent
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

/** The contribution button has to address him, carry the subject, and send nothing by itself. */
@RunWith(AndroidJUnit4::class)
class AboutTest {
    @Test fun contributeOpensAnAddressedMessageOnly() {
        val intent = contributeIntent()
        assertEquals(Intent.ACTION_SENDTO, intent.action)
        assertEquals("mailto", intent.data?.scheme)
        assertEquals("mohamed.solimann01@gmail.com", intent.data?.schemeSpecificPart)
        assertTrue(intent.data.toString().contains("subject=%D9%85%D8%B3%D9%8A%D8%B1%D8%A9"))
        println("Contribute intent: ${intent.data}")
    }
}

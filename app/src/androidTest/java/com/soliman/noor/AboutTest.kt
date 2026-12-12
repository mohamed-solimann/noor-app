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
        // A mailto: URI is opaque, so read the address and the subject out of its scheme-specific part.
        val parts = intent.data?.schemeSpecificPart.orEmpty()
        assertEquals("mohamed.solimann01@gmail.com", android.net.Uri.decode(parts.substringBefore("?")))
        val subject = parts.substringAfter("subject=", "").substringBefore("&")
        assertEquals("مسيرة - مساهمة", android.net.Uri.decode(subject))
        println("Contribute intent: ${intent.data}")
    }
}

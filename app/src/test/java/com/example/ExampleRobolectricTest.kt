package com.example

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.example.data.firebase.OperationType
import com.example.data.firebase.handleFirestoreError
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class ExampleRobolectricTest {

    @Test
    fun `app name and navigation resources match CatatKas branding`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        assertEquals("CatatKas", context.getString(R.string.app_name))
        assertEquals("Beranda", context.getString(R.string.nav_home))
        assertEquals("Statistik", context.getString(R.string.nav_stats))
        assertEquals("Asisten AI", context.getString(R.string.nav_ai))
        assertEquals("Tagihan", context.getString(R.string.nav_bills))
        assertEquals("Pengaturan", context.getString(R.string.nav_settings))
    }

    @Test
    fun `firestore error handler returns structured json even when FirebaseApp is uninitialized`() {
        val jsonText = handleFirestoreError(
            exception = IllegalStateException("Izin ditolak"),
            operationType = OperationType.LIST,
            path = "users/test_uid/transactions"
        )
        val json = JSONObject(jsonText)
        assertEquals("Izin ditolak", json.getString("error"))
        assertEquals("list", json.getString("operationType"))
        assertEquals("users/test_uid/transactions", json.getString("path"))
        assertTrue(json.has("authInfo"))
    }
}

package com.example

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import androidx.test.core.app.ApplicationProvider
import com.example.core.model.LanguageMode
import com.example.core.model.PersonalityPreset
import com.example.core.model.VoiceCatalog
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
    fun `app metadata and Malayalam bilingual strings resolve cleanly`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        assertEquals("Sonu AI", context.getString(R.string.app_name))
        assertEquals("SONU AI", context.getString(R.string.sonu_brand_title))
        assertTrue(context.getString(R.string.sonu_tagline_ml).contains("സഹായി"))
    }

    @Test
    fun `manifest declares RECORD_AUDIO and INTERNET permissions`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val pkgInfo = context.packageManager.getPackageInfo(
            context.packageName,
            PackageManager.GET_PERMISSIONS
        )
        val requested = pkgInfo.requestedPermissions?.toSet().orEmpty()
        assertTrue(Manifest.permission.RECORD_AUDIO in requested)
        assertTrue(Manifest.permission.INTERNET in requested)
    }

    @Test
    fun `firebase named database config is packaged`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val dbId = context.getString(R.string.firestore_database_id)
        assertTrue(dbId.isNotBlank())
    }

    @Test
    fun `voice catalog and personality presets are complete`() {
        assertTrue(VoiceCatalog.personas.size >= 5)
        assertEquals(LanguageMode.MALAYALAM, LanguageMode.fromRaw("MALAYALAM"))
        assertEquals(LanguageMode.AUTO_BILINGUAL, LanguageMode.fromRaw("UNKNOWN_VALUE"))
        assertEquals(PersonalityPreset.MALAYALI_BUDDY, PersonalityPreset.fromRaw("MALAYALI_BUDDY"))
    }
}

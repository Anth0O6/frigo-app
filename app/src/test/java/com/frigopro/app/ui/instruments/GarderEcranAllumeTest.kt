package com.frigopro.app.ui.instruments

import android.os.Looper
import android.view.View
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.ui.platform.LocalView
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class GarderEcranAllumeTest {

    @Test
    fun `la veille est bloquee sur l'onglet et rendue en le quittant`() {
        var surMesures by mutableStateOf(true)
        lateinit var vue: View
        val activite = Robolectric.buildActivity(ComponentActivity::class.java).setup()
        activite.get().setContent {
            vue = LocalView.current
            if (surMesures) GarderEcranAllume()
        }
        shadowOf(Looper.getMainLooper()).idle()
        assertTrue(vue.keepScreenOn)

        surMesures = false
        Snapshot.sendApplyNotifications()
        shadowOf(Looper.getMainLooper()).idle()
        assertFalse(vue.keepScreenOn)
    }
}

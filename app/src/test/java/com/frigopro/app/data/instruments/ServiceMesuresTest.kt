package com.frigopro.app.data.instruments

import android.app.Notification
import android.app.Service
import android.os.Looper
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewmodel.MutableCreationExtras
import com.frigopro.app.FrigoProApplication
import com.frigopro.app.ui.instruments.InstrumentsViewModel
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class ServiceMesuresTest {

    private val pression = Lecture(mesures = listOf(Mesure(Grandeur.PRESSION, 40.0)))

    @Test
    fun `une sonde perdue garde sa valeur a l'ecran mais ne compte plus dans un calcul`() {
        val connecte = EtatInstrument(EtatLiaison.CONNECTE, pression)
        assertEquals(40.0, connecte.lectureUtile.valeur(Grandeur.PRESSION)!!, 1e-9)
        val perdu = connecte.copy(liaison = EtatLiaison.PERDU)
        assertEquals(40.0, perdu.lecture.valeur(Grandeur.PRESSION)!!, 1e-9)
        assertTrue(perdu.lectureUtile.mesures.isEmpty())
        assertTrue(perdu.copy(liaison = EtatLiaison.CONNEXION).lectureUtile.mesures.isEmpty())
    }

    @Test
    fun `la notification dit combien d'instruments repondent`() {
        assertEquals("Instrument connecté", ServiceMesures.texte(1, 1))
        assertEquals("1 instrument sur 3 connecté", ServiceMesures.texte(1, 3))
        assertEquals("2 instruments sur 3 connectés", ServiceMesures.texte(2, 3))
        assertEquals("Sondes hors de portée, FrigoPro les attend", ServiceMesures.texte(0, 2))
    }

    @Test
    fun `le service s'annonce avec de quoi l'arreter, et s'arrete quand plus rien n'est suivi`() {
        val service = Robolectric.buildService(ServiceMesures::class.java).create().startCommand(0, 1).get()
        val notification: Notification = shadowOf(service as Service).lastForegroundNotification
        assertNotNull(notification)
        assertEquals(ServiceMesures.CANAL, notification.channelId)
        assertEquals("Arrêter et déconnecter", notification.actions.single().title)
        shadowOf(Looper.getMainLooper()).idle()
        assertTrue(shadowOf(service).isStoppedBySelf)
    }

    @Test
    fun `le ViewModel des instruments appartient a l'application et survit a l'ecran`() {
        val application = RuntimeEnvironment.getApplication() as FrigoProApplication
        val extras = MutableCreationExtras().apply {
            set(ViewModelProvider.AndroidViewModelFactory.APPLICATION_KEY, application)
        }
        fun ouvrir() = ViewModelProvider.create(application, InstrumentsViewModel.Factory, extras)[InstrumentsViewModel::class]
        assertSame(ouvrir(), ouvrir())
        application.viewModelStore.clear()
    }
}

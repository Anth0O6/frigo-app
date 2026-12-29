package com.frigopro.app

import android.app.Application
import androidx.lifecycle.ViewModelStore
import androidx.lifecycle.ViewModelStoreOwner
import com.frigopro.app.data.RappelsFactures
import com.frigopro.app.data.instruments.ServiceMesures

/**
 * Porte le [ConteneurApp], construit paresseusement au premier accès, et les
 * ViewModels qui doivent survivre à l'écran.
 *
 * Il n'y en a qu'un, celui des instruments : attaché à l'activité, il mourrait
 * avec elle — un balayage dans les applications récentes suffit — et emporterait
 * la mesure et le test de pression en cours, alors que [ServiceMesures] garde
 * justement l'application en vie pour eux.
 */
class FrigoProApplication : Application(), ViewModelStoreOwner {

    override val viewModelStore = ViewModelStore()

    val conteneur: ConteneurApp by lazy { ConteneurApp(this) }

    override fun onCreate() {
        super.onCreate()
        RapportPlantage.installer(this)
        // Le canal et le travail quotidien, posés ici parce que c'est le seul
        // endroit qui s'exécute même quand l'application est ouverte par une
        // notification. Ni l'un ni l'autre ne touche la base : le conteneur
        // reste paresseux, et le démarrage n'est pas ralenti.
        RappelsFactures.poserLeCanal(this)
        RappelsFactures.planifier(this)
        ServiceMesures.poserLeCanal(this)
    }
}

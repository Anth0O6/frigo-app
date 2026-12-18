package com.frigopro.app

import android.content.Context
import com.frigopro.app.data.ClientRepository
import com.frigopro.app.data.DevisRepository
import com.frigopro.app.data.EquipementRepository
import com.frigopro.app.data.FichiersExternes
import com.frigopro.app.data.FrigoProDatabase
import com.frigopro.app.data.InterventionRepository
import com.frigopro.app.data.ItineraireGoogle
import com.frigopro.app.data.ParametresRepository
import com.frigopro.app.data.PrestationRepository
import com.frigopro.app.data.TechnicienRepository
import com.frigopro.app.data.SauvegardeRepository
import com.frigopro.app.data.ServiceItineraire
import com.frigopro.app.data.StockageDocuments
import com.frigopro.app.data.StockagePhotos
import com.frigopro.app.data.SuiviRepository
import com.frigopro.app.data.TypeInterventionRepository
import com.frigopro.app.data.VerificationFluideRepository
import com.frigopro.app.data.instruments.GestionnaireInstruments
import com.frigopro.app.data.instruments.InstrumentsConnus
import com.frigopro.app.data.instruments.PreferencesInstruments

/**
 * Assemblage manuel des dépendances de l'application.
 *
 * Une poignée d'objets suffit pour l'instant ; introduire Hilt coûterait plus
 * cher en configuration que ce que cette classe fait gagner. Le jour où les
 * dépendances se multiplient, c'est ici que le remplacement se joue.
 */
class ConteneurApp(private val contexte: Context) {

    private val base: FrigoProDatabase by lazy { FrigoProDatabase.creer(contexte) }

    val interventions: InterventionRepository by lazy { InterventionRepository(base.interventionDao()) }

    val clients: ClientRepository by lazy { ClientRepository(base.clientDao()) }

    val typesIntervention: TypeInterventionRepository by lazy {
        TypeInterventionRepository(base.typeInterventionDao())
    }

    private val stockagePhotos: StockagePhotos by lazy { StockagePhotos(contexte.applicationContext) }

    val equipements: EquipementRepository by lazy {
        EquipementRepository(base.equipementDao(), stockagePhotos)
    }

    /** Ce qui s'est passé sur place : relevés, fluide, pièces, photos avant/après. */
    val suivi: SuiviRepository by lazy { SuiviRepository(base.suiviDao(), stockagePhotos) }

    val devis: DevisRepository by lazy { DevisRepository(base.devisDao()) }

    val parametres: ParametresRepository by lazy { ParametresRepository(base.parametresDao(), stockagePhotos) }

    val techniciens: TechnicienRepository by lazy { TechnicienRepository(base.technicienDao()) }

    /** Le catalogue de prestations, d'où se construisent les devis. */
    val prestations: PrestationRepository by lazy { PrestationRepository(base.prestationDao()) }

    /**
     * Le calcul d'itinéraire, pour la facturation du déplacement.
     *
     * La clé est lue dans les réglages **à chaque appel** — d'où la lambda plutôt
     * qu'une valeur : elle se saisit dans l'onglet Réglages, et un service qui
     * garderait l'ancienne obligerait à redémarrer l'application après l'avoir
     * corrigée. Sans clé, le service répond `PAS_DE_CLE` et l'écran renvoie à la
     * saisie à la main ; c'est la seule dépendance réseau de l'application.
     */
    val itineraires: ServiceItineraire by lazy {
        ItineraireGoogle(cle = { parametres.lire().cleItineraire })
    }

    /** Les fluides dont l'utilisateur a contrôlé la courbe de saturation. */
    val verificationsFluide: VerificationFluideRepository by lazy {
        VerificationFluideRepository(base.verificationFluideDao())
    }

    val sauvegardes: SauvegardeRepository by lazy {
        SauvegardeRepository(
            base.interventionDao(),
            base.clientDao(),
            base.typeInterventionDao(),
            base.equipementDao(),
            base.suiviDao(),
            base.devisDao(),
            base.parametresDao(),
            base.technicienDao(),
            base.prestationDao(),
            base.verificationFluideDao(),
        )
    }

    /**
     * Le stockage des images, dont la sauvegarde a besoin directement : elle
     * embarque des fichiers, que le dépôt ne connaît que par leur nom.
     */
    val photos: StockagePhotos get() = stockagePhotos

    /** Les PDF produits pour être envoyés, dans le cache : ils sont dérivés. */
    val documents: StockageDocuments by lazy { StockageDocuments(contexte.applicationContext) }

    val fichiers: FichiersExternes by lazy {
        FichiersExternes(contexte.applicationContext.contentResolver)
    }

    /** Les instruments appairés, nommés par le technicien (voir [InstrumentsConnus]). */
    val instrumentsConnus: InstrumentsConnus by lazy {
        InstrumentsConnus(PreferencesInstruments(contexte.applicationContext))
    }

    /**
     * Le Bluetooth des instruments. Un seul pour toute l'application : une sonde
     * ne se connecte qu'à un client à la fois, et deux gestionnaires se la
     * disputeraient.
     */
    val instruments: GestionnaireInstruments by lazy {
        GestionnaireInstruments(contexte.applicationContext, instrumentsConnus)
    }
}

package com.frigopro.app

import android.content.Context
import com.frigopro.app.data.InstallationApk
import com.frigopro.app.data.MiseAJourEnLigne
import com.frigopro.app.data.ClientRepository
import com.frigopro.app.data.DevisRepository
import com.frigopro.app.data.EquipementRepository
import com.frigopro.app.data.FactureRepository
import com.frigopro.app.data.MaintenanceRepository
import com.frigopro.app.data.FichiersExternes
import com.frigopro.app.data.FrigoProDatabase
import com.frigopro.app.data.InterventionRepository
import com.frigopro.app.data.ItineraireRelais
import com.frigopro.app.data.LecteurDevis
import com.frigopro.app.data.LecteurTarif
import com.frigopro.app.data.ScansDevis
import com.frigopro.app.data.StockageScans
import com.frigopro.app.data.MaterielRepository
import com.frigopro.app.data.MesuresRepository
import com.frigopro.app.data.MeteoEnLigne
import com.frigopro.app.data.Localisation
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

    val clients: ClientRepository by lazy { ClientRepository(base.clientDao(), photos) }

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

    /** Les factures : ce que le client doit, et depuis quand. */
    val factures: FactureRepository by lazy { FactureRepository(base.factureDao()) }

    val parametres: ParametresRepository by lazy { ParametresRepository(base.parametresDao(), stockagePhotos) }

    val techniciens: TechnicienRepository by lazy { TechnicienRepository(base.technicienDao()) }

    /** Le catalogue de prestations, d'où se construisent les devis. */
    val prestations: PrestationRepository by lazy { PrestationRepository(base.prestationDao()) }

    /** Le magasin : fournisseurs, articles, et les stocks de l'atelier et du camion. */
    val materiel: MaterielRepository by lazy { MaterielRepository(base.materielDao()) }

    /** La lecture des devis fournisseurs, sur l'appareil. */
    val lecteurDevis: LecteurTarif by lazy { LecteurDevis(contexte.applicationContext) }

    /** Les pages de devis photographiées, effacées sitôt lues. */
    val scansDevis: ScansDevis by lazy { StockageScans(contexte.applicationContext) }

    /**
     * Le calcul d'itinéraire, pour la facturation du déplacement.
     *
     * Il passe par le **relais** du projet, qui tient la clé du service de
     * cartographie : l'utilisateur n'a donc rien à installer ni à saisir. C'est
     * la seule dépendance réseau de l'application, et le relais est le seul hôte
     * qu'elle contacte.
     */
    val itineraires: ServiceItineraire by lazy { ItineraireRelais() }

    /**
     * Les mesures gardées avec leur lieu et la météo extérieure. Le second
     * usage du réseau après l'itinéraire, et le seul qui parte vers un service
     * public plutôt que vers le relais : il n'y a pas de clé à cacher.
     */
    val mesures: MesuresRepository by lazy { MesuresRepository(base.mesureEnregistreeDao(), MeteoEnLigne()) }

    /**
     * La mise à jour par l'application elle-même : la dernière Release GitHub,
     * et l'installateur du système. Le troisième usage du réseau, et le seul
     * qui n'envoie rien.
     */
    val miseAJour: MiseAJourEnLigne by lazy { MiseAJourEnLigne() }

    val installationApk: InstallationApk by lazy { InstallationApk(contexte.applicationContext) }

    /** La position du téléphone, au moment d'enregistrer une mesure et à aucun autre. */
    val localisation: Localisation by lazy { Localisation(contexte.applicationContext) }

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
            base.factureDao(),
            base.materielDao(),
            base.maintenanceDao(),
            base.mesureEnregistreeDao(),
        )
    }

    /**
     * Le plan de maintenance préventive : les gammes, leurs affectations, et le
     * journal des visites. Voir `Maintenance.kt`.
     */
    val maintenance: MaintenanceRepository by lazy {
        MaintenanceRepository(base.maintenanceDao())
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

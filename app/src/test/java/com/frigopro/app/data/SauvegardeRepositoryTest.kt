package com.frigopro.app.data

import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime

/**
 * La sauvegarde est le seul filet contre un téléphone perdu : ce qui en sort
 * doit y rentrer à l'identique, et un fichier douteux ne doit rien abîmer.
 */
class SauvegardeRepositoryTest {

    private val daoInterventions = FauxInterventionDao()
    private val daoClients = FauxClientDao()
    private val daoTypes = FauxTypeInterventionDao(daoInterventions)
    private val daoEquipements = FauxEquipementDao(daoInterventions)
    private val daoSuivi = FauxSuiviDao(daoInterventions)
    private val daoDevis = FauxDevisDao()
    private val daoParametres = FauxParametresDao()
    private val daoTechniciens = FauxTechnicienDao(daoInterventions)
    private val daoPrestations = FauxPrestationDao()
    private val daoVerifications = FauxVerificationFluideDao()
    private val daoFactures = FauxFactureDao()
    private val daoMateriel = FauxMaterielDao()
    private val daoMaintenance = FauxMaintenanceDao()
    private val daoMesures = FauxMesureEnregistreeDao()
    private val repository =
        SauvegardeRepository(
            daoInterventions,
            daoClients,
            daoTypes,
            daoEquipements,
            daoSuivi,
            daoDevis,
            daoParametres,
            daoTechniciens,
            daoPrestations,
            daoVerifications,
            daoFactures,
            daoMateriel,
            daoMaintenance,
            daoMesures,
        )

    /**
     * Une mesure enregistrée revient entière — postes, lieu, météo et session :
     * rien ne la retrouve, la météo de ce matin-là ne se redemande pas.
     */
    @Test
    fun `une mesure et sa meteo font l'aller-retour sans perte`() = runTest {
        daoMesures.enregistrer(MESURE)

        val contenu = repository.exporter().contenu
        val accueil = FauxMesureEnregistreeDao()
        val interventions = FauxInterventionDao()
        SauvegardeRepository(
            interventions,
            FauxClientDao(),
            FauxTypeInterventionDao(interventions),
            FauxEquipementDao(interventions),
            FauxSuiviDao(),
            FauxDevisDao(),
            FauxParametresDao(),
            FauxTechnicienDao(interventions),
            FauxPrestationDao(),
            FauxVerificationFluideDao(),
            FauxFactureDao(),
            FauxMaterielDao(),
            FauxMaintenanceDao(),
            accueil,
        ).restaurer(contenu)

        assertEquals(MESURE, accueil.contenu.single())
    }

    @Test
    fun `une origine de lieu inconnue fait refuser le fichier`() = runTest {
        daoMesures.enregistrer(MESURE)
        val contenu = repository.exporter().contenu.replace("\"TELEPHONE\"", "\"SATELLITE\"")
        val accueil = FauxMesureEnregistreeDao()
        val interventions = FauxInterventionDao()
        val resultat = SauvegardeRepository(
            interventions,
            FauxClientDao(),
            FauxTypeInterventionDao(interventions),
            FauxEquipementDao(interventions),
            FauxSuiviDao(),
            FauxDevisDao(),
            FauxParametresDao(),
            FauxTechnicienDao(interventions),
            FauxPrestationDao(),
            FauxVerificationFluideDao(),
            FauxFactureDao(),
            FauxMaterielDao(),
            FauxMaintenanceDao(),
            accueil,
        ).restaurer(contenu)

        assertEquals(ResultatRestauration.Illisible, resultat)
        assertTrue("rien n'est écrit d'un fichier refusé", accueil.contenu.isEmpty())
    }

    /**
     * Le plan de maintenance fait l'aller-retour entier, journal compris.
     *
     * Il part dans l'archive pour la raison qui y a fait entrer les paliers
     * dégressifs et les seuils du magasin — ce n'est pas une donnée qu'on
     * retrouve —, et le journal pour une raison plus forte : c'est la preuve
     * qu'une maintenance contractuelle a été faite. Perdre une gamme coûte une
     * saisie ; perdre le journal coûte la pièce qu'un contrôle réclamera.
     */
    @Test
    fun `le plan de maintenance fait l'aller-retour sans perte`() = runTest {
        daoMaintenance.enregistrerGamme(GAMME)
        daoMaintenance.enregistrerPoint(POINT_GAMME)
        daoMaintenance.enregistrerAffectation(AFFECTATION)
        daoMaintenance.enregistrerReleve(VISITE)

        val contenu = repository.exporter().contenu
        val neuf = FauxMaintenanceDao()
        val accueil = SauvegardeRepository(
            FauxInterventionDao(),
            FauxClientDao(),
            FauxTypeInterventionDao(),
            FauxEquipementDao(),
            FauxSuiviDao(),
            FauxDevisDao(),
            FauxParametresDao(),
            FauxTechnicienDao(),
            FauxPrestationDao(),
            FauxVerificationFluideDao(),
            FauxFactureDao(),
            FauxMaterielDao(),
            neuf,
            FauxMesureEnregistreeDao(),
        )
        accueil.restaurer(contenu)

        assertEquals(listOf(GAMME), neuf.gammes)
        assertEquals(listOf(POINT_GAMME), neuf.points)
        assertEquals(listOf(AFFECTATION), neuf.affectations)
        assertEquals(listOf(VISITE), neuf.releves)
    }

    /**
     * Une périodicité qu'on ne sait pas lire fait refuser **le fichier entier**,
     * avant toute écriture. Même règle qu'un statut d'intervention inconnu : une
     * périodicité est une valeur fixe de l'application, et un plan dont une
     * cadence manquerait réclamerait des visites à la mauvaise date.
     */
    @Test
    fun `une periodicite inconnue fait refuser l'archive`() = runTest {
        daoMaintenance.enregistrerGamme(GAMME)
        val contenu = repository.exporter().contenu
            .replace("\"MENSUEL\"", "\"TOUS_LES_TROIS_JEUDIS\"")

        val resultat = vierge().restaurer(contenu)

        assertEquals(ResultatRestauration.Illisible, resultat)
    }

    @Test
    fun `ce qui est exporte revient identique`() = runTest {
        daoClients.enregistrer(CLIENT)
        daoInterventions.enregistrer(INTERVENTION)
        daoTypes.enregistrer(TYPE)
        daoEquipements.enregistrer(EQUIPEMENT)
        daoEquipements.enregistrerPhoto(PHOTO)

        val export = repository.exporter()
        val resultat = vierge().restaurer(export.contenu)

        assertEquals(
            ResultatRestauration.Reussie(
                types = 1,
                clients = 1,
                equipements = 1,
                photos = 1,
                interventions = 1,
            ),
            resultat,
        )
    }

    /**
     * L'horodatage ne doit pas être réécrit à la restauration : c'est lui qui
     * départagera un jour deux versions concurrentes d'une même ligne.
     */
    @Test
    fun `la restauration conserve les valeurs, horodatage compris`() = runTest {
        daoClients.enregistrer(CLIENT)
        daoInterventions.enregistrer(INTERVENTION)
        val contenu = repository.exporter().contenu

        val autreInterventions = FauxInterventionDao()
        val autreClients = FauxClientDao()
        val autreTypes = FauxTypeInterventionDao(autreInterventions)
        SauvegardeRepository(
            autreInterventions,
            autreClients,
            autreTypes,
            FauxEquipementDao(autreInterventions),
            FauxSuiviDao(),
            FauxDevisDao(),
            FauxParametresDao(),
            FauxTechnicienDao(autreInterventions),
            FauxPrestationDao(),
            FauxVerificationFluideDao(),
            FauxFactureDao(),
            FauxMaterielDao(),
            FauxMaintenanceDao(),
            FauxMesureEnregistreeDao(),
        ).restaurer(contenu)

        assertEquals(CLIENT, autreClients.contenu.single())
        assertEquals(INTERVENTION, autreInterventions.contenu.single())
    }

    /**
     * Le parc et les photos suivent la même règle : ce qui sort doit rentrer à
     * l'identique, `priseLe` comprise, puisque c'est elle qui donne l'ordre
     * d'affichage.
     */
    @Test
    fun `le parc et ses photos reviennent identiques`() = runTest {
        daoEquipements.enregistrer(EQUIPEMENT)
        daoEquipements.enregistrerPhoto(PHOTO)
        val contenu = repository.exporter().contenu

        val autreInterventions = FauxInterventionDao()
        val autreEquipements = FauxEquipementDao(autreInterventions)
        SauvegardeRepository(
            autreInterventions,
            FauxClientDao(),
            FauxTypeInterventionDao(autreInterventions),
            autreEquipements,
            FauxSuiviDao(),
            FauxDevisDao(),
            FauxParametresDao(),
            FauxTechnicienDao(autreInterventions),
            FauxPrestationDao(),
            FauxVerificationFluideDao(),
            FauxFactureDao(),
            FauxMaterielDao(),
            FauxMaintenanceDao(),
            FauxMesureEnregistreeDao(),
        ).restaurer(contenu)

        assertEquals(EQUIPEMENT, autreEquipements.contenu.single())
        assertEquals(PHOTO, autreEquipements.contenuPhotos.single())
    }

    /**
     * L'export nomme les fichiers à joindre à l'archive, et seulement ceux que
     * la base connaît : une image orpheline n'a pas à grossir la sauvegarde.
     */
    @Test
    fun `l'export nomme les fichiers des photos`() = runTest {
        daoEquipements.enregistrer(EQUIPEMENT)
        daoEquipements.enregistrerPhoto(PHOTO)
        daoEquipements.enregistrerPhoto(PHOTO.copy(id = "ph-2", fichier = "coin.jpg"))

        val export = repository.exporter()

        assertEquals(listOf("plaque.jpg", "coin.jpg"), export.fichiersPhotos)
    }

    /**
     * La catégorie est une valeur fixe de l'application, comme le statut : une
     * valeur inconnue fait refuser le fichier entier.
     */
    @Test
    fun `une categorie de photo inconnue fait refuser tout le fichier`() = runTest {
        daoEquipements.enregistrer(EQUIPEMENT)
        daoEquipements.enregistrerPhoto(PHOTO)
        val contenu = repository.exporter().contenu.replace("PLAQUE", "AUTRE_CHOSE")

        val interventions = FauxInterventionDao()
        val equipements = FauxEquipementDao(interventions)
        val resultat = SauvegardeRepository(
            interventions,
            FauxClientDao(),
            FauxTypeInterventionDao(interventions),
            equipements,
            FauxSuiviDao(),
            FauxDevisDao(),
            FauxParametresDao(),
            FauxTechnicienDao(interventions),
            FauxPrestationDao(),
            FauxVerificationFluideDao(),
            FauxFactureDao(),
            FauxMaterielDao(),
            FauxMaintenanceDao(),
            FauxMesureEnregistreeDao(),
        ).restaurer(contenu)

        assertEquals(ResultatRestauration.Illisible, resultat)
        assertTrue("rien ne doit être écrit avant la vérification", equipements.contenu.isEmpty())
    }

    /**
     * Une archive bricolée pourrait nommer une photo `../databases/frigopro.db`
     * pour faire écrire ailleurs que dans le dossier des images. Un nom qui n'en
     * est pas un fait refuser le fichier, avant toute écriture.
     */
    @Test
    fun `un nom de fichier qui n'en est pas un fait refuser le fichier`() = runTest {
        val contenu = """
            {
              "format": 3,
              "exporteeLe": "2026-09-10T10:00:00Z",
              "photos": [
                {
                  "id": "ph-1", "equipementId": "eq-1", "categorie": "PLAQUE",
                  "fichier": "../databases/frigopro.db", "priseLe": 0
                }
              ]
            }
        """.trimIndent()

        val resultat = repository.restaurer(contenu)

        assertEquals(ResultatRestauration.Illisible, resultat)
        assertTrue(daoEquipements.contenuPhotos.isEmpty())
    }

    /**
     * Une sauvegarde faite avant le parc reste restaurable : elle n'en parle
     * pas, et l'absence de machines n'est pas une anomalie.
     */
    @Test
    fun `une sauvegarde du format 2 se restaure sans parc`() = runTest {
        val contenu = """
            {
              "format": 2,
              "exporteeLe": "2026-09-09T08:00:00Z",
              "interventions": [
                {
                  "id": "id-1", "date": "2026-09-10", "heure": "08:30",
                  "client": "Boucherie Lemoine", "ville": "Rouen",
                  "typeLibelle": "Fuite de fluide", "statut": "A_FAIRE"
                }
              ]
            }
        """.trimIndent()

        val resultat = repository.restaurer(contenu)

        assertEquals(
            ResultatRestauration.Reussie(
                types = 0,
                clients = 0,
                equipements = 0,
                photos = 0,
                interventions = 1,
            ),
            resultat,
        )
        val restauree = daoInterventions.contenu.single()
        assertNull("le parc n'existait pas", restauree.equipementId)
        assertEquals("", restauree.equipementNom)
        assertEquals(
            "« à faire » est devenu « planifié » : le mot a changé, pas l'état",
            StatutIntervention.PLANIFIEE,
            restauree.statut,
        )
    }

    /**
     * Le piège que ce test garde fermé : un statut inconnu fait refuser le
     * fichier entier, à dessein. Le jour où `A_FAIRE` est devenu `PLANIFIEE`,
     * oublier la correspondance aurait rendu illisibles **toutes** les
     * sauvegardes déjà faites — et on ne s'en apercevrait qu'au moment où
     * quelqu'un essaie de restaurer, c'est-à-dire au pire moment.
     */
    @Test
    fun `un statut retire depuis reste lisible`() = runTest {
        val contenu = """
            {
              "format": 4,
              "exporteeLe": "2026-09-09T08:00:00Z",
              "interventions": [
                {
                  "id": "id-1", "date": "2026-09-10", "heure": "08:30",
                  "client": "Boucherie Lemoine", "ville": "Rouen",
                  "typeLibelle": "Fuite de fluide", "statut": "A_FAIRE"
                }
              ]
            }
        """.trimIndent()

        val resultat = repository.restaurer(contenu)

        assertTrue(
            "une sauvegarde d'avant le renommage doit se restaurer, pas être refusée",
            resultat is ResultatRestauration.Reussie,
        )
        assertEquals(StatutIntervention.PLANIFIEE, daoInterventions.contenu.single().statut)
    }

    /**
     * Et l'inverse doit rester vrai : un statut qui n'a jamais existé trahit un
     * fichier abîmé, et le refus est la bonne réponse.
     */
    @Test
    fun `un statut qui n'a jamais existe fait refuser le fichier`() = runTest {
        val contenu = """
            {
              "format": 4,
              "exporteeLe": "2026-09-09T08:00:00Z",
              "interventions": [
                {
                  "id": "id-1", "date": "2026-09-10", "heure": "08:30",
                  "client": "Boucherie Lemoine", "ville": "Rouen",
                  "typeLibelle": "Fuite de fluide", "statut": "PEUT_ETRE"
                }
              ]
            }
        """.trimIndent()

        assertEquals(ResultatRestauration.Illisible, repository.restaurer(contenu))
        assertTrue("rien n'est écrit avant la validation", daoInterventions.contenu.isEmpty())
    }

    /** Restaurer deux fois la même sauvegarde ne doit pas tout dédoubler. */
    @Test
    fun `restaurer deux fois ne cree pas de doublon`() = runTest {
        daoClients.enregistrer(CLIENT)
        daoInterventions.enregistrer(INTERVENTION)
        val contenu = repository.exporter().contenu

        repository.restaurer(contenu)
        repository.restaurer(contenu)

        assertEquals(1, daoClients.contenu.size)
        assertEquals(1, daoInterventions.contenu.size)
    }

    /** Une restauration fusionne : elle n'efface pas ce qu'elle ne contient pas. */
    @Test
    fun `la restauration n'efface pas les lignes absentes du fichier`() = runTest {
        daoInterventions.enregistrer(INTERVENTION)
        val contenu = repository.exporter().contenu
        val ailleurs = INTERVENTION.copy(id = "id-2", client = "Saisie depuis")
        daoInterventions.enregistrer(ailleurs)

        repository.restaurer(contenu)

        assertEquals(setOf("id-1", "id-2"), daoInterventions.contenu.map { it.id }.toSet())
    }

    @Test
    fun `un fichier qui n'est pas du JSON est refuse`() = runTest {
        val resultat = repository.restaurer("ceci n'est pas une sauvegarde")

        assertEquals(ResultatRestauration.Illisible, resultat)
        assertTrue(daoInterventions.contenu.isEmpty())
    }

    @Test
    fun `un fichier ecrit par une version plus recente est refuse`() = runTest {
        val contenu = """{"format":${FORMAT_COURANT + 1},"exporteeLe":"2026-09-10T10:00:00Z"}"""

        val resultat = repository.restaurer(contenu)

        assertEquals(ResultatRestauration.TropRecente(FORMAT_COURANT + 1), resultat)
    }

    /**
     * Un statut inconnu fait rejeter le fichier **en entier** : une tournée
     * restaurée à moitié serait pire qu'une restauration refusée.
     */
    @Test
    fun `une valeur inconnue fait refuser tout le fichier`() = runTest {
        daoClients.enregistrer(CLIENT)
        daoInterventions.enregistrer(INTERVENTION)
        val contenu = repository.exporter().contenu.replace("EN_COURS", "STATUT_INVENTE")

        val viergeInterventions = FauxInterventionDao()
        val viergeClients = FauxClientDao()
        val viergeTypes = FauxTypeInterventionDao(viergeInterventions)
        val viergeEquipements = FauxEquipementDao(viergeInterventions)
        val resultat = SauvegardeRepository(
            viergeInterventions,
            viergeClients,
            viergeTypes,
            viergeEquipements,
            FauxSuiviDao(),
            FauxDevisDao(),
            FauxParametresDao(),
            FauxTechnicienDao(viergeInterventions),
            FauxPrestationDao(),
            FauxVerificationFluideDao(),
            FauxFactureDao(),
            FauxMaterielDao(),
            FauxMaintenanceDao(),
            FauxMesureEnregistreeDao(),
        ).restaurer(contenu)

        assertEquals(ResultatRestauration.Illisible, resultat)
        assertTrue("rien ne doit être écrit avant la vérification", viergeClients.contenu.isEmpty())
        assertTrue(viergeInterventions.contenu.isEmpty())
        assertTrue(viergeTypes.contenu.isEmpty())
    }

    /**
     * L'intitulé du type est libre : une valeur qu'aucune liste ne contient ne
     * rend pas le fichier illisible, contrairement au statut.
     */
    @Test
    fun `un intitule de type inconnu passe tel quel`() = runTest {
        daoInterventions.enregistrer(INTERVENTION.copy(typeId = null, typeLibelle = "Carotte"))

        val resultat = vierge().restaurer(repository.exporter().contenu)

        assertEquals(
            ResultatRestauration.Reussie(
                types = 0,
                clients = 0,
                equipements = 0,
                photos = 0,
                interventions = 1,
            ),
            resultat,
        )
    }

    @Test
    fun `la liste des types fait partie de la sauvegarde`() = runTest {
        daoTypes.enregistrer(TYPE)
        daoTypes.enregistrer(TYPE.copy(id = "t2", libelle = "Entretien annuel"))

        val export = repository.exporter()
        val autreInterventions = FauxInterventionDao()
        val autreTypes = FauxTypeInterventionDao(autreInterventions)
        SauvegardeRepository(
            autreInterventions,
            FauxClientDao(),
            autreTypes,
            FauxEquipementDao(autreInterventions),
            FauxSuiviDao(),
            FauxDevisDao(),
            FauxParametresDao(),
            FauxTechnicienDao(autreInterventions),
            FauxPrestationDao(),
            FauxVerificationFluideDao(),
            FauxFactureDao(),
            FauxMaterielDao(),
            FauxMaintenanceDao(),
            FauxMesureEnregistreeDao(),
        ).restaurer(export.contenu)

        assertEquals(2, export.types)
        assertEquals(setOf("Fuite de fluide", "Entretien annuel"), autreTypes.contenu.map { it.libelle }.toSet())
    }

    /**
     * Le plus important des cas de compatibilité : une sauvegarde faite avant
     * que les types deviennent modifiables doit rester restaurable, et retrouver
     * l'intitulé français que l'application affichait alors.
     */
    @Test
    fun `une sauvegarde du format 1 se restaure avec l'intitule d'alors`() = runTest {
        val contenu = """
            {
              "format": 1,
              "exporteeLe": "2026-09-09T08:00:00Z",
              "interventions": [
                {
                  "id": "id-1", "date": "2026-09-10", "heure": "08:30",
                  "client": "Boucherie Lemoine", "ville": "Rouen",
                  "typePanne": "ENTRETIEN", "statut": "A_FAIRE"
                }
              ]
            }
        """.trimIndent()

        val resultat = repository.restaurer(contenu)

        assertEquals(
            ResultatRestauration.Reussie(
                types = 0,
                clients = 0,
                equipements = 0,
                photos = 0,
                interventions = 1,
            ),
            resultat,
        )
        val restauree = daoInterventions.contenu.single()
        assertEquals("Entretien préventif", restauree.typeLibelle)
        assertNull("le format 1 ne connaissait pas de liste", restauree.typeId)
    }

    /** Une valeur fixe que l'application n'a jamais connue vaut mieux qu'un vide. */
    @Test
    fun `un type inconnu du format 1 est recopie tel quel`() = runTest {
        val contenu = """
            {
              "format": 1,
              "exporteeLe": "2026-09-09T08:00:00Z",
              "interventions": [
                {
                  "id": "id-1", "date": "2026-09-10", "heure": "08:30",
                  "client": "Boucherie Lemoine", "ville": "Rouen",
                  "typePanne": "AUTRE_CHOSE", "statut": "A_FAIRE"
                }
              ]
            }
        """.trimIndent()

        repository.restaurer(contenu)

        assertEquals("AUTRE_CHOSE", daoInterventions.contenu.single().typeLibelle)
    }

    @Test
    fun `l'export annonce ce qu'il contient`() = runTest {
        daoTypes.enregistrer(TYPE)
        daoClients.enregistrer(CLIENT)
        daoInterventions.enregistrer(INTERVENTION)
        daoInterventions.enregistrer(INTERVENTION.copy(id = "id-2"))

        val export = repository.exporter()

        assertEquals(1, export.types)
        assertEquals(1, export.clients)
        assertEquals(0, export.equipements)
        assertEquals(2, export.interventions)
    }

    /** Un dépôt dont toutes les tables sont vides, pour restaurer à froid. */
    /**
     * Le déplacement facturé fait l'aller-retour du fichier, chiffres et origine
     * compris : c'est *ce* montant-là qui est parti chez le client, et un
     * itinéraire ne se recalcule pas à l'identique six mois plus tard.
     */
    @Test
    fun `un deplacement facture revient identique`() = runTest {
        daoDevis.enregistrer(DEVIS_AVEC_TRAJET)
        daoDevis.enregistrerTrajet(TRAJET)

        val export = repository.exporter()
        val cible = Cible()
        cible.depot.restaurer(export.contenu)

        val revenu = cible.devis.contenuTrajets.single()
        assertEquals(TRAJET, revenu)
        assertEquals("le calcul reste daté", TRAJET.calculeLe, revenu.calculeLe)
        assertEquals(OrigineTrajet.CALCULE, revenu.origine)
    }

    /**
     * Le tarif revient, la clé non : voir [FORMAT_COURANT]. Et surtout, restaurer
     * **n'efface pas** la clé déjà saisie sur le téléphone — sinon une
     * restauration couperait le calcul d'itinéraire sans rien dire.
     */
    @Test
    fun `le tarif de deplacement revient entier`() = runTest {
        daoParametres.enregistrer(
            Parametres(
                modeDeplacement = ModeDeplacement.KM_ET_HEURE,
                prixKm = 0.45,
                prixHeureTrajet = 35.0,
                minimumDeplacement = 25.0,
                adresseDepart = "12 rue des Lilas, Lyon",
            ),
        )

        val export = repository.exporter()
        val cible = Cible()
        cible.depot.restaurer(export.contenu)

        val reglages = cible.parametres.contenu!!
        assertEquals(ModeDeplacement.KM_ET_HEURE, reglages.modeDeplacement)
        assertEquals(0.45, reglages.prixKm, 0.001)
        assertEquals(35.0, reglages.prixHeureTrajet, 0.001)
        assertEquals(25.0, reglages.minimumDeplacement, 0.001)
        assertEquals("12 rue des Lilas, Lyon", reglages.adresseDepart)
    }

    /**
     * Plus aucune sauvegarde ne transporte de secret. La version précédente
     * excluait une clé d'API du fichier ; celle-ci n'en a plus du tout, la clé
     * vivant dans le relais. Le test reste, pour que la propriété ne se reperde
     * pas le jour où un champ de ce genre reviendrait.
     *
     * **Il cherche un nom de champ, et non une sous-chaîne**, et il a fallu s'y
     * reprendre : la première version balayait le fichier entier à la recherche
     * de « cle », ce qui a fini par mordre le jour où le magasin a ajouté une
     * liste `articles` — qui contient les trois lettres. Un test qui échoue sur
     * un mot français ordinaire ne survit pas longtemps : il finit désactivé, et
     * la propriété qu'il gardait avec lui. Il découpe donc les noms de champ en
     * mots et compare mot à mot, ce qui attrape toujours `cleApi` ou
     * `tokenItineraire` sans se déclencher sur `articles`.
     *
     * Les mots sans ambiguïté — `token`, `secret` — restent cherchés **partout**,
     * valeurs comprises : un secret rangé sous un nom de champ anodin ne se
     * repère qu'ainsi.
     */
    @Test
    fun `le fichier ne transporte aucun secret`() = runTest {
        daoParametres.enregistrer(Parametres(technicien = "Anthony Ouvrard", prixKm = 0.45))

        val contenu = repository.exporter().contenu

        val nomsDeChamp = Regex("\"([A-Za-z0-9_]+)\"\\s*:").findAll(contenu)
            .map { it.groupValues[1] }
            .toSet()
        val motsSuspects = listOf("cle", "clé", "key", "apikey", "api", "token", "secret", "motdepasse")
        nomsDeChamp.forEach { champ ->
            // « cleApi » et « api_key » se découpent tous deux en mots ; le nom
            // entier est comparé aussi, pour un champ qui serait juste « cle ».
            val mots = champ.split(Regex("(?=[A-Z])|_")).map { it.lowercase() }.filter { it.isNotBlank() }
            (mots + champ.lowercase()).forEach { mot ->
                assertTrue(
                    "le champ « $champ » porte le mot « $mot » : un secret ne doit " +
                        "jamais entrer dans une sauvegarde",
                    mot !in motsSuspects,
                )
            }
        }

        listOf("token", "secret").forEach { suspect ->
            assertTrue(
                "le fichier ne devrait nulle part contenir « $suspect »",
                !contenu.contains(suspect, ignoreCase = true),
            )
        }
    }

    /** Un mode de facturation inconnu fait refuser le fichier entier. */
    @Test
    fun `un mode de deplacement inconnu fait refuser le fichier`() = runTest {
        val douteux = """
            {"format": 7, "exporteeLe": "2026-09-12T10:00:00Z",
             "parametres": {"modeDeplacement": "AU_PIFOMETRE"}}
        """.trimIndent()

        assertEquals(ResultatRestauration.Illisible, vierge().restaurer(douteux))
    }

    /** Une origine de trajet inconnue, de même. */
    @Test
    fun `une origine de trajet inconnue fait refuser le fichier`() = runTest {
        val douteux = """
            {"format": 7, "exporteeLe": "2026-09-12T10:00:00Z",
             "trajets": [{"id": "t-1", "devisId": "d-1", "origine": "DEVINE"}]}
        """.trimIndent()

        assertEquals(ResultatRestauration.Illisible, vierge().restaurer(douteux))
    }

    /**
     * Un téléphone d'arrivée, avec de quoi regarder ce qui y a été écrit.
     *
     * [vierge] rend le dépôt seul, ce qui suffit à la plupart des cas ; ici il
     * faut aussi inspecter les faux DAO d'arrivée, et surtout pouvoir y poser un
     * réglage **avant** la restauration — c'est tout l'objet du test sur la clé.
     */
    private class Cible {
        val interventions = FauxInterventionDao()
        val devis = FauxDevisDao()
        val parametres = FauxParametresDao()
        val depot = SauvegardeRepository(
            interventions,
            FauxClientDao(),
            FauxTypeInterventionDao(interventions),
            FauxEquipementDao(interventions),
            FauxSuiviDao(),
            devis,
            parametres,
            FauxTechnicienDao(interventions),
            FauxPrestationDao(),
            FauxVerificationFluideDao(),
            FauxFactureDao(),
            FauxMaterielDao(),
            FauxMaintenanceDao(),
            FauxMesureEnregistreeDao(),
        )
    }

    private fun vierge(): SauvegardeRepository {
        val interventions = FauxInterventionDao()
        return SauvegardeRepository(
            interventions,
            FauxClientDao(),
            FauxTypeInterventionDao(interventions),
            FauxEquipementDao(interventions),
            FauxSuiviDao(),
            FauxDevisDao(),
            FauxParametresDao(),
            FauxTechnicienDao(interventions),
            FauxPrestationDao(),
            FauxVerificationFluideDao(),
            FauxFactureDao(),
            FauxMaterielDao(),
            FauxMaintenanceDao(),
            FauxMesureEnregistreeDao(),
        )
    }

    private companion object {

        val MESURE = MesureEnregistree(
            id = "mes-1",
            prisLe = Instant.parse("2026-07-03T13:42:10Z"),
            fluide = "R32",
            mode = "Froid",
            application = "Climatisation",
            detendeur = "Électronique",
            bpBar = 9.4,
            hpBar = 27.1,
            aspirationC = 14.2,
            liquideC = 38.0,
            exterieurC = 34.5,
            evaporationC = 8.1,
            condensationC = 44.3,
            surchauffeK = 6.1,
            sousRefroidissementK = 6.3,
            saisiesManuelles = "EXTERIEUR",
            interventionId = "int-1",
            interventionLibelle = "14:00 · Boulangerie Péan",
            clientNom = "Boulangerie Péan",
            latitude = 45.7578,
            longitude = 4.832,
            lieu = "",
            origineLieu = OrigineLieu.TELEPHONE,
            meteoTemperatureC = 33.0,
            meteoHumiditePourcent = 38.0,
            meteoPressionMerHpa = 1014.2,
            meteoVentMs = 3.1,
            meteoSymbole = "clearsky_day",
            meteoValableLe = Instant.parse("2026-07-03T14:00:00Z"),
            meteoSource = Meteo.SOURCE,
            serie = serieEnTexte(listOf(PointSerie(0.0, bp = 9.3), PointSerie(5.0, bp = 9.4))),
            modifieLe = Instant.ofEpochMilli(42),
        )

        val FACTURE_EMISE = Facture(
            id = "fac-1",
            numero = "FAC-2026-0042",
            clientId = "cl-1",
            clientNom = "Boucherie Lemoine",
            objet = "Fuite de fluide",
            statut = StatutFacture.EMISE,
            emiseLe = LocalDate.of(2026, 3, 12),
            echeanceLe = LocalDate.of(2026, 4, 11),
            modifieLe = Instant.ofEpochMilli(1_757_500_000_000),
        )

        val AVOIR = Facture(
            id = "av-1",
            numero = "AV-2026-0001",
            clientId = "cl-1",
            clientNom = "Boucherie Lemoine",
            objet = "Fuite de fluide",
            statut = StatutFacture.EMISE,
            emiseLe = LocalDate.of(2026, 3, 20),
            nature = NatureFacture.AVOIR,
            factureOrigineId = "fac-1",
            factureOrigineNumero = "FAC-2026-0042",
            factureOrigineEmiseLe = LocalDate.of(2026, 3, 12),
            modifieLe = Instant.ofEpochMilli(1_757_500_000_000),
        )

        val LIGNE_FACTURE = LigneFacture(
            id = "lf-1",
            factureId = "fac-1",
            designation = "Main-d'œuvre",
            quantite = 2.0,
            unite = "h",
            prixUnitaire = 60.0,
        )

        val GAMME = GammeMaintenance(
            id = "g-1",
            libelle = "Visite mensuelle groupe froid",
            periodicite = Periodicite.MENSUEL,
            rang = 1,
            modifieLe = Instant.ofEpochMilli(18),
        )

        val POINT_GAMME = PointGamme(
            id = "pg-1",
            gammeId = "g-1",
            libelle = "Nettoyer le condenseur",
            rang = 0,
            modifieLe = Instant.ofEpochMilli(18),
        )

        val AFFECTATION = AffectationGamme(
            id = "ag-1",
            equipementId = "eq-1",
            gammeId = "g-1",
            depuisLe = LocalDate.of(2026, 6, 1),
            modifieLe = Instant.ofEpochMilli(18),
        )

        val VISITE = ReleveGamme(
            id = "rg-1",
            equipementId = "eq-1",
            equipementNom = "Centrale négatif",
            gammeId = "g-1",
            gammeLibelle = "Visite mensuelle groupe froid",
            periodicite = Periodicite.MENSUEL,
            faitLe = LocalDate.of(2026, 7, 2),
            technicienId = null,
            technicienNom = "Anthony O.",
            notes = "Condenseur encrassé, nettoyé",
            modifieLe = Instant.ofEpochMilli(18),
        )

        val CLIENT = Client(
            id = "cl-1",
            nom = "Boucherie Lemoine",
            ville = "Rouen",
            adresse = "12 rue des Carmes",
            telephone = "02 35 00 00 00",
            modifieLe = Instant.ofEpochMilli(1_757_500_000_000),
        )

        val TYPE = TypeIntervention(
            id = "t1",
            libelle = "Fuite de fluide",
            modifieLe = Instant.ofEpochMilli(1_757_500_000_000),
        )

        val EQUIPEMENT = Equipement(
            id = "eq-1",
            clientId = "cl-1",
            nom = "Vitrine salle 2",
            // La zone est posée ici plutôt que dans un test à elle : l'aller-retour
            // compare les deux `Equipement` par égalité de `data class`, si bien
            // qu'un champ oublié dans l'un des deux convertisseurs se voit sans
            // qu'on ait à le nommer. C'est ce qui a fait entrer la zone au format 15.
            zone = "Toiture",
            // Même raison pour le détecteur (format 16), et posé à `true` plutôt
            // qu'à son défaut : un champ oublié dans un convertisseur retomberait
            // sur `false`, et l'aller-retour passerait sans rien avoir éprouvé.
            detecteurFuite = true,
            modifieLe = Instant.ofEpochMilli(1_757_500_000_000),
        )

        val PHOTO = Photo(
            id = "ph-1",
            equipementId = "eq-1",
            categorie = CategoriePhoto.PLAQUE,
            fichier = "plaque.jpg",
            priseLe = Instant.ofEpochMilli(1_757_500_000_000),
        )

        val INTERVENTION = Intervention(
            id = "id-1",
            date = LocalDate.of(2026, 9, 10),
            heure = LocalTime.of(8, 30),
            client = "Boucherie Lemoine",
            ville = "Rouen",
            typeId = "t1",
            typeLibelle = "Fuite de fluide",
            clientId = "cl-1",
            equipementId = "eq-1",
            equipementNom = "Vitrine salle 2",
            statut = StatutIntervention.EN_COURS,
            notes = "Fuite au détendeur.",
            modifieLe = Instant.ofEpochMilli(1_757_500_000_000),
        )

        val DEVIS_AVEC_TRAJET = Devis(
            id = "dev-1",
            numero = "DEV-2609-004",
            clientId = "cl-1",
            clientNom = "Boucherie Lemoine",
            objet = "Remplacement compresseur",
            statut = StatutDevis.ENVOYE,
            creeLe = LocalDate.of(2026, 9, 11),
            modifieLe = Instant.ofEpochMilli(1_757_500_000_000),
        )

        val TRAJET = Trajet(
            id = "tr-1",
            devisId = "dev-1",
            depart = "12 rue des Lilas, Lyon",
            arrivee = "Boucherie Lemoine, Rouen",
            distanceKm = 24.87,
            dureeMinutes = 22,
            peages = 8.40,
            peagesConnus = true,
            allerRetour = true,
            origine = OrigineTrajet.CALCULE,
            calculeLe = Instant.ofEpochMilli(1_757_400_000_000),
            modifieLe = Instant.ofEpochMilli(1_757_500_000_000),
        )
    }

    /**
     * Un fichier d'avant le format 15 ne porte pas de zone, et son absence veut
     * dire ce qu'elle veut dire en base : le parc n'était pas rangé.
     *
     * Le test porte sur le convertisseur plutôt que sur un fichier entier,
     * parce que c'est là que la propriété vit : un champ **facultatif avec sa
     * valeur par défaut** est tout ce qui rend une sauvegarde ancienne relisible,
     * et c'est la seule chose à ne pas perdre en ajoutant un champ. Une zone est
     * du texte libre : elle ne fait jamais refuser le fichier, à la différence
     * d'un statut ou d'une périodicité.
     */
    /**
     * Une facture et son avoir font l'aller-retour, lien et référence compris.
     *
     * Sans l'avoir, une restauration referait apparaître **due** une facture
     * qu'on a soi-même créditée. La comparaison porte sur les `data class`
     * entières, si bien qu'un champ oublié dans l'un des deux convertisseurs se
     * voit sans qu'on ait à le nommer.
     */
    @Test
    fun `une facture et son avoir reviennent identiques`() = runTest {
        daoFactures.creer(FACTURE_EMISE, listOf(LIGNE_FACTURE))
        daoFactures.creer(AVOIR, listOf(LIGNE_FACTURE.copy(id = "lf-2", factureId = AVOIR.id)))
        val contenu = repository.exporter().contenu

        val arrivee = FauxFactureDao()
        val interventions = FauxInterventionDao()
        val depot = SauvegardeRepository(
            interventions,
            FauxClientDao(),
            FauxTypeInterventionDao(interventions),
            FauxEquipementDao(interventions),
            FauxSuiviDao(),
            FauxDevisDao(),
            FauxParametresDao(),
            FauxTechnicienDao(interventions),
            FauxPrestationDao(),
            FauxVerificationFluideDao(),
            arrivee,
            FauxMaterielDao(),
            FauxMaintenanceDao(),
            FauxMesureEnregistreeDao(),
        )
        depot.restaurer(contenu)

        assertEquals(FACTURE_EMISE, arrivee.parId(FACTURE_EMISE.id))
        assertEquals(AVOIR, arrivee.parId(AVOIR.id))
        assertEquals(2, arrivee.contenuLignes.size)
    }

    /**
     * Un fichier d'avant le format 17 ne connaît pas les avoirs : tout y est
     * facture, et c'est ce que son absence de nature doit vouloir dire.
     */
    @Test
    fun `une facture d'avant le format 17 se relit en facture`() {
        val ancienne = FactureSauvegarde(id = "fac-1", numero = "FAC-2026-0001", statut = "EMISE")

        val relue = ancienne.versFacture()!!

        assertEquals(NatureFacture.FACTURE, relue.nature)
        assertNull(relue.factureOrigineId)
        assertEquals("", relue.factureOrigineNumero)
    }

    /**
     * Une nature inconnue fait refuser le fichier, comme un statut : la deviner
     * ferait d'un avoir une facture à réclamer, ou l'inverse.
     */
    @Test
    fun `une nature de facture inconnue fait refuser le fichier`() = runTest {
        val contenu = """
            {
              "format": 16,
              "exporteeLe": "2026-09-09T08:00:00Z",
              "factures": [
                { "id": "fac-1", "numero": "FAC-2026-0001", "statut": "EMISE", "nature": "REMISE" }
              ]
            }
        """.trimIndent()

        assertEquals(ResultatRestauration.Illisible, repository.restaurer(contenu))
        assertTrue("rien n'est écrit avant la validation", daoFactures.contenu.isEmpty())
    }

    @Test
    fun `une machine d'avant le format 15 se relit sans zone`() {
        val ancienne = EquipementSauvegarde(id = "eq-1", clientId = "cl-1", nom = "Vitrine")

        val relue = ancienne.versEquipement()

        assertEquals("", relue.zone)
        assertEquals("Vitrine", relue.nom)
    }

    /**
     * Un fichier d'avant le format 16 ne dit rien du détecteur de fuite, et son
     * silence se relit **sans détecteur** : la périodicité la plus exigeante,
     * comme en base. L'inverse ferait reculer d'un an, à la restauration, les
     * échéances d'un parc dont personne n'a dit qu'il était équipé.
     *
     * Lu depuis du texte, et non depuis un constructeur, parce que c'est la
     * propriété qui compte : une clé **absente** du fichier, pas un paramètre
     * omis dans le code.
     */
    @Test
    fun `une machine d'avant le format 16 se relit sans detecteur`() {
        val texte = """{"id":"eq-1","clientId":"cl-1","nom":"Vitrine","fluide":"R404A","chargeKg":12.0}"""

        val relue = JSON_SAUVEGARDE.decodeFromString(EquipementSauvegarde.serializer(), texte).versEquipement()

        assertEquals(false, relue.detecteurFuite)
        assertEquals("R404A", relue.fluide)
    }

    /**
     * Les choix HT ou TTC reviennent entiers : restaurer sans eux ferait marger
     * sur le HT une entreprise en franchise qui paie la TVA du fournisseur sans la
     * récupérer — une marge plus faible que prévu, sur chaque devis repris.
     */
    @Test
    fun `le chiffrage HT ou TTC revient entier`() = runTest {
        daoParametres.enregistrer(
            Parametres(
                coutAchat = CoutAchat.TTC,
                saisieTtc = true,
                ttcParLigne = true,
                sousTotaux = true,
            ),
        )

        val cible = Cible()
        cible.depot.restaurer(repository.exporter().contenu)

        val reglages = cible.parametres.contenu!!
        assertEquals(CoutAchat.TTC, reglages.coutAchat)
        assertTrue(reglages.saisieTtc)
        assertTrue(reglages.ttcParLigne)
        assertTrue(reglages.sousTotaux)
    }

    /** Des réglages d'avant le format 18 se relisent comme la base migrée : rien ne change. */
    @Test
    fun `des reglages d'avant le format 18 se relisent sans rien changer`() {
        val texte = """{"technicien":"Karim","coefficientMateriel":1.4}"""

        val relus = JSON_SAUVEGARDE.decodeFromString(ParametresSauvegarde.serializer(), texte).versParametres()!!

        assertEquals(CoutAchat.SELON_REGIME, relus.coutAchat)
        assertFalse(relus.saisieTtc)
        assertFalse(relus.ttcParLigne)
        assertFalse(relus.sousTotaux)
    }

    /** Un coût d'achat inconnu fait refuser le fichier, comme un mode de déplacement. */
    @Test
    fun `un cout d'achat inconnu fait refuser le fichier`() = runTest {
        val douteux = """
            {"format": 18, "exporteeLe": "2026-10-27T10:00:00Z",
             "parametres": {"coutAchat": "A_PEU_PRES"}}
        """.trimIndent()

        assertEquals(ResultatRestauration.Illisible, vierge().restaurer(douteux))
    }
}

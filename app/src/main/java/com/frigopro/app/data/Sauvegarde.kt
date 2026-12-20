package com.frigopro.app.data

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.format.DateTimeFormatter

/**
 * Format du fichier de sauvegarde.
 *
 * Il est **volontairement distinct des entités Room**. Le schéma de la base
 * suit les besoins de l'application et change à chaque migration ; un fichier
 * de sauvegarde, lui, doit rester lisible par les versions suivantes. Les deux
 * évolueront donc séparément, et [FORMAT_COURANT] se numérote à part de la
 * version de la base.
 *
 * Les champs qui peuvent manquer portent une valeur par défaut : un fichier
 * écrit par une version antérieure reste ainsi lisible sans cas particulier.
 */
@Serializable
data class Sauvegarde(
    val format: Int,
    val exporteeLe: String,
    val types: List<TypeInterventionSauvegarde> = emptyList(),
    val clients: List<ClientSauvegarde> = emptyList(),
    val equipements: List<EquipementSauvegarde> = emptyList(),
    val photos: List<PhotoSauvegarde> = emptyList(),
    val interventions: List<InterventionSauvegarde> = emptyList(),
    val releves: List<ReleveSauvegarde> = emptyList(),
    val mouvementsFluide: List<MouvementFluideSauvegarde> = emptyList(),
    val pieces: List<PiecePoseeSauvegarde> = emptyList(),
    val devis: List<DevisSauvegarde> = emptyList(),
    val lignesDevis: List<LigneDevisSauvegarde> = emptyList(),
    val parametres: ParametresSauvegarde? = null,
    val techniciens: List<TechnicienSauvegarde> = emptyList(),
    val checklists: List<PointChecklistSauvegarde> = emptyList(),
    val prestations: List<PrestationSauvegarde> = emptyList(),
    val verificationsFluide: List<VerificationFluideSauvegarde> = emptyList(),
    val trajets: List<TrajetSauvegarde> = emptyList(),
    val factures: List<FactureSauvegarde> = emptyList(),
    val lignesFacture: List<LigneFactureSauvegarde> = emptyList(),
    val fournisseurs: List<FournisseurSauvegarde> = emptyList(),
    val articles: List<ArticleSauvegarde> = emptyList(),
    val stocks: List<StockSauvegarde> = emptyList(),
    val paliers: List<PalierSauvegarde> = emptyList(),
    val gammes: List<GammeSauvegarde> = emptyList(),
    val pointsGamme: List<PointGammeSauvegarde> = emptyList(),
    val affectationsGamme: List<AffectationGammeSauvegarde> = emptyList(),
    val relevesGamme: List<ReleveGammeSauvegarde> = emptyList(),
    val mesures: List<MesureSauvegarde> = emptyList(),
)

/**
 * Une mesure enregistrée, avec son lieu et sa météo.
 *
 * Elle part dans l'archive pour la raison qui y a fait entrer le journal des
 * visites : **rien ne la retrouve**. Les sondes ont dit ce chiffre à cet
 * instant-là, et la météo de ce matin-là ne se redemande pas — le service ne
 * donne pas le passé. Une analyse sur six mois de mesures qu'un changement de
 * téléphone effacerait n'en serait pas une.
 */
@Serializable
data class MesureSauvegarde(
    val id: String,
    val prisLe: Long,
    val fluide: String,
    val mode: String,
    val application: String = "",
    val detendeur: String = "",
    val bpBar: Double? = null,
    val hpBar: Double? = null,
    val aspirationC: Double? = null,
    val liquideC: Double? = null,
    val repriseC: Double? = null,
    val soufflageC: Double? = null,
    val exterieurC: Double? = null,
    val evaporationC: Double? = null,
    val condensationC: Double? = null,
    val surchauffeK: Double? = null,
    val sousRefroidissementK: Double? = null,
    val saisiesManuelles: String = "",
    val interventionId: String? = null,
    val interventionLibelle: String = "",
    val equipementId: String? = null,
    val equipementNom: String = "",
    val clientNom: String = "",
    val notes: String = "",
    val latitude: Double? = null,
    val longitude: Double? = null,
    val lieu: String = "",
    val origineLieu: String = OrigineLieu.AUCUN.name,
    val meteoTemperatureC: Double? = null,
    val meteoHumiditePourcent: Double? = null,
    val meteoPressionMerHpa: Double? = null,
    val meteoVentMs: Double? = null,
    val meteoVentDirectionDeg: Double? = null,
    val meteoNebulositePourcent: Double? = null,
    val meteoSymbole: String = "",
    val meteoValableLe: Long? = null,
    val meteoSource: String = "",
    val serie: String = "",
    val modifieLe: Long = 0L,
)

/**
 * Le prix d'une prestation à partir d'un rang d'unité.
 *
 * Il part dans la sauvegarde pour la même raison que les prix du catalogue :
 * c'est une **décision commerciale** de l'entreprise, pas une donnée qu'on
 * retrouve. Un technicien qui restaure sur un téléphone neuf et voit toutes ses
 * dégressions effacées referait ses devis au plein tarif sans s'en apercevoir.
 */
@Serializable
data class PalierSauvegarde(
    val id: String,
    val prestationId: String,
    val aPartirDe: Int,
    val prixUnitaire: Double = 0.0,
    val modifieLe: Long = 0L,
)

/**
 * Un fournisseur du carnet.
 *
 * Il part dans la sauvegarde pour la même raison que le carnet de clients : ce
 * sont des coordonnées qu'on a saisies une fois et qu'on ne retrouverait pas
 * ailleurs. Le lien du catalogue en fait partie — c'est souvent la page d'un
 * espace professionnel, qu'aucune recherche ne redonne.
 */
@Serializable
data class FournisseurSauvegarde(
    val id: String,
    val nom: String,
    val categorie: String,
    val telephone: String = "",
    val email: String = "",
    val adresse: String = "",
    val ville: String = "",
    val siteCatalogue: String = "",
    val prefere: Boolean = false,
    val notes: String = "",
    val modifieLe: Long = 0L,
)

/**
 * Un article du magasin.
 *
 * Le **prix d'achat** part avec, et c'est ce qui justifie de sauvegarder cette
 * table : c'est une donnée qu'on a relevée sur une facture fournisseur, pas un
 * chiffre qu'on retrouve. Sans lui, une restauration rendrait toutes les marges
 * incalculables.
 */
@Serializable
data class ArticleSauvegarde(
    val id: String,
    val reference: String = "",
    val designation: String,
    val fournisseurId: String? = null,
    val fournisseurNom: String = "",
    val prixAchat: Double = 0.0,
    val prixVente: Double = 0.0,
    val unite: String = "u",
    val modifieLe: Long = 0L,
)

/**
 * Ce qu'on a d'un article, à un endroit.
 *
 * Le **seuil** part avec la quantité, et c'est le plus important des deux : une
 * quantité se recompte en ouvrant une armoire, un seuil est un jugement qu'on a
 * porté sur son propre métier — « en dessous de trois, je suis en panne ». Le
 * perdre rendrait toutes les alertes muettes sans que rien ne le signale.
 */
@Serializable
data class StockSauvegarde(
    val id: String,
    val articleId: String,
    val lieu: String,
    val quantite: Double = 0.0,
    val minimum: Double = 0.0,
    val modifieLe: Long = 0L,
)

/**
 * Une facture.
 *
 * Elle est sauvegardée pour une raison que les autres lignes n'ont pas : c'est
 * un **document comptable**, et l'entreprise doit pouvoir le représenter pendant
 * dix ans. Perdre un devis coûte un chiffrage à refaire ; perdre une facture
 * émise coûte une pièce que l'administration réclamera.
 *
 * Le numéro part avec, évidemment, et c'est aussi ce qui protège la continuité
 * de la séquence : sans lui, une restauration sur un téléphone neuf ferait
 * repartir la numérotation à `0001` alors que des factures sont déjà chez des
 * clients — deux factures porteraient le même numéro.
 *
 * `clientAdresse`, `tauxTva`, `assujettiTva` et `tauxPenalites` sont recopiés sur
 * la facture et le restent ici : ce sont les mentions **du document envoyé**, pas
 * l'état actuel du carnet ni des réglages.
 *
 * Les **avoirs** y entrent au format 17, par la même ligne : un avoir est une
 * facture de nature `AVOIR` (voir [NatureFacture]). Ils sont sauvegardés pour la
 * raison des factures, en plus forte — un avoir émis est une pièce comptable, et
 * sans lui une restauration referait apparaître **due** une facture qu'on a
 * soi-même créditée : elle remonterait dans les relances, et le client recevrait
 * une réclamation pour une somme qu'on lui a reconnue.
 */
@Serializable
data class FactureSauvegarde(
    val id: String,
    val numero: String = "",
    val clientId: String? = null,
    val clientNom: String = "",
    val clientAdresse: String = "",
    val interventionId: String? = null,
    val devisId: String? = null,
    val equipementNom: String = "",
    val objet: String = "",
    val statut: String,
    val tauxTva: Double = 20.0,
    val tvaOfferte: Boolean = false,
    val assujettiTva: Boolean = true,
    val emiseLe: String? = null,
    val echeanceLe: String? = null,
    val tauxPenalites: Double = 0.0,
    val payeeLe: String? = null,
    val relanceeLe: String? = null,
    /**
     * Facture ou avoir. Absente d'un fichier d'avant le format 17, et son
     * absence veut dire ce qu'elle veut dire en base : il n'y avait que des
     * factures. Une valeur **inconnue**, elle, fait refuser le fichier, comme un
     * statut — c'est une valeur fixe de l'application, et la deviner ferait d'un
     * avoir une facture à réclamer, ou l'inverse.
     */
    val nature: String = "FACTURE",
    val factureOrigineId: String? = null,
    val factureOrigineNumero: String = "",
    val factureOrigineEmiseLe: String? = null,
    val modifieLe: Long = 0L,
)

@Serializable
data class LigneFactureSauvegarde(
    val id: String,
    val factureId: String,
    val designation: String,
    val quantite: Double = 1.0,
    val unite: String = "",
    val prixUnitaire: Double = 0.0,
    val offerte: Boolean = false,
    /**
     * Ce que la ligne a coûté, à l'unité.
     *
     * Sauvegardé pour la raison qui a fait entrer les prix d'achat des pièces au
     * format 12 : c'est le prix **du jour du chiffrage**, et rien ne le retrouve.
     * Un devis restauré sans lui afficherait une marge inconnue sur du matériel
     * dont on sait très bien ce qu'il a coûté.
     */
    val prixAchat: Double = 0.0,
    val rang: Int = 0,
)

/**
 * Le déplacement facturé d'un devis.
 *
 * Sauvegardé, et il faut le dire : ce n'est pas un chiffre qu'on retrouve. Un
 * itinéraire a été calculé un jour donné, par un service qui ne rendra pas
 * forcément le même résultat six mois plus tard — et si le devis est parti chez
 * le client, c'est *ce* chiffre-là qui fait foi. Le perdre obligerait à
 * rappeler pour savoir ce qu'on avait facturé.
 *
 * [origine] et [calculeLe] partent avec le reste, pour la même raison : « calculé
 * le 12 mars » et « saisi à la main » ne se valent pas devant un client qui
 * discute la note.
 */
@Serializable
data class TrajetSauvegarde(
    val id: String,
    val devisId: String,
    val depart: String = "",
    val arrivee: String = "",
    val distanceKm: Double = 0.0,
    val dureeMinutes: Int = 0,
    val peages: Double = 0.0,
    val peagesConnus: Boolean = false,
    val allerRetour: Boolean = false,
    val offert: Boolean = false,
    val origine: String = "SAISI",
    val calculeLe: Long? = null,
    val modifieLe: Long = 0L,
)

/**
 * Un fluide dont la courbe de saturation a été contrôlée.
 *
 * Sauvegardé comme le reste : quelqu'un qui a comparé douze fluides à sa
 * réglette et perd ce travail en changeant de téléphone ne le refera pas, et la
 * réglette l'avertira indéfiniment sans qu'il y prête plus attention — ce qui est
 * le pire résultat possible pour un avertissement.
 */
@Serializable
data class VerificationFluideSauvegarde(
    val fluide: String,
    val verifieLe: Long = 0L,
    val par: String = "",
)

@Serializable
data class TypeInterventionSauvegarde(
    val id: String,
    val libelle: String,
    val modifieLe: Long = 0L,
)

@Serializable
data class ClientSauvegarde(
    val id: String,
    val nom: String,
    val ville: String,
    val adresse: String = "",
    val telephone: String = "",
    /**
     * Le donneur d'ordre dont ce client est un site. Absent d'un fichier
     * d'avant le format 9, où le carnet était plat.
     */
    val parentId: String? = null,
    val modifieLe: Long = 0L,
)

@Serializable
data class EquipementSauvegarde(
    val id: String,
    val clientId: String,
    val nom: String,
    /** Le groupe d'une unité intérieure. Absent d'un fichier d'avant le format 6. */
    val parentId: String? = null,
    val marque: String = "",
    val modele: String = "",
    val numeroSerie: String = "",
    val fluide: String = "",
    val chargeKg: Double? = null,
    val misEnServiceLe: String? = null,
    val dernierControleLe: String? = null,
    /**
     * Où la machine se trouve sur le site. Absente d'un fichier d'avant le
     * format 15, et son absence veut dire dans un fichier ce qu'elle veut dire
     * en base : le parc n'était pas rangé par zones. Du texte libre, donc jamais
     * de quoi refuser le fichier — à la différence d'un statut ou d'une
     * périodicité, qui sont des valeurs fixes de l'application.
     */
    val zone: String = "",
    /**
     * La machine porte un détecteur de fuite fixe. Absent d'un fichier d'avant
     * le format 16, et son absence veut dire ce que dit le défaut en base :
     * **sans détecteur**, c'est-à-dire la périodicité la plus exigeante. Un
     * fichier ancien relu ne recule donc aucune échéance — l'erreur, s'il y en
     * a une, est un contrôle annoncé trop tôt.
     */
    val detecteurFuite: Boolean = false,
    val modifieLe: Long = 0L,
)

/**
 * Une photo, décrite ici, rangée dans `photos/` de l'archive : le JSON dit à
 * quelle machine et à quelle catégorie appartient chaque image, [fichier] fait
 * le lien entre les deux.
 */
@Serializable
data class PhotoSauvegarde(
    val id: String,
    /** Nullable depuis le format 4 : une photo peut appartenir à une intervention. */
    val equipementId: String? = null,
    val interventionId: String? = null,
    val categorie: String,
    val fichier: String,
    val legende: String = "",
    val priseLe: Long = 0L,
)

@Serializable
data class InterventionSauvegarde(
    val id: String,
    val date: String,
    val heure: String,
    val client: String,
    val ville: String,
    val statut: String,
    val typeId: String? = null,
    val typeLibelle: String = "",
    /**
     * Format 1 : le type était une valeur fixe de l'application
     * (`FUITE_FLUIDE`, `ENTRETIEN`…). Conservé en lecture seule pour qu'une
     * sauvegarde faite avant ce changement reste restaurable.
     */
    val typePanne: String? = null,
    val clientId: String? = null,
    /**
     * Qui a été facturé, quand ce n'est pas celui chez qui on est allé.
     *
     * Absent d'un fichier d'avant le format 9, et `null` y veut dire la même
     * chose qu'en base : « le même ». Une tournée d'alors se relit donc juste,
     * sans supposer quoi que ce soit.
     */
    val clientFactureId: String? = null,
    val clientFactureNom: String = "",
    val equipementId: String? = null,
    val equipementNom: String = "",
    val notes: String = "",
    val urgente: Boolean = false,
    val dureeMin: Int = DUREE_PAR_DEFAUT_MIN,
    val technicienId: String? = null,
    val technicienNom: String = "",
    val arriveeLe: Long? = null,
    val demarreLe: Long? = null,
    val cumuleS: Long = 0L,
    val numero: String = "",
    val signatureFichier: String? = null,
    val signeeLe: Long? = null,
    val modifieLe: Long = 0L,
)

/** Un relevé frigorifique. Les quatre grandeurs peuvent manquer. */
@Serializable
data class ReleveSauvegarde(
    val id: String,
    val interventionId: String,
    val equipementId: String? = null,
    val bpBar: Double? = null,
    val hpBar: Double? = null,
    val surchauffeK: Double? = null,
    val sousRefroidissementK: Double? = null,
    val releveLe: Long = 0L,
    val modifieLe: Long = 0L,
)

/**
 * Un mouvement de fluide.
 *
 * C'est la ligne la plus précieuse du fichier : le registre des fluides est
 * une obligation réglementaire, et il ne se reconstitue pas de mémoire.
 */
@Serializable
data class MouvementFluideSauvegarde(
    val id: String,
    val interventionId: String,
    val equipementId: String? = null,
    val fluide: String,
    val sens: String,
    val masseKg: Double,
    /** Le prix du kilo au jour du mouvement. Absent d'avant le format 12. */
    val prixAchatKg: Double = 0.0,
    val le: Long = 0L,
    val modifieLe: Long = 0L,
)

@Serializable
data class PiecePoseeSauvegarde(
    val id: String,
    val interventionId: String,
    val designation: String,
    val reference: String = "",
    val quantite: Double = 1.0,
    val prixUnitaire: Double? = null,
    /** Le prix d'achat au jour de la pose. Absent d'avant le format 12. */
    val prixAchat: Double = 0.0,
    val modifieLe: Long = 0L,
)

@Serializable
data class DevisSauvegarde(
    val id: String,
    val numero: String = "",
    val clientId: String? = null,
    val clientNom: String = "",
    val equipementId: String? = null,
    val equipementNom: String = "",
    val objet: String = "",
    val statut: String,
    val tauxTva: Double = 20.0,
    val tvaOfferte: Boolean = false,
    /**
     * `true` par défaut : un devis d'avant le format 6 a été établi par une
     * entreprise assujettie, puisque le régime n'existait pas encore et que la
     * TVA s'appliquait toujours.
     */
    val assujettiTva: Boolean = true,
    val creeLe: String? = null,
    val valableJusquau: String? = null,
    val modifieLe: Long = 0L,
)

@Serializable
data class LigneDevisSauvegarde(
    val id: String,
    val devisId: String,
    val designation: String,
    val quantite: Double = 1.0,
    val unite: String = "",
    val prixUnitaire: Double = 0.0,
    val offerte: Boolean = false,
    /**
     * La ligne vient du calcul du déplacement.
     *
     * Sans elle, une restauration rendrait indiscernables les lignes du trajet et
     * celles saisies à la main : le premier recalcul du déplacement aurait alors
     * effacé les secondes, ou laissé les premières en double.
     */
    val deplacement: Boolean = false,
    /**
     * Ce que la ligne a coûté, à l'unité.
     *
     * Sauvegardé pour la raison qui a fait entrer les prix d'achat des pièces au
     * format 12 : c'est le prix **du jour du chiffrage**, et rien ne le retrouve.
     * Un devis restauré sans lui afficherait une marge inconnue sur du matériel
     * dont on sait très bien ce qu'il a coûté.
     */
    val prixAchat: Double = 0.0,
    val rang: Int = 0,
)

/**
 * Les réglages.
 *
 * Sauvegardés comme le reste : un technicien qui restaure sur un téléphone
 * neuf et retrouve ses clients mais pas son taux horaire ni son attestation
 * considérera, à juste titre, que la restauration a échoué.
 */
@Serializable
data class ParametresSauvegarde(
    val technicien: String = "",
    val attestation: String = "",
    val themeSombre: Boolean = true,
    val modeGants: Boolean = false,
    val chronoAuto: Boolean = false,
    val tauxHoraire: Double = 0.0,
    /** Ce qu'une heure coûte à l'entreprise, distinct du taux facturé. */
    val coutHoraireInterne: Double = 0.0,
    /**
     * Le coefficient matériel.
     *
     * Une décision commerciale de l'entreprise, comme les prix du catalogue et
     * les paliers dégressifs : ce n'est pas une donnée qu'on retrouve, et un
     * technicien qui restaure sans elle chiffrerait son matériel au prix coûtant
     * sans s'en apercevoir.
     */
    val coefficientMateriel: Double = 0.0,
    val tauxTva: Double = 20.0,
    val assujettiTva: Boolean = true,
    val entreprise: String = "",
    val entrepriseAdresse: String = "",
    val entrepriseTelephone: String = "",
    val entrepriseEmail: String = "",
    val entrepriseSiret: String = "",
    /**
     * Le nom du fichier du logo. L'image elle-même part dans `photos/` de
     * l'archive, comme les signatures : l'oublier rendrait les devis restaurés
     * sans en-tête.
     */
    val logoFichier: String? = null,
    val adresseDepart: String = "",
    val modeDeplacement: String = "KM",
    val prixKm: Double = 0.0,
    val prixHeureTrajet: Double = 0.0,
    val minimumDeplacement: Double = 0.0,
    val refacturerPeages: Boolean = true,
    /**
     * Trente jours par défaut, comme en base : c'est le délai supplétif du code
     * de commerce, et une sauvegarde d'avant le format 8 a été faite sous ce
     * régime — rien n'ayant été convenu, c'est lui qui s'appliquait.
     */
    val delaiPaiementJours: Int = 30,
    val tauxPenalitesRetard: Double = 0.0,
    /**
     * Les choix de chiffrage HT ou TTC, depuis le format 18. Absents d'un fichier
     * d'avant, ils valent ce qu'ils valent en base après la migration : le coût
     * d'achat suit le régime, et les trois cases sont décochées — un devis se
     * chiffre et s'affiche comme il le faisait alors.
     */
    val coutAchat: String = "SELON_REGIME",
    val saisieTtc: Boolean = false,
    val ttcParLigne: Boolean = false,
    val sousTotaux: Boolean = false,
    val modifieLe: Long = 0L,
)

@Serializable
data class TechnicienSauvegarde(
    val id: String,
    val nom: String,
    val modifieLe: Long = 0L,
)

@Serializable
data class PointChecklistSauvegarde(
    val id: String,
    val interventionId: String,
    val libelle: String,
    val fait: Boolean = false,
    val rang: Int = 0,
    val modifieLe: Long = 0L,
)

/**
 * Une ligne du catalogue.
 *
 * Le prix part dans la sauvegarde comme le reste : c'est un tarif d'entreprise,
 * et le retrouver après un changement de téléphone évite d'avoir à retaper
 * vingt et une lignes avant de pouvoir chiffrer quoi que ce soit.
 */
@Serializable
data class PrestationSauvegarde(
    val id: String,
    val designation: String,
    val categorie: String,
    val prixUnitaire: Double = 0.0,
    val unite: String = "",
    val parUnite: Boolean = false,
    val rang: Int = 0,
    val modifieLe: Long = 0L,
)

/**
 * Version courante du format de fichier.
 *
 * Le format 17 ajoute les **avoirs**, dans la liste des factures : leur nature,
 * la facture qu'ils corrigent, et la copie de sa référence. Trois champs
 * facultatifs, si bien qu'un fichier d'avant se relit tel qu'il était — que des
 * factures. Voir [FactureSauvegarde].
 *
 * Le format 16 ajoute le **détecteur de fuite fixe** d'une machine, facultatif
 * avec son défaut comme la zone du format 15. Le perdre à la restauration ne
 * casserait rien de visible et ramènerait chaque machine équipée à la
 * périodicité courte : des contrôles annoncés un an trop tôt sur tout un parc,
 * sans rien pour dire pourquoi.
 *
 * Le format 7 ajoute la facturation du déplacement : le trajet de chaque devis,
 * le marqueur des lignes qu'il a produites, et le tarif kilométrique.
 *
 * **La clé du service d'itinéraire n'y est pas**, et c'est le seul réglage
 * volontairement laissé de côté. Une sauvegarde protège ce qui ne se retrouve
 * pas ; une clé d'API, elle, se recopie en trente secondes depuis la console qui
 * l'a émise, et elle est facturée à l'usage — une archive déposée sur un espace
 * partagé se serait mise à faire payer son propriétaire. Le tarif, lui, part
 * avec le reste : c'est une décision d'entreprise, et la retrouver sur un
 * téléphone neuf est exactement ce qu'on attend d'une restauration.
 *
 * Le format 5 avait ajouté les techniciens, la checklist des interventions et le
 * catalogue de prestations.
 *
 * Le format 4 avait ajouté ce qui s'est passé sur place — temps chronométré,
 * relevés, mouvements de fluide, pièces posées, photos avant/après — ainsi que
 * les devis et les réglages.
 *
 * Le format 19 ajoute les **mesures enregistrées** — postes, saturations, lieu
 * et météo extérieure. Absentes d'un fichier d'avant, il n'y en avait pas ; une
 * origine de lieu inconnue fait refuser le fichier, comme un statut.
 *
 * Le format 3 avait ajouté le parc de machines et leurs photos, et fait sortir
 * la sauvegarde du seul fichier texte : c'est désormais une archive (voir
 * [ArchiveSauvegarde]) dont ce JSON n'est qu'une entrée. Un fichier `.json`
 * exporté par une version antérieure reste restaurable tel quel.
 */
const val FORMAT_COURANT: Int = 19

/**
 * `prettyPrint` parce qu'une sauvegarde doit pouvoir se relire à l'œil, et
 * `ignoreUnknownKeys` pour qu'un champ ajouté plus tard ne rende pas le fichier
 * illisible par une version qui l'ignore.
 */
internal val JSON_SAUVEGARDE: Json = Json {
    prettyPrint = true
    ignoreUnknownKeys = true
    encodeDefaults = true
    // Sans cela, chaque champ facultatif non renseigné écrirait une ligne
    // `null` : un fichier que l'on veut pouvoir relire à l'œil n'y gagne rien.
    explicitNulls = false
}

/**
 * Intitulés des types figés de l'époque du format 1, pour relire ces fichiers.
 * Les mêmes que ceux posés par `MIGRATION_4_5` : une sauvegarde d'alors et une
 * base d'alors doivent donner le même résultat.
 */
private val LIBELLES_HISTORIQUES = mapOf(
    "FUITE_FLUIDE" to "Fuite de fluide",
    "COMPRESSEUR" to "Compresseur",
    "REGULATION" to "Régulation",
    "GIVRAGE" to "Givrage",
    "ENTRETIEN" to "Entretien préventif",
)

/**
 * Les statuts retirés, et ce qu'ils sont devenus.
 *
 * `A_FAIRE` est devenu `PLANIFIEE` au format 5 : le mot a changé parce que
 * l'écran a changé, pas l'état. Toute sauvegarde écrite avant porte encore
 * l'ancien nom, et sans cette correspondance elle serait **refusée en entier** —
 * un statut inconnu fait rejeter le fichier, à dessein. Autrement dit : sans ces
 * deux lignes, la mise à jour rendrait illisibles toutes les sauvegardes déjà
 * faites, ce qui est exactement ce que la sauvegarde est censée empêcher.
 *
 * La même correspondance vit en SQL dans `MIGRATION_7_8`, et pour la même
 * raison que pour `typePanne` : un fichier d'alors et une base d'alors doivent
 * donner le même résultat.
 */
private val STATUTS_HISTORIQUES = mapOf(
    "A_FAIRE" to StatutIntervention.PLANIFIEE,
)

/**
 * Formats du fichier, dupliqués à dessein de ceux de [Convertisseurs] : le
 * stockage de la base peut changer sans que le fichier en souffre.
 */
private val FORMAT_DATE: DateTimeFormatter = DateTimeFormatter.ISO_LOCAL_DATE
private val FORMAT_HEURE: DateTimeFormatter = DateTimeFormatter.ofPattern("HH:mm")

internal fun TypeIntervention.versSauvegarde(): TypeInterventionSauvegarde = TypeInterventionSauvegarde(
    id = id,
    libelle = libelle,
    modifieLe = modifieLe.toEpochMilli(),
)

internal fun Client.versSauvegarde(): ClientSauvegarde = ClientSauvegarde(
    id = id,
    nom = nom,
    ville = ville,
    adresse = adresse,
    telephone = telephone,
    parentId = parentId,
    modifieLe = modifieLe.toEpochMilli(),
)

internal fun Equipement.versSauvegarde(): EquipementSauvegarde = EquipementSauvegarde(
    id = id,
    clientId = clientId,
    nom = nom,
    parentId = parentId,
    marque = marque,
    modele = modele,
    numeroSerie = numeroSerie,
    fluide = fluide,
    chargeKg = chargeKg,
    misEnServiceLe = misEnServiceLe?.format(FORMAT_DATE),
    dernierControleLe = dernierControleLe?.format(FORMAT_DATE),
    zone = zone,
    detecteurFuite = detecteurFuite,
    modifieLe = modifieLe.toEpochMilli(),
)

internal fun Photo.versSauvegarde(): PhotoSauvegarde = PhotoSauvegarde(
    id = id,
    equipementId = equipementId,
    interventionId = interventionId,
    categorie = categorie.name,
    fichier = fichier,
    legende = legende,
    priseLe = priseLe.toEpochMilli(),
)

internal fun Intervention.versSauvegarde(): InterventionSauvegarde = InterventionSauvegarde(
    id = id,
    date = date.format(FORMAT_DATE),
    heure = heure.format(FORMAT_HEURE),
    client = client,
    ville = ville,
    statut = statut.name,
    typeId = typeId,
    typeLibelle = typeLibelle,
    clientId = clientId,
    clientFactureId = clientFactureId,
    clientFactureNom = clientFactureNom,
    equipementId = equipementId,
    equipementNom = equipementNom,
    notes = notes,
    urgente = urgente,
    dureeMin = dureeMin,
    technicienId = technicienId,
    technicienNom = technicienNom,
    arriveeLe = chrono.arriveeLe?.toEpochMilli(),
    demarreLe = chrono.demarreLe?.toEpochMilli(),
    cumuleS = chrono.cumuleS,
    numero = numero,
    signatureFichier = signatureFichier,
    signeeLe = signeeLe?.toEpochMilli(),
    modifieLe = modifieLe.toEpochMilli(),
)

internal fun TypeInterventionSauvegarde.versType(): TypeIntervention = TypeIntervention(
    id = id,
    libelle = libelle,
    modifieLe = Instant.ofEpochMilli(modifieLe),
)

internal fun ClientSauvegarde.versClient(): Client = Client(
    id = id,
    nom = nom,
    ville = ville,
    adresse = adresse,
    telephone = telephone,
    parentId = parentId,
    modifieLe = Instant.ofEpochMilli(modifieLe),
)

internal fun EquipementSauvegarde.versEquipement(): Equipement = Equipement(
    id = id,
    clientId = clientId,
    nom = nom,
    parentId = parentId,
    marque = marque,
    modele = modele,
    numeroSerie = numeroSerie,
    fluide = fluide,
    chargeKg = chargeKg,
    misEnServiceLe = misEnServiceLe?.let { jourOuNull(it) },
    dernierControleLe = dernierControleLe?.let { jourOuNull(it) },
    zone = zone,
    detecteurFuite = detecteurFuite,
    modifieLe = Instant.ofEpochMilli(modifieLe),
)

/**
 * `null` pour une photo qui ne se relit pas : une catégorie inconnue, comme un
 * statut inconnu, est une valeur fixe de l'application et non du texte libre —
 * et un nom de fichier qui n'en est pas un (un chemin, un `..`) trahit une
 * archive bricolée. Dans les deux cas le fichier entier sera refusé, ce qui
 * vaut mieux qu'une photo rangée hors de son dossier.
 */
internal fun Fournisseur.versSauvegarde(): FournisseurSauvegarde = FournisseurSauvegarde(
    id = id,
    nom = nom,
    categorie = categorie.name,
    telephone = telephone,
    email = email,
    adresse = adresse,
    ville = ville,
    siteCatalogue = siteCatalogue,
    prefere = prefere,
    notes = notes,
    modifieLe = modifieLe.toEpochMilli(),
)

/**
 * `null` sur une catégorie inconnue, ce qui fait refuser le fichier entier.
 *
 * C'est la règle du projet, et elle vaut ici comme pour un statut : une
 * catégorie est une valeur **fixe de l'application**, au contraire d'un intitulé
 * de type, qui est libre par nature. En deviner une reviendrait à ranger un
 * fournisseur de fluides parmi les outilleurs sans que rien ne le dise.
 */
internal fun FournisseurSauvegarde.versFournisseur(): Fournisseur? {
    val famille = CategorieFournisseur.entries.firstOrNull { it.name == categorie } ?: return null
    return Fournisseur(
        id = id,
        nom = nom,
        categorie = famille,
        telephone = telephone,
        email = email,
        adresse = adresse,
        ville = ville,
        siteCatalogue = siteCatalogue,
        prefere = prefere,
        notes = notes,
        modifieLe = Instant.ofEpochMilli(modifieLe),
    )
}

/**
 * Une gamme de maintenance, dans l'archive.
 *
 * Le plan de maintenance part dans la sauvegarde pour la raison qui y a fait
 * entrer les paliers dégressifs et les seuils du magasin : **ce n'est pas une
 * donnée qu'on retrouve.** Les points d'une visite mensuelle sont le fruit d'un
 * contrat négocié et de ce qu'on a appris du site ; un technicien qui restaure et
 * voit son plan effacé repartirait de zéro sur des centaines de machines.
 *
 * Le **journal** y entre pour une raison plus forte encore, celle qui vaut pour
 * les factures émises : c'est la preuve qu'une maintenance contractuelle a été
 * faite. Perdre une gamme coûte une saisie à refaire ; perdre le journal coûte la
 * pièce qu'un client ou un contrôle réclamera.
 */
@Serializable
data class GammeSauvegarde(
    val id: String,
    val libelle: String,
    val periodicite: String,
    val rang: Int = 0,
    val modifieLe: Long = 0L,
)

@Serializable
data class PointGammeSauvegarde(
    val id: String,
    val gammeId: String,
    val libelle: String,
    val rang: Int = 0,
    val modifieLe: Long = 0L,
)

@Serializable
data class AffectationGammeSauvegarde(
    val id: String,
    val equipementId: String,
    val gammeId: String,
    /**
     * Le point de départ du plan, **indispensable** : sans lui une machine
     * restaurée réclamerait toutes les visites depuis sa mise en service. Voir
     * [Maintenance.echeance].
     */
    val depuisLe: String,
    val modifieLe: Long = 0L,
)

@Serializable
data class ReleveGammeSauvegarde(
    val id: String,
    val equipementId: String? = null,
    val equipementNom: String = "",
    val gammeId: String? = null,
    val gammeLibelle: String = "",
    val periodicite: String,
    val faitLe: String,
    val technicienId: String? = null,
    val technicienNom: String = "",
    val notes: String = "",
    val interventionId: String? = null,
    val modifieLe: Long = 0L,
)

internal fun GammeMaintenance.versSauvegarde(): GammeSauvegarde = GammeSauvegarde(
    id = id,
    libelle = libelle,
    periodicite = periodicite.name,
    rang = rang,
    modifieLe = modifieLe.toEpochMilli(),
)

/**
 * `null` sur une périodicité inconnue, ce qui fait refuser **le fichier entier**.
 *
 * Même règle qu'un statut d'intervention ou qu'une catégorie de photo : une
 * périodicité est une valeur fixe de l'application, pas un intitulé libre, et une
 * valeur qu'on ne sait pas lire ne se devine pas. Une archive à moitié restaurée
 * serait pire qu'une restauration refusée — ici, un plan dont une cadence
 * manquerait réclamerait des visites à la mauvaise date.
 */
internal fun GammeSauvegarde.versGamme(): GammeMaintenance? {
    val pas = Periodicite.entries.firstOrNull { it.name == periodicite } ?: return null
    return GammeMaintenance(
        id = id,
        libelle = libelle,
        periodicite = pas,
        rang = rang,
        modifieLe = Instant.ofEpochMilli(modifieLe),
    )
}

internal fun PointGamme.versSauvegarde(): PointGammeSauvegarde = PointGammeSauvegarde(
    id = id,
    gammeId = gammeId,
    libelle = libelle,
    rang = rang,
    modifieLe = modifieLe.toEpochMilli(),
)

internal fun PointGammeSauvegarde.versPointGamme(): PointGamme = PointGamme(
    id = id,
    gammeId = gammeId,
    libelle = libelle,
    rang = rang,
    modifieLe = Instant.ofEpochMilli(modifieLe),
)

internal fun AffectationGamme.versSauvegarde(): AffectationGammeSauvegarde =
    AffectationGammeSauvegarde(
        id = id,
        equipementId = equipementId,
        gammeId = gammeId,
        depuisLe = depuisLe.toString(),
        modifieLe = modifieLe.toEpochMilli(),
    )

/** `null` sur une date illisible : voir [GammeSauvegarde.versGamme]. */
internal fun AffectationGammeSauvegarde.versAffectation(): AffectationGamme? {
    val depart = runCatching { LocalDate.parse(depuisLe) }.getOrNull() ?: return null
    return AffectationGamme(
        id = id,
        equipementId = equipementId,
        gammeId = gammeId,
        depuisLe = depart,
        modifieLe = Instant.ofEpochMilli(modifieLe),
    )
}

internal fun ReleveGamme.versSauvegarde(): ReleveGammeSauvegarde = ReleveGammeSauvegarde(
    id = id,
    equipementId = equipementId,
    equipementNom = equipementNom,
    gammeId = gammeId,
    gammeLibelle = gammeLibelle,
    periodicite = periodicite.name,
    faitLe = faitLe.toString(),
    technicienId = technicienId,
    technicienNom = technicienNom,
    notes = notes,
    interventionId = interventionId,
    modifieLe = modifieLe.toEpochMilli(),
)

/** `null` sur une périodicité ou une date illisible. Voir [GammeSauvegarde.versGamme]. */
internal fun ReleveGammeSauvegarde.versReleveGamme(): ReleveGamme? {
    val pas = Periodicite.entries.firstOrNull { it.name == periodicite } ?: return null
    val jour = runCatching { LocalDate.parse(faitLe) }.getOrNull() ?: return null
    return ReleveGamme(
        id = id,
        equipementId = equipementId,
        equipementNom = equipementNom,
        gammeId = gammeId,
        gammeLibelle = gammeLibelle,
        periodicite = pas,
        faitLe = jour,
        technicienId = technicienId,
        technicienNom = technicienNom,
        notes = notes,
        interventionId = interventionId,
        modifieLe = Instant.ofEpochMilli(modifieLe),
    )
}

internal fun PalierPrestation.versSauvegarde(): PalierSauvegarde = PalierSauvegarde(
    id = id,
    prestationId = prestationId,
    aPartirDe = aPartirDe,
    prixUnitaire = prixUnitaire,
    modifieLe = modifieLe.toEpochMilli(),
)

internal fun PalierSauvegarde.versPalier(): PalierPrestation = PalierPrestation(
    id = id,
    prestationId = prestationId,
    aPartirDe = aPartirDe,
    prixUnitaire = prixUnitaire,
    modifieLe = Instant.ofEpochMilli(modifieLe),
)

internal fun Article.versSauvegarde(): ArticleSauvegarde = ArticleSauvegarde(
    id = id,
    reference = reference,
    designation = designation,
    fournisseurId = fournisseurId,
    fournisseurNom = fournisseurNom,
    prixAchat = prixAchat,
    prixVente = prixVente,
    unite = unite,
    modifieLe = modifieLe.toEpochMilli(),
)

internal fun ArticleSauvegarde.versArticle(): Article = Article(
    id = id,
    reference = reference,
    designation = designation,
    fournisseurId = fournisseurId,
    fournisseurNom = fournisseurNom,
    prixAchat = prixAchat,
    prixVente = prixVente,
    unite = unite,
    modifieLe = Instant.ofEpochMilli(modifieLe),
)

internal fun Stock.versSauvegarde(): StockSauvegarde = StockSauvegarde(
    id = id,
    articleId = articleId,
    lieu = lieu.name,
    quantite = quantite,
    minimum = minimum,
    modifieLe = modifieLe.toEpochMilli(),
)

/** `null` sur un lieu inconnu : même règle que la catégorie d'un fournisseur. */
internal fun StockSauvegarde.versStock(): Stock? {
    val endroit = LieuStock.entries.firstOrNull { it.name == lieu } ?: return null
    return Stock(
        id = id,
        articleId = articleId,
        lieu = endroit,
        quantite = quantite,
        minimum = minimum,
        modifieLe = Instant.ofEpochMilli(modifieLe),
    )
}

internal fun PhotoSauvegarde.versPhoto(): Photo? {
    val rangement = CategoriePhoto.entries.firstOrNull { it.name == categorie } ?: return null
    val nom = StockagePhotos.nomSur(fichier) ?: return null
    return Photo(
        id = id,
        equipementId = equipementId,
        interventionId = interventionId,
        categorie = rangement,
        fichier = nom,
        legende = legende,
        priseLe = Instant.ofEpochMilli(priseLe),
    )
}

/**
 * `null` quand une valeur du fichier ne se relit pas — un statut inconnu, une
 * date mal formée. Plutôt que de deviner, la restauration refusera le fichier
 * en entier : à moitié restaurée, une tournée ne vaut rien.
 *
 * L'intitulé du type, lui, ne peut pas rendre un fichier illisible : il est
 * libre, et un fichier du format 1 n'en portait pas — on le déduit alors de
 * l'ancienne valeur fixe.
 */
internal fun InterventionSauvegarde.versIntervention(): Intervention? {
    val avancement = StatutIntervention.entries.firstOrNull { it.name == statut }
        ?: STATUTS_HISTORIQUES[statut]
        ?: return null
    val jour = runCatching { LocalDate.parse(date, FORMAT_DATE) }.getOrNull() ?: return null
    val moment = runCatching { LocalTime.parse(heure, FORMAT_HEURE) }.getOrNull() ?: return null

    return Intervention(
        id = id,
        date = jour,
        heure = moment,
        client = client,
        ville = ville,
        typeId = typeId,
        typeLibelle = typeLibelle.ifBlank { intituleHistorique() },
        clientId = clientId,
        clientFactureId = clientFactureId,
        clientFactureNom = clientFactureNom,
        equipementId = equipementId,
        equipementNom = equipementNom,
        statut = avancement,
        notes = notes,
        urgente = urgente,
        dureeMin = dureeMin,
        technicienId = technicienId,
        technicienNom = technicienNom,
        chrono = Chrono(
            arriveeLe = arriveeLe?.let(Instant::ofEpochMilli),
            demarreLe = demarreLe?.let(Instant::ofEpochMilli),
            cumuleS = cumuleS,
        ),
        numero = numero,
        signatureFichier = signatureFichier?.let { StockagePhotos.nomSur(it) },
        signeeLe = signeeLe?.let(Instant::ofEpochMilli),
        modifieLe = Instant.ofEpochMilli(modifieLe),
    )
}

/**
 * Intitulé d'une intervention venue d'un fichier du format 1. Une valeur
 * inconnue est recopiée telle quelle plutôt que perdue, et l'absence de type
 * donne une chaîne vide — ce qui est désormais permis.
 */
private fun InterventionSauvegarde.intituleHistorique(): String {
    val ancien = typePanne ?: return ""
    return LIBELLES_HISTORIQUES[ancien] ?: ancien
}

// — Les tables arrivées avec le format 4 ————————————————————————————————————

internal fun Releve.versSauvegarde(): ReleveSauvegarde = ReleveSauvegarde(
    id = id,
    interventionId = interventionId,
    equipementId = equipementId,
    bpBar = bpBar,
    hpBar = hpBar,
    surchauffeK = surchauffeK,
    sousRefroidissementK = sousRefroidissementK,
    releveLe = releveLe.toEpochMilli(),
    modifieLe = modifieLe.toEpochMilli(),
)

internal fun ReleveSauvegarde.versReleve(): Releve = Releve(
    id = id,
    interventionId = interventionId,
    equipementId = equipementId,
    bpBar = bpBar,
    hpBar = hpBar,
    surchauffeK = surchauffeK,
    sousRefroidissementK = sousRefroidissementK,
    releveLe = Instant.ofEpochMilli(releveLe),
    modifieLe = Instant.ofEpochMilli(modifieLe),
)

internal fun MouvementFluide.versSauvegarde(): MouvementFluideSauvegarde = MouvementFluideSauvegarde(
    id = id,
    interventionId = interventionId,
    equipementId = equipementId,
    fluide = fluide,
    sens = sens.name,
    masseKg = masseKg,
    prixAchatKg = prixAchatKg,
    le = le.toEpochMilli(),
    modifieLe = modifieLe.toEpochMilli(),
)

/**
 * `null` pour un sens inconnu : comme un statut, c'est une valeur fixe de
 * l'application et non du texte libre, et le fichier entier sera refusé. Sur
 * une ligne de registre, deviner serait particulièrement malvenu — confondre
 * un ajout et une récupération inverse le bilan d'une installation.
 */
internal fun MouvementFluideSauvegarde.versMouvement(): MouvementFluide? {
    val direction = SensFluide.entries.firstOrNull { it.name == sens } ?: return null
    return MouvementFluide(
        id = id,
        interventionId = interventionId,
        equipementId = equipementId,
        fluide = fluide,
        sens = direction,
        masseKg = masseKg,
        prixAchatKg = prixAchatKg,
        le = Instant.ofEpochMilli(le),
        modifieLe = Instant.ofEpochMilli(modifieLe),
    )
}

internal fun PiecePosee.versSauvegarde(): PiecePoseeSauvegarde = PiecePoseeSauvegarde(
    id = id,
    interventionId = interventionId,
    designation = designation,
    reference = reference,
    quantite = quantite,
    prixUnitaire = prixUnitaire,
    modifieLe = modifieLe.toEpochMilli(),
)

internal fun PiecePoseeSauvegarde.versPiece(): PiecePosee = PiecePosee(
    id = id,
    interventionId = interventionId,
    designation = designation,
    reference = reference,
    quantite = quantite,
    prixUnitaire = prixUnitaire,
    modifieLe = Instant.ofEpochMilli(modifieLe),
)

internal fun Devis.versSauvegarde(): DevisSauvegarde = DevisSauvegarde(
    id = id,
    numero = numero,
    clientId = clientId,
    clientNom = clientNom,
    equipementId = equipementId,
    equipementNom = equipementNom,
    objet = objet,
    statut = statut.name,
    tauxTva = tauxTva,
    tvaOfferte = tvaOfferte,
    assujettiTva = assujettiTva,
    creeLe = creeLe?.format(FORMAT_DATE),
    valableJusquau = valableJusquau?.format(FORMAT_DATE),
    modifieLe = modifieLe.toEpochMilli(),
)

/** `null` pour un statut inconnu, même raison que partout ailleurs. */
internal fun DevisSauvegarde.versDevis(): Devis? {
    val etat = StatutDevis.entries.firstOrNull { it.name == statut } ?: return null
    return Devis(
        id = id,
        numero = numero,
        clientId = clientId,
        clientNom = clientNom,
        equipementId = equipementId,
        equipementNom = equipementNom,
        objet = objet,
        statut = etat,
        tauxTva = tauxTva,
        tvaOfferte = tvaOfferte,
        assujettiTva = assujettiTva,
        creeLe = creeLe?.let { jourOuNull(it) },
        valableJusquau = valableJusquau?.let { jourOuNull(it) },
        modifieLe = Instant.ofEpochMilli(modifieLe),
    )
}

internal fun LigneDevis.versSauvegarde(): LigneDevisSauvegarde = LigneDevisSauvegarde(
    id = id,
    devisId = devisId,
    designation = designation,
    quantite = quantite,
    unite = unite,
    prixUnitaire = prixUnitaire,
    offerte = offerte,
    prixAchat = prixAchat,
    deplacement = deplacement,
    rang = rang,
)

internal fun LigneDevisSauvegarde.versLigne(): LigneDevis = LigneDevis(
    id = id,
    devisId = devisId,
    designation = designation,
    quantite = quantite,
    unite = unite,
    prixUnitaire = prixUnitaire,
    offerte = offerte,
    prixAchat = prixAchat,
    deplacement = deplacement,
    rang = rang,
)

internal fun Parametres.versSauvegarde(): ParametresSauvegarde = ParametresSauvegarde(
    technicien = technicien,
    attestation = attestation,
    themeSombre = themeSombre,
    modeGants = modeGants,
    chronoAuto = chronoAuto,
    tauxHoraire = tauxHoraire,
    coutHoraireInterne = coutHoraireInterne,
    coefficientMateriel = coefficientMateriel,
    tauxTva = tauxTva,
    assujettiTva = assujettiTva,
    entreprise = entreprise,
    entrepriseAdresse = entrepriseAdresse,
    entrepriseTelephone = entrepriseTelephone,
    entrepriseEmail = entrepriseEmail,
    entrepriseSiret = entrepriseSiret,
    logoFichier = logoFichier,
    adresseDepart = adresseDepart,
    modeDeplacement = modeDeplacement.name,
    prixKm = prixKm,
    prixHeureTrajet = prixHeureTrajet,
    minimumDeplacement = minimumDeplacement,
    refacturerPeages = refacturerPeages,
    delaiPaiementJours = delaiPaiementJours,
    tauxPenalitesRetard = tauxPenalitesRetard,
    coutAchat = coutAchat.name,
    saisieTtc = saisieTtc,
    ttcParLigne = ttcParLigne,
    sousTotaux = sousTotaux,
    modifieLe = modifieLe.toEpochMilli(),
)

/** Les réglages du fichier, ou `null` si l'un d'eux nomme une valeur inconnue. */
internal fun ParametresSauvegarde.versParametres(): Parametres? {
    // Un mode inconnu **fait refuser le fichier**, au même titre qu'un statut :
    // c'est une valeur fixe de l'application, pas un intitulé libre. Le ramener à
    // `KM` par défaut aurait facturé au kilomètre un artisan qui facture à
    // l'heure, sans que rien ne le signale.
    val mode = ModeDeplacement.entries.firstOrNull { it.name == modeDeplacement }
        ?: return null
    // Même règle : deviner le coût d'achat ferait marger sur le HT une
    // entreprise qui paie la TVA sans la récupérer, ou l'inverse.
    val cout = CoutAchat.entries.firstOrNull { it.name == coutAchat } ?: return null
    return Parametres(
        technicien = technicien,
        attestation = attestation,
        themeSombre = themeSombre,
        modeGants = modeGants,
        chronoAuto = chronoAuto,
        tauxHoraire = tauxHoraire,
        coutHoraireInterne = coutHoraireInterne,
    coefficientMateriel = coefficientMateriel,
        tauxTva = tauxTva,
        assujettiTva = assujettiTva,
        entreprise = entreprise,
        entrepriseAdresse = entrepriseAdresse,
        entrepriseTelephone = entrepriseTelephone,
        entrepriseEmail = entrepriseEmail,
        entrepriseSiret = entrepriseSiret,
        // Le nom vient de l'extérieur : même rempart que pour une photo. Une archive
        // nommant le logo `../databases/frigopro.db` ferait écrire hors du dossier.
        logoFichier = logoFichier?.let { StockagePhotos.nomSur(it) },
        adresseDepart = adresseDepart,
        modeDeplacement = mode,
        prixKm = prixKm,
        prixHeureTrajet = prixHeureTrajet,
        minimumDeplacement = minimumDeplacement,
        refacturerPeages = refacturerPeages,
        delaiPaiementJours = delaiPaiementJours,
        tauxPenalitesRetard = tauxPenalitesRetard,
        coutAchat = cout,
        saisieTtc = saisieTtc,
        ttcParLigne = ttcParLigne,
        sousTotaux = sousTotaux,
        modifieLe = Instant.ofEpochMilli(modifieLe),
    )
}

internal fun Trajet.versSauvegarde(): TrajetSauvegarde = TrajetSauvegarde(
    id = id,
    devisId = devisId,
    depart = depart,
    arrivee = arrivee,
    distanceKm = distanceKm,
    dureeMinutes = dureeMinutes,
    peages = peages,
    peagesConnus = peagesConnus,
    allerRetour = allerRetour,
    offert = offert,
    origine = origine.name,
    calculeLe = calculeLe?.toEpochMilli(),
    modifieLe = modifieLe.toEpochMilli(),
)

/** `null` si l'origine est inconnue : le fichier est alors refusé en entier. */
internal fun TrajetSauvegarde.versTrajet(): Trajet? {
    val source = OrigineTrajet.entries.firstOrNull { it.name == origine } ?: return null
    return Trajet(
        id = id,
        devisId = devisId,
        depart = depart,
        arrivee = arrivee,
        distanceKm = distanceKm,
        dureeMinutes = dureeMinutes,
        peages = peages,
        peagesConnus = peagesConnus,
        allerRetour = allerRetour,
        offert = offert,
        origine = source,
        calculeLe = calculeLe?.let(Instant::ofEpochMilli),
        modifieLe = Instant.ofEpochMilli(modifieLe),
    )
}

/**
 * Une date du fichier, ou `null` si elle est mal formée.
 *
 * Contrairement à la date d'une intervention, ces dates-là sont accessoires —
 * une mise en service inconnue n'empêche pas de restaurer une machine — et
 * une valeur illisible se perd plutôt que de faire refuser toute l'archive.
 */
private fun jourOuNull(valeur: String): LocalDate? =
    runCatching { LocalDate.parse(valeur, FORMAT_DATE) }.getOrNull()


// — Les tables arrivées avec le format 5 ————————————————————————————————————

internal fun Technicien.versSauvegarde(): TechnicienSauvegarde = TechnicienSauvegarde(
    id = id,
    nom = nom,
    modifieLe = modifieLe.toEpochMilli(),
)

internal fun TechnicienSauvegarde.versTechnicien(): Technicien = Technicien(
    id = id,
    nom = nom,
    modifieLe = Instant.ofEpochMilli(modifieLe),
)

internal fun PointChecklist.versSauvegarde(): PointChecklistSauvegarde = PointChecklistSauvegarde(
    id = id,
    interventionId = interventionId,
    libelle = libelle,
    fait = fait,
    rang = rang,
    modifieLe = modifieLe.toEpochMilli(),
)

internal fun PointChecklistSauvegarde.versPoint(): PointChecklist = PointChecklist(
    id = id,
    interventionId = interventionId,
    libelle = libelle,
    fait = fait,
    rang = rang,
    modifieLe = Instant.ofEpochMilli(modifieLe),
)

internal fun Prestation.versSauvegarde(): PrestationSauvegarde = PrestationSauvegarde(
    id = id,
    designation = designation,
    categorie = categorie.name,
    prixUnitaire = prixUnitaire,
    unite = unite,
    parUnite = parUnite,
    rang = rang,
    modifieLe = modifieLe.toEpochMilli(),
)

/**
 * `null` pour une famille inconnue : comme un statut, c'est une valeur fixe de
 * l'application et non du texte libre, et le fichier entier sera refusé.
 */
internal fun PrestationSauvegarde.versPrestation(): Prestation? {
    val famille = CategoriePrestation.entries.firstOrNull { it.name == categorie } ?: return null
    return Prestation(
        id = id,
        designation = designation,
        categorie = famille,
        prixUnitaire = prixUnitaire,
        unite = unite,
        parUnite = parUnite,
        rang = rang,
        modifieLe = Instant.ofEpochMilli(modifieLe),
    )
}

internal fun VerificationFluide.versSauvegarde(): VerificationFluideSauvegarde =
    VerificationFluideSauvegarde(
        fluide = fluide,
        verifieLe = verifieLe.toEpochMilli(),
        par = par,
    )

/**
 * Un nom de fluide est du texte libre — il peut désigner un fluide que cette
 * version ne connaît pas encore — et ne peut donc pas rendre un fichier
 * illisible. Il est seulement normalisé, pour que « r410a » et « R-410A »
 * désignent bien la même courbe.
 */
internal fun VerificationFluideSauvegarde.versVerification(): VerificationFluide =
    VerificationFluide(
        fluide = Fluides.normaliser(fluide),
        verifieLe = Instant.ofEpochMilli(verifieLe),
        par = par,
    )

internal fun Facture.versSauvegarde(): FactureSauvegarde = FactureSauvegarde(
    id = id,
    numero = numero,
    clientId = clientId,
    clientNom = clientNom,
    clientAdresse = clientAdresse,
    interventionId = interventionId,
    devisId = devisId,
    equipementNom = equipementNom,
    objet = objet,
    statut = statut.name,
    tauxTva = tauxTva,
    tvaOfferte = tvaOfferte,
    assujettiTva = assujettiTva,
    emiseLe = emiseLe?.format(FORMAT_DATE),
    echeanceLe = echeanceLe?.format(FORMAT_DATE),
    tauxPenalites = tauxPenalites,
    payeeLe = payeeLe?.format(FORMAT_DATE),
    relanceeLe = relanceeLe?.format(FORMAT_DATE),
    nature = nature.name,
    factureOrigineId = factureOrigineId,
    factureOrigineNumero = factureOrigineNumero,
    factureOrigineEmiseLe = factureOrigineEmiseLe?.format(FORMAT_DATE),
    modifieLe = modifieLe.toEpochMilli(),
)

/**
 * `null` pour un statut ou une nature inconnus, même raison que partout
 * ailleurs.
 */
internal fun FactureSauvegarde.versFacture(): Facture? {
    val etat = StatutFacture.entries.firstOrNull { it.name == statut } ?: return null
    val genre = NatureFacture.entries.firstOrNull { it.name == nature } ?: return null
    return Facture(
        id = id,
        numero = numero,
        clientId = clientId,
        clientNom = clientNom,
        clientAdresse = clientAdresse,
        interventionId = interventionId,
        devisId = devisId,
        equipementNom = equipementNom,
        objet = objet,
        statut = etat,
        tauxTva = tauxTva,
        tvaOfferte = tvaOfferte,
        assujettiTva = assujettiTva,
        emiseLe = emiseLe?.let { jourOuNull(it) },
        echeanceLe = echeanceLe?.let { jourOuNull(it) },
        tauxPenalites = tauxPenalites,
        payeeLe = payeeLe?.let { jourOuNull(it) },
        relanceeLe = relanceeLe?.let { jourOuNull(it) },
        nature = genre,
        factureOrigineId = factureOrigineId,
        factureOrigineNumero = factureOrigineNumero,
        factureOrigineEmiseLe = factureOrigineEmiseLe?.let { jourOuNull(it) },
        modifieLe = Instant.ofEpochMilli(modifieLe),
    )
}

internal fun LigneFacture.versSauvegarde(): LigneFactureSauvegarde = LigneFactureSauvegarde(
    id = id,
    factureId = factureId,
    designation = designation,
    quantite = quantite,
    unite = unite,
    prixUnitaire = prixUnitaire,
    offerte = offerte,
    prixAchat = prixAchat,
    rang = rang,
)

internal fun LigneFactureSauvegarde.versLigne(): LigneFacture = LigneFacture(
    id = id,
    factureId = factureId,
    designation = designation,
    quantite = quantite,
    unite = unite,
    prixUnitaire = prixUnitaire,
    offerte = offerte,
    prixAchat = prixAchat,
    rang = rang,
)

internal fun MesureEnregistree.versSauvegarde(): MesureSauvegarde = MesureSauvegarde(
    id = id,
    prisLe = prisLe.toEpochMilli(),
    fluide = fluide,
    mode = mode,
    application = application,
    detendeur = detendeur,
    bpBar = bpBar,
    hpBar = hpBar,
    aspirationC = aspirationC,
    liquideC = liquideC,
    repriseC = repriseC,
    soufflageC = soufflageC,
    exterieurC = exterieurC,
    evaporationC = evaporationC,
    condensationC = condensationC,
    surchauffeK = surchauffeK,
    sousRefroidissementK = sousRefroidissementK,
    saisiesManuelles = saisiesManuelles,
    interventionId = interventionId,
    interventionLibelle = interventionLibelle,
    equipementId = equipementId,
    equipementNom = equipementNom,
    clientNom = clientNom,
    notes = notes,
    latitude = latitude,
    longitude = longitude,
    lieu = lieu,
    origineLieu = origineLieu.name,
    meteoTemperatureC = meteoTemperatureC,
    meteoHumiditePourcent = meteoHumiditePourcent,
    meteoPressionMerHpa = meteoPressionMerHpa,
    meteoVentMs = meteoVentMs,
    meteoVentDirectionDeg = meteoVentDirectionDeg,
    meteoNebulositePourcent = meteoNebulositePourcent,
    meteoSymbole = meteoSymbole,
    meteoValableLe = meteoValableLe?.toEpochMilli(),
    meteoSource = meteoSource,
    serie = serie,
    modifieLe = modifieLe.toEpochMilli(),
)

/** `null` sur une origine de lieu inconnue : le fichier entier est alors refusé. */
internal fun MesureSauvegarde.versMesure(): MesureEnregistree? {
    val origine = OrigineLieu.entries.firstOrNull { it.name == origineLieu } ?: return null
    return MesureEnregistree(
        id = id,
        prisLe = Instant.ofEpochMilli(prisLe),
        fluide = fluide,
        mode = mode,
        application = application,
        detendeur = detendeur,
        bpBar = bpBar,
        hpBar = hpBar,
        aspirationC = aspirationC,
        liquideC = liquideC,
        repriseC = repriseC,
        soufflageC = soufflageC,
        exterieurC = exterieurC,
        evaporationC = evaporationC,
        condensationC = condensationC,
        surchauffeK = surchauffeK,
        sousRefroidissementK = sousRefroidissementK,
        saisiesManuelles = saisiesManuelles,
        interventionId = interventionId,
        interventionLibelle = interventionLibelle,
        equipementId = equipementId,
        equipementNom = equipementNom,
        clientNom = clientNom,
        notes = notes,
        latitude = latitude,
        longitude = longitude,
        lieu = lieu,
        origineLieu = origine,
        meteoTemperatureC = meteoTemperatureC,
        meteoHumiditePourcent = meteoHumiditePourcent,
        meteoPressionMerHpa = meteoPressionMerHpa,
        meteoVentMs = meteoVentMs,
        meteoVentDirectionDeg = meteoVentDirectionDeg,
        meteoNebulositePourcent = meteoNebulositePourcent,
        meteoSymbole = meteoSymbole,
        meteoValableLe = meteoValableLe?.let(Instant::ofEpochMilli),
        meteoSource = meteoSource,
        serie = serie,
        modifieLe = Instant.ofEpochMilli(modifieLe),
    )
}

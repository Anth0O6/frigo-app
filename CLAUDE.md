# FrigoPro

Application Android native destinée aux techniciens frigoristes en tournée.
Elle affiche les interventions d'une journée, se déplace d'un jour à l'autre ou
d'une semaine à l'autre, et permet de les créer, les modifier, les supprimer et
de suivre leur avancement, chacune rangée sous un type que le technicien nomme
lui-même dans les Réglages.

Chaque intervention s'ouvre sur **ce qui s'y est vraiment passé** : un
chronomètre qui se met en pause et reprend, les relevés frigorifiques (BP, HP,
surchauffe, sous-refroidissement), les mouvements de fluide consignés au
registre, les pièces posées, des photos avant/après, et un compte-rendu que le
client signe du doigt. Les relevés alimentent une **aide au dépannage** qui
propose des pistes — jamais un verdict — et le contrôle qui tranche chacune.

Un onglet Clients tient le carnet des clients — adresse et téléphone compris — ainsi que le
parc de machines de chaque client : plaque signalétique, fluide et charge,
photos, échéance du contrôle d'étanchéité et historique. Un onglet Factures
permet de chiffrer sur place, **déplacement compris** : temps de trajet,
kilomètres et péages, au km, à l'heure ou les deux, avec un plancher et le choix
de l'offrir. Il porte aussi les **factures** : une intervention terminée ou un
devis accepté en devient une, elle s'envoie par courriel ou par message, se
pointe payée, et se relance quand l'échéance est passée. Depuis la tournée,
appeler un client ou ouvrir l'itinéraire tient en un geste.

Un **plan de maintenance préventive** répond à l'autre question du métier : non
plus « qu'est-ce qui est tombé en panne ? » mais « qu'est-ce que le calendrier me
doit ? ». Des gammes — une liste de points et une cadence, de la ronde
journalière au contrôle annuel — s'affectent à autant de machines qu'il faut, les
échéances se déduisent de la dernière visite, et une attestation d'entretien se
remet au client en fin d'année. Les données sont persistées localement, et
exportables dans une archive de sauvegarde.

Les Outils ouvrent aussi les **instruments connectés** : manifolds, manos,
pinces, thermomètres et vacuomètres Elitech et testo, en Bluetooth. On les
nomme (« Pince aspi »), on leur donne un rôle et une couleur, et ils
alimentent une mesure en direct — surchauffe et sous-refroidissement calculés
sur les courbes de FrigoPro —, un **test de pression** compensé en température
et un **tirage au vide** jugé sur sa remontée.

## Stack

| Élément | Choix |
| --- | --- |
| Langage | Kotlin |
| UI | Jetpack Compose + Material 3 |
| Persistance | Room (SQLite local), KSP pour la génération |
| Travail différé | WorkManager, pour le seul rappel des factures échues |
| Polices | Roboto, celle du système (aucune police embarquée depuis la refonte « Professional Minimal ») |
| minSdk / targetSdk / compileSdk | 26 / 36 / 36 |
| Build | Gradle (wrapper committé), AGP, catalogue de versions `gradle/libs.versions.toml` |
| JDK | 17 (source/target et `jvmTarget`) |
| Package | `com.frigopro.app` |

`minSdk 26` donne accès à `java.time` nativement : aucun *desugaring* n'est
nécessaire pour `LocalDate` et `LocalTime`.

## Structure

```
.
├── app/
│   ├── build.gradle.kts            # configuration du module applicatif
│   ├── schemas/                    # schémas Room exportés (migrations)
│   ├── src/test/java/com/frigopro/app/  # tests JVM (voir « Tests »)
│   └── src/main/
│       ├── AndroidManifest.xml
│       ├── java/com/frigopro/app/
│       │   ├── FrigoProApplication.kt  # porte le conteneur de dépendances
│       │   ├── ConteneurApp.kt         # assemblage base ← dépôt
│       │   ├── MainActivity.kt         # unique activité, héberge l'arbre Compose
│       │   ├── RapportPlantage.kt      # le dernier plantage, lu au lancement suivant
│       │   ├── data/               # modèle, base et source de données
│       │   │   ├── Intervention.kt
│       │   │   ├── Client.kt
│       │   │   ├── TypeIntervention.kt
│       │   │   ├── TypeInterventionDao.kt
│       │   │   ├── TypeInterventionRepository.kt
│       │   │   ├── Equipement.kt
│       │   │   ├── Photo.kt
│       │   │   ├── Chrono.kt              # le temps passé, et son arithmétique
│       │   │   ├── Fluide.kt              # GWP, classe ISO 817, périodicité 517/2014
│       │   │   ├── RegistreFluides.kt     # ce qu'un contrôle demande à voir
│       │   │   ├── Conversions.kt         # huit familles d'unités, affines
│       │   │   ├── PuissanceEchangee.kt   # débit × ρ × cp × Δt, dans les trois sens
│       │   │   ├── CourbesSaturation.kt   # bulle et rosée, calculées, 23 fluides
│       │   │   ├── ChampMagnetique.kt     # ce qu'un magnétomètre sait dire, et pas plus
│       │   │   ├── VerificationFluide.kt  # « j'ai recoupé cette courbe »
│       │   │   ├── Depannage.kt           # les pistes déduites des relevés
│       │   │   ├── DepannageDaikin.kt     # sondes Daikin R32 et contrôles du défaut F3
│       │   │   ├── Releve.kt              # relevés, fluide, pièces posées
│       │   │   ├── Devis.kt               # devis, lignes, et les totaux partagés
│       │   │   ├── ChiffrageTtc.kt        # HT ↔ TTC, et les sous-totaux par famille
│       │   │   ├── Facture.kt             # facture et avoir, lignes, échéance, relance et solde
│       │   │   ├── FactureDao.kt
│       │   │   ├── FactureRepository.kt    # numérote, fige, et refuse d'effacer
│       │   │   ├── RappelsFactures.kt      # le rappel du matin, et rien d'autre
│       │   │   ├── Benefice.kt            # ce qui reste dans la poche, par période
│       │   │   ├── Deplacement.kt         # tarif, trajet, et ce qu'il facture
│       │   │   ├── ServiceItineraire.kt   # le contrat, et la lecture de la réponse
│       │   │   ├── ItineraireRelais.kt    # la connexion vers le relais d'itinéraire
│       │   │   ├── MesureEnregistree.kt   # une mesure gardée, son lieu et sa météo
│       │   │   ├── EnregistrementContinu.kt # la courbe gardée sans qu'on le demande
│       │   │   ├── Meteo.kt               # la lecture de MET Norway et du géocodage
│       │   │   ├── MeteoEnLigne.kt        # la seule autre classe qui ouvre une connexion
│       │   │   ├── Localisation.kt        # la seule à connaître LocationManager
│       │   │   ├── MiseAJour.kt           # la dernière Release GitHub, lue et comparée
│       │   │   ├── MiseAJourEnLigne.kt    # la troisième classe qui ouvre une connexion
│       │   │   ├── InstallationApk.kt     # la seule à remettre une APK à l'installateur
│       │   │   ├── ExportMesures.kt       # CSV pour un tableur, JSON pour une IA
│       │   │   ├── Parametres.kt          # les réglages, en une seule ligne
│       │   │   ├── Prestation.kt          # technicien, checklist, catalogue
│       │   │   ├── Degressif.kt           # un prix par rang d'unité
│       │   │   ├── Rentabilite.kt         # ce qu'une intervention coûte
│       │   │   ├── Materiel.kt            # fournisseurs, articles, deux stocks
│       │   │   ├── MaterielDao.kt
│       │   │   ├── MaterielRepository.kt
│       │   │   ├── LectureTarif.kt        # un devis fournisseur lu, par son arithmétique
│       │   │   ├── LecteurDevis.kt        # la seule classe qui reconnaît du texte
│       │   │   ├── ScansDevis.kt          # une page photographiée, effacée sitôt lue
│       │   │   ├── Substitution.kt        # par quoi remplacer un fluide
│       │   │   ├── Maintenance.kt         # gammes, cadences, échéances dérivées
│       │   │   ├── MaintenanceDao.kt
│       │   │   ├── MaintenanceRepository.kt
│       │   │   ├── AttestationMaintenance.kt # ce qu'un contrat a reçu
│       │   │   ├── CatalogueDao.kt
│       │   │   ├── CatalogueRepository.kt
│       │   │   ├── Initiales.kt           # « KB », une seule fois pour quatre écrans
│       │   │   ├── Numerotation.kt        # INT-2605-018, DEV-2605-007
│       │   │   ├── SuiviDao.kt
│       │   │   ├── SuiviRepository.kt
│       │   │   ├── DevisDao.kt
│       │   │   ├── DevisRepository.kt
│       │   │   ├── EquipementDao.kt
│       │   │   ├── EquipementRepository.kt
│       │   │   ├── RangementPhotos.kt     # ce que le dépôt attend du stockage
│       │   │   ├── StockagePhotos.kt      # les images, dans files/photos/
│       │   │   ├── StockageDocuments.kt   # les PDF à envoyer, dans le cache
│       │   │   ├── ReductionPhoto.kt      # arithmétique de la réduction
│       │   │   ├── Sauvegarde.kt          # format du fichier de sauvegarde
│       │   │   ├── SauvegardeRepository.kt
│       │   │   ├── ArchiveSauvegarde.kt   # l'archive : le json et les images
│       │   │   ├── FichiersExternes.kt    # fichiers désignés par l'utilisateur
│       │   │   ├── Convertisseurs.kt
│       │   │   ├── Migrations.kt
│       │   │   ├── InterventionDao.kt
│       │   │   ├── ClientDao.kt
│       │   │   ├── FrigoProDatabase.kt
│       │   │   ├── InterventionRepository.kt
│       │   │   ├── ClientRepository.kt
│       │   │   └── instruments/           # Bluetooth des instruments (voir « Instruments connectés »)
│       │   │       ├── Octets.kt          # CRC-16 Modbus, lectures gros/petit-boutistes
│       │   │       ├── Grandeurs.kt       # Grandeur, Mesure, Lecture : ce qu'on a appris
│       │   │       ├── Identification.kt  # qui est cet appareil, d'après sa publicité
│       │   │       ├── TramesElitech.kt   # protocole AA 55 (et FF 55, AT, expérimentaux)
│       │   │       ├── TramesTesto.kt     # protocole SACP de testo
│       │   │       ├── Pilotes.kt         # caractéristiques, ouverture, relances
│       │   │       ├── Corrections.kt     # le décalage d'une sonde, le zéro des pressions
│       │   │       ├── Postes.kt          # qui mesure quoi : BP, HP, aspiration…
│       │   │       ├── CalculFrigo.kt     # saturations, surchauffe, sous-refroidissement
│       │   │       ├── Diagnostic.kt      # sept indicateurs, signatures des causes, stabilité
│       │   │       ├── EauGlacee.kt       # clim à eau : unité, vanne, groupe, pompe
│       │   │       ├── Essais.kt          # test de pression, tirage au vide
│       │   │       ├── InstrumentsConnus.kt  # le registre, nommé par le technicien
│       │   │       ├── ServiceMesures.kt  # la mesure qui continue application quittée
│       │   │       └── GestionnaireInstruments.kt  # le seul à connaître android.bluetooth
│       │   └── ui/                 # écrans, ViewModels et thème
│       │       ├── FrigoProApp.kt      # coquille : les six onglets et la roue des Réglages
│       │       ├── EcranDemarrage.kt  # logo, anneau et nom, le temps que ce soit prêt
│       │       ├── Dates.kt            # formats et conversions de dates
│       │       ├── ActionsExternes.kt  # appel et itinéraire (intentions Android)
│       │       ├── LigneTournee.kt     # intervention + fiche de son client
│       │       ├── EtatFormulaire.kt
│       │       ├── FormulaireIntervention.kt
│       │       ├── SelecteurDate.kt
│       │       ├── InterventionsScreen.kt # les morceaux d'une journée, et la feuille de saisie
│       │       ├── PlanningRoute.kt     # Semaine | Entretien
│       │       ├── InterventionsViewModel.kt
│       │       ├── RechercheGlobaleViewModel.kt # le même champ, hors des interventions
│       │       ├── EtatFicheClient.kt
│       │       ├── FicheClient.kt      # l'édition des coordonnées, en feuille
│       │       ├── EcranClient.kt      # la page d'un client : le pivot de l'onglet
│       │       ├── ClientsScreen.kt
│       │       ├── ClientsViewModel.kt
│       │       ├── SelectionMachines.kt # cocher un parc : zone et gamme en lot
│       │       ├── EcranCarnets.kt     # l'Atelier : magasin, fournisseurs, outils
│       │       ├── EcranMagasin.kt     # l'inventaire, atelier et camion
│       │       ├── EcranFournisseurs.kt # le carnet, filtré, et le catalogue
│       │       ├── EcranSaisiePrix.kt   # un tarif fournisseur, ligne après ligne
│       │       ├── EtatSaisiePrix.kt    # ce qui est tapé, ce qui se propose
│       │       ├── EtatImportFournisseur.kt # un devis fournisseur repris sur un devis
│       │       ├── FeuilleImportFournisseur.kt # la marge demandée, ligne par ligne
│       │       ├── SaisiePrixViewModel.kt
│       │       ├── MaterielViewModel.kt
│       │       ├── DialoguePaliers.kt  # le prix par rang d'unité
│       │       ├── EcranIntervention.kt # les cinq volets d'une intervention
│       │       ├── OngletReleves.kt     # chrono, relevés frigorifiques, fluide
│       │       ├── OngletPieces.kt      # pièces posées, photos avant/après
│       │       ├── OngletRapport.kt     # compte-rendu, et tracé de la signature
│       │       ├── InterventionViewModel.kt
│       │       ├── InterventionRoute.kt
│       │       ├── EcranDepannage.kt    # les pistes, et le contrôle qui tranche
│       │       ├── DialogueSignature.kt # signer au doigt, puis rasteriser
│       │       ├── EcranSemaine.kt      # le planning des cinq jours ouvrés
│       │       ├── FriseHoraire.kt      # le temps en hauteur, les créneaux dessus
│       │       ├── EcranAujourdhui.kt   # Aujourd'hui : « et maintenant ? », puis la journée
│       │       ├── AccesRapides.kt      # les raccourcis de l'accueil, après ce qui presse
│       │       ├── AujourdhuiViewModel.kt
│       │       ├── AujourdhuiRoute.kt
│       │       ├── OngletFiche.kt       # créneau, adresse, machine, checklist
│       │       ├── CouleurStatut.kt     # deux dimensions réduites à une couleur
│       │       ├── DevisScreen.kt
│       │       ├── SectionDeplacement.kt  # le déplacement dans un devis
│       │       ├── DevisViewModel.kt
│       │       ├── DocumentImprime.kt   # un document imprimable, quel qu'il soit
│       │       ├── DocumentDevis.kt     # ce que le devis imprimé dit
│       │       ├── DocumentFacture.kt   # ce que la facture imprimée dit
│       │       ├── DocumentRapport.kt   # ce que le compte-rendu imprimé dit
│       │       ├── DocumentRegistre.kt  # ce que le registre des fluides dit
│       │       ├── EcranFactures.kt     # la liste, la facture, et ses gestes
│       │       ├── FacturesViewModel.kt
│       │       ├── CarteBenefice.kt     # le bénéfice du jour à « depuis le début »
│       │       ├── MiseEnPageDevis.kt   # l'arithmétique de la page A4
│       │       ├── PdfDevis.kt          # le seul à connaître Canvas
│       │       ├── EtatReglette.kt      # pression ↔ température, et le côté
│       │       ├── FeuilleReglette.kt   # la réglette, curseur et avertissement
│       │       ├── EcranPreventif.kt     # l'Entretien : ce que le calendrier doit, par statut
│       │       ├── FeuilleVisite.kt      # consigner une visite, et ses points
│       │       ├── EcranTourneeSite.kt   # la tournée d'un site : cocher, consigner en lot
│       │       ├── SectionPlanMachine.kt # le plan d'une machine, sur sa fiche
│       │       ├── SectionGammes.kt      # créer et tenir une gamme
│       │       ├── MaintenanceViewModel.kt
│       │       ├── DocumentAttestation.kt # ce que l'attestation imprimée dit
│       │       ├── EcranOutils.kt       # les outils de l'Atelier, et le cadre d'un outil
│       │       ├── OutilsCalculs.kt     # convertisseur, bilan, F-Gas, fiche fluide
│       │       ├── OutilSubstitution.kt # par quoi remplacer, et à quel prix
│       │       ├── OutilDaikin.kt       # le F3 pas à pas, et une sonde comparée à sa table
│       │       ├── OutilChampMagnetique.kt # bobine alimentée, aimant, contacteur collé
│       │       ├── LecteurChamp.kt     # la seule classe qui parle au magnétomètre
│       │       ├── OutilsViewModel.kt
│       │       ├── FicheMachine.kt      # plaque, fluide, étanchéité, tendance
│       │       ├── SectionsReglages.kt  # une page des Réglages par section
│       │       ├── Nombres.kt           # virgule décimale à la saisie
│       │       ├── Recherche.kt         # accents repliés, mots cherchés séparément
│       │       ├── composants/          # le vocabulaire visuel commun
│       │       ├── instruments/         # accueil, recherche, fiche, mesure,
│       │       │                        # sources, essais, PDF d'un essai,
│       │       │                        # mesures enregistrées
│       │       ├── EcranPlantage.kt     # le rapport montré après un plantage
│       │       ├── EcranEquipement.kt  # photos et historique d'une machine
│       │       ├── EquipementsViewModel.kt
│       │       ├── PhotoChargee.kt     # décodage d'une image à la demande
│       │       ├── VisionneusePhoto.kt # une photo en plein écran
│       │       ├── DialogueIntitule.kt # saisie d'un intitulé ou d'un nom
│       │       ├── DialoguePrestation.kt # créer, retarifer, retirer
│       │       ├── ReglagesScreen.kt
│       │       ├── ReglagesViewModel.kt
│       │       ├── SectionSauvegarde.kt # l'export et la restauration, dans les Réglages
│       │       ├── SectionMiseAJour.kt  # chercher, télécharger, installer la nouvelle version
│       │       ├── MiseAJourViewModel.kt
│       │       ├── SauvegardeViewModel.kt
│       │       └── theme/
│       └── res/                    # chaînes, couleurs, thème XML, icône,
│                                   # chemins du FileProvider (xml/)
├── design/                         # le logo source et le script qui en tire
│                                   # les icônes (voir « Icône »)
├── donnees/                        # `genere-courbes.py` : les courbes de
│                                   # saturation, calculées par CoolProp
├── relais/                         # le relais d'itinéraire : il tient la clé
│                                   # pour que l'utilisateur n'ait rien à faire
├── gradle/libs.versions.toml       # versions centralisées
├── gradle/wrapper/                 # wrapper committé (jar inclus)
├── .github/workflows/build.yml     # CI : tests, APK et Release (sur main)
└── .github/workflows/checks.yml    # CI : tests et compilation (sur une branche)
```

## Architecture

Découpage en trois couches, sens de dépendance `ui → data` uniquement :

- **`data`** — `Intervention` (date, heure, client, ville, type, statut, notes)
  et `Client` (nom, ville) sont à la fois modèles du domaine et
  entités Room ; les deux se confondent tant que le stockage épouse le domaine, et se
  sépareront le jour où ils divergeront. `Convertisseurs` traduit les types
  `java.time` en colonnes : dates et heures sont stockées en texte de largeur
  fixe, ce qui les rend **triables et comparables directement en SQL** — c'est
  ce sur quoi reposent le `WHERE date = :date` et le `ORDER BY heure` du DAO.
  `InterventionRepository` expose un `Flow` par journée et deux écritures
  (`enregistrer`, `supprimer`) ; Room réémet le `Flow` à chaque écriture, donc
  l'UI se remet à jour sans que personne n'ait à la prévenir.
  `Client` porte aussi l'adresse et le téléphone, qui peuvent rester vides —
  c'est le cas normal, le carnet se remplissant depuis les interventions où
  seuls le nom et la ville sont demandés ; `appelable` et `localisable` disent à
  l'écran ce qu'il peut proposer.
  `TypeIntervention` est la liste des types, **vide au premier lancement** :
  « fuite de fluide » et « entretien préventif » sont le vocabulaire d'un métier,
  pas celui d'une entreprise. L'intervention en porte à la fois le lien
  (`typeId`) et une copie de l'intitulé (`typeLibelle`), et c'est ce doublon qui
  réconcilie deux exigences contradictoires : le lien permet de répercuter un
  renommage sur les tournées passées, la copie garantit qu'une intervention
  affiche toujours quelque chose — celle d'avant la liste, qui ne peut désigner
  aucun type, comme celle dont le type a été supprimé depuis. Le type est
  **facultatif** : l'exiger alors que la liste démarre vide interdirait la
  première saisie. `TypeInterventionDao` est la seule classe à écrire dans deux
  tables, par `@Transaction` : un type renommé sans ses interventions, ou
  l'inverse, laisserait la base incohérente.
  `Equipement` est le parc d'un client, et `Photo` ce qu'on en a photographié.
  La fiche d'une machine ne porte **qu'un nom d'usage** : marque, modèle et
  numéro de série sont écrits sur la plaque signalétique, et la photographier
  vaut mieux que les retaper sur un toit. La contrepartie est assumée — un
  numéro de série ne se cherche pas en texte, il se lit sur la photo — et ces
  champs s'ajouteront par une migration le jour où commander une pièce depuis
  l'application aura un sens. L'intervention porte `equipementId` et
  `equipementNom`, même couple lien / copie que pour le type et pour les mêmes
  raisons. `EquipementDao` touche trois tables par `@Transaction` : supprimer une
  machine doit effacer ses photos, détacher ses interventions et disparaître d'un
  bloc — et, depuis le multi-split, faire le même travail pour chacune de ses
  unités.
  `Equipement.zone` dit **où la machine se trouve sur le site** — « toiture »,
  « linéaire surgelés », « local technique » —, et c'est la maintenance
  préventive qui l'a rendue nécessaire, à partir d'un seuil précis : une ronde
  journalière sur **cinquante** machines produit chaque matin une liste de
  cinquante lignes, qu'on ne parcourt pas. On parcourt un site zone par zone, et
  la liste doit suivre le trajet des pieds plutôt que l'ordre alphabétique. En
  dessous d'une dizaine la question ne se posait pas, et c'est pourquoi ce champ
  n'existait pas.
  **Du texte libre, et non une table.** Une zone n'a ni adresse, ni historique,
  ni photos : ce n'est pas une entité, c'est une étiquette. Lui donner sa table
  aurait demandé un écran pour la créer, une règle pour la supprimer et une
  propagation de renommage — tout cela pour une chaîne. La contrepartie est
  connue et assumée : le texte libre dérive, « Toiture » et « toit »
  cohabiteront. C'est pour cela que la saisie **propose les zones déjà
  employées** (`zonesDe`), exactement comme l'écran des fournisseurs filtre sur
  la ville, qui est aussi du texte libre sur `Client`. La liste est **dérivée,
  jamais stockée** : elle *est* l'ensemble des valeurs posées sur les machines, et
  une table à côté aurait pu contenir une zone que plus rien n'emploie — ou
  manquer celle qu'une restauration vient d'apporter. Vide veut dire **non
  rangée** et non « zone sans nom » : la machine remonte sous « Sans zone »
  plutôt que de disparaître, parce qu'une machine qu'on ne voit nulle part est une
  machine qu'on n'entretient pas.
  Une machine peut porter des **unités intérieures** : un bi-split est un groupe
  extérieur et deux unités, et non trois machines au même rang. Le lien est un
  `parentId` sur la même table plutôt qu'une table à part : une unité est une
  machine — elle se nomme, se photographie, porte un historique — et lui donner sa
  propre table aurait doublé les quatre écrans qui la montrent. `GroupeMachines`
  réunit un groupe et ses unités, et **le compte d'unités est dérivé, jamais
  stocké** : un champ `nombreUnites` aurait dérivé à la première unité arrivée
  autrement que par l'écran qui l'incrémente — une restauration de sauvegarde, par
  exemple. La hiérarchie n'a **qu'un seul niveau**, et c'est une décision de l'UI
  et non une limite du modèle : `parentId` autoriserait un arbre de profondeur
  quelconque, qui demanderait un écran sachant le parcourir pour un besoin qui
  n'existe pas — un split se branche sur un groupe, pas sur un autre split.
  Les images ne vont pas en base : SQLite n'est pas un entrepôt de fichiers, et
  une photo dans une colonne alourdirait chaque lecture de la ligne. Elles vivent
  dans `files/photos/`, la base ne portant que leur nom — un chemin absolu
  changerait d'une installation à l'autre, et une sauvegarde restaurée sur un
  autre téléphone doit retrouver ses images. Toute photo entrante est **réduite**
  (`ReductionPhoto`, grand côté à 2048) : l'original de l'appareil photo ne sert
  à rien et se paierait dans l'archive de sauvegarde. `EquipementRepository` est
  le seul endroit où la base et les fichiers avancent ensemble, et toujours dans
  le même ordre — la ligne d'abord, le fichier ensuite : une ligne sans fichier se
  voit à l'écran, un fichier sans ligne ne se voit nulle part. `RangementPhotos`
  est l'interface qui permet d'éprouver cette coordination sans Android ;
  `StockagePhotos` en est la seule implémentation, et la seule à connaître
  `BitmapFactory`, l'EXIF et le `FileProvider`.
  `Technicien` porte le même couple lien / copie que le type et la machine, et
  pour la même raison : un renommage suit les tournées passées, une suppression
  coupe le lien et laisse le nom — une tournée de mars doit continuer de dire qui
  l'a faite. `PointChecklist` est **recopié** sur chaque intervention plutôt que
  référencé : le modèle peut changer sans réécrire ce qu'on avait demandé de
  vérifier aux interventions passées. Trois de ses quatre points par défaut sont
  des obligations réglementaires, et c'est pour cela qu'ils sont là plutôt que
  laissés à la mémoire ; la liste est posée à l'**ouverture** d'une intervention
  et non à sa création, pour qu'une intervention saisie la semaine dernière la
  reçoive aussi.
  `Prestation` est le catalogue d'où se chiffrent les devis. Il est **livré avec
  ses intitulés et sans ses prix** : « recharge R-449A » est le vocabulaire d'un
  métier, un tarif horaire celui d'une entreprise, et un prix inventé partirait
  chez un vrai client sans que personne ne l'ait relu — une ligne à zéro euro se
  voit et appelle une correction. Deux chemins le posent et **partagent le même
  SQL** (`SQL_CATALOGUE_INITIAL`) : `MIGRATION_7_8` pour un téléphone déjà garni
  de tournées, le `onCreate` de Room pour une installation neuve. Les laisser
  diverger reviendrait à livrer deux applications différentes selon l'ancienneté
  du téléphone. Une prestation peut se compter **par unité intérieure** : poser un
  bi-split double la main-d'œuvre sans doubler le forfait de déplacement, et les
  deux cas cohabitent donc dans le catalogue. La case ne fait que **pré-remplir**
  la quantité de la ligne de devis, qui reste modifiable : une deuxième unité au
  même étage ne coûte pas le même temps qu'une deuxième trois étages plus haut, et
  proposer est utile là où imposer serait faux. Son `@ColumnInfo(defaultValue)`
  est le seul indispensable du projet — voir [Prestation] pour ce qu'il a coûté de
  l'oublier.
  Le montant d'un devis n'est pas recopié sur sa ligne : il est la somme de ses
  lignes, et le recopier serait s'exposer à ce qu'il cesse d'être juste après une
  modification. `DevisDao.observerTotaux` les calcule tous en un `GROUP BY`,
  d'où sortent `DevisChiffre` et les compteurs de l'accueil comme de l'onglet — et
  son `CASE WHEN offerte = 0` est ce qui en écarte les lignes offertes.
  **Un devis facturé est figé**, et c'est la facture qui le fige, pas le
  statut : « Accepté » se pose d'un doigt et doit pouvoir se reprendre.
  `DevisRepository.estFige` (`DevisDao.estFacture`, une facture quel qu'en soit
  le statut) fait refuser toute écriture — lignes, en-tête, déplacement, TVA
  offerte, suppression — et l'écran ne propose plus les gestes. Une ligne de
  devis se modifie par sa boîte (désignation, quantité, unité, prix, offerte,
  retrait confirmé) : le toucher **offrait** la ligne, geste commercial
  accidentel, et l'appui long la supprimait sans rien demander. Le devis désigne
  sa machine dans le parc du client (`onMachine`, ou la machine de
  l'intervention dont il naît), et c'est elle qui fait proposer le nombre
  d'unités.
  **Offrir la TVA est une remise commerciale égale à son montant, pas un taux
  ramené à zéro.** La distinction n'est pas cosmétique : la taxe reste due, et un
  document annonçant « TVA 0 % » alors qu'on y est assujetti serait faux — c'est
  l'entreprise qui en répondrait. Le devis porte donc la TVA à son taux, puis la
  remise en dessous. Une **ligne offerte garde son prix** pour la même raison,
  barré à l'écran comme au PDF : une remise qu'on ne voit pas n'est pas un
  argument de vente, et remettre le prix à zéro aurait interdit de reprendre le
  geste sans ressaisir. `assujettiTva` est **recopié** sur chaque devis comme
  `tauxTva`, et pour la même raison : franchir le seuil de la franchise en base ne
  doit pas faire apparaître de la TVA sur un devis envoyé il y a six mois.
  `Parametres.MENTION_FRANCHISE` est nommée plutôt que recopiée — elle paraît à
  l'écran et sur le PDF, et les laisser diverger ferait partir chez un client une
  formule qui n'est pas celle du code général des impôts.
  **La facturation du déplacement** est le seul endroit de l'application qui
  sorte du téléphone. `Trajet` porte les chiffres d'un **aller** — distance, durée,
  péage — et `allerRetour` est une décision de facturation appliquée au calcul, non
  une distance déjà doublée : stocker le double aurait figé ce choix, et cocher la
  case après coup aurait laissé un chiffre faux sans que rien ne le signale. Le
  résultat d'un calcul est en revanche **stocké et jamais recalculé** : un
  itinéraire est un fait daté venu de l'extérieur, et un devis de mars doit rester
  chiffrable en février suivant, sans réseau et sans que le prix ait bougé parce
  qu'une autoroute a ouvert. C'est l'inverse exact des échéances F-Gas, qui se
  recalculent parce qu'elles ne découlent que de la date du dernier contrôle.
  `peagesConnus` est séparé du montant, et ce n'est pas un raffinement : « pas de
  péage sur ce trajet » et « je n'en sais rien » valent tous deux zéro dans une
  colonne de chiffres et ne valent pas la même chose sur un devis.
  Le déplacement **devient des lignes de devis ordinaires** (`LignesDeplacement`)
  plutôt qu'un second chemin vers le total, et c'est la décision centrale : tout ce
  qui existait fonctionne alors sans retouche — le `GROUP BY` des totaux, la TVA,
  la pagination du PDF, et « offrir » qui est déjà porté par `LigneDevis.offerte`
  et s'affiche barré. Un total parallèle aurait demandé de toucher sept endroits,
  chacun avec ses tests, pour dire la même chose. La contrepartie est assumée :
  `Trajet` garde les données d'entrée, les lignes en sont l'expression commerciale,
  et le marqueur `LigneDevis.deplacement` permet de refaire *les siennes* sans
  toucher à celles qu'on a saisies — une retouche à la main sur une ligne de
  déplacement est donc perdue au recalcul suivant, et c'est pourquoi le recalcul ne
  se déclenche jamais tout seul.
  **Les quantités sont arrondies avant de servir**, et c'est le point le plus
  subtil de tout le calcul : la quantité s'imprime sur le devis à deux décimales,
  si bien qu'un montant calculé sur la valeur exacte ne retomberait pas sur la
  ligne que le client a sous les yeux. Trente-cinq minutes aller-retour font
  1,1666… h ; la ligne annonce « 1,17 h » et doit valoir 1,17 × le tarif, sinon
  elle se contredit toute seule. On facture douze secondes de plus, ce qui est sans
  conséquence, là où un devis qui ne s'additionne pas fait rappeler. Le **plancher**
  ne s'applique qu'au trajet et jamais aux péages, qui sont des débours : les
  fondre dedans les ferait disparaître sur les courtes distances — celles,
  justement, où le plancher joue. Il produit une ligne de **forfait** et non un
  tarif kilométrique déduit : annoncer « 3 km à 8,33 € » aurait inventé un tarif
  pour justifier le montant, et un tarif qu'un client peut opposer au trajet
  suivant.
  `CourbesSaturation` porte les courbes bulle / rosée de vingt-trois fluides.
  Elles sont **calculées** et non recopiées : `donnees/genere-courbes.py` les
  produit avec CoolProp, l'implémentation libre des équations d'état de référence.
  La première version avait été écrite de mémoire, et elle avait un défaut
  caractéristique — les corps purs anciens justes, **tous les mélanges récents
  trop bas**, le R-449A de 4,80 bar au lieu de 6,15 à 0 °C, soit plus de 8 K
  d'erreur sur la rosée. La leçon n'est pas « mieux recopier » mais **ne plus
  recopier** : une valeur douteuse se recontrôle en relançant le script, et le
  tableau ne se retouche donc jamais à la main — une correction faite là et pas
  dans le script serait reperdue au calcul suivant. Le format reste une chaîne
  relisible ligne à ligne contre une table constructeur, pour la même raison
  qu'avant : ces valeurs doivent pouvoir être contrôlées par quelqu'un qui n'écrit
  pas de code. **Qui les a recoupées reste une donnée de l'utilisateur** et va en
  base (`VerificationFluide`) — la marque ne commande plus rien, elle dit avec
  quelle table du commerce la courbe a été confrontée, ce qui a un sens sur un
  parc servi par deux fournisseurs. Rien n'est extrapolé hors de la plage
  calculée, et la courbe du CO₂ s'arrête au point critique : au-delà il n'y a plus
  de saturation, et un chiffre inventé serait le plus nuisible là précisément.
  `ClasseSecurite` porte la classification ISO 817 des fluides du catalogue. Elle
  commande la façon de travailler : l'inflammabilité décide des outils, du brasage
  et de la charge admise dans un local, la toxicité de la ventilation. Le libellé
  porte le **sens** et pas seulement le code, parce que « A2L » ne dit rien à qui
  n'a pas la table en tête — et un code faux passerait alors inaperçu là où une
  mention « faiblement inflammable » sur un R-410A sauterait aux yeux. Comme le
  GWP, rien n'est deviné : un fluide inconnu n'a pas de classe, le dire
  ininflammable sans rien en savoir étant le genre de supposition qui met le feu à
  un local technique. `PeriodiciteControle.pour` modélise enfin le **détecteur de
  fuite fixe**, qui double les intervalles (art. 4 § 3) ; son défaut est *sans*
  détecteur, et ce défaut est un choix — annoncer un contrôle trop tôt fait perdre
  une heure, trop tard expose à une sanction. Doubler une absence d'obligation ne
  veut rien dire : une machine non soumise le reste.
  La machine porte désormais ce fait (`Equipement.detecteurFuite`), et les écrans
  ne calculent plus une échéance qu'à travers `EtatEtancheite.de(machine)` : la
  fiche et l'accueil recopiaient chacun fluide, charge et date, et c'est
  exactement ainsi qu'un champ ajouté manque à l'un des deux — la même machine
  due en 2026 sur l'accueil et en 2027 sur sa fiche. `calculer` exige donc le
  détecteur **sans défaut**, à la différence de `pour`, dont le défaut ne sert
  plus qu'à l'outil F-Gas. La fiche dit quand la périodicité a été doublée
  (`doubleeParDetecteur`, faux sur une machine non soumise), parce qu'une
  échéance qui recule d'un an sans explication se lit comme une erreur. La case
  de saisie écarte en toutes lettres le détecteur **portatif** : tout frigoriste
  en a un dans sa caisse, et seul un système installé à demeure double
  l'intervalle. Le détecteur **suit la duplication**, comme la zone : c'est un
  équipement de l'installation et non un acte, le fluide et la charge qui
  décident aussi de la périodicité suivent déjà, et la copie n'ayant pas de
  dernier contrôle, il ne recule aucune échéance à lui seul.
  `Conversions` décrit chaque unité comme une **fonction affine** de la référence
  de sa famille. Porter un décalage pour toutes — alors qu'il ne sert qu'aux
  températures — évite deux codes de conversion dont un seul serait éprouvé. La
  distinction qui compte est celle entre une **température** et un **écart de
  température** : 10 °C valent 50 °F, mais un écart de 10 K vaut 18 °F, et les
  confondre se paie sur une surchauffe. Ce sont deux familles séparées, et la
  conversion de l'une vers l'autre est refusée. Les facteurs sont les valeurs
  exactes des définitions, pas des arrondis, qu'un recopiage de proche en proche
  ferait dériver. `PuissanceEchangee` porte `P = débit × ρ × cp × Δt` dans ses
  **trois sens**, parce que les trois se posent sur le terrain ; un seul chemin
  aurait laissé passer une division inversée dans les deux autres. Les valeurs des
  caloporteurs sont données à une condition de référence, dite dans le modèle et
  reprise à l'écran : la masse volumique de l'air varie de près de moitié entre une
  chambre froide et une toiture en août, et le résultat est un **ordre de grandeur
  juste**, pas un relevé de réception.
  **Le magasin** (`Materiel.kt`) tient ce qu'on achète, ce qu'on en a, et chez
  qui. Le fil qui relie ses trois tables est le **prix d'achat**, la seule donnée
  qui manquait pour savoir ce qu'une pièce rapporte. `Marge` en tire trois
  grandeurs et refuse de les confondre : 100 € acheté, 150 € vendu font 50 € de
  marge brute, 33 % de **taux de marque** et un **coefficient** de 1,5.
  « 50 % de marge » n'est ni vrai ni faux, c'est ambigu — et l'ambiguïté se règle
  en nommant les trois plutôt qu'en choisissant, exactement comme la séparation
  entre une température et un écart de température. Rien n'est stocké : un
  troisième champ aurait cessé d'être juste au premier prix d'achat qui monte.
  Rien n'est deviné non plus — sans prix d'achat la marge est **inconnue**, pas
  nulle, même règle que le GWP d'un fluide hors catalogue.
  **Deux stocks**, parce que la question n'est pas « est-ce que j'en ai ? » mais
  « est-ce que j'en ai *ici* ? » : ce qui est à l'atelier ne dépanne personne à
  40 km, ce qui est dans le camion n'est pas là pour demain. Le manque est
  dérivé (`quantite < minimum`) et jamais stocké ; un seuil à zéro veut dire
  « pas de seuil » et non « seuil à zéro », sans quoi tout article épuisé
  alerterait — y compris celui qu'on commande à la demande, et une alerte qui se
  déclenche toujours est une alerte qu'on cesse de lire. Un mouvement
  **additionne** au lieu d'écraser, ce qui le rend juste quand deux écrans
  l'appellent coup sur coup, et un transfert atelier → camion ne prend jamais
  plus que ce qu'il y a. L'unicité `(articleId, lieu)` est portée par le **seul
  index unique du projet**, et c'est une règle et non une optimisation : deux
  lignes « atelier » donneraient deux comptes contradictoires sans que rien ne
  dise lequel est bon.
  **Le catalogue d'un fournisseur est un lien, pas un import.** Un catalogue n'a
  pas de format d'échange et change sans prévenir ; l'aspirer reviendrait à tenir
  une copie fausse au premier changement de tarif — le genre de faux qui part
  ensuite sur un devis. La préférence est un booléen et non une note : on n'a pas
  d'avis nuancé sur un fournisseur, on a celui qu'on appelle en premier et les
  autres, et il remonte en tête de liste plutôt que d'être marqué au milieu.
  **Le catalogue d'accessoires est livré garni d'intitulés et vide de prix**,
  exactement comme celui des prestations, et c'est la même raison qui l'exige
  en plus fort. Trente-huit accessoires — goulottes de climatisation et leurs
  angles, cuivre frigorifique en couronne, liaisons pré-isolées, pompes de
  relevage, évacuation des condensats, châssis et consoles de groupe extérieur,
  finition et fixation — arrivent par `MIGRATION_19_20` avec leur désignation et
  leur unité, et **rien d'autre** : ni prix, ni référence, ni fournisseur. Un
  prix de distributeur **n'est pas une donnée publique** : ce que facture une
  enseigne est le tarif du fabricant moins une remise négociée qui dépend du
  compte, si bien qu'un chiffre pris ailleurs serait faux de plusieurs dizaines
  de pour cent — dans le sens qui rogne la marge sans que rien ne le signale. Et
  la couronne de cuivre est une **matière première** dont le prix suit le cours
  du métal : figée en base, elle serait fausse avant la fin du mois. La
  référence est vide pour une raison plus bête mais aussi nette — une référence
  inventée se dicte au téléphone à une agence qui ne la connaît pas, et coûte
  l'appel.
  Le **fournisseur par article** est vide lui aussi, et c'est le point le moins
  évident : les deux enseignes vendent toutes ces familles, si bien que trancher
  d'avance afficherait à l'écran une certitude qu'on n'a pas. Un prix et son
  fournisseur arrivent **ensemble** — celui du tarif d'où le prix est tiré —, et
  les deux se posent donc au remplissage. Ce qui est **su** est en revanche
  posé : les deux fournisseurs, avec l'adresse de leur catalogue en ligne, ce
  qui est la seule façon honnête de donner le prix du jour.
  La désignation porte **sa famille d'abord** — « Goulotte clim 80x60 — angle
  plat » et non « Angle plat pour goulotte 80x60 » : `MaterielRepository.magasin`
  trie par désignation avec un collateur français, et c'est le seul ordre que
  l'écran connaisse. L'inverse aurait dispersé une même famille entre les A et
  les G. Les sections et les diamètres sont ceux du commerce courant, à reprendre
  sur le tarif du fournisseur retenu : une désignation se corrige d'un renommage
  et elle se lit, au contraire d'un prix.
  `Degressif.kt` porte le **prix par rang d'unité** : entretenir un split coûte
  100 €, la deuxième unité 80, la troisième 70. C'est un prix par unité qui
  décroît et non une remise sur le total — le déplacement et la mise en route
  sont payés par la première. La lecture est **par rang et non par tranche**, et
  les deux diffèrent : trois unités font 100 + 80 + 70 = 250 € et non 3 × 70.
  Celle-ci est la lecture du métier, et surtout la seule qui ne fasse jamais
  *baisser* la facture quand on ajoute une unité — un test tient cette propriété.
  Le rang 1 n'est pas un palier : c'est `Prestation.prixUnitaire`, et le
  dupliquer l'aurait fait diverger au premier changement de tarif. La dégression
  **devient des lignes de devis ordinaires** (`LignesDegressives`), comme le
  déplacement avant elle et pour les mêmes raisons — et c'est aussi ce qui la
  rend visible pour le client, là où un prix moyenné l'aurait cachée.
  Elle est posée à l'**ajout** : choisir au catalogue une prestation comptée par
  unité qui porte des paliers fait confirmer le nombre d'unités — proposé
  d'après la machine du devis —, montre les tranches et leur total, puis pose
  une ligne par tranche (`DevisRepository.ajouterLignes`). Elle **n'était appelée
  par aucun écran** jusque-là, si bien que les paliers réglés aux Réglages
  n'avaient aucun effet. Une fois posées, ce sont des lignes ordinaires :
  changer leur quantité ne redécoupe pas les tranches, faute d'un lien entre une
  ligne et sa prestation — l'ajouter demanderait une colonne. Un brouillon de
  facture puise dans le catalogue à quantité 1, sans dégression : elle se pose
  sur le devis, que la facture reprend.
  `Substitutions` répond à « par quoi remplacer ce fluide, et pourquoi celui-là
  plutôt que l'autre ? ». **Ce n'est jamais un verdict**, comme `Depannage` : la
  table connaît des familles de fluides, pas *cette* machine — le compresseur,
  son année et sa garantie décident, et le renvoi au constructeur est en tête de
  l'écran plutôt qu'en pied de page, parce que lu après avoir choisi il ne sert
  plus à rien. Rien n'y est extrapolé : un fluide absent n'a aucune piste, et
  rapprocher deux fluides « parce qu'ils se ressemblent » serait plus grave
  qu'un GWP deviné — c'est un compresseur qui le paie. Rien n'y est recopié non
  plus : `EcartFluides` tire le GWP et la classe du catalogue, le glissement des
  courbes calculées, si bien qu'une correction de GWP se répercute seule. Une
  **hausse** de GWP s'affiche comme telle : une conversion de prolongation
  alourdit le bilan, et le taire laisserait croire que toute conversion est un
  progrès.
  `RentabiliteIntervention` dit ce qu'une intervention a coûté et ce qu'elle
  rapporte — et **nomme ce qu'elle ignore**, ce qui est le point : c'est une
  marge sur *coûts directs*, pas un résultat d'exploitation. Le véhicule,
  l'assurance, l'outillage, le local et les heures de bureau n'y entrent pas,
  faute d'une clé de répartition que l'application n'a pas à inventer. Le taire
  serait pire que de le dire : un technicien qui lirait « 256 € de marge » en
  croyant que c'est ce qui lui reste facturerait trop bas l'année suivante.
  `Parametres.coutHoraireInterne` est **distinct** de `tauxHoraire` : entre ce
  qu'une heure coûte et ce qu'elle se facture il y a le salaire chargé, et c'est
  tout l'écart qu'on mesure. Les intervertir donnerait une marge négative sur une
  intervention rentable, et un test fige la distinction. Zéro veut dire « non
  renseigné » : le calcul se déclare alors **non chiffrable** plutôt que
  d'afficher une marge égale à la recette — un chiffre juste par accident ne se
  distingue pas d'un vrai. Les prix d'achat sont **recopiés sur la ligne**
  (`PiecePosee.prixAchat`, `MouvementFluide.prixAchatKg`) et non lus dans le
  magasin au moment du calcul : une intervention de mars doit rester chiffrable
  en mars, et sur un fluide dont le tarif a doublé en un an l'écart n'est pas
  anecdotique. Le fluide **récupéré** ne coûte rien — c'est une reprise, et
  l'imputer reviendrait à se faire payer deux fois le même kilo.
  `initialesDe` est partagée : quatre écrans la dérivaient chacun à sa façon, et
  elles divergeaient déjà — « L'Épicerie du coin » donnait « L » sur l'un et
  « LÉ » sur l'autre.
  **Supprimer un client** est le seul endroit du projet où deux traitements
  opposés se croisent dans une même transaction, et c'est ce qui en faisait une
  décision plutôt qu'un bouton. Ce qui **n'existe que par le client est effacé** :
  son parc, les photos de ce parc, et ses sites — un site est l'adresse d'une
  enseigne et n'a pas de sens sans elle, et chaque site repasse par le même
  chemin, si bien qu'il emporte son propre parc. La récursion s'arrête là : le
  carnet est un arbre à un seul niveau. Ce qui **raconte ce qui s'est passé est
  gardé, lien coupé** : interventions, devis, factures. C'est le couple lien /
  copie du type et de la machine, et il compte double ici — effacer une
  intervention aurait emporté le temps chronométré, les relevés et la signature
  du client, et effacer une facture aurait creusé un trou dans une séquence dont
  la continuité est précisément ce qu'un contrôle vérifie. `ClientDao` est donc
  devenu une classe abstraite, comme `EquipementDao` et `TypeInterventionDao` et
  pour la même raison : un client à moitié supprimé serait pire qu'un client
  qu'on ne peut pas supprimer. Les **fichiers image** ne sont pas du ressort de
  SQLite — le dépôt les relève avant la transaction, parce qu'après plus aucune
  ligne ne dit lesquels étaient là, et les efface après, dans l'ordre que tout le
  projet suit : la base d'abord, les fichiers ensuite.
  Le geste est sur la **fiche ouverte** et non en appui long sur la carte du
  carnet, à la différence d'un devis : celle-ci montre déjà le parc et plusieurs
  boutons, et un appui long y aurait effacé un client pendant qu'on cherchait une
  machine. La confirmation nomme ce qui part **et ce qui reste**, le second
  comptant autant — la crainte qui retient le doigt est celle d'effacer une année
  de tournées, et ce n'est pas ce qui se produit.
  `ClientRepository` tient le carnet. Son tri passe par un `Collator` français
  plutôt que par SQL : `COLLATE NOCASE` ne replie pas les accents et rejetterait
  « Élise » après « Zoé ». `trouverOuCreer` est ce qui remplit le carnet — une
  intervention chez un client inconnu l'y inscrit au passage, sans écran dédié.
  La recherche du carnet, les parcs dépliés et « voir tout le parc » vivent dans
  `ClientsViewModel`, sur le modèle de `MaterielViewModel.recherche` : l'écran du
  carnet quitte la composition quand une machine s'ouvre, et contrôler cinq
  machines d'un site obligeait à refaire cinq fois recherche et dépliage. Une
  recherche qui désigne des machines (`parcTrouve`) déplie la carte **sur elles
  seules** ; elle cherche aussi la zone. Une unité ouverte se referme sur son
  groupe, le retour étant retenu à l'ouverture depuis son `parentId`. Une
  machine, un article ou un fournisseur créés s'ouvrent aussitôt ; une unité
  reste sur la fiche de son groupe, pour poser les unités d'un bi-split à la
  suite. Les dates d'une machine — mise en service, dernier contrôle — se
  choisissent **au calendrier**, avec « Effacer » : tapées en AAAA-MM-JJ, une
  saisie mal formée devenait `null` sans un mot, et l'échéance F-Gas disparaissait.
  **La page d'un client est le pivot de l'onglet Clients** (`EcranClient`).
  Toucher une carte du carnet ne l'édite plus : elle ouvre en plein onglet ce
  qu'on veut savoir en arrivant chez lui ou en décrochant quand il appelle — ce
  qu'il doit, ses interventions à venir puis passées, ses devis en cours, son
  parc, ses sites, l'attestation d'entretien. Cela demandait de traverser trois
  onglets. L'ordre suit l'urgence : l'argent d'abord, parce qu'une facture échue
  change la conversation. La page **remplace** le carnet, une seule profondeur et
  un `BackHandler` ; ce qu'elle ouvre — facture, devis, intervention — change
  d'onglet par le ViewModel partagé de l'onglet visé, le chemin de l'accueil vers
  une facture à relancer. L'édition des coordonnées reste la feuille
  `FicheClient`, derrière « Modifier », et l'attestation l'a quittée pour la
  page. `ClientsViewModel` tient le client **par son identifiant**, comme la
  machine ouverte : une suppression referme la page d'elle-même, et un site
  revient à son enseigne. Le `DossierClient` filtre en mémoire les flux de
  toutes les interventions, factures et devis, et ne les fait couler **que page
  ouverte** (`flatMapLatest`), même règle que la recherche de la journée. Il ne
  retient que **ce client** — ses sites ont chacun leur page, et les mêler
  montrerait deux fois la même intervention et ferait lire à l'enseigne une dette
  qu'un site règle lui-même —, mais il compte les interventions **qu'on lui
  facture** en sous-traitance, parce que c'est à lui qu'on en parle. Le parc
  garde son pliage sur la carte du carnet, et se montre toujours déplié sur la
  page, où il est ce qu'on est venu voir.
- **`ui`** — `FrigoProApp` est la coquille : six onglets, **`Aujourd'hui`,
  `Planning`, `Clients`, `Factures`, `Atelier` et `Mesures`**, et les **Réglages en plein
  écran derrière une roue crantée**, qui masquent la barre du bas. C'est l'état
  issu de la réorganisation, et il prime sur l'historique qui suit, conservé
  parce qu'il dit pourquoi :
  - **Aujourd'hui** réunit « Maintenant » et « Jour » : la carte de ce qui se
    passe, les alertes, puis la journée (frise ou liste) et sa recherche ;
    `onRevenirAAujourdhui` y ramène, et toucher l'onglet déjà ouvert revient au
    début — sans fermer une feuille, une fiche ou une saisie de prix, qui
    tiennent une saisie pas encore écrite.
  - **Planning** (`PlanningRoute`, `VuePlanning`) porte `Semaine | Entretien` ;
    l'écran des gammes (`EcranGammes`) y vit, et non plus aux Réglages
    (`PageReglages.GAMMES` a disparu). Un jour ou une intervention touchés dans
    la semaine ouvrent Aujourd'hui sur eux.
  - **Clients** est un onglet seul : une échéance F-Gas de l'accueil y ouvre
    enfin la fiche de sa machine.
  - **Atelier** (`AtelierRoute`, `VueAtelier`) réunit `Magasin | Fournisseurs |
    Outils` ; l'outil ouvert est tenu par `OutilsViewModel`.
  - **Factures** s'ouvre sur `Factures | Devis`, la vue tenue par la coquille.
  - **Mesures** porte les instruments connectés (`InstrumentsRoute`,
    `VueInstruments`, la vue tenue par la coquille). Il a d'abord vécu comme un
    outil de l'Atelier, à trois touchers de la barre — trop loin pour ce qu'on
    ouvre à chaque mise en service, manomètres en main, et c'est l'utilisateur
    qui l'a demandé en onglet. C'est le **sixième**, et l'historique qui suit dit
    ce qu'avait coûté le précédent : des libellés abrégés. Ce coût-là n'est pas
    repayé : la barre est dessinée par `BarreOnglets` et non par la
    `NavigationBar` de Material, dont la marge entre éléments rognait
    « Planning » en « Plannin » ; chaque onglet prend sa part entière de la
    largeur. Le premier onglet s'appelle **Accueil**, le nom que lui donne la
    maquette de la refonte : « Aujourd'hui » ne tenait en 53 points qu'en Barlow
    condensé, et l'écran garde « Aujourd'hui » pour titre de sa journée.
    Rien n'est abrégé, et un septième demanderait de reprendre cette décision.
  - La feuille de saisie d'une intervention est posée **une seule fois, par la
    coquille**. Le retour système à la racine d'un onglet ramène à
    Aujourd'hui ; Réglages ouverts, il referme la page puis les Réglages.
  - **Les objets se désignent les uns les autres** : la fiche d'une
    intervention mène à la page de son client et à la fiche de sa machine,
    chaque ligne de l'historique d'une machine rouvre son intervention. Un nom
    qu'on lit sans pouvoir le toucher obligeait à changer d'onglet et à
    rechercher ce qu'on avait sous les yeux. Le chemin est toujours le même : le
    `ViewModel` partagé de l'onglet visé reçoit l'objet, la coquille change
    d'onglet. Une machine supprimée depuis ne laisse que son nom recopié, et sa
    carte n'est alors pas cliquable — un geste qui ne fait rien est pire qu'aucun.
  - La pastille de bascule suit le mode gants (`Cibles.pastille`, 40 / 52 dp).
  Ce qui suit, jusqu'à `VueTournee` et `TourneeRoute`, décrit l'organisation
  d'avant et ses raisons ; les noms supprimés (`VueTournee`, `TourneeRoute`,
  `VueCarnet`, `CarnetsRoute`) ne se cherchent plus dans le code.
  Avant : cinq onglets, `Tournée`,
  `Factures`, `Carnets`, `Outils` et `Réglages`, et la barre qui en change.
  **Trois de ces onglets portent plusieurs vues sous une bascule** — la tournée
  ses trois distances de lecture plus le préventif, la facturation ses deux
  documents, les carnets ses trois listes — et c'est la réponse constante du
  projet au fait que la barre est étroite : une bascule sous le titre plutôt
  qu'un onglet de plus. C'est aussi ce qui a permis au plan de maintenance
  d'arriver sans sixième onglet.
  Ils étaient **six**, et c'était un de plus que ce que Material recommande. La
  contrepartie ne se payait pas où on l'avait écrite : elle se payait sur les
  **libellés**, abrégés au point de ne plus rien dire — « Auj. » — et sur l'un
  d'eux qui **mentait**, l'onglet « Devis » ouvrant un écran intitulé
  « Facturation ». Le sixième a disparu en réunissant l'accueil et le planning,
  qui montraient **les mêmes interventions sous deux entrées différentes** sans
  que rien ne dise laquelle regarder : c'était le point le plus déroutant de
  l'application, et c'était aussi le plus facile à ne pas voir de l'intérieur.
  Un menu « plus » reste exclu : un onglet derrière un menu n'est pas un onglet,
  et celui-ci doit s'atteindre d'un pouce, gants aux mains.
  `VueTournee` porte les vues du premier onglet — `Maintenant`, `Jour`,
  `Semaine`, `Préventif`. Les trois premières ne sont pas trois écrans mais trois
  **distances de lecture** de la même chose : « et maintenant ? », « et le reste
  de la journée ? », « et le reste de la semaine ? ». La quatrième répond à une
  question d'une autre nature — « qu'est-ce que le calendrier me doit ? » — et
  c'est pourquoi elle ferme la rangée plutôt que de s'insérer entre les trois :
  les autres montrent du travail **daté**, celle-ci du travail **dû**, qui n'a
  pas encore d'heure. L'état vit dans
  `InterventionsViewModel` et non dans la coquille, à la différence du carnet
  ouvert : l'accueil et le planning partagent déjà ce ViewModel, si bien qu'une
  carte de l'accueil n'a rien à transporter pour ouvrir la semaine. On rouvre
  toujours sur `Maintenant` — revenir sur la vue qu'on avait quittée aurait
  rouvert le planning de jeudi prochain un mardi matin. `TourneeRoute` héberge
  les trois, **et l'intervention ouverte**, qui les remplace toutes : le
  branchement « une intervention est ouverte » et la feuille de saisie étaient
  auparavant recopiés dans l'accueil *et* dans le planning, et deux copies du
  même branchement finissent par ne plus se comporter pareil selon l'onglet d'où
  l'on vient.
  Le choix **frise / liste** de la journée n'entre pas dans cette bascule, et la
  distinction est le point à ne pas perdre : les trois vues sont une navigation,
  frise-ou-liste une préférence d'affichage. Il est donc **à côté** de la
  bascule, sur la même rangée mais séparé — une quatrième pastille aurait laissé
  croire à une quatrième destination. Il était auparavant dans la barre du haut,
  qui portait **quatre boutons carrés** sur la rangée du titre : jour précédent,
  jour suivant, frise/liste et le menu de sauvegarde. Le compte ne tenait pas —
  en mode gants les quatre laissaient une trentaine de points au titre, si bien
  que « Aujourd'hui » s'affichait « Auj… », exactement l'abréviation que la
  refonte de la barre du bas avait chassée, revenue en haut par le même
  mécanisme : un libellé qui paie la place qu'on a donnée aux boutons. Deux
  boutons en sont partis, la sauvegarde aux Réglages et frise/liste à la rangée
  d'en dessous, et le titre a de quoi se lire en entier. Il **ouvre le sélecteur
  de date et le dit** maintenant, par une icône de calendrier : un texte
  cliquable dont rien n'annonce qu'il l'est n'est pas une fonctionnalité — même
  règle que l'appui long doublé d'un bouton visible.
  **Chercher une intervention traverse les dates.** La vue du jour porte un champ
  de recherche, et dès qu'on y tape l'écran cesse d'être une journée pour devenir
  la liste des interventions qui correspondent, **toutes dates confondues**,
  groupées par jour et antichronologiques — on cherche presque toujours quelque
  chose de récent. La semaine, le bandeau du jour et la frise disparaissent
  alors : une pastille « mercredi » retenue au-dessus d'une intervention de mars
  ferait croire que l'une désigne l'autre. Le flux de **toutes** les
  interventions est le plus lourd du projet, et il ne coule donc que tant que la
  recherche n'est pas vide (`flatMapLatest` sur la saisie) : sans cela l'onglet le
  plus ouvert de l'application observerait la table entière en permanence pour
  n'afficher qu'une journée. Le retour système défait la recherche avant la vue,
  et changer de vue l'abandonne.
  **Le même champ cherche partout** (`RechercheGlobaleViewModel`) : clients,
  machines — par leur zone et par le nom de leur client, « carrefour toiture » —,
  factures, devis et articles paraissent au-dessus des interventions, chaque
  famille plafonnée à cinq et disant son compte complet. Un seul champ plutôt
  qu'un par onglet : on cherche une chose qu'on a en tête, pas un onglet. Chaque
  résultat s'ouvre dans son onglet par le chemin habituel — le `ViewModel`
  partagé reçoit l'objet, la coquille bascule —, et ses cinq flux ne coulent
  que tant que la saisie n'est pas vide, pour la même raison que celui des
  interventions.
  Le titre d'un écran nomme **la vue ouverte et non l'onglet** — « Devis », pas
  « Facturation » —, comme celui des carnets le faisait déjà : répéter le nom du
  groupe au-dessus d'une bascule laissait l'écran sans dire lequel des deux
  documents on regarde. **Quatre listes** y répondent
  ensemble et pour la même raison : les factures **à relancer**, les articles
  **à racheter**, les **visites préventives dues**, les **échéances F-Gas**.
  Aucune n'est stockée — un impayé, un manque, une visite due et une échéance se
  déduisent tous d'un seuil et d'une date, et un booléen en base serait faux le
  lendemain. Toutes sont **plafonnées à trois lignes** — « À relancer » ne l'était pas, et
  l'est désormais — : l'accueil alerte, les
  onglets tiennent le détail, et une liste de trente lignes ne serait plus lue.
  Celles des factures, du magasin et du préventif comptent le reste et y mènent ;
  une échéance F-Gas ouvre sa machine — un manque qui ne mène nulle part n'est
  pas une réponse à « et maintenant ? ».
  Les **visites** y sont arrivées en dernier, et avec un argument que les trois
  autres n'ont pas : c'est le seul travail du métier que **personne ne vient
  demander**. Un dépannage arrive par un appel, une facture par une échéance, un
  manque se voit en chargeant ; une ronde du matin oubliée ne se manifeste jamais
  — elle se découvre à la fin du contrat, quand le client compte les visites.
  Elles passent **avant** les échéances F-Gas, qui sont une obligation légale
  mais à des mois : un préavis de maintenance va de zéro à trente jours, et
  l'ordre de l'écran suit l'urgence et non la gravité. C'est pourquoi **la coquille tient le carnet ouvert** plutôt
  que `CarnetsRoute` : un état posé dans la route aurait été hors d'atteinte de
  l'accueil. `EcranAujourdhui` met en avant
  l'intervention en cours, ou à défaut la prochaine, et ne navigue **jamais**
  dans le temps : donner deux façons de changer de date conduirait à se demander
  laquelle des deux on regarde. Sa carte porte **« Démarrer »**, qui est le geste
  le plus fréquent de la journée : il demandait trois appuis — ouvrir la fiche,
  trouver le chronomètre dans le volet des relevés, le lancer — dont le premier
  n'apprenait rien à personne, puisqu'on sait chez qui l'on est et qu'on vient de
  s'y garer. Il passe par `InterventionRepository.basculerChrono`, le même chemin
  que le chronomètre de la barre du bas de l'intervention : **un seul endroit décide que le travail a
  commencé**, et le statut suit le chronomètre plutôt que d'être posé à part. Il
  disparaît dès que le temps tourne — un « Démarrer » sur une intervention en
  cours n'aurait su que la mettre en pause, ce que personne ne vient faire là —
  et un second appui ne met pas en pause : le doigt qui insiste ne veut jamais
  arrêter ce qu'il vient de lancer. Il prend l'intervention **en paramètre** et ne
  la lit pas dans `etat.value` : ce flux n'est collecté que par l'écran de
  l'intervention, et `.value` sur un flux que personne ne collecte reste à sa
  valeur initiale pour toujours — c'est le défaut qui avait fait partir des
  factures sans logo. Les échéances F-Gas qu'il annonce ne sont
  stockées nulle part — elles se recalculent (`EtatEtancheite`), une échéance en
  base étant fausse le lendemain d'un contrôle.
  **Un seul chemin par transition** (`GesteStatut`). La pastille d'une ligne
  faisait tourner le statut en boucle en écrivant le statut seul : « en cours »
  sans chronomètre, « terminé » sans arrêt du temps ni numéro — alors que
  « Facturer » paraît dès le statut terminé — et un appui de trop rouvrait une
  intervention close. Elle **démarre** une intervention planifiée par
  `basculerChrono`, comme « Démarrer », et **mène au volet Rapport** toutes les
  autres, où l'on fait signer puis où l'on clôture ; « Terminer » sur la carte en
  cours fait de même. La feuille ne propose plus « Terminé » et ne rouvre pas une
  intervention close, et le chronomètre d'une intervention close ne se relance
  plus — `basculerChrono` la rend telle quelle. La clôture est le seul chemin vers « terminé », et elle
  **demande confirmation** en disant ce qu'elle fait : le temps s'arrête, la
  référence est définitive. « Facturer » est sur le volet Rapport, où la clôture
  mène, et passe par `facturerIntervention` et `onAllerAuxFactures` — et non plus
  par le chemin du devis, qui laissait un devis vide et numéroté derrière chaque
  facture. `chronoAuto` vaut pour le seul passage en cours qui reste sans
  chronomètre — celui de la feuille — et y lance le temps quand il est activé ;
  il n'était lu nulle part.
  **Rien ne s'efface d'un frôlement** : un mouvement de fluide — donnée du
  registre — et une pièce posée se retiraient au simple toucher de leur ligne.
  Ils se retirent désormais par une corbeille visible puis une confirmation qui
  nomme ce qui part ; pour une pièce, elle dit qu'elle n'est pas remise au
  camion. La feuille porte l'**urgence**, qui s'affichait partout et ne se
  saisissait nulle part, et l'**adresse** et le **téléphone** du client,
  facultatifs, qui complètent sa fiche **là où elle est vide**
  (`ClientRepository.completer`) : un client créé depuis la tournée n'avait
  jamais ni Itinéraire ni Appeler, sans rien pour dire pourquoi. Le volet Fiche
  dit ce qui manque et y mène, le bouton grisé dit ce qui manque
  (`EtatFormulaire.manque`), et le chronomètre n'a plus qu'un bouton, celui de la
  barre du bas.
  Le planning offre deux vues de la même journée, et c'est délibéré : la liste
  dit ce qui vient ensuite, `FriseHoraire` dit **où sont les trous** — la seule
  question qui compte quand un client demande à être dépanné aujourd'hui. Les
  créneaux y sont posés en décalage absolu et non empilés, si bien que deux
  interventions qui se chevauchent se chevauchent à l'écran : un chevauchement
  est une erreur de planification, et il faut qu'elle se voie. Son amplitude
  horaire s'adapte à la journée au lieu d'être figée — une astreinte à 5 h
  sortirait d'une frise fixe, et une intervention invisible sur le planning est
  pire qu'un planning plus long.
  `CouleurStatut` réduit à une seule couleur les deux dimensions que le modèle
  garde séparées : l'avancement et l'urgence. Le modèle les sépare parce qu'une
  urgence reste une urgence une fois terminée ; l'écran n'a qu'une pastille à
  peindre. **Pas de graphe de
  navigation** : des sections sans lien hiérarchique se passent d'une pile
  arrière, et une variable
  `rememberSaveable` suffit. Une intervention, une machine ou un devis ouverts
  *remplacent* leur liste plutôt que de s'empiler dessus, ce qui garde une seule
  profondeur et un simple `BackHandler`. La bibliothèque de navigation s'imposera le jour
  d'une vraie destination à empiler ou d'un lien profond. Corollaire à ne pas
  perdre de vue : **c'est la coquille qui pose les marges des barres système**,
  et elle seule — la barre d'onglets porte celle du bas, et `FrigoProApp` pose
  celle du haut et des côtés. Les écrans qu'elle héberge passent donc
  `contentWindowInsets = WindowInsets(0, 0, 0, 0)` à leur `Scaffold`, et les deux
  `TopAppBar` restantes reçoivent le même `windowInsets`, sans quoi la marge
  serait comptée deux fois. La marge du haut vient de `safeDrawing` et non des
  seules barres système : sur un téléphone à appareil photo perforé, la découpe
  déborde de la barre d'état et masquerait le titre de l'écran. Les boîtes plein
  écran (`VisionneusePhoto`, `DialogueSignature`) sont des **fenêtres à part**,
  que la marge de la coquille n'atteint pas : elles la posent elles-mêmes.
  `InterventionsViewModel` détient la journée consultée
  (`StateFlow<LocalDate>`) et en dérive la liste par `flatMapLatest` : changer
  la date suffit à recharger l'écran. Il la rapproche du carnet par `combine`
  pour produire des `LigneTournee` — l'intervention *et* la fiche du client chez
  qui elle a lieu, `null` pour une ligne d'avant le carnet. Le rapprochement se
  fait là plutôt que par une jointure SQL : les deux flux sont déjà observés, et
  l'écran reçoit de quoi afficher comme de quoi agir. `ClientsViewModel` tient
  le carnet des clients sur le même modèle, `EtatFicheClient` jouant pour la fiche le
  rôle d'`EtatFormulaire` pour l'intervention. `EquipementsViewModel` tient le
  parc : la carte d'un client se déplie sur ses machines, et une machine s'ouvre
  en plein onglet — on y regarde des photos, ce qu'une feuille à mi-hauteur ne
  permet pas. Il retient la fiche ouverte **par son identifiant** et non par sa
  valeur : ce qu'affiche l'écran vient alors toujours de la base, si bien qu'un
  renommage s'y voit sans rien recopier et qu'une suppression le referme
  d'elle-même. Le retour système tient en un `BackHandler` : une seule profondeur
  à défaire ne justifie toujours pas un graphe de navigation. `PhotoChargee`
  décode une image à la taille demandée, sans bibliothèque de chargement : les
  fichiers sont locaux, peu nombreux et déjà réduits, et ce qu'une bibliothèque
  apporterait — cache réseau, préchargement — ne servirait à rien ici.
  `EcranCarnets` fait de l'onglet `Carnets` les **trois carnets** de l'entreprise :
  pour qui je travaille, chez qui j'achète, et ce que je transporte. Trois listes
  qu'on tient à jour, par opposition aux autres onglets qui montrent du
  temps — une tournée, une semaine — ou des documents. Le magasin est au milieu
  parce que c'est celui qu'on ouvre le plus souvent : chaque matin, avant de
  charger. `CadreCarnet` est leur coquille commune — titre, bascule, bouton
  d'ajout — et l'écran des clients y passe aussi plutôt que de garder son propre
  `Scaffold` : trois copies des mêmes marges divergent au premier ajustement,
  ce qui est exactement le travers que `ui.composants` existe pour éviter.
  **Le parc d'un client se coche**, et c'est la première sélection multiple de
  l'application. Elle comble le cas qui manquait entre « tout le parc » et
  « cette machine » : *ces douze meubles-là*. On y entre par « Sélectionner », en
  tête du parc déplié, ou par l'appui long sur une machine, qui la coche du même
  coup — l'appui long double le bouton et ne le remplace pas. Le carnet laisse
  alors place au **seul parc de ce client**, sous un bandeau qui ne défile pas :
  sortir, le compteur, un filtre sur le nom, la zone et le modèle, « Tout cocher »
  sur ce qu'on voit, et deux gestes. La sélection ne sort **jamais d'un parc**
  (`SelectionParc` porte un `clientId`, et un site est un client) : une zone est
  un endroit d'un site, et une sélection qui en traverserait deux rangerait des
  machines qu'on ne voit plus. Les **unités intérieures** y paraissent chacune
  sur sa ligne, en retrait sous leur groupe, alors que le carnet ne montre que
  les groupes : c'est la zone qui l'impose, le groupe étant en toiture et ses
  unités en salle, si bien que cocher un groupe ne coche pas ses unités. « Tout
  cocher » prend ce que le filtre laisse voir — « vitrine », puis tout — et c'est
  ce qui rend le geste tenable sur trois cents machines. Le retour système défait
  la sélection avant tout le reste, et le mode se referme sur le geste réussi :
  garder ouverte une sélection qui a servi inviterait à lui appliquer par
  mégarde le geste suivant.
  `EcranMagasin` montre **les deux endroits côte à côte** sur chaque article,
  parce que la question du terrain n'est pas « est-ce que j'en ai ? » mais
  « est-ce que j'en ai *ici* ? ». Ce qui manque remonte en tête avec un liseré,
  comme les factures échues sur l'accueil : la seule chose de l'écran qui appelle
  une action doit être la première qu'on voit. Les boutons `−` et `+` posent un
  **mouvement**, qui s'additionne à ce qu'il y avait et reste donc juste même si
  l'écran montre une valeur d'il y a une seconde ; la fiche écrit une quantité
  **absolue**, qui est le vrai inventaire. Les deux cohabitent parce qu'ils ne
  disent pas la même chose — l'un compte, l'autre corrige.
  **Poser une pièce se fait depuis le camion**, et c'est ce qui ferme la boucle
  entre l'inventaire et la marge : la boîte de saisie propose d'abord ce que le
  véhicule transporte, recopie le **prix d'achat du jour** sur la ligne
  (`PiecePosee.prixAchat`) et retranche la pièce du stock. Le prix est recopié et
  non relu plus tard dans le magasin, pour la raison qui vaut déjà pour le taux
  de TVA d'une facture : une intervention de mars doit rester chiffrable en mars.
  La **saisie libre reste ouverte** — un frigoriste passe chez un grossiste en
  cours de route, et lui interdire de noter la pièce tant qu'elle n'est pas au
  magasin l'aurait fait renoncer à la noter. Un article que le camion n'a plus
  reste choisissable, et la sortie descend le stock à zéro sans jamais passer en
  dessous : refuser la saisie aurait obligé à corriger l'inventaire avant de
  pouvoir rendre compte du travail. Retirer la ligne ensuite **ne remet rien au
  camion** : la ligne ne désigne pas l'article, et une pièce réellement posée
  puis effacée du compte-rendu n'est pas revenue dans le véhicule — le magasin se
  corrige depuis sa fiche, qui écrit une quantité absolue.
  `EcranFournisseurs` filtre par famille, par préférence et par **ville**. La
  ville et non le GPS : demander la permission de localisation pour trier une
  liste de numéros serait disproportionné — elle n'est demandée que pour situer
  une mesure enregistrée, au geste même — et c'est de toute façon la meilleure réponse, puisqu'on
  cherche un fournisseur près du *chantier* et non près d'où l'on tient son
  téléphone. Trois gestes ferment la question : appeler, l'itinéraire, et ouvrir
  le catalogue au navigateur (`Context.ouvrirLien`).
  **Les prix du magasin se saisissent d'un trait** (`EcranSaisiePrix`), et c'est
  le catalogue d'accessoires qui l'a rendu nécessaire : trente-huit lignes
  livrées sans prix demandaient trente-huit ouvertures de fiche, et la soirée ne
  se prendrait pas. Un bouton visible du magasin y mène et dit combien d'articles
  attendent un prix. Chaque ligne porte **en place** sa référence et ses deux
  prix, parce qu'on recopie un tarif ligne après ligne ; le **fournisseur se
  donne en lot** aux lignes cochées, parce qu'un tarif vient d'un seul
  fournisseur et que le choisir trente-huit fois serait trente-huit occasions de
  se tromper. « Sans prix » et le tri se jugent **sur la base et non sur la
  saisie** : une ligne qu'on remplit ne saute pas de sous le doigt au premier
  chiffre, elle quitte le filtre à l'enregistrement.
  Le **prix de vente se propose** à partir du prix d'achat et du coefficient
  matériel, arrondi au centime, par le même calcul que la feuille du matériel
  d'un devis — sans quoi un article tarifé ici ne retomberait pas sur le prix que
  le devis aurait proposé. Tapé à la main, il fait foi et aucun calcul ne
  l'écrase ; **vider son champ rend la main au coefficient**, seul geste qui le
  fasse. Une vente déjà en base est gardée si elle diffère de la proposition, et
  suit le calcul si elle vaut zéro ou n'était que cette proposition : c'est ce
  qui fait suivre la hausse d'un tarif sans retaper la vente de chaque ligne.
  Sans coefficient réglé, rien ne se propose, et l'écran le dit en menant aux
  Réglages, même règle que `ReglageManquant`.
  **Rien ne s'écrit avant « Enregistrer »**, et alors **une seule fois** :
  `MaterielRepository.enregistrerPrix` relit les articles, n'écrit que ceux qui
  ont réellement changé et les range par `enregistrerArticles`, dont Room fait
  une transaction. Une ligne retapée à l'identique ne prend pas de `modifieLe`
  neuf. `PrixArticle` ne porte que les quatre champs qu'un tarif apporte, si
  bien que la saisie se reporte sur l'article **lu au moment d'écrire** : un
  renommage fait dans la fiche entre-temps n'est pas écrasé, et un article
  supprimé n'est pas recréé par un prix. Le retour système, s'il reste des prix
  non enregistrés, **demande** : enregistrer, abandonner ou reprendre.
  L'enregistrement implicite aurait écrit un tarif à moitié relu, qui part
  ensuite sur des devis ; l'abandon silencieux aurait perdu une demi-heure sur un
  geste réflexe.
  **Un devis fournisseur se lit** (`LectureTarif`, `LecteurDevis`), depuis la
  saisie des prix : une photo de l'écran de l'agence ou un PDF reçu par courriel.
  Les prix nets d'un compte changent d'une semaine à l'autre et ne sont ceux de
  personne d'autre — ils ne vont donc **jamais dans le code, dans une migration
  ni dans un test**, le dépôt étant public : ils se lisent sur le téléphone, où
  ils restent, et les tests portent des chiffres inventés. Trois décisions.
  **Aucun format par enseigne** : une ligne de tarif se reconnaît à son
  arithmétique — une quantité fois un prix redonne le montant au centime —, ce
  qui vaut chez Richardson, chez GFF et ailleurs, avec ou sans remise, et écarte
  d'office les totaux, les adresses et un chiffre mal lu. **La lecture remplit la
  saisie et n'écrit rien** : tout ce que la saisie garantit vaut alors pour elle,
  relire avant « Enregistrer » compris, et le filtre passe sur « À enregistrer »
  pour montrer ce qui a été lu. **Le rapprochement ne se fait que par la
  référence** ; une ligne sans référence connue est proposée, avec au mieux une
  suggestion tirée de la désignation, et rapprochée d'un geste — ce qui pose la
  référence sur l'article, si bien que le devis suivant du même fournisseur passe
  seul. Créer un article depuis une ligne le fait naître **sans prix** : le prix
  attend « Enregistrer » comme les autres. La reconnaissance de caractères est
  celle de ML Kit, **modèle embarqué** et sur l'appareil : un PDF est dessiné page
  à page puis lu comme une photo, un seul chemin pour les deux. Elle alourdit
  l'APK de quelques mégaoctets, prix d'une lecture qui marche sans réseau.
  **Un devis papier se scanne** sans passer par la galerie : « Scanner un devis »
  ouvre l'appareil photo, qui écrit dans `cache/scans/` (`StockageScans`), et la
  page se lit par le même chemin qu'un fichier choisi — puis **s'efface, lue ou
  non**. Ses prix sont passés dans la saisie ; gardée, l'image emporterait des
  prix nets dans la prochaine sauvegarde. Une prise de vue abandonnée n'ouvre
  aucun bilan : « aucune ligne reconnue » accuserait une photo qu'on n'a pas
  prise. Un scan lit **une page** et remplace le bilan du précédent ; les prix
  déjà reportés restent dans la saisie, mais les lignes de la page d'avant qui
  attendaient un rapprochement ne sont plus proposées — rapprocher avant de
  scanner la suivante.
  **Un devis fournisseur se reprend aussi depuis un devis client**
  (`ImportFournisseur`, `FeuilleImportFournisseur`) : « Scanner » ou « Ouvrir un
  fichier », sous « Ajouter du matériel », passent par la même lecture. Chaque
  ligne garde **sa quantité**, modifiable, et la référence rapproche la fiche du
  magasin — seul rapprochement fait d'office. **La marge est demandée et jamais
  supposée** (`ChoixMarge`) : rien ne s'ajoute avant d'avoir choisi de marger ou
  non, parce qu'un devis repris tel quel est souvent une commande spéciale sur
  laquelle on ne marge pas comme sur une goulotte. Elle se dit en
  **coefficient**, proposé depuis les Réglages, avec le taux de marque écrit à
  côté (voir `Marge`) ; un coefficient tapé sur une ligne l'emporte sur le
  général, et vidé l'y rend. Les lignes posées portent le **prix d'achat lu**,
  celui du jour du chiffrage. À l'ajout, et seulement si les lignes ont été
  posées, les prix lus se reportent sur les articles de même référence — **même
  décochés** du devis, la case « mettre à jour » restant au choix — par la règle
  de la saisie des prix : une vente décidée sur la fiche est gardée, une simple
  proposition du coefficient suit. Une ligne **cochée hors magasin fait naître
  sa fiche** (`versArticles`, case « créer » au choix), au prix d'achat lu et
  chez le fournisseur du devis — c'est « Ajouter au devis » qui est le geste
  explicite, et une fiche vide du prix qu'on vient de lire attendrait dans
  « sans prix » qu'on le retape. La vente y est proposée au coefficient des
  **Réglages** et non à celui du devis : une marge consentie à un client ne
  devient pas le tarif. Une ligne décochée n'en crée pas, à la différence du
  report de prix : l'avoir écartée, c'est souvent l'avoir jugée mal lue. Le
  magasin est relu au moment d'écrire, si bien qu'une référence déjà arrivée —
  le même devis lu deux fois — ou répétée dans le document ne fait qu'une fiche.
  Les deux messages d'échec sont partagés (`LectureTarif.ECHEC_*`), et la case à
  cocher des deux écrans est devenue `CaseACocher`, dans les composants.
  **HT ou TTC se règle, et se change sur place** (`ChiffrageTtc`, quatre
  colonnes de `Parametres`, bloc « HT ou TTC » des Tarifs). **Le document reste
  en HT** : un prix pensé TTC est ramené au HT avant d'être écrit, si bien que
  totaux, facture et PDF gardent leur règle ; le TTC n'est qu'une façon de
  saisir et de lire, jamais une seconde valeur stockée. Le **coût d'achat** d'un
  devis fournisseur repris (`CoutAchat`) suit par défaut le régime — l'assujetti
  récupère la TVA du fournisseur et marge sur le HT, le franchisé la paie et
  marge sur le TTC —, se force en HT ou en TTC, et se tranche encore par devis
  repris, taux du fournisseur modifiable. Ce coût part en prix d'achat sur la
  ligne, pour que la marge affichée soit celle qu'on fait ; le magasin garde le
  HT, que sa fiche annonce. La **saisie TTC** des lignes libres et retouchées
  — penser sa main-d'œuvre en TTC — ne retire jamais la TVA d'une ligne :
  assujetti, elle est due sur tout le devis, et la case ne se propose pas en
  franchise. La boîte montre le TTC **recalculé** depuis le HT arrondi, qui peut
  s'écarter d'un centime de la saisie. Le **TTC par ligne** et les
  **sous-totaux** (matériel par son prix d'achat, déplacement par son marqueur,
  le reste en main-d'œuvre et prestations) se cochent aussi sous le total du
  devis, ce qui règle le même réglage plutôt qu'une préférence du devis qui le
  contredirait ; chaque TVA de famille s'arrondit à part, et l'écran dit que le
  total fait foi. Rien de cela n'est imprimé : le PDF garde sa présentation —
  sauf en **franchise**, où ni l'écran ni le PDF ne disent plus « HT » : le prix
  écrit est celui que le client paie, et des colonnes « P.U. HT » sous un devis
  sans TVA faisaient attendre une taxe qui ne viendra pas (`horsTaxes`).
  `DialoguePaliers` ne s'ouvre que sur une prestation **comptée par unité** : un
  forfait n'a pas de rangs, et proposer la boîte sur « déplacement zone 1 »
  aurait invité à saisir des paliers qui ne serviraient jamais. Elle montre le
  total pour deux, trois et quatre unités pendant la saisie, parce que les prix
  unitaires se lisent mal et que leur somme se lit tout de suite.
  **`ReglageManquant` dit ce qui n'est pas réglé, sur l'accueil.** Six valeurs
  arrivent vides ou à zéro sur une installation neuve, à dessein — une valeur
  inventée partirait chez un vrai client sans que personne ne l'ait relue — mais
  rien ne le disait : un devis sortait à 0 €, la marge se déclarait « non
  chiffrable », et il fallait avoir lu le code pour savoir qu'un réglage
  manquait. La liste est **dérivée, jamais stockée**, comme le retard d'une
  facture : un booléen « configuration terminée » serait faux le jour où l'on
  remet un taux à zéro. Chaque ligne nomme **la conséquence** plutôt que le
  réglage — « le matériel se propose au prix coûtant » se juge tout de suite,
  « coefficientMateriel = 0 » ne se juge pas du tout — et mène à la page qui la
  corrige, parce qu'une alerte qui ne mène nulle part n'est pas une réponse à
  « et maintenant ? ». Le bandeau disparaît de lui-même : rien à fermer, rien à
  faire taire.
  L'**adresse** et le **SIRET** de l'entreprise en font partie : ce sont des
  mentions obligatoires d'une facture. Le **régime de TVA** n'en fait pas partie,
  et c'est assumé : sans colonne, rien ne distingue un « assujetti » choisi d'un
  « assujetti » jamais regardé. Il a donc quitté « Mon entreprise » pour former
  avec le taux un bloc « TVA » des tarifs, où il se choisit entre deux pastilles —
  un franchisé qui ne passait que par les tarifs facturait 20 %.
  Le **coût horaire interne** en fait partie, et c'est ce qui l'a fait
  découvrir : la colonne existait depuis la migration 16, la sauvegarde
  l'emportait et `RentabiliteIntervention` la lisait, mais **aucun écran ne la
  saisissait**. La fiche d'une intervention invitait donc à la renseigner « dans
  les Réglages », où il n'y avait rien à renseigner, et la marge d'une
  intervention était de ce fait impossible à obtenir.
  La **marge d'une intervention** est en bas de sa fiche et non en haut : ce
  n'est pas une information de terrain — elle ne sert ni à trouver le client ni à
  savoir quoi vérifier —, elle se lit après coup, et la mettre devant l'adresse
  et la checklist aurait inversé les priorités de l'écran. Sans coût horaire
  renseigné elle **réclame le réglage** au lieu d'afficher une marge égale à la
  recette : un chiffre juste par accident ne se distingue pas d'un vrai.
  **L'onglet Réglages est un sommaire, et non une page.** Il a longtemps été six
  sections déroulées l'une sous l'autre, ce qui en faisait le plus long écran de
  l'application : changer un taux horaire demandait de faire défiler le
  technicien, le thème, l'entreprise et le déplacement. Et le bouton flottant
  posé par-dessus les six n'ajoutait qu'un **type d'intervention**, c'est-à-dire
  l'avant-dernière chose de la page — une action flottante qui ne désigne pas ce
  qu'on regarde est une invitation à se tromper. `PageReglages` en nomme donc les
  dix pages, et chaque ligne du sommaire dit **ce que la page contient
  aujourd'hui** : « 0,00 € HT · coût interne non réglé » se lit d'un coup d'œil,
  là où il aurait fallu ouvrir les dix pour s'en assurer. C'est ce résumé qui
  distingue un sommaire d'un menu, et rien n'en est stocké — il se relit dans les
  réglages courants. Une seule profondeur, un `BackHandler`, toujours pas de
  graphe de navigation ; et la page ouverte est tenue par **la coquille** et non
  par la route, pour la même raison que le carnet : l'accueil doit pouvoir la
  désigner.
  La **sauvegarde ouvre le sommaire** et dit sa date (`derniereSauvegardeLe`, que
  rien n'écrivait jusqu'ici ; elle n'est posée que sur une archive réellement
  écrite). Les pages s'ouvrent dépliées, sans intitulé répété sous la barre :
  c'étaient les vestiges de l'ancien écran déroulé. À la racine d'un onglet autre
  que la Tournée, le **retour système ramène à la Tournée** au lieu de fermer
  l'application. Le `BackHandler` de la coquille est composé avant les routes :
  le système donne la main au rappel ajouté en dernier, et celui-ci ne passe
  donc jamais devant ceux des écrans.
  `ReglagesViewModel` tient cet onglet — la liste des types, et les prix du
  catalogue, qui ne se saisissent que là : le catalogue est livré sans tarifs, et
  un catalogue qu'on ne peut pas tarifer ne sert à rien — et n'expose qu'un seul
  `StateFlow<DialogueReglages?>` plutôt que trois booléens : deux boîtes de
  dialogue ne peuvent pas être ouvertes en même temps, et le dire au type
  supprime la question. `DialogueIntitule` est partagée par les types, les
  machines et les unités : nommer, renommer et refuser un doublon se font de la
  même façon, et des boîtes jumelles finiraient par diverger — seuls le
  vocabulaire et le test du doublon sont des paramètres. Ce dernier n'est pas le
  même pour une unité : deux groupes homonymes chez un client sont une confusion,
  deux unités « Salon » sous deux groupes différents ne le sont pas — c'est le cas
  ordinaire d'un immeuble. `DialoguePrestation` suit le même motif et sert les deux
  chemins par où le catalogue s'enrichit : les Réglages, et la feuille du devis.
  Le second compte autant que le premier — une pièce qu'il faudrait aller déclarer
  dans les Réglages finit saisie en ligne libre, et le catalogue ne grossit jamais.
  `FeuilleReglette` et `EtatReglette` sont la réglette pression / température, et
  `CoteCircuit` en est la pièce centrale : il **choisit la colonne**, rosée à
  l'aspiration pour la surchauffe, bulle au refoulement pour le
  sous-refroidissement. Les confondre sur un R-448A donne un écart faux de tout le
  glissement — près de 5 K, dans le sens qui fait croire à une surchauffe
  suffisante quand elle ne l'est pas, et c'est du liquide qui arrive au
  compresseur. Les pressions sont en **bar relatifs**, comme sur un manomètre, et
  l'unité est dite à l'écran plutôt que supposée : l'écart avec l'absolu fait
  1,013 bar, soit environ 7 K sur un R-410A en basse pression. `reportable` a longtemps
  été un garde-fou — aucun écart calculé sur une courbe non cochée n'entrait dans
  un relevé —, et il l'était à raison : les courbes étaient fausses. Depuis
  qu'elles sont calculées, il ne reste que la condition qui compte, l'écart doit
  exister. Le verrou aurait obligé à cocher « j'ai contrôlé » pour se servir de
  valeurs qui n'en ont plus besoin, et une case qu'on coche par habitude est un
  garde-fou vide. Reporter la *pression* n'a jamais rien demandé : c'est celle
  qu'on a lue au manomètre. La plage du curseur vient de la courbe et est
  l'**intersection** des deux colonnes : sur un mélange la rosée descend plus bas
  que la bulle et monte moins haut, si bien qu'une plage prise aux extrêmes
  afficherait « hors plage » aux deux bouts. `CorpsReglette` est le corps commun
  aux **deux entrées** — l'onglet Outils et l'onglet des relevés d'une
  intervention — et la feuille n'est plus qu'une coquille autour de lui. Les deux
  ne se valent pas, et c'est le seul écart : les rappels de report sont
  **facultatifs**, parce que depuis les Outils il n'y a aucun relevé où écrire et
  qu'un bouton sans effet vaut moins que pas de bouton.
  `EcranOutils` tient l'onglet **Outils**, d'une autre nature que les quatre
  autres : il ne regarde **aucune donnée de l'application**. Ce sont des outils de
  métier — réglette, convertisseur, bilan de puissance, périodicité réglementaire,
  fiche fluide, substitution de fluide — qu'on consulte sans client ni
  intervention ouverte, et rien n'y
  est persisté : un convertisseur n'a pas d'état à conserver, et lui donner un
  historique aurait créé quelque chose à sauvegarder, restaurer et migrer pour
  rien. Un outil ouvert *remplace* la liste, comme un devis ou une machine
  ailleurs : une seule profondeur, un `BackHandler`, toujours pas de graphe de
  navigation. Le **convertisseur** demande la famille avant les unités, parce que
  c'est l'ordre de la question — « j'ai des psi, je veux des bars » suppose qu'on
  sait déjà parler de pression —, et deux encarts veillent sur les deux pièges :
  une pression convertie ne dit pas si elle est relative ou absolue, et une
  température n'est pas un écart de température. Le **bilan** ne demande que les
  deux grandeurs connues des trois : les laisser toutes ouvertes aurait posé la
  question de celle qui gagne. La **fiche fluide** met la classe de sécurité avant
  le GWP, et c'est volontaire : le GWP décide d'une paperasse, la classe décide de
  la façon de travailler et de ce qui peut prendre feu.
  **Le dépannage Daikin** (`DepannageDaikin`, `OutilDaikin`) est le seul outil
  attaché à une marque. Il donne le défaut F3 dans l'ordre des contrôles et
  compare une sonde débranchée à sa table, en disant la température que la carte
  croit lire. Les valeurs sont celles que Daikin imprime, jamais une loi ajustée ;
  elles viennent de manuels de modèles **proches**, celui de l'ARXC-E étant
  introuvable, et l'écran le dit. Les lignes de 54 à 58 °C de l'ESIE16-02B, décalées
  à l'impression, ne sont pas reprises. Un autre code ne s'ajoute qu'avec sa source.
  **Le champ magnétique est le seul outil qui *mesure*** plutôt que de calculer, et
  c'est pour cela qu'il ferme la liste : les six autres répondent à une question
  qu'on se pose de tête, celui-ci demande d'approcher le téléphone d'une bobine. Il
  répond à quatre questions du terrain — cette bobine de solénoïde est-elle excitée,
  ce contacteur a-t-il collé, où est passé l'aimant de ce contact de porte, ce câble
  débite-t-il — qui se posent toutes capot fermé. `LecteurChamp` est la **seule**
  pièce qui touche le magnétomètre, même motif qu'`ItineraireRelais` pour le réseau
  et que `StockagePhotos` pour les images ; l'arithmétique qui décide de quelque
  chose vit dans `ChampMagnetique` et s'éprouve sans téléphone. Aucune permission :
  Android ne protège pas la boussole, et l'application en reste à ses deux.
  Trois décisions le gouvernent. **Ce qui s'affiche est le dépassement de
  l'ambiant**, pas le total : le champ terrestre est là de toute façon, et afficher
  « 52 µT » en grand ferait lire la même chose devant une bobine morte que devant
  rien. **L'ambiant se relève sur place** plutôt que d'être supposé, parce que la
  tôle d'une armoire le décale de plusieurs dizaines de microteslas — supposer
  48 µT permet seulement de servir dès l'ouverture. Et **l'agitation de la mesure
  distingue l'alternatif du continu** : un aimant donne une valeur qui ne bouge pas,
  une bobine en alternatif une valeur qui bat, parce que l'échantillonnage n'est pas
  accroché au 50 Hz du réseau. Elle ne vaut que **comparée à celle de l'ambiant** —
  une main qui tremble agite déjà la mesure, et sans point de comparaison le
  tremblement passerait pour une bobine alimentée. Un test tient précisément cela.
  Rien ne s'y affirme : « compatible avec une bobine alimentée » et « la bobine est
  alimentée » ne s'écrivent pas de la même façon, et l'outil s'en tient à la
  première — même règle que l'aide au dépannage, qui propose et ne tranche jamais.
  Le niveau se dit en **quatre marches** et non en valeur, parce qu'un magnétomètre
  de téléphone n'est pas calibré et que deux centimètres changent la mesure d'un
  facteur dix : « champ net » répond à la question, « 340 µT » inventerait une
  précision. La **saturation** est une marche à part, jugée contre la plage que
  l'appareil déclare — de 2 000 à 4 900 µT selon les téléphones : sans elle, deux
  aimants très différents afficheraient le même chiffre et on croirait l'instrument
  précis là où il a décroché.
  `SectionDeplacement` est le déplacement dans la feuille d'un devis, posée juste
  avant les totaux : un déplacement se lit après ce qu'on est venu faire, et avant
  l'addition. Elle tient la **saisie en cours** en état local et n'écrit qu'à un
  geste explicite — enregistrer refait les lignes du devis, et sauver à chaque
  caractère aurait réécrit trois lignes de facture à chaque frappe. Les trois
  chiffres restent saisissables **après** un calcul : c'est le compteur du véhicule
  qui fait foi devant un client, pas une estimation. Un recalcul conserve
  l'aller-retour et le geste commercial, sinon chaque appel du service aurait
  décoché l'un et repris l'autre — le genre de perte qu'on ne remarque qu'en
  relisant le total. Le tarif, lui, n'est pas modifiable là : il se règle une fois
  dans les Réglages, et le proposer sur chaque devis aurait invité à facturer chaque
  client différemment sans s'en souvenir. Les rappels des deux écrans concernés sont
  **regroupés en objets** (`EtatDeplacement`, `ActionsDeplacement`,
  `ActionsTarifDeplacement`) plutôt qu'ajoutés un à un : `EcranDevis` en portait
  déjà dix-huit et `ReglagesScreen` vingt-cinq.
  Appeler et ouvrir un itinéraire passent par des intentions Android
  (`ActionsExternes.kt`) : `ACTION_DIAL` plutôt que `ACTION_CALL`, pour n'avoir
  pas à demander la permission d'appeler, et le schéma `geo:` pour laisser
  l'utilisateur choisir sa cartographie ; `envoyerDocument` ouvre un sélecteur
  plutôt qu'une application désignée, un devis partant tantôt par courriel à un
  syndic, tantôt par message à un restaurateur qui ne lit pas ses mails. Il détient aussi le formulaire ouvert
  (`StateFlow<EtatFormulaire?>`, `null` quand l'écran n'affiche que la liste).
  `EtatFormulaire` porte la saisie en cours ; son `id` vaut `null` en création
  et identifie la ligne éditée sinon, ce qui distingue « Ajouter » d'«
  Enregistrer ». Il porte aussi `origine`, l'intervention **telle qu'elle
  était**, et `versIntervention` écrit par-dessus elle. Ce n'est pas un détail :
  le formulaire n'affiche qu'une partie d'une intervention — le reste s'est passé
  sur place — et reconstruire la ligne à neuf remettait le chronomètre à zéro,
  effaçait le numéro attribué et la signature du client dès qu'on corrigeait une
  heure mal saisie. Tout nouveau champ qui ne passe pas par le formulaire doit
  donc traverser par `copy`, et non être réécrit. Les écrans suivent le motif *state hoisting* :
  `TourneeRoute` (avec état) enveloppe `InterventionsScreen` et
  `FormulaireIntervention` (sans état, testables et prévisualisables).
  **Le formulaire s'ouvre depuis les quatre endroits où l'on voit une
  intervention** — la liste du jour, la carte de celle en cours, la frise de la
  semaine et la fiche ouverte —, ce qui a demandé de rendre `TourneeRoute`
  capable de le superposer à n'importe laquelle de ses vues plutôt que de
  sortir par un `return` avant de l'atteindre. Une heure mal saisie se corrige là
  où elle se voit : l'ouvrir depuis la seule liste du jour obligeait à en sortir
  d'abord, et depuis la fiche c'était impossible. La feuille elle-même est un
  composable à part, `FeuilleFormulaireIntervention` : l'accueil et le planning
  l'ouvrent tous deux, et la recopier dans chacun aurait fait diverger cinq flux
  au premier champ ajouté. Depuis la réunion des deux sous `TourneeRoute`, elle
  n'est plus posée **qu'une fois**, pour les trois vues comme pour
  l'intervention ouverte. Toutes passent le **même** `InterventionsViewModel` —
  `viewModel()` rend une seule instance par classe —, si bien qu'une saisie
  commencée dans un onglet se retrouve intacte dans l'autre. L'appui long y mène partout, et
  un bouton visible là où la place le permet — un geste qui ne se voit pas n'est
  pas une fonctionnalité. **Supprimer passe par une confirmation** qui nomme ce
  qui disparaît avec la ligne : le temps chronométré, la signature du client, le
  numéro attribué. Ce qui s'est passé sur place ne se retrouve pas, et l'annuler
  par `Snackbar` aurait demandé de garder la ligne en attente quelque part.
- **`ui.theme`** — thème Material 3, direction **« Professional Minimal »**
  (refonte de décembre 2026, d'après la maquette fournie par l'utilisateur ; elle
  remplace la direction « Instrument de mesure », fond OLED, ambre et cyan).
  La charte : bleu principal `#0D6EFD` pour l'action, bleu secondaire `#00B4FF`
  (devis, information), accent chaud `#FF8A00` pris à la flamme du logo (ce qui
  est à relancer), succès `#22C55E`, avertissement `#F59E0B` (en cours, alerte),
  erreur `#EF4444` (la seule urgence) ; fonds `#F8FAFC` et `#0F172A`, surfaces en
  gris ardoise — cartes blanches cernées d'un filet en clair, anthracite en
  sombre. Chaque signal existe en **deux luminances** (`Color.kt`) : la vive pour
  le fond sombre, une assombrie qui passe le seuil de contraste sur blanc.
  Les écrans ne choisissent jamais : `LocalStatuts` et le `colorScheme` tranchent,
  et les anciens noms (`AValider`, `Termine`, `Urgence`, `Bleu`…) sont des
  getters `@Composable` qui lisent le thème — ils étaient figés sur les teintes
  sombres, si bien qu'un ambre vif s'imprimait sur blanc en thème clair. Le
  thème sombre reste le défaut (`Parametres.themeSombre`).
  Formes modérées et cohérentes : 8 dp sur une carte, 12 pour un bouton ou un
  champ, 14 pour une carte, 20 pour une feuille ou une boîte ; puces de statut et
  bascules en pilule (`FormePilule`). Typographie **Roboto**, celle du système —
  hors ligne par nature, ce qui était la seule raison d'embarquer Barlow —, H1
  24 sp gras, H2 20, H3 16 demi-gras, corps 14, secondaire 12 ; les chiffres en
  chasse tabulaire (`tnum`), qui aligne les montants et empêche le chronomètre
  de trembler sans police à chasse fixe. Les intitulés de section sont en casse
  de phrase, et non plus en capitales espacées.
  Les couleurs dynamiques (Material You) restent écartées : une couleur
  *signifie* quelque chose, et laisser le fond d'écran du téléphone la repeindre
  reviendrait à effacer une information. `LocalCibles` porte la taille des cibles
  tactiles, que le **mode gants** fait passer de 56 à 68 dp.
- **`ui.composants`** — le vocabulaire visuel commun aux écrans : `Carte`,
  `Section`, `TuileChiffre`, `Puce`, `BoutonPlein`, `BoutonCarre`, `Encart`,
  `ChampChiffre`, `ChampRecherche`, `RangeePastilles`, `RangeeOnglets`,
  `Cadran`, `Reglette`, `LigneAlerte`, et depuis la refonte `LogoFrigoPro`,
  `BarreMarque`, `BarreOnglets` et `couleursBarreHaut`. **Le logo n'est jamais
  redessiné** : `LogoFrigoPro` superpose les deux couches que
  `design/genere-icones.py` tire du logo source, si bien que l'en-tête et l'icône
  du téléphone sont la même image. `BarreMarque` — logo, nom, « Froid ·
  Climatisation · PAC » et la roue des Réglages — est posée une fois par la
  coquille en tête de chaque onglet : la roue n'était qu'en tête d'« Aujourd'hui »,
  et les Réglages ne s'ouvraient que depuis un onglet sur six. L'accueil porte
  enfin des **accès rapides** (`AccesRapides.kt`) — six destinations et quatre
  outils frigorifiques —, *après* ce qui demande une action : un raccourci n'est
  pas une réponse à « et maintenant ? ». La
  maquette répète partout les mêmes formes ;
  les nommer une fois évite qu'elles divergent écran par écran, ce qui est
  exactement ce qui arrive quand chacun recopie un `Box` et ses marges.
  `RangeeOnglets` existe pour un cas que `RangeePastilles` ne sait pas tenir :
  **cinq** choix. Les cinq volets d'une intervention faisaient près de quatre
  cents points de large pour trois cent vingt disponibles, la rangée défilait
  donc horizontalement, et « Rapport » — le volet où l'on fait signer et où l'on
  clôture, c'est-à-dire le dernier geste de chaque intervention — pouvait se
  trouver hors de l'écran sans rien pour dire qu'il existait. Empiler l'icône et
  le libellé est ce qui fait tenir les cinq : la largeur d'un onglet n'est plus
  celle de son texte en corps courant mais celle de son libellé en petites
  capitales. L'icône n'est pas décorative — elle porte le sens à la place des
  lettres retirées. **Aucun défilement**, et c'est la propriété à garder : tout
  ce qui est atteignable se voit ; un sixième volet demanderait de reprendre
  cette décision plutôt que de rétrécir celui-ci.
  **Un champ de saisie possède son texte tant qu'il a le focus**, et ne le reprend
  de l'état que lorsqu'il l'a perdu. Ce n'est pas une optimisation : un champ qui
  ne reçoit qu'une `String` laisse Compose replacer le curseur au début à chaque
  aller-retour par le ViewModel, si bien que la deuxième lettre s'insérait devant
  la première — « intervention » tapé donnait « nterventioni ». Les champs
  tiennent donc un `TextFieldValue`, qui porte la position du curseur avec le
  texte, et `onFocusChanged` dit lequel des deux fait autorité. La resynchro-
  nisation hors focus reste nécessaire : c'est ce qui fait voir un intitulé
  nettoyé par le dépôt, ou le champ vidé après enregistrement.
  **Les instruments** (`Instruments.kt`) : le `Cadran` — un arc de 240° ouvert
  vers le bas, la valeur au centre en mono, la saturation dessous — et la
  `Reglette` de plage — l'échelle, la zone habituelle, un curseur. Ils existent
  parce qu'**un relevé se lit contre une plage, pas comme un nombre seul** :
  « 4 K » ne dit rien à qui n'a pas la plage en tête, un curseur à gauche de la
  zone se juge sans lire le chiffre. Ils **lisent** et ne saisissent pas : la
  saisie reste dans les `ChampChiffre` du dessous, sur place. Les zones
  habituelles de surchauffe et de sous-refroidissement ne sont pas inventées
  là : ce sont les seuils de `Depannage`, si bien que le curseur sort de la zone
  exactement quand une piste s'affiche. Les échelles des cadrans (0–10 et
  0–30 bar) ne jugent rien, elles disent jusqu'où l'arc se remplit ; au-delà il
  est plein et le chiffre reste exact. `PlageMesure` porte l'arithmétique du
  curseur, qui **bute** au bord hors échelle plutôt que de disparaître.
  `LigneAlerte` et `IconeAlerte` (`Alertes.kt`) disent le degré par la
  **forme** autant que par la couleur — carré plein « ! » pour l'urgence,
  triangle vide pour l'alerte —, parce qu'ambre et framboise se confondent au
  soleil ou pour un œil daltonien. Le bouton cyan de la ligne nomme le geste et
  ne fait que ce que la ligne faisait déjà : « Ouvrir » plutôt que
  « Planifier », et « Commander » seulement sur un article à racheter dont le
  fournisseur a un téléphone (il appelle) ou un catalogue (il l'ouvre) —
  `choisirGesteCommande` —, la ligne gardant « Ouvrir » (`onLigne`) : aucune
  commande n'est passée.

Les dépendances sont assemblées à la main dans `ConteneurApp`, porté par
`FrigoProApplication` et atteint par `InterventionsViewModel.Factory`. Une
poignée d'objets ne justifie pas encore Hilt.

La saisie se fait dans une `ModalBottomSheet` plutôt que sur une destination
dédiée : un seul écran, pas de navigation. Ajouter une vraie destination
impliquera d'introduire un graphe de navigation et d'y déplacer la coquille.

### Instruments connectés

Le but est que **n'importe quel instrument Elitech ou testo** fonctionne, et que
les deux marques se mêlent sur la même mesure — un manifold Elitech avec des
pinces testo, par exemple. Les protocoles ont été relevés dans Elitech Tools 6.3
et testo Smart 32.1 (code Java, module JavaScript, bibliothèques natives
exécutées en émulation) ; le détail octet par octet est dans le document
« Protocoles Bluetooth Elitech et testo », et l'essentiel en tête de
`TramesElitech` et `TramesTesto`.

- **Deux protocoles, une seule sortie.** `TramesElitech` (service `FCFD`, trames
  `AA 55` à CRC-16 Modbus) et `TramesTesto` (service `FFF0`, protocole SACP à
  deux CRC) rendent tous deux une `Lecture` : des `Mesure` en unités de
  l'application — bar **relatifs**, °C, µm —, et des `Anomalie` à part. Un code
  « sonde absente » n'est jamais un zéro : il manque, et l'écran le dit. Tout ce
  qui touche aux octets est pur Kotlin et éprouvé sur la JVM ; seul
  `GestionnaireInstruments` connaît `android.bluetooth`, comme `StockagePhotos`
  est seul à connaître `BitmapFactory`.
- **Le pilote sépare le dialogue du transport.** `Pilote` dit sur quelles
  caractéristiques écouter et écrire, quoi envoyer à l'ouverture et quand
  relancer ; la connexion fait la file des opérations GATT (une à la fois,
  qu'Android l'exige ou perde des écritures), l'abonnement par le descripteur
  `2902` et la reconnexion. Si le service attendu manque, elle prend la première
  paire notification / écriture d'un service propriétaire : c'est ainsi que
  parlent les anciens modules série, dont les identifiants varient.
- **testo se décrit lui-même**, mais son abonnement n'a pas pu être vérifié sur
  une vraie sonde. `PiloteTesto` s'abonne d'abord globalement, puis propriété
  par propriété avec et sans le préfixe `DeviceParam.`, puis interroge : les
  trois graphies existent dans les listes de fonctions, une seule sonde dira la
  bonne. L'unité des pressions testo est déduite de leur ordre de grandeur.
- **Les familles marquées `experimentale`** (anciens SMG/LMG en `FF 55`,
  PGW/VGW en ASCII `AT+`) sont décodées sans appareil sous la main ; la fiche le
  dit, et invite à comparer une fois à l'écran de l'instrument.
- **Les saturations sont celles de FrigoPro, jamais celles de l'instrument.**
  Un manifold calcule les siennes, sur ses propres tables ; les mêler aux
  courbes de l'application ferait deux vérités. `CalculFrigo` lit la **rosée**
  à l'aspiration et la **bulle** au refoulement (voir `CoteCircuit`), et la règle
  de la réglette s'applique telle quelle : un écart entre dans un relevé dès
  qu'il existe, la marque « vérifiée » restant une information et non un
  verrou.
- **Le poste plutôt que l'instrument.** Le calcul ne connaît que `Poste` — BP,
  HP, aspiration, liquide, reprise, soufflage — et `Affectation.automatique`
  décide qui le remplit : le **rôle** donné à une sonde l'emporte, puis un
  manifold remplit ses quatre postes comme son propre écran. L'écran « Qui
  mesure quoi » permet de corriger, et dit d'où vient chaque chiffre.
- **Le registre n'est pas en base.** `InstrumentsConnus` est un JSON dans les
  préférences : une sonde appairée est un réglage du téléphone, pas une donnée
  de l'entreprise — son adresse Bluetooth n'a pas de sens sur un autre
  téléphone, et elle n'a rien à faire dans une sauvegarde. La mettre en base
  aurait coûté une migration, un schéma et un format de sauvegarde pour
  quelque chose qui se refait en deux gestes.
- **Le test de pression juge la variation compensée** : la pression finale
  ramenée à la température du départ, en absolus et en kelvins. La variation
  brute reste affichée — c'est elle que montre le manomètre. Sans sonde de
  température, la brute fait foi, et l'écran le dit.
- **Le tirage au vide** estime le temps restant sur la pente du logarithme du
  vide (une descente exponentielle est une droite en log), et n'affiche rien
  tant que la courbe ne descend pas : un compte à rebours qui ne finit jamais
  est pire que pas de compte à rebours. La remontée se juge à sa **forme** — une
  courbe qui se couche est de l'humidité, une droite est une fuite.
- **Les essais vivent dans le ViewModel**, et non en base : ils survivent à un
  changement d'onglet — indispensable pour un test d'une heure — et se
  terminent en un **résumé ajouté aux notes** d'une intervention du jour, ou en
  un PDF partagé (`PdfEssai`).
- **Quitter l'écran, ou l'application, ne déconnecte rien.** L'onglet coupait les
  sondes en se fermant, et l'utilisateur l'a refusé : on pose ses manos, on va
  remplir la fiche, et la mesure doit continuer. `ServiceMesures`, un service au
  premier plan de type `connectedDevice`, empêche Android de geler l'application,
  sous une notification qui porte « Arrêter et déconnecter » ; il tient aussi le
  processeur éveillé, sans quoi un test écran éteint cesserait de noter ses
  points. Le ViewModel des instruments appartient à **l'application**
  (`FrigoProApplication` est son `ViewModelStoreOwner`) : attaché à l'activité, un
  balayage dans les applications récentes l'emporterait avec le test en cours. Le
  service démarre depuis `MainActivity`, dès qu'un instrument répond et
  application visible — Android refuse l'inverse. Une heure sans entendre
  personne, et `GestionnaireInstruments` renonce : des sondes dans leur mallette
  videraient la batterie la nuit.
- **Une sonde perdue ne compte plus** (`EtatInstrument.lectureUtile`) : l'écran
  montre encore sa dernière valeur, aucun calcul, essai ni enregistrement ne la
  lit. Une pression figée passerait pour une pression qui tient, et le test
  conclurait « pas de fuite » parce que le téléphone était au camion.
- **Une sonde se décale, une pression se remet à zéro** (`Corrections`,
  `ReglageSonde`), et c'est la même arithmétique : lu + décalage, gardé grandeur
  par grandeur dans `InstrumentConnu.decalages`. Il s'applique **une seule fois**,
  dans `EtatInstrument` (`brute` → `lecture`), si bien que tout l'aval — calcul,
  essais, enregistrements — lit la valeur corrigée sans le savoir. Le zéro part
  de la lecture brute, donc le refaire remplace le précédent. **Un capteur qui lit
  plus de 0,5 bar refuse le zéro** : afficher « 0 bar » sur un flexible plein
  serait le seul défaut dangereux de la fonction. Rien n'est envoyé à
  l'instrument, dont l'écran ne change pas ; le vide ne se décale pas ; et aucun
  réglage ne passe pendant un test de pression, où il se lirait comme une fuite.
  Le décalage se donne par crans ou par la **valeur juste**, ce qui évite de se
  tromper de signe. Le zéro est aussi sur la mesure en direct.
- **La mesure s'enregistre toute seule** (`EnregistrementContinu`) tant qu'une
  sonde parle, à côté du geste « Enregistrer la mesure » : une
  `MesureEnregistree` ordinaire, dont `serie` porte la courbe entière, réécrite
  chaque minute — c'est ce qu'on perdrait au pire. Le poids est borné : passé
  240 points, un sur deux est retiré et le pas double. Changer de fluide ou de
  mode, ou quinze minutes de silence, en ouvre un autre. Pas de météo : elle
  demanderait la position en tâche de fond. Aucune colonne n'a été ajoutée,
  `enContinu` se déduit d'une courbe sans usage de diagnostic.
- **Le mode Diagnostic** (`Diagnostic.kt`, `EcranDiagnostic`) prolonge
  `Depannage`, qui ne regardait que la surchauffe et le sous-refroidissement à
  seuils fixes. Il en garde le parti — **des pistes, jamais un verdict**, chacune
  avec le contrôle qui la tranche — et regarde **sept indicateurs** : les deux
  écarts, l'**approche évaporateur** (air entrant − rosée), l'**approche
  condenseur** (bulle − air entrant), l'écart d'air, le taux de compression, et
  les **tendances** d'une session. C'est ce qui sépare des causes que les deux
  écarts confondent : un évaporateur encrassé et un détendeur trop ouvert donnent
  tous deux une surchauffe basse, l'approche évaporateur les départage.
  Chaque cause est une **signature** — ce que chaque indicateur devrait montrer
  si elle était la bonne —, et son score est ce qui la soutient moins ce qui la
  contredit, rapporté à ce qui a pu être jugé. **Un indicateur absent ne compte
  ni pour ni contre** : un relevé à deux grandeurs s'analyse comme un relevé à
  sept, en piste moins sûre, et l'écran dit ce qu'il faudrait brancher pour
  départager. Une signature faite seulement de « dans la cible » ne désigne pas
  une panne. Les plages viennent du **détendeur** (un capillaire ne se juge pas
  sur la plage d'un électronique) et de l'**usage** (clim, froid positif,
  négatif, PAC) ; ce sont des ordres de grandeur du métier et non des valeurs
  constructeur, et elles se choisissent sur l'écran faute d'être portées par la
  fiche machine.
  **La stabilisation se juge avant le reste** (`AnalyseStabilite`, trois minutes
  à un point toutes les cinq secondes) : un relevé pris pendant la mise en
  régime trompe, et c'est la première chose que demande un formateur. Une
  surchauffe qui oscille en traversant sa moyenne est un **pompage**, qui se
  règle au détendeur ; une surchauffe qui dérive s'attend. Les deux ne se voient
  que sur des courbes, d'où la session, tenue dans le ViewModel comme les essais
  et qui garde les connexions ouvertes hors de l'écran.
  **Les valeurs se tapent là où aucune sonde ne répond** (`EtatMesure.saisies`) :
  le diagnostic sert sans instrument connecté, et une sonde qui parle fait foi
  sur une saisie ancienne. Le poste **Air extérieur** est arrivé pour l'approche
  du condenseur — de l'évaporateur en PAC, où les rôles s'inversent.
  Le **diagramme pression-température** pose le cycle sur les deux courbes du
  fluide, pressions en échelle logarithmique graduée en relatif : le trait de
  la surchauffe va de la rosée à l'aspiration, celui du sous-refroidissement de
  la bulle au liquide, et la traîne d'une session montre d'où vient le cycle
  pendant qu'on charge. Ce n'est pas un diagramme enthalpique : il faudrait les
  enthalpies des vingt-trois fluides, et c'est la suite naturelle.
- **La clim à eau glacée a son propre mode** (`EauGlacee.kt`, `EcranEauGlacee`), à
  côté du Diagnostic et non dedans : un ventilo-convecteur n'a ni fluide ni
  compresseur, et les sept indicateurs du froid n'ont rien à en dire. Deux côtés,
  l'**unité intérieure** et le **groupe**, et un symptôme qui trie les causes.
  Le parti est celui du Diagnostic — des pistes, jamais un verdict —, à deux
  différences près. **Les observations comptent comme les mesures** (« la vanne
  reçoit sa tension ? »), parce que cette machine se dépanne au multimètre et à
  la main ; « pas vérifié » n'est jamais « non ». Et **une observation contraire
  écarte la cause** au lieu d'en baisser le score, là où une mesure ne fait que
  pencher. Chaque cause a des `cles`, dont une au moins est exigée : « l'eau arrive
  à 7 °C » soutient une vanne en défaut et ne la désigne pas.
  Les plages sont celles d'un régime 7/12 °C, ordres de grandeur et non valeurs
  constructeur. Le groupe n'est jugé qu'**en froid** ; ses pressions passent par
  `EtatMesure`, donc par les mêmes courbes. **Une évaporation négative sans
  glycol alerte avant toute piste** : l'échangeur gèle et éclate. Les rôles
  « Eau aller » et « Eau retour » d'une sonde remplissent les deux températures
  sans devenir des `Poste`, qui sont ceux du circuit frigorifique.
- **Une mesure s'enregistre avec la météo du lieu** (`MesureEnregistree`,
  `EcranMesuresEnregistrees`), depuis la mesure en direct ou le diagnostic. Le
  relevé d'intervention garde quatre chiffres pour le compte-rendu ; la mesure
  enregistrée est une donnée d'**analyse** — les sept postes, les saturations,
  le fluide, le mode, la session du diagnostic s'il y en a une, et le temps
  qu'il faisait dehors, qui explique la moitié d'une HP. Elle s'exporte en CSV
  (tableur français : `;`, virgule décimale, BOM) ou en JSON qui **dit ses
  unités** et tait ce qui manque, pour une IA. Quatre décisions :
  **la ligne d'abord, la météo ensuite** — une mesure sans réseau s'écrit et
  reçoit sa météo plus tard, jamais l'inverse ; **la météo ne se rattrape que
  dans l'heure** (`Meteo.ECART_MAXIMUM`), le service ne donnant pas le passé, et
  prendre 16 h pour une mesure de 9 h serait inventer ; **la position est
  approximative et lue au seul geste**, avec la permission demandée à ce moment
  et nulle part ailleurs, l'adresse du client de l'intervention prenant le
  relais si elle est refusée ; et **ce qui sort est arrondi au kilomètre**. La
  météo est celle de **MET Norway**, sortie de modèle et non relevé de station —
  gratuite, sans clé, usage commercial permis sous attribution, là où Open-Meteo
  réserve sa gratuité au non commercial. Le géocodage d'une adresse est celui de
  la Géoplateforme de l'IGN. La sonde d'air extérieur et la météo sont gardées
  côte à côte : la sonde fait foi pour le condenseur, leur écart dit quelque
  chose (un groupe au soleil, une toiture qui recycle son air chaud). Le bouton
  de session du diagnostic s'appelle désormais « Suivre le régime », pour ne pas
  se confondre avec « Enregistrer la mesure ».
- Les instruments ont leur **onglet**, Mesures (voir la coquille) : ils ont
  commencé dans les Outils de l'Atelier, trop loin pour un geste de chaque mise
  en service. `InstrumentsRoute` tient ses propres vues avec le même parti — un écran en
  remplace un autre, un `BackHandler` remonte d'un cran.
- **L'écran ne se met pas en veille dans l'onglet** (`GarderEcranAllume`), sur
  toutes ses vues et là seulement : on lit ses mesures les mains prises. Le
  drapeau est celui de la vue, sans permission ; verrouiller à la main marche
  toujours, et quitter l'onglet rend la veille.

### Deux choix faits pour une synchronisation future

L'application est locale et le restera tant qu'un seul technicien l'utilise.
Deux décisions anticipent néanmoins l'arrivée d'un serveur, parce qu'elles
seraient coûteuses à rattraper après coup :

- **Les identifiants sont des UUID**, pas un compteur auto-incrémenté. Deux
  appareils travaillant hors réseau doivent pouvoir créer des interventions
  sans se donner le même identifiant.
- **Chaque ligne porte `modifieLe`**, posé par le dépôt à chaque écriture.
  Inutilisé aujourd'hui, c'est ce qui permettra de départager deux versions
  concurrentes d'une même intervention.

Rien d'autre n'anticipe le réseau : ni comptes, ni notion d'entreprise, ni
état de synchronisation. Ces éléments arriveront avec le besoin réel.

### Migrations

`exportSchema` est actif et `room.schemaLocation` pointe sur `app/schemas`.
Toute évolution de `Intervention` doit s'accompagner d'une migration dans
`Migrations.kt`, du schéma régénéré **committé**, et d'un cas dans
`MigrationTest` : sans le schéma, aucune migration ne peut être écrite ni
vérifiée, et une mise à jour effacerait les tournées déjà saisies.

Le schéma est produit à la compilation. Chaque build en publie une copie en
artefact `room-schemas`, d'où il se récupère sans construire le projet
localement.

**`SchemaCommitteTest` vérifie que le schéma committé est le bon**, et il a fallu
s'y reprendre : le même contrôle écrit en intégration continue était *incapable
d'échouer*. Le schéma n'est réécrit que si KSP retraite réellement les sources ;
or Gradle croit la tâche à jour — `app/schemas` n'est pas déclaré parmi ses
sorties — et même forcée par `--rerun-tasks`, KSP garde son propre état
incrémental et conclut en neuf secondes qu'il n'a rien à faire. Le contrôle
comparait donc le fichier committé **à lui-même**, et il est passé au vert sur un
schéma dont l'empreinte d'identité était le texte « à remplacer ».

Le test, lui, ne dépend d'aucun cache : il crée une vraie base par Robolectric et
compare l'empreinte que Room y inscrit — celle qu'il a compilée depuis les
entités — à celle du fichier. L'empreinte est la seule valeur d'un schéma qui ne
se déduise pas du précédent, et c'est elle dont `MigrationTest` a besoin : fausse,
elle ne se serait vue qu'en écrivant la migration *suivante*.

Une colonne qui **disparaît** impose de reconstruire la table : `DROP COLUMN`
n'existe dans SQLite que depuis la version 3.35, absente des appareils couverts
par `minSdk 26`. C'est le cas de `MIGRATION_4_5`, qui en profite pour traduire
les anciennes constantes en intitulés. Attention à reposer les index : ils
suivent la table détruite, et Room refuse d'ouvrir une base dont le schéma ne
correspond plus — `MigrationTest` le vérifie explicitement.

Une table qui **arrive** est plus simple : `MIGRATION_5_6` crée `equipements` et
`photos` et ajoute deux colonnes aux interventions, sans rien reconstruire. Ses
index sont aussi obligatoires que les tables, Room validant le schéma entier à
l'ouverture. Les fichiers image, eux, ne sont pas du ressort d'une migration.

`MIGRATION_6_7` est la plus lourde du projet : elle apporte le suivi
d'intervention, les devis et les réglages — six tables — et **reconstruit la
table des photos**. Cette reconstruction est sa seule partie délicate : une
photo pouvant désormais appartenir à une intervention, son `equipementId` doit
devenir nullable, et SQLite ne sait pas relâcher un `NOT NULL` par
`ALTER TABLE`. Elle insère aussi la ligne unique de `parametres` : sans elle,
chaque écran devrait traiter le cas « pas encore de réglages ».

`MIGRATION_7_8` apporte les techniciens, la durée d'une intervention, la
checklist et le catalogue. Tout y est ajout sauf un renommage de valeur :
`A_FAIRE` devient `PLANIFIEE`, parce que « planifié » se dit d'un créneau posé
sur une frise horaire et « à faire » d'une case de liste — c'est le même état. La
durée arrive à une heure par défaut : c'est une supposition assumée, sans durée
le planning ne saurait pas quelle hauteur donner à un créneau.

`MIGRATION_9_10` apporte la facturation du déplacement : la table des trajets, le
marqueur des lignes qu'ils produisent, et le tarif sur la ligne unique des
réglages. Tout y est ajout, donc rien à reconstruire. Les défauts disent quelque
chose : les prix arrivent à **zéro** comme le catalogue et pour la même raison —
un tarif kilométrique inventé partirait chez un vrai client sans que personne ne
l'ait relu — et `refacturerPeages` à `1`, parce que qui a avancé un péage
s'attend à le récupérer et que l'oubli coûte de l'argent là où l'inverse se
remarque à la lecture du devis.

`MIGRATION_10_11` retire la clé d'itinéraire des réglages : elle n'a plus d'objet
depuis que le calcul passe par le relais. C'est une colonne qui **disparaît**,
donc une table reconstruite — peu coûteux ici, `parametres` n'ayant qu'une ligne.
La laisser en place aurait laissé en base un champ de *credential* que plus rien
ne lit ni n'efface, et une clé oubliée dans une colonne morte est une clé qui
traîne.

`MIGRATION_11_12` apporte la facturation : deux tables et deux colonnes sur les
réglages, que des ajouts. Ses défauts disent quelque chose, comme ceux de
`MIGRATION_9_10`. `delaiPaiementJours` arrive à **30**, et c'est le seul défaut
du projet qui soit une valeur réglementaire plutôt qu'un choix : c'est le délai
supplétif du code de commerce, celui qui s'applique quand rien n'a été convenu.
`tauxPenalitesRetard` arrive à **zéro**, qui veut dire « non fixé » et non « pas
de pénalités » — faute de taux convenu, c'est le taux légal qui s'applique de
plein droit, et le document le mentionne ainsi. Y mettre un chiffre inventé
l'aurait fait partir chez un vrai client sans que personne ne l'ait relu.

Aucune des deux colonnes ne porte de `@ColumnInfo(defaultValue)` sur l'entité,
alors que l'`ALTER TABLE` en pose un — SQLite l'exige pour une colonne `NOT
NULL`. Ce n'est pas une incohérence : Room ne compare un défaut que lorsqu'il
vient de l'entité, si bien qu'un défaut côté base qu'aucune entité ne déclare est
ignoré à la validation. C'est déjà le cas des colonnes de tarif de
`MIGRATION_9_10`.

`MIGRATION_12_13` apporte les sites et la sous-traitance : trois colonnes,
aucune table, rien à reconstruire — et c'est le signe que le modèle s'y prêtait.
`clients.parentId` fait du carnet un arbre à un niveau, et les machines n'ont
rien eu à changer puisqu'elles pendent déjà d'un `clientId`.
`interventions.clientFactureId` arrive **nullable**, et c'est ce qui rend justes
toutes les tournées déjà saisies sans les toucher : `null` veut dire « facturé à
celui chez qui on est allé ». Un défaut non nul les aurait toutes fait passer
pour de la sous-traitance d'elles-mêmes, et le test de migration porte là-dessus.

`MIGRATION_13_14` apporte le magasin : trois tables, **cinq index**, aucune
reconstruction. L'index de `stocks` est le **seul unique du projet** et porte une
règle plutôt qu'une optimisation — un article n'a qu'une ligne par lieu, et deux
lignes « atelier » donneraient deux comptes contradictoires sans que rien ne dise
lequel est bon. La base le refuse, plutôt que de compter sur le dépôt pour y
penser. Les prix arrivent à zéro comme partout ailleurs.

`MIGRATION_14_15` apporte le prix dégressif : une table, un index. Le prix du
rang 1 est déjà `prestations.prixUnitaire`, et un palier `aPartirDe = 1` aurait
dupliqué cette valeur pour la faire diverger au premier changement de tarif.

`MIGRATION_15_16` apporte ce qu'une intervention coûte : trois colonnes, aucune
table. `coutHoraireInterne` arrive à **zéro**, qui veut dire « non renseigné » et
non « une heure ne coûte rien » — même choix que le taux de pénalités, et pour la
même raison : un chiffre inventé donnerait une marge fausse, et une marge fausse
se paie sur la tarification de l'année suivante.

`MIGRATION_16_17` apporte le matériel chiffré sur un devis : trois colonnes,
aucune table. `prixAchat` est ajouté aux **deux** tables de lignes et pas
seulement à celle des devis — un devis accepté devient une facture en recopiant
ses lignes, et sans la colonne côté facture le coût se serait perdu exactement au
moment où le document devient celui qui compte. `coefficientMateriel` arrive à
**zéro**, qui veut dire « non réglé » : même choix que le taux de pénalités et le
coût horaire interne, et c'est ce que l'accueil réclame désormais.

`MIGRATION_17_18` apporte la maintenance préventive : quatre tables, six index,
aucune reconstruction. L'index unique `(equipementId, gammeId)` d'`affectations_gamme`
est le **deuxième unique du projet** après celui des stocks, et porte une règle du
même ordre : une machine n'a qu'une affectation par gamme, et deux lignes
donneraient deux échéances contradictoires sans que rien ne dise laquelle est
bonne. `releves_gamme.equipementId` et `gammeId` arrivent **nullables**, et c'est
ce qui permet à une visite de survivre à la suppression de la machine ou de la
gamme qu'elle désignait — elle en garde une copie du nom, et reste donc une preuve
lisible.

`MIGRATION_18_19` apporte la zone d'une machine, et c'est la **plus petite
migration du projet** : une colonne, aucun index. On ne cherche jamais « toutes
les machines de la toiture » en SQL — le parc tient en mémoire, et groupement
comme filtrage se font côté Kotlin, exactement comme le tri du carnet. Le défaut
`''` veut dire « non rangée », et c'est ce qui rend juste tout parc déjà saisi
sans le toucher : un défaut inventé — « Site », « Général » — aurait fait croire
à un rangement que personne n'a fait, et se serait répandu dans chaque
sauvegarde. L'entité ne déclare pas ce défaut, pour la raison déjà écrite plus
haut.

`MIGRATION_19_20` n'apporte **aucune colonne et aucune table** : que des
lignes. C'est la première du projet dans ce cas, et c'est pourtant bien une
migration qu'il faut — `onCreate` ne s'exécute qu'à la création du fichier, si
bien qu'un téléphone déjà installé n'aurait jamais reçu le catalogue
d'accessoires. Le schéma étant inchangé, l'**empreinte d'identité est la même
qu'en 19** et seul le numéro de version bouge, ce qui en fait la migration la
moins risquée du projet. Elle est **rejouable** (`INSERT OR IGNORE` sur des
identifiants stables) et c'est ce qui compte : ces lignes sont faites pour
recevoir un prix, et une migration qui repasserait dessus l'effacerait.

`MIGRATION_20_21` apporte le détecteur de fuite fixe d'une machine, et c'est le
même cas exact que `MIGRATION_18_19` : une colonne, aucun index. Le défaut `0`
veut dire **sans détecteur**, et c'est ce qui rend juste tout parc déjà saisi :
une machine dont personne n'a dit qu'elle était équipée garde l'intervalle
court — le défaut inverse aurait fait reculer d'un an, d'un seul coup, toutes
les échéances d'un parc.

`MIGRATION_21_22` apporte l'avoir : quatre colonnes sur `factures` et un index,
aucune table, rien à reconstruire. `nature` arrive à `FACTURE`, et c'est ce qui
rend justes toutes les lignes déjà en base : il n'existait que des factures.
`factureOrigineId` arrive nullable et sans défaut — « ne corrige rien » —, ses
deux copies vides. L'index sur `factureOrigineId` suit ceux des trois autres
liens de la table. Aucune des deux entités ne déclare ces défauts, pour la
raison écrite à `MIGRATION_11_12`.

**Les deux sont arrivées ensemble, écrites en parallèle**, et c'est la
numérotation qui les a ordonnées à l'intégration : ni l'une ni l'autre ne
dépend de la colonne de l'autre, et un schéma par version reste la règle — le
21 décrit le détecteur seul, le 22 les deux.

**Un renommage de valeur a un jumeau côté sauvegarde.** `A_FAIRE` vit encore dans
tous les fichiers déjà exportés, et un statut inconnu fait refuser le fichier
entier — à dessein. `STATUTS_HISTORIQUES`, dans `Sauvegarde.kt`, est donc aussi
obligatoire que la migration : sans lui, la mise à jour rendrait illisibles
toutes les sauvegardes existantes, et rien ne le signalerait avant le jour où
quelqu'un essaie de restaurer. Même règle que pour `typePanne` — un fichier
d'alors et une base d'alors doivent donner le même résultat.

`MIGRATION_22_23` apporte le chiffrage HT ou TTC : quatre colonnes sur la ligne
des réglages, aucune table. Ses défauts ne changent rien à une base en service :
le coût d'achat suit le régime — assujettie, elle reste au coût HT — et les trois
cases arrivent décochées.

`MIGRATION_23_24` apporte les mesures enregistrées : une table et trois index,
rien d'autre. Les liens vers l'intervention et la machine sont nullables et sans
clé étrangère, comme ceux du journal des visites : une mesure survit à ce qu'elle
désignait, et en garde les copies. Son DDL est partagé avec le test
(`SQL_MESURES_V24`), recopié de `24.json`.

`MigrationTest` recrée une base telle que la version précédente l'écrivait —
empreinte d'identité comprise — puis l'ouvre par `FrigoProDatabase.creer` : la
migration est ainsi vérifiée dans les conditions réelles, y compris son
enregistrement auprès du constructeur, qu'un simple test de SQL laisserait
passer.

## Conventions

- **Nommage** : code du domaine en français (`Intervention`, `TypePanne`,
  `enregistrer`, `EtatFormulaire`) pour coller au vocabulaire métier ; les API
  Android et Compose gardent évidemment leurs noms d'origine.
- **Composables** : `PascalCase`, un `Modifier` en premier paramètre optionnel,
  paramètres d'état avant les lambdas de rappel, `@Preview` privé en fin de
  fichier.
- **État** : exposé en `StateFlow` et collecté avec
  `collectAsStateWithLifecycle()`. Pas d'état mutable dans les composables
  au-delà de l'affichage local (ouverture d'une boîte de dialogue, par exemple).
- **Recherche** : `Recherche.kt` est la seule recherche de l'application, et les
  cinq listes qui filtrent y passent — clients, magasin, feuille du matériel,
  devis, factures, interventions. Elles étaient chacune un
  `contains(ignoreCase)` sur la chaîne entière, ce qui avait deux conséquences
  que rien à l'écran ne laissait deviner : « pean » ne trouvait pas « Péan », et
  « carrefour toit » ne trouvait rien du tout. Les accents sont repliés par
  **décomposition Unicode** et non par une table de correspondances, qui aurait
  oublié un caractère au premier nom hors de l'alphabet français ; les mots se
  cherchent séparément, tous requis, dans n'importe quel ordre et dans n'importe
  lequel des champs, parce qu'on se souvient d'une fiche et non de la façon dont
  elle est rédigée ; et la ponctuation ne compte pas, si bien que « dev 2609 »
  retrouve « DEV-2609-007 ». La leçon est celle que le projet tire partout de son
  vocabulaire partagé : trois filtres qui se ressemblent sans être le même
  apprennent à l'utilisateur que « la recherche marche ici mais pas là », ce qui
  est la façon la plus sûre de lui faire cesser de s'en servir.
- **Dates** : `Dates.kt` centralise formats et conversions. Le sélecteur
  Material 3 raisonne en **millisecondes UTC** — y passer par le fuseau local
  décale la date d'un jour selon l'heure qu'il est.
- **Dépendances** : toujours passer par `gradle/libs.versions.toml`, jamais de
  coordonnées en dur dans un `build.gradle.kts`. Compose est géré par la BOM.
- **Chaînes** : `strings.xml` pour tout texte destiné à l'utilisateur dès qu'une
  localisation sera nécessaire ; les libellés en dur restent tolérés tant que
  l'application n'existe qu'en français.
- **Formatage** : style officiel Kotlin (`kotlin.code.style=official`),
  indentation 4 espaces, virgule finale sur les listes multi-lignes.
- **Une promesse se vérifie en cherchant qui l'appelle.** Un audit a trouvé une
  dizaine de gestes écrits, testés et décrits ici, et qu'aucun écran n'appelait :
  la modification d'une ligne de devis, la dégression, l'ajout d'une ligne à un
  brouillon de facture, l'urgence, `chronoAuto`, la date de dernière sauvegarde,
  l'affectation de tout un parc. Chacun passait ses tests, et aucun n'existait
  pour l'utilisateur. Une fonctionnalité n'est faite que lorsqu'un écran la mène.

## Tests

Tout tourne sur la JVM, sans émulateur, donc en CI avant la construction de
l'APK : un test rouge bloque la publication.

| Cible | Ce qui est couvert |
| --- | --- |
| `DemarrageTest` | Le minutage du démarrage : pas de clignotement, pas d'attente ajoutée, et une chorégraphie qui tient dans le temps affiché |
| `DatesTest` | La conversion vers le sélecteur Material 3 ne doit pas dériver d'un jour selon le fuseau |
| `PlageMesureTest` | Le curseur à sa valeur, qui bute au bord hors échelle, la zone habituelle prise à l'aide au dépannage, et rien de « normal » sans zone |
| `NombresTest` | Le montant abrégé des tuiles, et la forme longue exacte au centime |
| `EtatFormulaireTest` | Validation de la saisie, distinction création/édition par l'`id`, édition qui n'efface ni chrono ni numéro ni signature, ce qui manque nommé, urgence posée et retirée, adresse qui ne touche pas l'intervention |
| `InterventionRepositoryTest` | Nettoyage des saisies, horodatage, filtre et tri par journée, chronomètre d'une intervention close qui ne repart pas |
| `InterventionsViewModelTest` | Navigation entre les jours, pastille qui démarre par le chrono et ne rouvre ni ne termine rien, chronoAuto qui lance le temps d'un passage en cours par la feuille et rien sans lui, urgence enregistrée, adresse et téléphone qui complètent la fiche sans écraser, formulaire retenu sur saisie incomplète, rapprochement avec le carnet, technicien inscrit au passage, recherche qui traverse les dates et n'observe rien à vide, refermer la recherche qui l'efface, revenir à aujourd'hui |
| `ClientTest` | Ce qui rend un client appelable ou localisable, et son adresse complète |
| `ClientRepositoryTest` | Tri français du carnet, absence de doublon à la casse près, nettoyage des coordonnées, suppression qui emporte le plan du parc — et celui du parc de chaque site — en gardant les visites, fiche complétée là où elle est vide, jamais écrasée, rien d'écrit sans nouveauté |
| `TypeInterventionRepositoryTest` | Tri français, absence de doublon, propagation d'un renommage, suppression qui laisse l'intitulé |
| `EtatFicheClientTest` | Validation de la fiche, identifiant stable d'une création |
| `ClientsViewModelTest` | Ouverture et enregistrement d'une fiche, saisie incomplète refusée, recherche et parcs dépliés tenus hors de l'écran, « voir tout le parc » oublié à la recherche suivante, la page ouverte par identifiant qui suit un renommage et se referme quand le client est supprimé, le site qui revient à son enseigne, interventions — sous-traitées comprises —, factures dues et devis en cours filtrés sur ce seul client et non sur ses sites, et rien d'observé page fermée |
| `ReglagesViewModelTest` | Création, renommage propagé, suppression confirmée qui laisse l'intitulé, prix du catalogue renseigné et prix négatif refusé, coût horaire interne enfin saisissable et jamais confondu avec le taux facturé |
| `SauvegardeRepositoryTest` | Aller-retour export/restauration sans perte, refus d'un fichier douteux, relecture d'un fichier du format 1, statut retiré depuis qui reste lisible, machine d'avant le format 15 relue sans zone, machine d'avant le format 16 relue sans détecteur, une facture et son avoir qui reviennent identiques, une facture d'avant le format 17 relue en facture, une nature inconnue qui fait refuser le fichier, le chiffrage HT ou TTC qui revient entier, relu sans rien changer d'avant le format 18, et refusé sur un coût d'achat inconnu, une mesure et sa météo qui reviennent entières, une origine de lieu inconnue qui fait refuser le fichier |
| `EquipementRepositoryTest` | Tri français, parcs distincts entre clients, renommage propagé, suppression qui emporte les fichiers et le plan mais garde les visites, duplication qui recopie le matériel — zone et détecteur de fuite compris — et jamais ce qui a été fait, le nom de copie qui prend le rang suivant, les zones dérivées du parc et triées sans les vides, une zone donnée à une sélection et à elle seule — ni au reste du parc ni au voisin —, vidée qui ramène « Sans zone », nettoyée, et un grand parc rangé entier malgré le découpage en paquets |
| `ReductionPhotoTest` | L'arithmétique de la réduction : une photo ne doit pas finir deux fois trop petite |
| `ArchiveSauvegardeTest` | Aller-retour dans l'archive, JSON relu seul, ancien fichier texte reconnu |
| `EquipementsViewModelTest` | Ouverture d'une fiche, renommage vu aussitôt, suppression qui referme, photos et historique, duplication qui ouvre la copie et non l'original, l'appui long qui ouvre la sélection sur la machine touchée, une sélection qui ne sort pas du parc d'un client, la zone donnée qui referme le mode, la sélection vide qui n'écrit rien, le retour d'une unité qui rouvre son groupe, l'unité supprimée qui ramène au groupe, la machine créée qui s'ouvre et l'unité créée qui laisse le groupe ouvert |
| `ChronoTest` | Reprise après pause, heure d'arrivée jamais réécrite, horloge qui recule |
| `FluideTest` | GWP, équivalent CO₂, périodicité 517/2014, détecteur de fuite qui double les intervalles, la machine qui en porte un et voit son échéance doublée, la non soumise qui le reste sans être dite doublée, classe de sécurité jamais devinée, silence quand la charge est inconnue |
| `DepannageTest` | Le croisement surchauffe / sous-refroidissement, et le silence d'un relevé muet |
| `NumerotationTest` | Le rang repart au mois, et une suppression ne réattribue pas un numéro |
| `SuiviRepositoryTest` | Relevé vide effacé, masse ramenée au positif, suppression qui emporte tout |
| `DevisRepositoryTest` | Numérotation, totaux arrondis ligne à ligne, montant de chaque devis, ce qui compte comme « en attente », lignes emportées avec le devis, un devis facturé figé — aucune écriture, aucune suppression —, un devis sans facture qui se modifie et se supprime |
| `ParametresRepositoryTest` | Valeurs par défaut sans ligne en base, ligne unique, initiales |
| `InterventionViewModelTest` | Chrono qui met « en cours », démarrage en un appui depuis l'accueil dont le second appui ne met pas en pause, clôture qui numérote une seule fois, relevé créé à la première valeur, checklist posée à l'ouverture et non reposée ensuite, pièce prise au camion qui emporte son prix d'achat et sort du stock, pièce saisie à la main qui ne touche rien, ouvrir sur le Rapport sans rien clôturer, le mouvement nommé par sa masse, son fluide, son sens et la date de l'intervention |
| `InitialesTest` | « KB », « LÉ » : deux lettres au plus, apostrophe comprise |
| `FriseHoraireTest` | L'arithmétique du planning : amplitude adaptée, créneau à son heure, chevauchement visible |
| `ConversionsTest` | Les repères du métier (1 bar = 14,5 psi, 0 °C = 32 °F), la distinction température / écart, et l'aller-retour de toute paire d'unités |
| `PuissanceEchangeeTest` | Les deux règles de pouce (1 m³/h d'eau sur 5 K ≈ 5,8 kW), et les trois sens de la formule qui se retrouvent |
| `CourbesSaturationTest` | Cohérence interne des courbes calculées : pression croissante, bulle jamais sous la rosée, corps purs sans glissement, rien d'extrapolé |
| `EtatRegletteTest` | La bonne colonne de chaque côté du circuit, et le report fermé tant qu'il n'y a pas d'écart à reporter |
| `DevisViewModelTest` | Devis facturé rangé sans disparaître, quantité pré-remplie par unité, régime recopié, prestation créée depuis le devis, ligne modifiée qui garde son coût et s'offre sans perdre son prix, prestation dégressive devenue ses lignes par rang, machine choisie qui fait proposer ses unités, réglages lus en base sans écran ouvert, devis facturé qui ne se supprime ni ne se retouche, itinéraire devenu lignes, recalcul qui garde l'aller-retour et n'emporte pas les lignes saisies, échec rapporté sans rien écrire, un devis fournisseur repris qui n'écrit rien avant le choix de la marge puis pose ses lignes, met le magasin à jour et crée la fiche de la ligne qu'il ne connaissait pas — une seule fois, même relu — ou rien de tout cela si on ne le demande pas, le coût d'achat proposé TVA comprise en franchise, une lecture cochée depuis le devis qui devient le réglage, et le scan illisible qui le dit et s'efface |
| `SaisiePrixViewModelTest` | La vente proposée au coefficient et arrondie au centime, rien de proposé sans coefficient, la vente tapée jamais écrasée et le champ vidé qui rend la main au calcul, la vente de la fiche gardée quand elle n'était pas une proposition, seules les lignes modifiées écrites en une fois, le fournisseur en lot avec son lien et sa copie — ligne masquée comprise —, le filtre « sans prix » qui ne lâche pas la ligne en cours de saisie, l'abandon qui n'écrit rien, un devis lu reporté dans la saisie sans rien écrire, sa référence retenue au rapprochement, l'article créé sans prix, le document illisible qui le dit, et la page scannée effacée sitôt lue — illisible ou abandonnée comprise |
| `EtatImportFournisseurTest` | La marge demandée et jamais supposée, le prix de vente tiré du prix lu au coefficient ou au coûtant, le coefficient d'une ligne qui l'emporte et vidé qui rend au général, la quantité retouchée et le prix d'achat lu sur la ligne posée, la quantité vidée qui empêche d'ajouter, les prix du magasin reportés même décochés selon la règle de la saisie des prix, la fiche née d'une ligne cochée hors magasin au prix lu et à la vente des Réglages, aucune pour une ligne décochée, une seule par référence, la marge appliquée sur le coût TVA comprise sans toucher le HT du magasin, et le total ajouté dit HT et TTC |
| `ChiffrageTtcTest` | Le HT déduit du TTC et qui le refait, les sous-totaux rangés par famille sans la ligne offerte, la franchise sans TVA, le coût d'achat qui suit le régime ou le force |
| `MiseEnPageDevisTest` | Pagination du PDF : rien de perdu, totaux jamais coupés, « Page 2 / 3 » juste, tableau au-dessus du pied |
| `DocumentDevisTest` | Ce que le devis imprimé dit : en-tête, mentions légales, rien de dit « HT » en franchise, TVA offerte en remise, nom de fichier assaini, aucune note technique sur le document du client |
| `FactureRepositoryTest` | Le brouillon qui ne consomme aucun rang, les numéros qui se suivent, l'émission qui n'attribue qu'un numéro, la facture émise qui s'annule au lieu de s'effacer, les lignes qui ne bougent plus, l'échéance qui ne se déplace pas, ce qu'une intervention et un devis deviennent, les pénalités calculées et jamais devinées, l'avoir qui ne naît que d'une facture émise et ne passe pas pour la facture de l'intervention, le brouillon d'avoir qui ne consomme aucun rang, la séquence AV distincte et continue, l'avoir émis qui ne se supprime pas et ne bouge plus, l'avoir total qui retombe au centime, la garde qui refuse de créditer plus que la facture, la facture couverte qui ne se relance plus et la partiellement couverte qui se relance pour son reste, le centime d'arrondi qui ne laisse ni facture due ni reste négatif, une facture annulée ou entièrement créditée qui laisse refacturer, une facture vivante rouverte et non doublée, une facture créditée qui ne s'annule plus |
| `BeneficeTest` | La marge du matériel et le montant de la main-d'œuvre, le matériel offert qui retire son coût, la TVA offerte retirée, chaque période — semaine du lundi — qui compte ce qui la contient, facturé ou encaissé, brouillon et annulée jamais comptés, l'avoir qui retire son montant, la période vide qui ne compte aucun document |
| `DocumentFactureTest` | Ce que la facture imprimée dit : les mentions obligatoires, le taux légal quand aucun taux n'est fixé, rien de dit « HT » en franchise, l'adresse du jour de la facture, l'avoir qui porte la référence d'origine et aucune mention de paiement, son total positif et nommé, son propre nom de fichier, aucune note technique — SIRET, Réglages — sur le document du client |
| `FacturesViewModelTest` | La facture imprimée qui porte logo, en-tête et adresse ; l'émission qui fige les vrais réglages ; l'avoir qui s'ouvre une fois créé, et la facture d'origine qui se sait couverte; un brouillon qui se complète et une facture émise non, une facture pointée payée à la date donnée |
| `FacturerInterventionTest` | Facturer ouvre la facture et mène aux factures une fois, sans passer par les devis ; facturer deux fois rouvre la même |
| `DocumentRapportTest` | Ce que le compte-rendu imprimé dit : le relevé non pris qui ne s'invente pas, le prix d'achat qui ne sort jamais, chaque mouvement de fluide détaillé, le point non fait qui se voit, l'export avant clôture qui dit ce qui lui manque, l'attestation manquante jamais imprimée chez le client |
| `MiseEnPageRapportTest` | La page du compte-rendu : rien de perdu, un bloc coupé qui reprend son titre, aucun titre orphelin, la signature jamais séparée de ce qu'elle signe, le texte libre enveloppé sur les mots |
| `RegistreFluidesTest` | Le registre : la date du chantier et non celle de la saisie, un mouvement orphelin qui ne disparaît pas, le net négatif d'un démantèlement, l'équivalent CO₂ calculé sur l'ajouté et jamais deviné |
| `DocumentRegistreTest` | Ce que le registre imprimé dit : le bilan avant le détail, le sens en toutes lettres, l'année sans mouvement qui produit quand même un document, l'attestation manquante jamais imprimée |
| `RappelsFacturesTest` | Le rappel vise le matin et jamais un délai négatif ; une facture est nommée, plusieurs se comptent, une facture créditée en partie qui se rappelle pour son reste |
| `DeplacementTest` | Ce qui double en aller-retour, la ligne qui retombe sur sa propre quantité, le plancher qui ne mange pas les péages, le forfait plutôt qu'un tarif inventé |
| `AnalyseItineraireRelaisTest` | La lecture d'une réponse du relais : un trajet nul qui est un échec et non un déplacement gratuit, chaque échec qui garde son sens, et aucun message qui renvoie à une configuration |
| `MaterielRepositoryTest` | Les trois façons de dire une marge et leur non-confusion, le manque jugé endroit par endroit, le seuil à zéro qui n'alerte pas, un mouvement qui additionne, un transfert qui ne prend que le disponible, la saisie de prix en lot écrite en une fois et seulement sur ce qui a changé, reportée sur l'article du moment sans réécrire sa désignation, le prix négatif ramené à zéro, et la copie du fournisseur qui suit le lien |
| `LectureTarifTest` | Une ligne reconnue à sa multiplication et à rien d'autre, la décimale coupée recollée, le prix net d'une ligne à remise, les milliers recollés, le chiffre mal lu qui fait écarter la ligne, la référence tirée de sa colonne, les morceaux d'une même hauteur remis en ligne, le rapprochement par la seule référence et la suggestion qui n'en dit pas plus que le tarif |
| `MaterielViewModelTest` | Article et fournisseur créés qui s'ouvrent, l'ordre français gardé sous le manquant, le filtre de ville qui replie les accents |
| `DegressifTest` | Le prix par rang et non par tranche, le total qui ne décroît jamais quand on ajoute une unité, les rangs au même prix regroupés, la dégression devenue lignes de devis |
| `RentabiliteTest` | Le coût direct qui additionne temps, pièces et fluide, le fluide repris qui ne coûte rien, le calcul qui se tait faute de coût horaire, la perte qui se voit, et le coût interne jamais confondu avec le taux facturé |
| `DepannageDaikinTest` | La table des sondes qui décroît sans ligne décalée, une valeur entre deux lignes qui retombe sur le manuel, rien d'extrapolé, la résistance trop basse qui se lit trop chaud, la coupure et le court-circuit sans température |
| `SubstitutionTest` | Toute piste au catalogue, l'ordre par GWP croissant, le passage en A2L signalé, la hausse de GWP jamais tue, rien d'inventé hors table |
| `ChampMagnetiqueTest` | Le champ terrestre qui ne déclenche rien, la main qui bouge qui n'est pas un champ, le champ qui s'oppose et se détecte quand même, la saturation jugée contre la plage de l'appareil, et le tremblement qui ne fait pas passer un aimant pour une bobine |
| `MaintenanceTest` | L'arithmétique du plan : un trimestre qui n'a pas quatre-vingt-dix jours, l'échéance tirée de la dernière visite ou de l'entrée au plan, le retard en jours, les occurrences attendues d'une machine arrivée en cours de route, le taux qui n'existe pas quand rien n'était attendu |
| `MaintenanceViewModelTest` | Créer une gamme l'ouvre, changer la cadence ne régénère rien, affecter tout un parc d'un geste, rattacher deux fois sans remettre le départ à zéro, l'entrée au plan déplacée qui change le dû et jamais le fait, la visite qui repousse l'échéance, la gamme supprimée qui garde ses visites, la gamme retirée d'une machine qui laisse l'autre machine, la visite retirée qui ramène l'échéance, ce que l'accueil annonce et ce qu'il laisse hors préavis, le taux sur douze mois glissants, et l'attestation d'une année en cours qui s'arrête à aujourd'hui, l'affectation d'une sélection qui ne remet pas à zéro l'entrée au plan d'une machine déjà suivie, la date choisie qui ne vaut que pour les nouvelles, le compte annoncé égal au compte rendu, le retrait d'une sélection qui laisse le reste du plan et le journal, et la tournée d'un site : N cochées font N visites aux copies d'une visite seule et à la date choisie, l'échéance repoussée et le mode refermé, rien d'écrit sans case cochée, le seul site choisi, les zones dans leur ordre |
| `DocumentAttestationTest` | Ce que l'attestation imprimée dit : le bilan avant le détail et les deux nombres, la machine jamais visitée qui le dit, « pas de contrat » distingué de « contrat non honoré », aucune certification, toutes les dates, le dénominateur pris au départ du plan de chaque machine, le rangement par zone puis machine puis cadence, et le parc du voisin qui n'y entre pas |
| `SchemaCommitteTest` | Le schéma committé porte l'empreinte que Room compile depuis les entités |
| `CommandeArticleTest` | Le geste de « Commander » : téléphone avant catalogue, sinon « Ouvrir », rien d'inventé sans coordonnées |
| `RechercheGlobaleTest` | Rien de cherché ni de compté à vide, chaque famille aux règles de `Recherche`, la machine trouvée par sa zone et par son client, le plafond qui dit le compte complet |
| `RechercheTest` | Accents repliés dans les deux sens, mots cherchés séparément et tous requis, numéro retrouvé sans sa ponctuation, zone trouvée comme le reste, un avoir trouvé par son numéro et par celui de sa facture, le carnet trouvé par la zone, le parc filtré sur les seules machines désignées, l'unité qui ramène son groupe |
| `ReglagesManquantsTest` | Ce que l'accueil réclame sur une installation neuve, ce qu'il cesse de réclamer, et le taux facturé qui ne dispense pas du coût interne, l'adresse et le SIRET réclamés malgré la raison sociale |
| `TramesElitechTest` | Les trames de l'application Elitech, CRC compris ; un EMG-40V Pro lu en entier ; un code d'anomalie qui n'est pas une mesure ; une trame recollée et une trame au contrôle faux écartée |
| `TramesTestoTest` | Les messages SACP de testo Smart ; une notification de sonde et une de manifold ; un message recollé ; l'abonnement par propriété quand rien n'arrive |
| `IdentificationTest` | Un EMG-40V Pro reconnu à son code constructeur, une sonde testo à son nom, un écouteur qui n'est pas un instrument |
| `AffectationTest` | Un manifold seul remplit ses postes, un rôle l'emporte, deux manos font BP et HP, un instrument muet ne remplit rien |
| `CourbesReferencesTest` | Les courbes recoupées avec des tables de fabricants (Honeywell, Hudson) indépendantes de CoolProp, à 0,4 K près, sur des mélanges à glissement |
| `DiagnosticTest` | Le manque de fluide complet en piste forte, le sous-refroidissement qui sépare un filtre colmaté d'un manque, l'approche évaporateur qui sépare un évaporateur encrassé d'un détendeur ouvert, le compresseur vu aux deux approches, rien proposé quand tout est dans les cibles ni quand rien n'est mesuré, l'indicateur absent réclamé et jamais compté, le pompage qui ne sort que des courbes, la plage qui dépend du détendeur ; la stabilité jugée sur trois minutes, la HP qui monte, l'oscillation distinguée de la dérive |
| `EauGlaceeTest` | La vanne sans ordre, le moteur de vanne et le corps grippé séparés par trois observations, le débit d'une unité et celui du groupe, l'eau tiède qui désigne la production — dans le bon sens en chauffage —, le sous-refroidissement qui sépare un manque de fluide d'un évaporateur emboué, l'alerte de gel sans glycol seulement, les sondes inversées dites au lieu de donner un écart, le débit jugé contre la plaque, et rien proposé sans relevé |
| `CalculFrigoTest` | Rosée pour la surchauffe et bulle pour le sous-refroidissement sur un R-448A, rien d'extrapolé, la plage visée |
| `GarderEcranAllumeTest` | La veille bloquée tant que l'onglet est affiché, rendue dès qu'on le quitte |
| `EssaisTest` | Une baisse due au refroidissement qui n'est pas une fuite, une vraie perte, le temps restant d'un tirage, une remontée humide contre une fuite |
| `InstrumentsConnusTest` | Un nom qui survit au redémarrage, deux pinces identiques nommées et colorées différemment, un registre illisible |
| `CorrectionsTest` | Le décalage qui ne touche que sa grandeur, le zéro de chaque pression qui laisse les températures, refusé sur un capteur sous pression ou au vide, les décalages gardés au redémarrage, remplacés et retirés, un registre d'avant relu, et « −0 » jamais affiché |
| `MeteoTest` | Le pas de temps le plus proche de la mesure et non le premier, rien de rattaché au-delà de l'heure, chaque échec qui garde son sens, la position envoyée arrondie au kilomètre, l'adresse géocodée et le hasard écarté |
| `MesuresRepositoryTest` | La position du téléphone avant l'adresse, l'adresse du client en repli, la mesure écrite sans réseau et rattrapée ensuite, rien qui sorte sans météo demandée, l'adresse introuvable gardée |
| `EnregistrementContinuTest` | Rien de gardé sous la minute, une seule ligne réécrite, une journée entière bornée à 240 points, un changement de fluide ou un long silence qui ouvre un autre enregistrement, la ligne supprimée qui ne revient pas |
| `ServiceMesuresTest` | La sonde perdue qui ne compte plus dans un calcul, la notification et de quoi arrêter, le service qui s'arrête quand plus rien n'est suivi, le ViewModel des instruments qui survit à l'écran |
| `ExportMesuresTest` | Le CSV d'un tableur français, la valeur absente vide et jamais zéro, la remarque qui ne décale pas les colonnes, le JSON qui dit ses unités et l'attribution du service |
| `MiseAJourTest` | La Release plus récente proposée avec son APK, la comparaison numérique et non alphabétique, une réponse sans APK ou au tag inconnu jamais dite « à jour », l'adresse non chiffrée refusée, chaque échec qui garde son sens, le téléchargement tronqué |
| `MiseAJourViewModelTest` | La version neuve proposée une seule fois par lancement, l'échec du lancement tu et l'échec demandé dit, rien de cherché seul par une build locale, l'APK déjà téléchargée qui ne se retélécharge pas, le téléchargement coupé qui se reprend |
| `MigrationTest` | Une base d'une version antérieure se migre sans perdre ses tournées, index reposés, zone arrivée vide sur tout un parc déjà saisi, catalogue d'accessoires posé sans un prix ni une référence ni un fournisseur, rejouable sans effacer un prix déjà saisi, et sans toucher un article saisi à la main, détecteur de fuite arrivé absent sur tout un parc, factures d'avant restées factures et index du lien d'origine posé, chiffrage TTC arrivé sans rien changer, table des mesures arrivée vide sans rien perdre |

Les dépôts et les ViewModels s'exercent sur des faux DAO — `FauxInterventionDao`,
`FauxClientDao`, `FauxTypeInterventionDao`, `FauxEquipementDao`, `FauxSuiviDao`,
`FauxDevisDao`, `FauxParametresDao`, `FauxTechnicienDao`, `FauxPrestationDao`,
`FauxVerificationFluideDao`, `FauxMaterielDao`, `FauxMaintenanceDao`,
`FauxMesureEnregistreeDao` — qui
reproduisent le contrat SQL des vrais (celui du magasin recopie à la main
l'unicité `(articleId, lieu)` et celui du plan l'unicité `(equipementId, gammeId)`
que l'index porte en base : les laisser au hasard ferait passer des tests que la
vraie base refuserait), et sur `FauxRangementPhotos`, une liste de noms de
fichiers qui tient lieu de stockage d'images.

Les faux se **tiennent les uns aux autres** quand la vraie base le fait :
`FauxEquipementDao` reçoit le faux DAO d'interventions *et* celui du plan, parce
que supprimer une machine détache ses interventions, efface ses affectations et
détache ses visites dans une seule transaction ; `FauxClientDao` reçoit les
quatre, et repasse par les primitives **par machine** du faux parc plutôt que
d'écrire une seconde fois la même règle — c'est le reproche que le projet fait
partout à deux copies d'un même traitement. Seul `MigrationTest` a besoin d'un
vrai SQLite, fourni par Robolectric. Rien ne décode d'image : ce qui se vérifie
sans téléphone est isolé dans `ReductionPhoto`.

## Build

```bash
./gradlew testDebugUnitTest # tests unitaires
./gradlew assembleDebug     # APK debug : app/build/outputs/apk/debug/app-debug.apk
./gradlew assembleRelease   # APK publiée ; non signée sans les variables de signature
./gradlew lint              # analyse statique Android
```

Le SDK Android est requis (`ANDROID_HOME`, ou `sdk.dir` dans `local.properties`,
fichier non versionné).

## Sauvegarde des données

Les données ne vivent que sur le téléphone. La sauvegarde automatique d'Android
fait le minimum, mais ne se restaure qu'à la réinstallation et suppose un compte
Google : les Réglages offrent donc un export explicite.

**Elle a longtemps vécu derrière le bouton ⋮ de la barre de la tournée**, et
elle y était introuvable — au point que la seule vue qui le portait était celle
du jour : depuis « Maintenant » ou « Semaine », le seul filet contre un
téléphone perdu ou cassé était hors d'atteinte. C'est la fonction la plus
importante de l'application et c'était la plus cachée, ce qui est l'inverse de
l'ordre à tenir. Elle est maintenant une page des Réglages, où l'on va la
chercher, et elle **nomme ce qu'elle emporte** : une liste vaut mieux qu'une
promesse, parce que c'est ce qui permet de juger, avant de changer de
téléphone, s'il manque quelque chose. Elle dit aussi qu'une restauration
fusionne et n'efface rien — c'est cette propriété qui la rend faisable sans
hésiter, et la taire faisait renoncer.

La liste nomme aussi les **avoirs**, le **plan de maintenance** et le **journal
des visites**, sauvegardés depuis les formats 14 et 17 et qu'elle taisait.

La sauvegarde est une **archive zip** (`ArchiveSauvegarde`) : `sauvegarde.json`
à la racine, les images dans `photos/`. Depuis que les machines portent des
photos, un export de texte seul serait un piège — on croirait tout avoir sauvé,
et un téléphone perdu emporterait les plaques signalétiques. Le zip est un
format ordinaire, ouvrable sur n'importe quel ordinateur, où le JSON reste
lisible à l'œil. Le JSON y est écrit **en premier**, ce qui permet de le relire
seul : le fichier est validé avant que la moindre image ne soit écrite sur le
téléphone, et les photos ne sont extraites qu'ensuite, par une seconde lecture
du même fichier.

Le JSON, lui, a un **format volontairement distinct du schéma
Room** : le schéma suit les besoins de l'application et change à chaque
migration, tandis qu'un fichier de sauvegarde doit rester lisible par les
versions suivantes. `FORMAT_COURANT` se numérote donc à part, les champs
facultatifs portent une valeur par défaut, et une sauvegarde écrite par une
version plus récente est refusée plutôt que devinée.

Le format 19 ajoute les **mesures enregistrées**, lieu et météo compris : rien
ne les retrouve, la météo de ce matin-là ne se redemande pas. Une origine de lieu
inconnue fait refuser le fichier, comme un statut.

Le format 18 ajoute les choix **HT ou TTC** : le coût d'achat d'un devis
fournisseur repris, la saisie TTC, le TTC par ligne et les sous-totaux. Absents
d'un fichier d'avant, ils valent ce que la migration pose ; un coût d'achat
inconnu fait refuser le fichier, parce que le deviner ferait marger sur la mauvaise
base.

Le format 17 ajoute les **avoirs**, dans la liste des factures : leur nature, la
facture qu'ils corrigent, et la copie de sa référence. Les champs sont
facultatifs, si bien qu'un fichier d'avant se relit tel qu'il était : que des
factures. Une nature inconnue fait refuser le fichier, comme un statut, parce
que la deviner ferait d'un avoir une facture à réclamer. Sans les avoirs, une
restauration referait apparaître **due** une facture qu'on a soi-même créditée.

Le format 16 ajoute le **détecteur de fuite fixe** d'une machine, facultatif et
faux par défaut comme la zone l'est à vide. Son absence veut dire dans un
fichier ce qu'elle veut dire en base — sans détecteur, donc la périodicité la
plus exigeante : un fichier ancien relu ne recule aucune échéance. Le perdre à
la restauration ne casserait rien de visible, et c'est la raison de l'emporter :
chaque machine équipée reviendrait à l'intervalle court, des contrôles annoncés
un an trop tôt sur tout un parc sans rien pour dire pourquoi.

Le format 15 ajoute la **zone** d'une machine. Facultative avec sa valeur par
défaut, comme tout champ ajouté, et c'est tout ce qui rend un fichier d'avant
relisible : son absence veut dire dans un fichier ce qu'elle veut dire en base —
le parc n'était pas rangé. Du texte libre, donc jamais de quoi refuser le
fichier, à la différence d'un statut ou d'une périodicité, qui sont des valeurs
fixes de l'application.

Le format 14 ajoute le **plan de maintenance** : les gammes, leurs points, les
affectations et le journal des visites. Les trois premières sont une décision
de l'entreprise — quelles machines sous quel contrat, et à quelle cadence —, et
un technicien qui restaure et retrouve son parc sans son plan verrait toutes ses
échéances disparaître sans rien pour le lui dire. Le **journal** y entre pour une
raison plus forte : c'est la preuve qu'un contrat d'entretien a été exécuté, et
c'est ce qu'un client réclame en fin d'année. Une périodicité inconnue ou une
date illisible fait refuser le fichier entier, au même titre qu'un statut.

Le format 13 ajoute les **prix d'achat des lignes de devis** et le coefficient
matériel. Le prix d'achat y est pour la raison qui a fait entrer celui des pièces
au format 12 — c'est le prix du jour du chiffrage, et rien ne le retrouve ; le
coefficient est une décision commerciale, comme les prix du catalogue et les
paliers dégressifs, et restaurer sans lui ferait chiffrer le matériel au prix
coûtant sans qu'on s'en aperçoive.

Le format 12 ajoute les deux prix d'achat des lignes d'intervention et le coût
horaire interne. Les prix d'achat y sont sauvegardés pour la même raison qu'ils
sont recopiés en base : ce sont les prix **du jour de l'intervention**, et rien ne
les retrouve.

Le format 11 ajoute les **paliers dégressifs**, pour la même raison que les prix
du catalogue : c'est une décision commerciale de l'entreprise, pas une donnée
qu'on retrouve. Un technicien qui restaure et voit ses dégressions effacées
referait ses devis au plein tarif sans s'en apercevoir.

Le format 10 ajoute le **magasin** — fournisseurs, articles, stocks. Deux champs
justifient à eux seuls que ces tables partent dans l'archive : le **prix
d'achat**, qui se relève sur une facture fournisseur et ne se retrouve nulle part
ailleurs, et le **seuil** de réapprovisionnement, qui est un jugement porté sur
son propre métier — « en dessous de trois, je suis en panne ». Le perdre rendrait
toutes les alertes muettes sans que rien ne le signale.

Le format 9 ajoute les **sites** (`clients.parentId`) et la **sous-traitance**
(`clientFactureId`). Les deux champs y sont facultatifs, et leur absence veut
dire dans un fichier ce qu'elle veut dire en base : le carnet était plat, et la
facture partait chez celui chez qui on était allé. Une tournée d'alors se relit
donc juste, sans rien supposer.

Le format 8 ajoute les factures et leurs lignes, ainsi que le délai de paiement
et le taux de pénalités des réglages. Une facture est sauvegardée pour une raison
que les autres lignes n'ont pas : c'est un **document comptable**, que
l'entreprise doit pouvoir représenter pendant dix ans. Perdre un devis coûte un
chiffrage à refaire ; perdre une facture émise coûte une pièce que
l'administration réclamera.

Le numéro part avec, et c'est aussi ce qui protège la **continuité de la
séquence** : sans lui, une restauration sur un téléphone neuf ferait repartir la
numérotation à `0001` alors que des factures sont déjà chez des clients — deux
documents porteraient le même numéro. `clientAdresse`, `tauxTva`, `assujettiTva`
et `tauxPenalites` partent aussi, parce que ce sont les mentions **du document
envoyé** et non l'état actuel du carnet ni des réglages.

Le format 7 ajoute la facturation du déplacement : le trajet de chaque devis, le
marqueur des lignes qu'il a produites, et le tarif kilométrique. Un trajet est
sauvegardé parce que ce n'est **pas un chiffre qu'on retrouve** : un itinéraire a
été calculé un jour donné, par un service qui ne rendra pas forcément le même
résultat six mois plus tard, et si le devis est parti chez le client c'est *ce*
chiffre-là qui fait foi. `origine` et `calculeLe` partent avec, pour la même
raison : « calculé le 12 mars » et « saisi à la main » ne se valent pas devant
quelqu'un qui discute la note, et une origine inconnue fait refuser le fichier au
même titre qu'un statut.

**Aucune sauvegarde ne transporte de secret**, et un test le vérifie. Le format 7
avait d'abord exclu une clé d'API des réglages exportés ; depuis que la clé vit
dans le relais, il n'y en a plus du tout à exclure. Le test reste, pour que la
propriété ne se reperde pas le jour où un champ de ce genre reviendrait.

Il cherche un **nom de champ**, et non une sous-chaîne, et il a fallu s'y
reprendre : la première version balayait le fichier entier à la recherche de
« cle », ce qui a fini par mordre le jour où le magasin a ajouté une liste
`articles` — qui contient les trois lettres. La leçon vaut d'être écrite parce
qu'elle ne concerne pas que ce test : **un test qui échoue sur un mot ordinaire
ne survit pas**, il finit désactivé, et la propriété qu'il gardait part avec lui.
Il découpe donc les noms de champ en mots et compare mot à mot, ce qui attrape
toujours `cleApi` ou `tokenRelais` sans se déclencher sur `articles`. Les mots
sans ambiguïté — `token`, `secret` — restent cherchés partout, valeurs comprises :
un secret rangé sous un nom anodin ne se repère qu'ainsi.

Le format 6 avait ajouté les unités intérieures (`parentId`), la prestation comptée par
unité, la ligne offerte et le régime de TVA du devis, l'en-tête d'entreprise avec
son logo, et les vérifications de courbe. **Le logo part dans l'archive comme une
photo** : un technicien qui restaure sur un téléphone neuf et retrouve ses clients
mais plus son logo conclurait, à juste titre, que la restauration a échoué. Les
vérifications y entrent aussi, et pour une raison plus sérieuse : sans elles, une
restauration rendrait toutes les courbes « non vérifiées » et refermerait le
report dans le relevé, si bien qu'on recocherait dix-sept fluides sans les avoir
contrôlés à nouveau — exactement ce que le dispositif cherche à éviter.

Le format 5 ajoute les techniciens, la durée d'une intervention, la checklist et
le catalogue. Il traduit aussi `A_FAIRE` en `PLANIFIEE` à la lecture, par
`STATUTS_HISTORIQUES` : c'est ce qui garde lisibles les sauvegardes d'avant le
renommage (voir « Migrations »).

Le format 4 ajoute ce qui s'est passé sur place — temps chronométré, relevés,
mouvements de fluide, pièces posées, photos avant/après — ainsi que les devis et
les réglages. Les réglages y entrent pour une raison précise : un technicien qui
restaure sur un téléphone neuf et retrouve ses clients mais pas son taux horaire
ni son attestation fluides considérera, à juste titre, que la restauration a
échoué. Les **signatures** sont des images comme les autres et partent dans
l'archive : les oublier rendrait des comptes-rendus non signés, ce qui vide le
document de sa valeur.

Le format 3 avait ajouté le parc de machines et leurs photos. Le format 2 avait
ajouté la liste des types. Un fichier du format 1 ou 2 reste lisible — et, s'il est du
JSON en clair, reconnu comme tel : la signature `PK` distingue une archive d'un
ancien export, et rien n'oblige l'utilisateur à savoir lequel il a sous la main.
Pour le format 1 :
`InterventionSauvegarde` conserve l'ancien champ `typePanne` en lecture seule et
en déduit l'intitulé français, avec les mêmes correspondances que
`MIGRATION_4_5` — une sauvegarde d'alors et une base d'alors doivent donner le
même résultat. Tout champ retiré d'un format doit être conservé ainsi, sinon une
sauvegarde devient irrécupérable sans qu'on s'en aperçoive.

Trois décisions à connaître :

- **Les écritures passent par les DAO, pas par les dépôts.** Ceux-ci horodatent
  chaque écriture, ce qui effacerait le `modifieLe` transporté par le fichier —
  or c'est précisément ce qui départagera deux versions d'une même ligne.
- **La restauration fusionne, elle ne remplace pas.** Chaque ligne écrase celle
  qui porte le même identifiant et laisse les autres en place ; rien n'est donc
  jamais supprimé par une restauration, et les identifiants étant des UUID, deux
  lignes réellement distinctes ne peuvent se confondre. Restaurer deux fois le
  même fichier ne crée aucun doublon.
- **Une valeur illisible fait refuser le fichier entier**, avant toute écriture :
  une tournée restaurée à moitié serait pire qu'une restauration refusée. Un
  *intitulé* de type inconnu ne compte pas : il est libre par nature, au
  contraire d'un statut ou d'une catégorie de photo, qui sont des valeurs fixes
  de l'application. Un **nom de fichier** de photo qui n'en est pas un non plus :
  une archive nommant une image `../databases/frigopro.db` chercherait à faire
  écrire ailleurs que dans le dossier des photos, et `StockagePhotos.nomSur` est
  le seul rempart contre cela — le fichier vient de l'extérieur, son contenu
  aussi.

L'accès aux fichiers passe par le sélecteur du système
(`ActivityResultContracts.CreateDocument` / `OpenDocument`), d'où l'absence de
toute permission de stockage. Le filtre de lecture est `*/*` à dessein : selon
l'endroit où la sauvegarde a été rangée, le système lui attribue parfois un
autre type, et un filtre strict la rendrait invisible dans le sélecteur — c'est
aussi ce qui laisse restaurer un ancien export `.json`.

Les photos entrent par l'appareil photo, via un `FileProvider` qui lui ouvre le
dossier `files/photos/` et rien d'autre, ou par le sélecteur d'images du système.
Aucune permission dans les deux cas : ni caméra — l'application ne photographie
pas elle-même, elle délègue —, ni stockage.

## Plantages

L'application s'installe hors du Play Store, qui ne remonte donc aucun rapport :
une fermeture brutale ne laissait rien à lire. `RapportPlantage` écrit la trace
dans `files/` juste avant qu'Android ferme l'application, et `MainActivity` la
montre au lancement suivant — **avant d'ouvrir la base**, au cas où ce serait
elle la cause —, avec un bouton pour l'envoyer. Rien ne sort du téléphone sans
ce geste.

## Le Bluetooth, et ses permissions

Les instruments demandent, avec les notifications et la position approximative
d'une mesure enregistrée (`ACCESS_COARSE_LOCATION`, demandée au seul geste
« Enregistrer la mesure » avec la météo cochée), les seules permissions de
l'application qui se **demandent** à l'utilisateur : `BLUETOOTH_SCAN` et `BLUETOOTH_CONNECT` depuis
Android 12, la position avant — le système l'exige alors pour toute recherche
Bluetooth, et `maxSdkVersion="30"` la limite à ces versions. `neverForLocation`
déclare que la recherche ne sert pas à localiser le téléphone. Elles sont
demandées à l'entrée de l'écran des instruments, et nulle part ailleurs : le
reste de l'application n'en a pas besoin, et un refus ne retire rien d'autre.
`bluetooth_le` est déclaré **non requis** : un téléphone sans lui garde tout le
reste.

## Le réseau, et le relais

L'application a longtemps revendiqué de fonctionner entièrement hors ligne, et
cela reste vrai de tout sauf de deux choses : le **calcul d'itinéraire**, et la
**météo d'une mesure enregistrée** (voir « Instruments connectés »), qui part
directement vers deux services publics sans clé — `api.met.no` pour le temps,
`data.geopf.fr` pour une adresse — et donc sans relais : il n'y a rien à cacher.
Un point arrondi au kilomètre, une adresse de client au besoin, aucun nom. Aucune API
Android ne calcule une route hors ligne. D'où la première permission de
l'application, `INTERNET`, qui est une permission dite *normale* : elle se
déclare et ne se demande pas à l'utilisateur.

La seconde, `POST_NOTIFICATIONS`, est arrivée avec les factures et c'est la
**première que l'utilisateur voit** — voir « Les factures ». Elle sert au
rappel du matin et à la notification d'une mesure en cours, l'application marche
entièrement sans, et elle n'est demandée qu'au moment où l'écran des factures
propose le rappel, ou au premier instrument connecté.

### Pourquoi un relais, et pas une clé

La première version demandait sa clé d'API à l'utilisateur. C'était une erreur de
conception, et elle vaut d'être écrite ici pour ne pas être refaite :

1. **Personne ne l'aurait fait.** Un technicien frigoriste ne crée pas un compte
   sur une console d'API pour saisir un kilométrage. La fonctionnalité existait et
   n'aurait jamais été activée — ce qui revient à faire porter le coût de
   l'infrastructure à celui qui n'a rien demandé.
2. **Embarquer la clé dans l'APK n'était pas une option non plus.** Elle s'en
   extrait, et l'API Routes de Google ne sait pas restreindre une clé à une
   application Android : seule l'adresse IP d'un serveur peut l'être. Un relais
   est donc littéralement la restriction que Google propose.

La clé vit donc dans `relais/` (un Worker Cloudflare), et l'application ne parle
qu'à lui. **Le contrat est volontairement étroit** — deux adresses entrent, une
distance et une durée sortent — et c'est ce qui en fait plus qu'un tour de passe-
passe : le fournisseur de cartographie devient interchangeable, et corriger la
lecture d'une réponse se fait en redéployant un fichier, sans publier de version
ni attendre que quiconque mette à jour son téléphone. Cela a servi immédiatement :
le relais a été écrit sans pouvoir interroger le service, il accepte donc les deux
formes de réponse connues et s'éprouve contre un faux service
(`relais/worker.test.mjs`).

Derrière le relais, OpenRouteService : gratuit, sans carte bancaire. La
contrepartie est nette et dite à l'écran — **il ne chiffre pas les péages**, qui
restent à saisir. Le relais répond alors « je ne sais pas » plutôt que zéro, parce
que les deux ne valent pas la même chose sur un devis.

### Trois règles

- **Trois classes ouvrent une connexion**, `ItineraireRelais`, `MeteoEnLigne` et
  `MiseAJourEnLigne`, et c'est là qu'on vérifie ce qui sort du téléphone : deux
  adresses vers le relais, un point arrondi et au besoin une adresse vers les
  services météo, et rien du tout vers GitHub — deux GET sans corps. Pas de
  bibliothèque HTTP — un appel, un POST, un JSON.
- **La saisie à la main reste le chemin de secours**, et non un mode dégradé : un
  technicien au fond d'une chambre froide n'a pas de réseau, et un devis doit se
  chiffrer quand même. Aucun message d'échec ne renvoie l'utilisateur vers une
  configuration, et un test le vérifie.
- **Les adresses des clients traversent le relais.** Il ne les journalise pas, et
  c'est une propriété à préserver si on le réécrit.

`RaisonEchec` porte un message par situation plutôt qu'un seul, parce que la
suite n'est pas la même : une adresse se réécrit, une absence de réseau se
contourne en tapant ses kilomètres.

## Les factures

**Une facture n'est pas un devis qui change d'état**, et tout le reste de cette
section en découle. Un devis se retouche, se refuse, s'abandonne ; une facture
émise fait foi — pour le client, pour l'administration, pour la comptabilité —
et sa numérotation doit être chronologique et **continue**. Un trou dans la
séquence est ce qu'un contrôle cherche en premier.

Trois règles, portées par `FactureRepository` plutôt que par le SQL, parce que
c'est là qu'elles se lisent et s'éprouvent :

1. **Le numéro n'est attribué qu'à l'émission**, jamais à la création. C'est ce
   qui rend la continuité tenable sans registre séparé : un brouillon abandonné
   n'a consommé aucun rang, et le `max + 1` de `Numerotation.suivantAnnuel`
   suffit alors — il ne suffirait pas si un brouillon avait déjà pris un numéro.
2. **Une facture numérotée ne se supprime pas.** Elle s'annule en gardant son
   numéro ; l'effacer creuserait le trou. `supprimer` rend `false`.
3. **Passé l'émission, plus rien ne bouge** : ni les lignes, ni l'objet, ni les
   montants. Les écritures rendent `null` sur une facture figée, et l'écran ne
   propose pas les gestes — les deux gardes valent mieux qu'une, celle du dépôt
   étant la seule qui survive à une refonte de l'écran.

Une facture **éteinte** — annulée, ou entièrement couverte par ses avoirs émis —
n'empêche plus d'en établir une nouvelle depuis le même devis ou la même
intervention ; une facture vivante (brouillon, émise même en partie créditée,
payée) est rouverte plutôt que doublée (`FactureRepository.vivante`). Un
brouillon se complète comme un devis — catalogue, ligne libre, objet : ses gestes
existaient dans le ViewModel, et aucun écran ne les appelait.

La numérotation est **annuelle** (`FAC-2026-0042`) là où le devis et le
compte-rendu sont mensuels : douze séquences par an feraient douze continuités à
justifier là où une seule suffit.

`LigneChiffree` et `TotauxDocument` sont partagés avec le devis, et c'est
volontaire. La règle d'arrondi — **au centime ligne à ligne, puis sommé** — est
le point le plus subtil du chiffrage ; deux copies auraient fini par diverger
d'un centime sur l'un des deux documents sans qu'on sache lequel avait raison.
C'est aussi ce qui garantit qu'un devis transformé en facture retombe exactement
sur le montant que le client avait accepté. Les **tables**, elles, restent
distinctes : les deux documents ne vivent pas la même vie, et les réunir aurait
demandé un `devisId` **et** un `factureId` nullables sur chaque ligne, plus une
règle pour dire lequel des deux est vrai.

Une facture vient de deux endroits, et aucun ne demande de ressaisir quoi que ce
soit. D'une **intervention terminée**, dont `LignesFacture` tire le temps passé,
les pièces posées et le fluide ajouté — c'est le dépannage imprévu, celui qui n'a
pas été devisé. Et d'un **devis accepté**, dont elle reprend les lignes à
l'identique — c'est le chantier annoncé. Les quantités y sont **arrondies avant
de servir**, comme pour le déplacement et pour la même raison : 1 h 47 s'imprime
« 1,78 h » et doit valoir 1,78 × le taux, sinon la ligne se contredit toute
seule. Le fluide **récupéré** ne produit aucune ligne : c'est une reprise, et la
facturer reviendrait à facturer au client le fluide qu'on lui a retiré.

Tout ce qui vient d'ailleurs est **recopié** — le nom et l'adresse du client, le
taux de TVA, le régime d'assujettissement, le taux de pénalités. Même raison que
pour le devis, en plus forte : une facture est un document daté qui a quitté
l'entreprise. Qu'un client déménage ou que l'entreprise franchisse le seuil de la
franchise en base ne doit rien changer à ce qui est parti en mars.

`DocumentFacture` porte les **mentions obligatoires**, et c'est là que la facture
se sépare vraiment du devis : sur un devis une mention oubliée est un manque de
soin, sur une facture c'est un manquement dont l'entreprise répond. Échéance,
pénalités de retard, indemnité forfaitaire de quarante euros (art. D. 441-5),
absence d'escompte. Faute de taux de pénalités convenu, le document renvoie au
taux légal plutôt que d'imprimer « 0 % », qui serait faux **et** vaudrait
renonciation au recours.

**Rien de technique n'est imprimé chez le client.** La facture portait en clair
« (SIRET non renseigné dans les Réglages) » : ce qui manque à l'en-tête — raison
sociale, adresse, SIRET (`manquesEmetteur`) — est désormais nommé par la
confirmation d'émission, qui laisse émettre quand même, et par un encart sur le
devis. L'attestation de capacité suit la même règle : son absence se dit sur le
volet Rapport et sur la page du registre, avant l'export, et plus sur les
documents.

### Ce qu'un devis devient

Un devis qui a produit une facture **se replie** en bas de la liste, sous un
en-tête qui les compte. Ni supprimé ni relégué derrière un filtre : c'est la
pièce qui dit ce que le client a accepté, celle qu'on ressort quand il conteste
la facture. Mais c'est une affaire close, et la laisser au milieu de ce qui
attend encore une réponse noie la seule question à laquelle l'écran doit
répondre d'un coup d'œil. Sur la ligne, le **numéro de la facture** remplace
alors le statut du devis : « Accepté » ne dit plus rien d'utile une fois la
facture partie, et le numéro permet de la retrouver dans l'autre vue.

Le lien passe par `DevisFacture`, une **projection de trois colonnes** — devis,
numéro, statut — et non par la facture entière : charger tout ce que
l'entreprise a jamais émis pour n'en lire que le numéro aurait fait payer
l'ouverture de l'onglet. Le statut en fait partie parce qu'une facture **annulée**
garde son numéro et son lien, et qu'un devis dans ce cas n'est pas dans la même
situation qu'un devis facturé pour de bon.

### Le retard, et ce qu'il fait courir

`PenalitesDues` dit ce qu'une facture échue a fait courir à une date donnée :
les intérêts, et l'indemnité forfaitaire de quarante euros. **Rien n'en est
stocké** — le montant grandit d'un jour à l'autre, et un chiffre en base serait
faux le lendemain matin. Même règle que « en retard » et que les échéances F-Gas.

Ce n'est pas une modification de la facture, et c'est le point : une facture
émise ne bouge plus, c'est ce qui tient toute la numérotation. Les pénalités sont
dues **en plus**, de plein droit, sans rappel préalable — l'écran les affiche
pour qu'on sache quoi réclamer, il ne retouche rien.

Sans taux convenu, les intérêts ne sont **pas chiffrés**. Le taux légal
s'applique alors de plein droit, mais c'est celui de la BCE majoré de dix points :
il varie dans le temps et n'est pas dans le téléphone. Annoncer un chiffre inventé
reviendrait à le réclamer à un vrai client — c'est la même règle que le GWP d'un
fluide inconnu. L'indemnité, elle, reste due : elle est fixée par la loi.

Le **délai de paiement** et le **taux de pénalités** se règlent enfin, dans la
boîte « Tarifs et paiement » des Réglages. Ils y étaient absents depuis leur
arrivée en base : les deux paraissent en mentions obligatoires sur chaque
facture, et le taux à zéro — « non fixé » — ne pouvait donc pas être changé.
Le délai est ramené dans les bornes du code de commerce (`DELAI_MAXIMUM_JOURS`,
soixante jours : au-delà l'échéance est nulle et c'est *l'entreprise* qui est
sanctionnée), le taux seulement ramené au positif — un taux sous le plancher
légal est inopposable, et l'écran le dit plutôt que de le réécrire dans le dos de
celui qui le saisit.

### L'avoir

**Un avoir est une facture de sens inverse, et il en a les trois règles** :
numéroté à l'émission seulement, insupprimable une fois numéroté, figé passé
l'émission. Une facture qui a reçu un avoir émis **ne s'annule plus** — l'avoir
resterait un document qui ne corrige plus rien — : ce qui reste se crédite par
un autre avoir, et le bouton « Annuler » disparaît. C'est ce qui l'a fait entrer **dans la table `factures`**, sous une
nature (`NatureFacture`), plutôt que dans des tables à lui : les lignes, les
totaux arrondis ligne à ligne, l'émission, le gel, la sauvegarde et l'impression
fonctionnent alors sans retouche, là où deux copies des trois règles auraient
fini par ne plus dire la même chose. Le lien `factureOrigineId` est doublé d'une
**copie** du numéro et de la date d'origine — le couple lien / copie du projet :
ce sont les deux mentions qu'un avoir doit porter, et il les imprime sans relire
sa facture.

**Ses montants sont positifs**, et c'est la nature qui porte le sens. Des lignes
négatives sous un titre « Avoir » se liraient comme une double négation, et
chaque calcul du projet aurait dû apprendre qu'un prix peut l'être. Le signe
n'apparaît qu'à l'**imputation** sur la facture (`Avoirs.imputer`), et à l'écran,
où l'avoir se lit au milieu des factures précédé d'un « − ».

Sa séquence est **à part, annuelle et continue** (`AV-2026-0001`) : glisser les
avoirs dans celle des factures y aurait fait alterner deux natures.
`suivantAnnuel` ne compte que les numéros de son préfixe, si bien que les deux
séquences se tiennent dans la même colonne sans se voir.

Il ne naît que d'une facture **émise** et non annulée : un brouillon se corrige
ou s'efface, une facture annulée ne réclame plus rien, et un avoir erroné
s'annule au lieu de recevoir un avoir d'avoir. Il reprend tout du document
d'origine, régime de TVA compris, **sauf** `interventionId` et `devisId` : ce sont
eux qui empêchent de facturer deux fois, et un avoir qui les porterait passerait
pour la facture. L'avoir **total** recopie les lignes à l'identique et retombe au
centime sur la facture ; le **partiel** choisit une quantité par ligne, jamais
plus que la quantité facturée et jamais à un autre prix — un prix libre serait
une remise déguisée.

**La garde du dépassement est dans le dépôt, et elle porte sur le hors-taxes.**
À la création elle compte aussi les brouillons, sans quoi deux brouillons
d'avoir total attendraient côte à côte ; à l'émission, qui tranche, elle ne
compte que les avoirs émis, et un avoir qui dépasserait est rendu tel quel, sans
numéro — aucun rang n'est consommé. Elle ne juge pas au TTC, parce que la TVA
s'arrondit document par document : deux lignes de 10,03 € font 24,07 € TTC, mais
deux avoirs d'une ligne chacun font 24,08 €. Juger au centime TTC aurait refusé
un avoir juste.

**Le solde se dérive et ne se stocke pas**, comme le retard. `FactureChiffree`
porte ce que les avoirs émis ont crédité. Une facture **couverte** — au
hors-taxes ou au TTC, pour que le centime d'arrondi ne la laisse pas due — ne se
relance plus et ne fait plus courir de pénalités ; une facture couverte en partie
se relance **pour son reste**, que l'accueil, les compteurs, le rappel du matin et
les pénalités comptent à la place du total. La facture elle-même ne bouge pas :
ses totaux restent ceux du document parti.

Le document imprimé est celui de la facture (`DocumentFacture`), titré « Avoir ».
Il porte le numéro et la date de la facture d'origine, et **aucune mention de
paiement** — ni échéance, ni pénalités, ni indemnité, ni escompte : elles
décrivent un paiement attendu du client, alors que sur un avoir c'est
l'entreprise qui doit. Le geste « Faire un avoir » est dans la section « Avoirs »
de la facture, à côté de ce qui a déjà été crédité, et non dans la barre du bas ;
le brouillon créé s'ouvre, pour être relu avant que le numéro soit consommé.

### Les relances

Deux endroits, et le premier est le principal.

Les factures échues paraissent sur **l'accueil**, à côté des échéances F-Gas et
pour la même raison : l'écran répond à « et maintenant ? », et une facture de six
semaines est une réponse à cette question. Rien n'est stocké — « en retard » se
déduit de l'échéance et du jour, et un booléen en base serait faux le lendemain.
Toucher la ligne ouvre la facture, d'où elle se renvoie ; l'envoi d'une facture
échue **vaut relance** et le note, sans quoi elle remonterait le lendemain dans
la liste alors qu'on vient de s'en occuper.

`RappelsFactures` ajoute une **notification le matin**, et c'est la seule chose
de l'application qui se manifeste sans qu'on l'ait ouverte. Cela demande d'être
justifié : un impayé est le seul événement du métier qui se produise pendant
qu'on ne regarde pas — une intervention, un contrôle, un devis attendent qu'on
ouvre l'application ; une facture devient exigible toute seule un matin. Trois
précautions : **l'application marche entièrement sans** (les impayés sont sur
l'accueil de toute façon), **une notification par jour au plus** pour toutes les
factures — un rappel par impayé serait la meilleure façon de faire couper les
notifications pour de bon —, et rien n'est stocké.

Le travail est programmé en `KEEP` et non `UPDATE`. Reprogrammer à chaque
démarrage remettrait le délai initial à zéro, et l'application ouverte tous les
matins à 7 h 30 n'aurait **jamais** notifié : le rappel serait toujours reporté
au lendemain. C'est un défaut qui ne se voit qu'en attendant plusieurs matins, et
`RappelsFacturesTest` tient le calcul du délai.

Sur une facture échue, « Envoyer » devient **« Relancer »**, et le message dit le
reste dû et l'échéance — il était identique à l'envoi initial. « Payée » demande
la date du règlement, aujourd'hui par défaut.

### Le bénéfice

La liste des factures s'ouvre sur **ce qui reste dans la poche** (`CalculBenefice`,
`CarteBenefice`) : aujourd'hui, cette semaine — du lundi —, ce mois, cette année et
depuis le début, les cinq **ensemble** pour se comparer d'un coup d'œil, chacun se
dépliant sur ce qui le compose. Une ligne de matériel — elle a un prix d'achat —
rapporte sa **marge**, et offerte elle retire **son coût** ; toute autre ligne
rapporte son montant, offerte rien ; la **TVA offerte** et les **avoirs émis** se
retirent, ces derniers sans rien rendre en coût faute de savoir si le matériel est
revenu. Tout est **HT**. Le déplacement compte avec la main-d'œuvre : une ligne de
facture ne le distingue pas, faute du marqueur qu'a la ligne de devis. Deux bases
répondent à deux questions, au choix sur la carte : **facturé**, à la date
d'émission, et **encaissé**, à la date de règlement des seules factures payées ;
brouillons et factures annulées ne comptent jamais. Ce **n'est pas un résultat** —
ni véhicule, ni charges, ni coût horaire interne, une ligne de facture ne disant pas
ses heures — et la carte l'écrit. Rien n'est stocké : le flux des factures et de
toutes leurs lignes le recompose, la date du jour étant relue à chaque émission.

### Là où elles vivent

L'onglet des documents commerciaux — **`Factures`** dans la barre — porte les
deux, séparés par une bascule, et son titre nomme celui qu'on regarde. Une bascule plutôt qu'un onglet de plus, et ce n'est
pas un pis-aller : c'est le motif que les trois onglets à plusieurs vues
partagent, et un onglet supplémentaire aurait réduit chaque cible à ce qu'un
pouce ganté ne trouve plus. Les deux documents se suivent d'ailleurs dans le
temps.

Créer une facture depuis une intervention ou depuis un devis **bascule l'onglet
tout seul**, sans que la coquille ait à transporter un identifiant : `viewModel()`
rend une seule instance par classe, si bien que la facture créée ailleurs est
déjà celle que l'onglet montre. C'est le même mécanisme que le formulaire
d'intervention partagé entre l'accueil et le planning.

## Le compte-rendu imprimé

**Une intervention laisse une trace chez le client, et ce n'est ni un devis ni
une facture.** Le devis dit ce qu'on propose, la facture ce qu'on réclame ; le
compte-rendu dit **ce qui s'est passé**. C'est la pièce qu'on tend au gérant
avant de repartir, celle qu'il ressort quand la même panne revient en août, et
celle qu'un contrôle rapproche du registre des fluides.

Il réutilise toute la chaîne du devis — `DocumentImprime`, l'en-tête, le pied,
le nom du fichier, `ProducteurPdf`, `Context.envoyerDocument` — et n'en diffère
que par une chose : **il ne chiffre rien**. Un devis et une facture sont des
tableaux à quatre colonnes dont trois portent des euros ; un compte-rendu est
une suite de **blocs** dont le nombre et la longueur varient d'une intervention
à l'autre. C'est le seul endroit où la chaîne se sépare, au moment de paginer
(`DocumentImprime.enBlocs`), et c'est délibéré : une seconde chaîne d'impression
aurait fait diverger les deux en-têtes au premier ajustement de maquette, et
forcer les blocs dans le tableau du devis aurait imprimé trois colonnes vides
sur un document qui ne parle pas d'argent.

Trois règles le gouvernent, et chacune répare une façon de mentir :

- **Il n'invente rien.** Un relevé non pris ne produit pas de ligne, et le bloc
  disparaît entièrement plutôt que d'aligner des tirets : une case vide sur un
  document signé se lit « rien à signaler », ce qui n'est pas « pas mesuré ».
  Même règle que le GWP d'un fluide hors catalogue.
- **Il ne laisse filtrer aucun prix.** `PiecePosee.prixAchat` est sur la ligne en
  base — il sert à la marge — et ne sort nulle part sur le document du client. Un
  test cherche le symbole « € » et le montant exact plutôt qu'un nombre : un
  contrôle qui mord sur un chiffre ordinaire finit désactivé, et la propriété
  part avec lui (voir la leçon du test de secret).
- **Il ne dit pas « conforme ».** Les points de la checklist sont rapportés tels
  quels, et un point non fait se voit. C'est un relevé de ce qui a été vérifié,
  pas un certificat, et l'application n'a pas qualité à en délivrer un.

Le fluide est détaillé **mouvement par mouvement**, et les totaux ne viennent
qu'après : « 2 kg ajoutés » et « 3 kg ajoutés puis 1 kg récupéré » ne racontent
pas la même intervention, et c'est la seconde qu'un contrôle veut lire. Le
document renvoie alors au registre du règlement 517/2014, et signale une
attestation de capacité non renseignée — à l'utilisateur, pas au client, et
seulement quand du fluide a bougé : un avertissement qui se déclenche toujours
est un avertissement qu'on cesse de lire.

**Il s'exporte avant la clôture**, sans numéro et sans signature, et c'est le
seul usage qui le demande vraiment : on fait signer sur place, parfois sur une
copie imprimée. Le document dit alors ce qui lui manque — « référence attribuée
à la clôture » — plutôt que de refuser. Le fichier s'appelle `compte-rendu.pdf`
tant qu'il n'a pas de référence. En **sous-traitance**, il va à celui chez qui on
est allé et non au donneur d'ordre : c'est la personne qui a vu les travaux qui
signe, et elle n'est pas celle qui paie — l'inverse exact de la facture.

`MiseEnPageRapport` porte l'arithmétique de sa page, et partage toute la
géométrie de `MiseEnPageDevis` — format, marges, en-tête, pied — pour que les
deux documents ne divergent pas d'un millimètre à chaque retouche. Trois règles
de pagination, et chacune répare un défaut qui ne se verrait qu'en ouvrant le
PDF : **aucun titre orphelin** (un bloc ne commence que si une de ses lignes
suit), **un bloc trop long se coupe et reprend son titre** — même raison que la
ligne de titres du devis, répétée à chaque page —, et **la signature ne se coupe
pas**, partant sur une page à elle avec les mentions qui disent ce qu'on signe.
Les séparer ferait signer une page blanche.

Le texte libre des travaux est **enveloppé sur les mots avant la pagination**,
sur un budget de caractères (`CARACTERES_PAR_LIGNE`) et non sur une largeur
mesurée : la vraie largeur demande un `Paint`, c'est-à-dire un téléphone, or
c'est ici que le nombre de lignes se décide et c'est de lui que dépend le
découpage. L'estimation est volontairement **prudente** — sous-estimer fait
perdre un peu de place à droite, surestimer ferait déborder le texte hors de la
page, où il ne se voit pas du tout.

## La maintenance préventive

**Un site, une équipe, des centaines d'équipements, et six cadences.** C'est le
besoin qui a fait naître cette partie : des machines à visiter chaque jour,
chaque semaine, chaque mois, chaque trimestre, chaque semestre et chaque année,
et aucun moyen de savoir ce qui tombe aujourd'hui autrement qu'un tableur tenu à
la main — c'est-à-dire faux au bout de deux semaines.

Elle n'est pas une sixième façon de noter une intervention. Une intervention est
un **passage imprévu** qu'on datera, chronométrera et facturera ; une visite
préventive est l'**exécution d'un contrat**, et ce qu'on en attend n'est pas le
temps passé mais la preuve qu'elle a eu lieu. Les deux ne vivent donc pas dans
les mêmes tables, et c'est délibéré : les réunir aurait demandé de rendre
nullables la moitié des colonnes d'une intervention.

### Le modèle, et la seule décision qui compte

Quatre tables : `gammes`, `points_gamme`, `affectations_gamme`, `releves_gamme`.
Une **gamme** est une liste de points et une cadence — « visite mensuelle groupe
froid », « ronde du matin » —, décrite une fois et affectée ensuite à autant de
machines qu'il faut. Une **affectation** rattache une machine à une gamme, à
partir d'une date. Un **relevé** est une visite faite.

**Aucune occurrence n'est stockée**, et c'est la décision centrale de toute cette
partie. L'échéance de chaque machine se **déduit** de sa dernière visite — ou de
son entrée au plan, faute de visite — par `Maintenance.echeance`, qui est une
fonction pure. La table d'occurrences qu'on aurait pu générer aurait demandé
d'être rattrapée à chaque changement : une cadence qui passe de trimestrielle à
mensuelle, une machine retirée du contrat, une visite corrigée après coup. Ici il
n'y a rien à rattraper — l'écran suivant recalcule. C'est la même règle que le
retard d'une facture, le manque du magasin et les échéances F-Gas : un booléen en
base serait faux le lendemain matin.

`depuisLe` est l'autre décision, et elle paraît mineure jusqu'à ce qu'on
l'oublie : c'est la date d'**entrée au plan**, et c'est elle qui empêche une
machine de 2015 rattachée aujourd'hui à une gamme mensuelle de devoir cent trente
visites en retard. Rattacher deux fois la même gamme **ne la remet pas à zéro**
(`MaintenanceRepository.affecter` réutilise l'affectation existante) : c'est
l'index unique `(equipementId, gammeId)` qui l'exige — une seconde ligne serait
refusée par la base —, et le refus se produirait au geste le plus banal, cocher
deux fois une case en balayant une liste de cent machines.

Le **journal est une preuve**, et tout ce qui vient d'ailleurs y est **recopié** :
le nom de la machine, l'intitulé de la gamme, sa périodicité, le nom du
technicien. Même règle qu'une facture émise, et pour la même raison — la ligne
doit rester lisible quand la gamme change de cadence, quand la machine est rangée
et quand le technicien quitte l'entreprise. C'est pourquoi `equipementId` et
`gammeId` y sont **nullables** : supprimer une gamme efface ses points et ses
affectations et **détache** ses visites ; supprimer une machine fait de même
(`EquipementDao.effacerPlanDe` et `detacherVisitesDe`, et
`ClientDao.effacerPlanDuParc` un rang au-dessus). Ces instructions vivent dans le
DAO qui efface la machine et non dans `MaintenanceDao`, parce que **seul un
`@Transaction` d'un même DAO est atomique** : une machine effacée dont le plan
survivrait serait exactement l'incohérence que ces classes abstraites existent
pour empêcher.

Un **trimestre n'a pas une longueur fixe**, et `Periodicite.prochaine` avance
donc par `plusMonths` et non par quatre-vingt-dix jours : l'écart fait cinq jours
par an, quinze sur trois ans, et une échéance trimestrielle qui dérive finit par
tomber le mauvais mois. `occurrencesAttendues` parcourt les occurrences une à une
pour la même raison, avec un garde-fou (`PAS_MAXIMUM`) sur une périodicité qui
n'avancerait pas.

### Les écrans

**Le « Préventif »** est la quatrième vue de la tournée, groupée par statut : en
retard, à faire, à venir — ce dernier replié, parce qu'une liste de trois cents
échéances futures n'est pas une réponse à « et maintenant ? ». Les trois chiffres
de l'en-tête comptent **tout le plan** et non la vue filtrée : une recherche en
cours ne doit pas faire croire que le retard a diminué. Le préavis est porté par
la cadence (`Periodicite.preavisJours`) — on prévient d'une visite annuelle un
mois avant, et d'une ronde journalière le jour même, parce qu'un préavis sur une
ronde du matin n'apprendrait rien à personne.

**Il se range par zone à l'intérieur de chaque statut** dès qu'une machine en
porte une. Le statut reste le premier niveau parce qu'il dit ce qui est urgent,
et c'est la question de l'écran ; la zone est le second parce qu'elle dit *l'ordre
dans lequel marcher*, ce qui ne devient une question qu'à partir d'un certain
nombre. L'inverse — zone d'abord, statut en couleur — a été écarté : sur un parc
de trois cents machines à cadences mêlées, il aurait noyé les quatre en retard au
milieu de trois cents à venir. Rien ne change tant qu'aucune machine n'a de zone,
même partage que la section de plan absente d'une fiche sans gamme ; et les
machines non rangées ont leur sous-groupe « Sans zone », **en dernier**. Le
sous-titre porte son compte, parce que c'est lui qu'on lit : « Toiture · 3 » dit
qu'on monte une fois pour trois machines, ce qui change l'ordre dans lequel on
décide de faire sa matinée. La **recherche** atteint la zone, et c'est l'autre
moitié de la réponse : le groupement dit l'ordre dans lequel marcher, la
recherche isole la zone où l'on se trouve déjà.

**La fiche d'une machine** porte le plan de celle-ci, avant ses photos : pendant
une ronde, « cette machine est due » et le bouton qui l'éteint sont ce qu'on
vient chercher. La section **disparaît entièrement tant qu'aucune gamme
n'existe** — une entreprise sans contrat d'entretien n'a rien à lire là. Le
journal y est plafonné à vingt lignes, et le compte complet annoncé au-dessus.

**Consigner une visite** passe par une feuille qui montre les points de la gamme
en cases à cocher, **non enregistrées** et le disant : ce qui part au journal est
la visite, sa date, son auteur et ses remarques. Les conserver une à une aurait
demandé une cinquième table pour une information que personne ne relit — à la
différence de la checklist d'une intervention, qui part sur un compte-rendu signé
par le client. La **date est modifiable**, et ce n'est pas un détail : on consigne
sa tournée le soir, parfois le lendemain, et dater la visite du jour de la saisie
décalerait tout le plan d'un jour à chaque fois. Même défaut que la date d'un
mouvement de fluide au registre, où il a déjà fallu le corriger.

**L'accueil** porte les visites en retard ou dans leur préavis, quatrième liste
à côté des impayés, des manquants et des échéances F-Gas (voir
« Architecture »). C'est `aFaire`, et c'est la seule des quatre dont l'absence
se serait vue tard : un contrat non honoré se découvre quand le client compte
les visites.

**L'entrée au plan se déplace**, depuis la ligne de la gamme sur la fiche
machine, et ce geste manquait : `depuisLe` se posait au jour du rattachement et
rien ne pouvait plus le corriger — rattacher de nouveau réutilise l'affectation
existante et garde donc l'ancienne date, à dessein. C'était le même défaut que le
coût horaire interne, une valeur qui décide de quelque chose et aucun écran pour
la saisir. Ce qu'elle décide est le **dénominateur de l'attestation** : un parc
inventorié en octobre sous un contrat mensuel commencé en janvier n'annoncerait
que deux visites attendues sur l'année, et ce chiffre-là part chez le client — il
sous-dit le travail fait, ce qui est aussi faux que de le surdire. Le journal des
visites ne bouge pas pour autant, et l'échéance non plus quand une visite
existe : la date d'entrée dit ce qui était **dû**, pas ce qui a été **fait**.

**La zone se saisit en premier champ** de la boîte « Zone, plaque et fluide »,
et c'est un choix de tâche plutôt que de maquette : ranger un parc de cinquante
machines veut dire ouvrir cinquante fois cette boîte pour un seul champ, et le
mettre sous la plaque aurait demandé de faire défiler chaque fois. Les zones
déjà employées sont proposées dessous, prises sur **tout le parc** et non sur le
seul client — sur un site, les zones sont celles du site, et un donneur d'ordre à
plusieurs magasins réemploie « réserve » et « vente » partout. La **duplication**
l'emporte, puisque les douze meubles d'un linéaire sont dans le même linéaire :
c'est une caractéristique du lieu et non un acte, et la règle de `dupliquer` la
classe du bon côté sans qu'on ait rien à écrire.

**Elle se donne aussi en lot**, depuis la sélection du carnet :
`EquipementDao.ranger` écrit la zone sur toutes les machines cochées en une
transaction, et le dépôt la nettoie — « Toiture » et « Toiture  » feraient deux
groupes au Préventif. La boîte propose les zones employées, comme la fiche, et
s'ouvre sur la zone **commune** quand il y en a une : proposer celle de la
première machine aurait invité à l'étendre aux autres sans l'avoir choisie.
Vider le champ **retire** la zone, et la boîte dit combien de machines
repasseraient « Sans zone » : c'est le chemin de retour d'une zone posée sur la
mauvaise sélection. Les deux requêtes en lot découpent leur liste par paquets
(`PAQUET_SQL`, 900), sous `@Transaction` : SQLite refuse plus de 999 paramètres
sur les versions couvertes par `minSdk 26`, et un site de mille machines n'est
pas une hypothèse d'école.

**Affecter une sélection d'un geste** (`onAffecterSelection`) est ce qui rend la
chose tenable sur un site de plusieurs centaines d'équipements : on coche le
linéaire dans le carnet, et la gamme s'y pose en une écriture.
`onAffecterAuParc` passe par le même chemin — tout le parc n'est que la plus
grande des sélections — et il **n'avait jusque-là aucun écran** : la fonction
existait, ce document la décrivait comme un geste, et aucun bouton ne
l'appelait. C'est « Tout cocher » qui la rend atteignable, site par site. La
leçon est celle du coût horaire interne et de l'entrée au plan : une
fonctionnalité se vérifie en cherchant **qui l'appelle**, pas en lisant sa
déclaration. `MaintenanceRepository.affecterGroupe` pousse d'un cran la règle
d'`affecter` : une machine qui suivait déjà la gamme **n'est pas réécrite du
tout**, ni son `depuisLe` — le dénominateur de son attestation — ni son
`modifieLe`, qui départagera un jour deux téléphones. La date d'entrée choisie
ne vaut donc que pour les nouvelles, et la boîte l'annonce **avant le geste**
(`PlanMaintenance.suiventDeja`) : « 3 suivent déjà cette gamme : leur entrée au
plan ne bouge pas ». Le retrait d'une gamme se fait de la même façon, à la
seconde touche, et laisse le journal intact, lien compris. C'est aussi pour cela
que **dupliquer une machine** ne recopie pas son plan : l'affectation en lot est
la bonne réponse, là où une recopie machine par machine aurait fait dépendre le
résultat de l'ordre des saisies.

**La tournée d'un site consigne en lot** (`EcranTourneeSite`), et c'est le cas
qui rendait le plan intenable : cinquante machines sous une ronde journalière,
consignées une feuille à la fois. « Tournée sur un site » propose les seuls
sites qui doivent quelque chose (`PlanMaintenance.sitesDus`) — un site dont tout
est à venir ouvrirait une liste sans une case —, puis **remplace** l'Entretien
par ce que ce site doit, **et ce site seul** : une tournée est un endroit, pas un
donneur d'ordre. Les lignes s'y rangent par zone dans l'ordre des zones, « Sans
zone » en dernier, par `PlanMaintenance.parZone`, que l'Entretien emprunte
désormais aussi : deux copies du même tri ne rangeraient plus « toiture » au même
endroit. On coche en marchant, par ligne, par zone ou pour tout le site, et une
seule feuille donne la date — modifiable, pour la raison de la visite seule —,
l'auteur et des remarques communes. `MaintenanceRepository.consignerGroupe` écrit
alors une visite par case en **une** écriture, chacune construite par la même
fonction que la visite unitaire : une preuve saisie en lot n'est pas d'une autre
nature. Aucun `IN (...)` n'y est en jeu — un `@Upsert` de liste, que Room passe
en transaction —, si bien qu'il n'y a pas de paquets à découper. Les machines et
les gammes sont relues en base au moment d'écrire, jamais dans un `.value` non
collecté. La feuille dit que les points des gammes ne s'y cochent pas : ils ne
sont pas enregistrés, même pour une visite seule.

**Retirer une visite et ne plus suivre une gamme demandent confirmation**, et la
boîte nomme ce qui part et ce qui reste : la visite du 12/03 et sa gamme ; ou
l'entrée au plan et l'échéance, le journal restant. Les deux se faisaient d'une
croix, sans rien demander — sur la preuve même qu'un contrat a été exécuté.
Retirer une prestation du catalogue demande une seconde touche, comme le retrait
en lot de la sélection.

### Le taux de réalisation

`RealisationGamme` porte **les deux nombres** — attendues, faites — et le
pourcentage n'est qu'une commodité : « 23 faites sur 26 attendues » se vérifie,
« 88 % » invite à croire à une précision que ce calcul n'a pas. Il mesure
**combien** de visites ont été faites et non si elles l'ont été à l'heure, et
l'écran le dit : juger la ponctualité demanderait d'apparier chaque visite à son
occurrence et de décider d'une tolérance, ce qui est une autre question — et une
tolérance inventée serait pire qu'un compte simple. Rien n'était attendu : le
taux **n'existe pas**, il ne vaut pas zéro — une gamme créée la semaine dernière
n'a rien à montrer, et « 0 % » la ferait passer pour négligée.

Il est exposé en **`StateFlow`** et non par une fonction lisant `.value`, et
c'est une leçon payée deux fois : le compte demande que trois flux soient
collectés, et `.value` sur un flux que personne ne collecte reste à sa valeur
initiale pour toujours. L'écran des Réglages n'observait pas le journal des
visites, si bien que le taux y aurait annoncé zéro visite faite sur **toutes** les
gammes — le genre de chiffre faux qu'on croit. C'est exactement le défaut qui
avait fait partir des factures sans logo ; en flux, la dépendance est portée par
le type et l'écran ne peut plus l'oublier.

### L'attestation d'entretien

Le **cinquième document** de la chaîne, et il répond à une question qu'aucun des
quatre autres ne couvre : le devis dit ce qu'on propose, la facture ce qu'on
réclame, le compte-rendu ce qui s'est passé lors d'*une* intervention, le registre
ce que les fluides ont fait. Celui-ci dit **qu'un contrat a été exécuté**. C'est
la pièce qu'un gérant demande en fin d'année, celle qu'une enseigne réclame à son
prestataire, et celle qu'une assurance regarde après un sinistre.

Il emprunte la mise en page du compte-rendu — des blocs, pas un tableau d'euros —
comme le registre avant lui. Il a, lui, **un destinataire**, et c'est tout ce qui
le sépare du registre : un registre est tenu par l'entreprise pour elle-même, une
attestation se remet à quelqu'un. Elle vit donc sur la **fiche du client**, la
seule surface qui désigne un client, là où le registre va aux Réglages. Les années
proposées sont dérivées des visites de son parc, l'année courante toujours
comprise — on remet l'attestation avec la facture de décembre.

Trois règles, et chacune répare une façon de mentir :

- **Il n'invente aucune visite.** Une machine suivie et jamais visitée le dit en
  toutes lettres, et c'est précisément le cas où la tentation serait de taire la
  ligne : un parc dont il manque une machine se lit « tout a été fait ». Et « pas
  de contrat » ne s'écrit pas comme « contrat non honoré ».
- **Toutes les dates y sont**, enveloppées sur plusieurs lignes au besoin : un
  client qui conteste pointe une date, et « 12 visites » ne lui répondrait pas.
- **Il ne dit pas « conforme », et ne se signe pas.** Un compte-rendu se signe
  parce que le client reconnaît des travaux faits devant lui ; une attestation
  porte une année de visites dont il n'a vu que quelques-unes, et lui faire signer
  un récapitulatif qu'il ne peut pas vérifier serait lui faire attester le travail
  de l'entreprise.

Elle se range **par zone, puis par machine, puis par cadence**, et chaque bloc
porte sa zone en tête de titre : c'est ainsi que le client connaît son site — il
demande ce qui a été fait « en chambre froide », pas ce qui a été fait sur
« VIT-02 ». La zone est portée par le titre du bloc plutôt que par un niveau de
groupement de plus : un document imprimé n'a pas de bloc dans un bloc, et le tri
met déjà les machines d'une même zone à la suite. Les non rangées passent en
dernier, comme à l'écran.

Deux points de calcul, parce que tous deux produisent un chiffre faux qui part
chez le client. **La période s'arrête à aujourd'hui** : un contrat mensuel sur
2026 demande douze visites, mais au 15 juin il n'en a pu recevoir que cinq, et
compter jusqu'au 31 décembre aurait annoncé 42 % sur un contrat parfaitement
honoré — la même erreur qu'une quantité non arrondie sur un devis, qui ne se voit
qu'une fois le document envoyé. Et **le dénominateur part du départ du plan de
chaque machine** : une armoire rattachée en octobre doit deux visites sur l'année
et non douze.

## Le registre des fluides

**La traçabilité des fluides frigorigènes est une obligation** (règlement (UE)
n° 517/2014, art. 6), et la table se remplissait depuis le début à chaque
mouvement : il ne manquait que la **sortie**. C'est le quatrième document de la
chaîne, et le seul qui ne s'adresse pas à un client — un registre est tenu par
l'entreprise, pour elle-même, et c'est la pièce qu'on pose sur la table quand un
inspecteur la demande. Il n'a donc **pas de destinataire**, et **pas de
numéro** : ce n'est pas une facture, c'est une tenue de comptes, et l'année suffit
à le désigner. Le fichier, lui, porte l'année — « 2026.pdf » dans un dossier de
téléchargements ne dirait rien.

Rien n'en est stocké : le registre se recompose à chaque export, et un document
figé en base aurait cessé d'être juste au premier mouvement corrigé. Même règle
que les pénalités de retard et que les échéances F-Gas.

**La date d'une ligne est celle de l'intervention, pas celle de la saisie.**
C'est le point le plus facile à rater : `MouvementFluide.le` est posé par le
dépôt au moment d'écrire, et consigner sa tournée le soir daterait le mouvement
du lendemain. Un contrôle rapproche le registre des fiches d'intervention, et
deux dates qui ne se répondent pas font ouvrir le dossier en grand. C'est pour
cette seule raison que `InterventionDao.observerToutes` existe. L'horodatage de
saisie reste le **recours** : un mouvement dont l'intervention a disparu — une
sauvegarde restaurée à moitié — garde une date plutôt que de sortir du registre.
Une ligne qui s'efface parce qu'un lien est cassé est plus grave qu'une ligne
imprécise, les kilos ayant bougé de toute façon.

**Les lignes sont groupées par fluide**, chronologiques à l'intérieur de chaque
groupe, et ce n'est pas l'ordre qu'on attendrait d'un journal. Un contrôle pose
deux questions — « quelles quantités de tel fluide » et « d'où vient ce kilo-là »
— et le groupement répond à la première d'un coup d'œil, la seconde restant
entière puisque chaque ligne nomme sa date, son intervention, son client et sa
machine. L'ordre purement chronologique aurait obligé à additionner à la main
sur un document dont c'est l'usage principal.

Le **bilan vient en tête**, avant le détail : c'est le chiffre qu'on demande en
premier, et le faire chercher au bout de quatre pages aurait inversé l'ordre de
la conversation. Il sépare ce qui entre de ce qui sort, et le **net peut être
négatif** — plus de fluide récupéré qu'ajouté, c'est un démantèlement, et le
ramener à zéro aurait effacé précisément ce qu'un contrôle cherche. L'équivalent
CO₂ porte sur ce qui a été **ajouté**, parce que c'est ce qui a été mis en
circulation ; l'additionner au récupéré compterait deux fois le même kilo. Il
vaut `null` pour un fluide hors catalogue et le document le dit — jamais zéro :
ce chiffre sert à se situer sous un seuil réglementaire, et un zéro inventé y
placerait l'entreprise à tort.

**Le registre ne se tait jamais.** Une année sans mouvement produit quand même un
document, qui dit qu'aucun fluide n'a bougé : « rien à montrer » et « rien ne
s'est passé » ne valent pas la même chose devant un contrôle, et seul le second
est une réponse. Il **ne se signe pas** non plus — un registre n'est pas un
engagement pris devant quelqu'un, et un cadre de signature aurait suggéré qu'il
vaut attestation.

L'année en cours est **toujours proposée** dans les Réglages, mouvement ou non :
elle n'avait pas de bouton tant qu'aucun fluide n'avait bougé, si bien que la
propriété existait dans le document et nulle part à l'écran.

Il vit dans les **Réglages**, à côté de la sauvegarde : ni dans Outils, qui ne
regarde aucune donnée de l'application, ni sur une fiche machine, qui n'en
montrerait qu'une. Les années proposées sont **dérivées des mouvements** — offrir
trois années dont deux sont vides ferait ouvrir deux registres blancs — et
observées plutôt que lues une fois, pour que le premier mouvement d'une
installation neuve fasse apparaître l'année sans relancer l'application. Le flux
des interventions est le plus lourd du projet, mais il ne coule que tant que
l'onglet est ouvert, et les Réglages sont l'onglet qu'on ouvre le moins.

### Le sens de rotation, et pourquoi l'outil ne le donne pas

C'est la demande qui a fait naître l'outil, et la réponse est **non** — pas « pas
encore », pas « avec un meilleur algorithme ». Elle vaut d'être écrite ici pour ne
pas être reposée.

Le champ tournant d'un moteur triphasé en 50 Hz fait **cinquante tours par
seconde**. Pour dire dans quel sens un vecteur tourne il faut au moins trois
mesures par tour, et en pratique huit — soit **quatre cents mesures par seconde**.
Un magnétomètre de téléphone en rend **cinquante à cent**, parce qu'il est conçu
pour une boussole. À cinquante mesures pour cinquante tours on retombe au même
point à chaque fois : le vecteur paraît immobile, et le sens n'est plus dans le
signal. Ce n'est pas une approximation qu'on pourrait resserrer, c'est une
information perdue **avant** d'arriver au code.

L'intuition qui trompe est celle de l'aiguille, et elle mérite d'être démontée :
une **vraie** aiguille de boussole ne tournerait pas davantage devant un moteur —
son inertie l'empêche de suivre du 50 Hz, elle resterait plantée. Les indicateurs
à disque tournant du commerce ne sont pas des boussoles : ce sont de petits
moteurs à induction **raccordés aux trois phases**. C'est le raccordement qui fait
le travail, jamais la proximité. Les applications qui affichent un disque qui
tourne devant un moteur animent du bruit.

L'enjeu interdit d'approximer : **un scroll ou une vis qui tourne à l'envers est
détruit en quelques secondes.** Un outil qui devinerait le sens serait pire que
pas d'outil — il ferait soit croiser deux phases sans raison, soit valider un sens
faux.

L'outil porte donc la réponse **en bas de son propre écran**, et pas seulement le
constat : un compresseur ne se teste jamais en démarrant, son sens se contrôle
avant le premier démarrage au contrôleur d'ordre des phases ; une pompe ou un
ventilateur se jugent à la flèche moulée sur le corps, un démarrage bref ne cassant
rien. C'est la règle du projet sur les messages d'échec : constater une
impossibilité sans ouvrir de porte ne vaut rien.

## Icône

Le logo vit dans `design/logo-frigopro.png`, et `design/genere-icones.py` en tire
tout ce que `res/` contient : c'est le script qui est la source, pas les PNG. Les
constantes en tête (la boîte de l'emblème dans l'image, le centre et le rayon de
l'anneau, les deux seuils d'alpha) sont **mesurées sur ce fichier précis** — un
logo redessiné demande de les reprendre, et c'est pour cela qu'il est versionné.

Une icône adaptative se dessine sur **108 dp dont seuls les 72 dp centraux sont
garantis visibles** : le lanceur rogne le reste en cercle, en carré arrondi ou en
goutte selon le téléphone. L'emblème occupe donc 66 % du canevas (`PART_EMBLEME`),
et le fond est un dégradé radial vectoriel (`drawable/ic_launcher_background.xml`)
plutôt qu'une couleur plate : c'est lui qui donne la profondeur du logo, et il se
laisse rogner sans perdre son centre. Les PNG de `mipmap-*` ne servent qu'au
**plan avant** et aux lanceurs d'avant Android 8 ; `mipmap-anydpi-v26` l'emporte
sur tous les appareils couverts par `minSdk 26`.

Le seuil d'alpha bas vaut 72 et non zéro, et ce n'est pas un réglage cosmétique :
le logo est posé sur une carte dont le fond plafonne à une luminance de 64, si
bien qu'un seuil plus bas la gardait à 30 % d'opacité — un rectangle visible
derrière l'emblème, une fois l'icône sur un fond clair.

Le flocon vectoriel d'origine reste sous le nom `ic_launcher_monochrome.xml` : il
sert de **silhouette** aux icônes thématisées d'Android 13, qui demandent une
forme d'une seule couleur là où le logo en a cinq.

Le même script produit `drawable-*/logo_demarrage.png`, qui est l'emblème **sans
la marge du lanceur** : l'écran de démarrage n'est masqué par personne, et lui
livrer les 34 % de vide qu'une icône adaptative exige l'aurait affiché tout petit
au milieu d'un grand fond. Il est fabriqué à 192 dp, qui est à la fois la zone
garantie visible d'une icône de démarrage Android et la plus grande taille à
laquelle l'emblème sorte de la source sans être agrandi.

## L'écran de démarrage

Il y en a **deux, et ils montrent la même image** : celui du système, qu'Android
12 impose qu'on le configure ou non, et celui de l'application. Les faire
coïncider est tout le travail — sinon on voit deux écrans de démarrage se
succéder au lieu d'un.

Celui du système est réglé dans `values-v31/themes.xml` : sans ces deux lignes il
affiche l'icône de lanceur, c'est-à-dire l'emblème **sur son disque bleu**, quand
celui de l'application montre l'emblème seul sur le fond nuit. C'est pour cela
que `drawable/ic_demarrage.xml` existe — le logo de démarrage rentré dans la
toile de 288 dp qu'Android lui donne, dont seuls les 192 dp centraux sont
garantis visibles.

Celui de l'application, `EcranDemarrage`, ajoute ce que le système ne sait pas
faire : **le nom**. Un écran de démarrage système n'accepte qu'une icône, jamais
de texte, et c'est la seule raison pour laquelle il y a une deuxième couche.

**Aucune bibliothèque pour cela**, et surtout pas
`androidx.core:core-splashscreen` : elle n'apporterait que le rétroportage sur
Android 8 à 11 — où `windowBackground` en nuit fait déjà l'affaire — et
`setKeepOnScreenCondition`, dont l'écran Compose tient le rôle, en mieux :
lui sait *ce qu'il attend*.

Car il attend vraiment quelque chose, et c'est ce qui le distingue d'une
animation de complaisance. Le thème dépend d'une lecture en base — `themeSombre`
et `modeGants` sont des réglages —, si bien que `MainActivity` collecte les
réglages avec `initial = null` et non avec une valeur par défaut : supposer le
thème revenait à ouvrir l'application en sombre puis à la repeindre en clair sous
les yeux du technicien qui avait choisi l'inverse. L'écran couvre exactement cet
intervalle, et le thème définitif n'est appliqué qu'au **début** de son fondu —
qui le découvre alors, au lieu de le précéder. Ses couleurs à lui sont fixes et
non prises au thème, pour la même raison : un nom qui virerait au noir en
sortant serait précisément ce qu'il est chargé de masquer.

`Demarrage.attenteRestante` est la règle de minutage, et elle tient en une
phrase : rien à programmer tant que ce n'est pas prêt, et une fois prêt, ce qui
manque au minimum — jamais plus. C'est un **plancher, pas un délai** : un
démarrage lent a déjà consommé son temps et n'attend rien de plus.

Le minimum a valu 550 ms — ce qu'il fallait pour qu'un téléphone rapide ne fasse
pas *clignoter* le logo, et rien de plus. Il vaut **2 550 ms** depuis qu'il y a
une animation à dérouler : l'anneau met à lui seul près de deux secondes à faire
le tour, et une animation coupée en son milieu est pire que pas d'animation. Le
coût est réel et assumé — deux secondes et demie à chaque démarrage **à froid**,
c'est-à-dire au premier lancement de la journée et chaque fois qu'Android a repris
la mémoire de l'application ; revenir sur une application restée en arrière-plan
ne recrée pas l'activité et ne rejoue donc rien.

**L'animation est une chorégraphie lue par une seule horloge** : une animation de
0 à 1 sur le minimum, dont chaque élément découpe sa fenêtre (`Demarrage.Phase`,
`avancement`). Quatre animations indépendantes auraient dérivé les unes des
autres sur un téléphone qui saute des images ; ici elles ne peuvent pas, elles
lisent le même temps. Et ce temps n'est lu que dans des lambdas de dessin
(`graphicsLayer`, `Canvas`) : l'arbre n'est pas recomposé soixante fois par
seconde, il est seulement redessiné.

L'**anneau** est dessiné et non embarqué en image : un dégradé tracé au pixel
près reste net à toutes les densités, et ses deux teintes sont relevées sur
l'emblème lui-même — le bleu du flocon, l'orange de la flamme. Il part du bas et
tourne dans le sens des aiguilles, ce qui le fait passer par la gauche, le froid,
avant d'arriver à droite, sur le chaud : c'est le sens de lecture de la jauge du
logo, et c'est aussi le métier. Son dégradé est **horizontal** et non circulaire,
si bien que chaque côté de l'anneau porte la couleur du côté du logo qu'il longe,
et qu'aucune couture n'apparaît là où le tour se referme.

`DemarrageTest` tient les trois erreurs possibles, dont la troisième n'existe que
depuis l'animation : un écran effacé si vite qu'il clignote, de l'attente ajoutée
à quelqu'un qui ouvre l'application vingt fois par jour dans une camionnette, et
une **chorégraphie plus longue que le temps affiché** — qui ferait partir l'écran
en plein mouvement. C'est ce dernier invariant qu'il faut garder en tête en
retouchant une phase : allonger un mouvement sans allonger le minimum casse
l'écran, et le test le dit.

Le numéro de version s'affiche en bas, discrètement. Ce n'est pas de la
décoration : les APK de test se succèdent, et savoir laquelle est installée sans
aller la chercher dans les paramètres du téléphone évite d'éprouver la
précédente. C'est ce qui a demandé d'activer `buildConfig` — AGP 8 ne génère plus
`BuildConfig` sans qu'on le demande.

## Signature et mises à jour

### Se mettre à jour depuis l'application

L'application s'installe hors du Play Store, et chaque version neuve demandait
d'aller sur GitHub, de retélécharger l'APK et de l'ouvrir. Elle se met
désormais à jour **d'elle-même** (`MiseAJour`, `MiseAJourEnLigne`,
`InstallationApk`, page « Mise à jour » des Réglages). Au lancement, elle lit la
dernière Release de `main` sur l'API publique de GitHub, sans compte ni jeton ;
si son numéro de build dépasse `BuildConfig.VERSION_CODE`, une boîte le propose,
une fois par lancement. L'APK se télécharge dans `cache/miseajour/` (en `.part`
renommé à la fin, taille vérifiée), puis s'ouvre dans l'installateur du système
par le `FileProvider`.

Trois décisions. **On compare des numéros de build**, que la CI met à la fois
dans le tag et dans le `versionCode` : rien à interpréter, et c'est la règle
d'Android lui-même. **Rien ne s'installe en silence** : Android demande une
fois d'autoriser FrigoPro à installer des applications
(`REQUEST_INSTALL_PACKAGES`), puis de confirmer chaque mise à jour ; l'écran
reprend l'installation seul au retour de ce réglage. **Une build locale ne
cherche rien d'elle-même** : elle n'est pas signée par la clé de la CI, et
Android refuserait d'y poser la Release. Un échec au lancement se tait — on n'a
rien demandé, et on est peut-être au fond d'une chambre froide.

Tout repose sur la signature décrite ci-dessous : c'est elle qui fait qu'une
Release se pose par-dessus sans rien effacer.


Android n'installe une mise à jour que si elle porte **la même signature** que
l'application déjà présente ; sinon il répond « Application non installée ». Une
APK construite sans clé déclarée est signée par la clé de debug de la machine
qui la construit — donc par une clé différente à chaque runner de CI. C'est
pourquoi le projet a sa propre clé, stable, et sans laquelle chaque nouvelle
version imposerait une désinstallation, c'est-à-dire la perte des tournées
saisies.

Cette clé ne peut pas vivre dans le dépôt, qui est public : elle est stockée en
secrets GitHub (`FRIGOPRO_KEYSTORE_BASE64`, `FRIGOPRO_KEYSTORE_PASSWORD`) et
reconstituée par la CI dans un répertoire temporaire du runner. Le
`build.gradle.kts` la lit dans l'environnement (`FRIGOPRO_KEYSTORE`,
`FRIGOPRO_KEYSTORE_PASSWORD`) ; en son absence — build local, fork — l'APK sort
non signée, ce qui permet de vérifier une compilation mais rien d'installer.
`*.keystore` et `*.jks` sont ignorés par git.

`versionCode` vient du numéro de run de la CI (`FRIGOPRO_VERSION_CODE`) : Android
refuse d'installer une version dont le code est inférieur à celui déjà posé, il
doit donc croître à chaque publication. Il vaut 1 en local, et `versionName`
affiche ce numéro (`0.2.0 (17)`) pour identifier une build depuis les
paramètres du téléphone.

**La clé est irremplaçable** : la perdre, c'est ne plus pouvoir mettre à jour
l'application sans une désinstallation chez chaque utilisateur. C'est aussi
elle qui signera les versions publiées sur le Play Store.

## Intégration continue

Deux workflows, et la séparation est volontaire : celui de publication signe et
publie une Release, ce qui ne doit pas arriver pour éprouver une branche en
cours. `.github/workflows/checks.yml` ne fait donc que ce qui doit passer avant
une fusion — compiler et lancer les tests — et ne produit rien. Il résume un
échec aux lignes `e:` du compilateur, imprimées en dernière étape : la trace
Gradle qui les suit fait plusieurs centaines de lignes et n'apprend rien.

`.github/workflows/build.yml` s'exécute à chaque push sur `main` et sur
déclenchement manuel (`workflow_dispatch`) : checkout, JDK Temurin 17,
`gradle/actions/setup-gradle`, `./gradlew testDebugUnitTest`, restitution de la
clé de signature, `./gradlew assembleRelease`, vérification de la signature par
`apksigner verify --print-certs`, publication du schéma Room en artefact, puis
publication de `app-release.apk` dans une GitHub Release taguée
`build-<numéro de run>` (`permissions: contents: write`).

Deux filets protègent la signature : sans clé, Gradle nomme sa sortie
`app-release-unsigned.apk` et l'étape de publication ne trouve plus son fichier ;
et `apksigner verify` échoue de son côté. L'empreinte du certificat est imprimée
dans le journal du build, où elle doit rester identique d'une build à l'autre.

## Pistes pour la suite

Dans l'ordre souhaité par l'utilisateur, « ce qui s'est vraiment passé sur
place » venant en tête :

- **Éprouver les instruments sur du vrai matériel.** Les protocoles sont
  relevés dans les applications des fabricants et les trames vérifiées contre
  elles, mais aucune sonde n'a encore été branchée : le premier essai dira
  notamment la graphie des propriétés testo et l'unité de leurs pressions, et
  validera les familles Elitech marquées expérimentales.
- **Plages visées réglables** pour la surchauffe et le sous-refroidissement
  (4–8 K et 3–8 K aujourd'hui) : un détendeur électronique et un capillaire ne
  visent pas la même chose, et la valeur pourrait venir de la fiche machine.
- **Le diagnostic, suite** : le diagramme enthalpique (log P-h), qui demande les
  enthalpies des fluides — `donnees/genere-courbes.py` peut les tirer de CoolProp
  comme les saturations ; le type de détendeur et l'usage portés par la fiche
  machine, plutôt que choisis à chaque fois ; une explication en clair par une
  IA, en option et par le relais, qui reprendrait les pistes du moteur sans les
  remplacer.
- **Optimisation des trajets** depuis la vue semaine. Le calcul d'itinéraire est
  désormais là (`ServiceItineraire`) ; il manque l'ordonnancement d'une journée,
  qui est un problème d'un autre ordre — et la question de ce qu'il coûte en appels
  au service, puisqu'ils sont facturés.
- **Déployer le relais, et l'éprouver contre le vrai service.** Tant qu'aucun
  relais n'est déployé, `Itineraire.RELAIS` est vide et le calcul automatique est
  simplement absent de l'écran — la saisie à la main reste le chemin normal. Le
  relais lui-même est éprouvé contre un faux service, mais aucun appel réel n'a
  encore été passé : un écart de forme se verrait alors en échec franc plutôt
  qu'en chiffre faux, ce qui est le bon sens de l'échec, mais ce n'est pas une
  vérification.
- **Les péages automatiques**, le jour où ils compteront plus que l'absence de
  carte bancaire. C'est le relais qui changerait, pas l'application : elle sait
  déjà lire un péage chiffré et le dire connu.
- **Recouper les courbes livrées** avec la table du fournisseur qu'on utilise,
  fluide par fluide, et cocher chacune dans la réglette. Ce n'est plus un
  préalable — les valeurs sont calculées, et le report est ouvert —, mais un
  frigoriste qui travaille sur les tables d'une marque a intérêt à savoir
  lesquelles il a confrontées aux siennes.
- **Éprouver la lecture des devis sur de vrais documents** de chaque
  fournisseur, photo et PDF : l'arithmétique est éprouvée, la reconnaissance de
  caractères ne l'est que sur le téléphone.
- **La ponctualité, et non seulement le compte.** `RealisationGamme` dit combien
  de visites ont été faites, pas si elles l'ont été à l'heure : une visite
  mensuelle faite trois fois en janvier puis plus rien jusqu'en mars compte trois
  sur trois. Juger la ponctualité demanderait d'apparier chaque visite à son
  occurrence et de **décider d'une tolérance**, qui est une clause de contrat et
  non une constante d'application — c'est pour cela que ce n'est pas fait.
- Plus d'un niveau de machines, si un jour un cas l'exige : `parentId` le
  permettrait, l'écran s'y refuse délibérément (voir « Architecture »).
- Plusieurs relevés horodatés par intervention : la table les accepte déjà
  (`releveLe`), l'écran n'en montre qu'un.
- Tests d'UI Compose.
- Synchronisation serveur, le jour où plusieurs techniciens partagent un planning.

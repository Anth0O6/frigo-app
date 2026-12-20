package com.frigopro.app.data

import android.content.Context
import androidx.sqlite.db.SupportSQLiteDatabase
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

/**
 * Les migrations séparent une mise à jour d'une perte de données chez un
 * client. Chaque cas recrée une base telle que la version visée l'écrivait —
 * empreinte d'identité comprise — puis l'ouvre par [FrigoProDatabase.creer].
 *
 * Passer par `creer` plutôt que par un constructeur de test vérifie aussi que
 * les migrations sont **enregistrées** auprès du constructeur : un oubli
 * d'`addMigrations` planterait chez l'utilisateur sans qu'un test exécutant
 * seulement le SQL le voie.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class MigrationTest {

    private val contexte: Context = RuntimeEnvironment.getApplication()

    private var base: FrigoProDatabase? = null

    @Before
    fun partirDeRien() {
        contexte.deleteDatabase(FrigoProDatabase.NOM)
    }

    /**
     * Fermer la base ouverte par le test : sans cela, Robolectric signale une
     * ressource SQLite abandonnée — et le verrou sur le fichier peut survivre
     * au test suivant, qui échouerait alors pour une raison sans rapport.
     */
    @After
    fun effacerLaBase() {
        base?.close()
        base = null
        contexte.deleteDatabase(FrigoProDatabase.NOM)
    }

    @Test
    fun `une base version 1 se migre jusqu'a la version courante sans rien perdre`() {
        creerBase(
            version = 1,
            empreinte = EMPREINTE_V1,
            ddl = listOf(DDL_INTERVENTIONS_V1, DDL_INDEX_DATE),
            insertions = listOf(
                "INSERT INTO `interventions` " +
                    "(`id`, `date`, `heure`, `client`, `ville`, `typePanne`, `modifieLe`) " +
                    "VALUES ('id-1', '2026-03-09', '08:30', 'Boucherie Lemoine', 'Rouen', 'FUITE_FLUIDE', 0)",
            ),
        )

        val db = ouvrirEtMigrer()

        db.query(
            "SELECT `client`, `heure`, `statut`, `notes`, `clientId` FROM `interventions`",
        ).use { curseur ->
            assertEquals(1, curseur.count)
            assertTrue("la ligne attendue a disparu de la table", curseur.moveToFirst())
            assertEquals("Boucherie Lemoine", curseur.getString(0))
            assertEquals("08:30", curseur.getString(1))
            assertEquals("une intervention d'avant le suivi reste à faire", "PLANIFIEE", curseur.getString(2))
            assertEquals("", curseur.getString(3))
            assertTrue("elle n'était rattachée à aucun client", curseur.isNull(4))
        }
        assertEquals(VERSION_COURANTE, db.version)
    }

    @Test
    fun `une base version 2 recoit le carnet sans rien perdre`() {
        creerBase(
            version = 2,
            empreinte = EMPREINTE_V2,
            ddl = listOf(DDL_INTERVENTIONS_V2, DDL_INDEX_DATE),
            insertions = listOf(
                "INSERT INTO `interventions` " +
                    "(`id`, `date`, `heure`, `client`, `ville`, `typePanne`, `statut`, `notes`, `modifieLe`) " +
                    "VALUES ('id-1', '2026-03-09', '14:00', 'Traiteur Delaunay', 'Barentin', " +
                    "'GIVRAGE', 'TERMINEE', 'Dégivrage complet.', 0)",
            ),
        )

        val db = ouvrirEtMigrer()

        db.query("SELECT `statut`, `notes`, `clientId` FROM `interventions`").use { curseur ->
            assertTrue("la ligne attendue a disparu de la table", curseur.moveToFirst())
            assertEquals("le suivi déjà saisi doit survivre", "TERMINEE", curseur.getString(0))
            assertEquals("Dégivrage complet.", curseur.getString(1))
            assertTrue("le carnet n'existait pas encore", curseur.isNull(2))
        }
        db.query("SELECT * FROM `clients`").use { curseur ->
            assertEquals("le carnet arrive vide", 0, curseur.count)
        }
        assertEquals(VERSION_COURANTE, db.version)
    }

    @Test
    fun `une base version 3 recoit adresse et telephone sans rien perdre`() {
        creerBase(
            version = 3,
            empreinte = EMPREINTE_V3,
            ddl = listOf(DDL_INTERVENTIONS_V3, DDL_CLIENTS_V3, DDL_INDEX_DATE),
            insertions = listOf(
                "INSERT INTO `clients` (`id`, `nom`, `ville`, `modifieLe`) " +
                    "VALUES ('cli-1', 'Primeur Vasseur', 'Elbeuf', 0)",
                "INSERT INTO `interventions` " +
                    "(`id`, `date`, `heure`, `client`, `ville`, `typePanne`, `clientId`, " +
                    "`statut`, `notes`, `modifieLe`) " +
                    "VALUES ('id-1', '2026-03-09', '09:15', 'Primeur Vasseur', 'Elbeuf', " +
                    "'COMPRESSEUR', 'cli-1', 'EN_COURS', 'Compresseur bruyant.', 0)",
            ),
        )

        val db = ouvrirEtMigrer()

        db.query("SELECT `nom`, `ville`, `adresse`, `telephone` FROM `clients`").use { curseur ->
            assertEquals(1, curseur.count)
            assertTrue("la ligne attendue a disparu de la table", curseur.moveToFirst())
            assertEquals("Primeur Vasseur", curseur.getString(0))
            assertEquals("Elbeuf", curseur.getString(1))
            assertEquals("un client inscrit depuis une intervention arrive sans adresse", "", curseur.getString(2))
            assertEquals("", curseur.getString(3))
        }
        db.query("SELECT `clientId`, `statut` FROM `interventions`").use { curseur ->
            assertTrue("la ligne attendue a disparu de la table", curseur.moveToFirst())
            assertEquals("le rattachement au carnet doit survivre", "cli-1", curseur.getString(0))
            assertEquals("EN_COURS", curseur.getString(1))
        }
        assertEquals(VERSION_COURANTE, db.version)
    }

    /**
     * Le cas le plus délicat de la série : la table des interventions est
     * reconstruite, et les types figés d'hier doivent ressortir en français.
     */
    @Test
    fun `une base version 4 traduit ses types de panne en intitules`() {
        creerBase(
            version = 4,
            empreinte = EMPREINTE_V4,
            ddl = listOf(DDL_INTERVENTIONS_V4, DDL_CLIENTS_V4, DDL_INDEX_DATE),
            insertions = listOf(
                "INSERT INTO `clients` (`id`, `nom`, `ville`, `adresse`, `telephone`, `modifieLe`) " +
                    "VALUES ('cli-1', 'Primeur Vasseur', 'Elbeuf', '3 place du Marché', '0235000000', 7)",
                "INSERT INTO `interventions` " +
                    "(`id`, `date`, `heure`, `client`, `ville`, `typePanne`, `clientId`, " +
                    "`statut`, `notes`, `modifieLe`) " +
                    "VALUES ('id-1', '2026-03-09', '09:15', 'Primeur Vasseur', 'Elbeuf', " +
                    "'ENTRETIEN', 'cli-1', 'EN_COURS', 'Entretien du groupe.', 7)",
                "INSERT INTO `interventions` " +
                    "(`id`, `date`, `heure`, `client`, `ville`, `typePanne`, `clientId`, " +
                    "`statut`, `notes`, `modifieLe`) " +
                    "VALUES ('id-2', '2026-03-10', '11:00', 'Client de passage', 'Rouen', " +
                    "'FUITE_FLUIDE', NULL, 'A_FAIRE', '', 7)",
            ),
        )

        val db = ouvrirEtMigrer()

        db.query(
            "SELECT `id`, `typeId`, `typeLibelle`, `clientId`, `statut`, `notes`, `modifieLe` " +
                "FROM `interventions` ORDER BY `id`",
        ).use { curseur ->
            assertEquals(2, curseur.count)

            assertTrue("la ligne attendue a disparu de la table", curseur.moveToFirst())
            assertEquals("id-1", curseur.getString(0))
            assertTrue("la liste démarre vide : aucun lien possible", curseur.isNull(1))
            assertEquals("Entretien préventif", curseur.getString(2))
            assertEquals("le rattachement au carnet doit survivre", "cli-1", curseur.getString(3))
            assertEquals("EN_COURS", curseur.getString(4))
            assertEquals("Entretien du groupe.", curseur.getString(5))
            assertEquals("l'horodatage doit traverser la reconstruction", 7L, curseur.getLong(6))

            assertTrue(curseur.moveToNext())
            assertEquals("Fuite de fluide", curseur.getString(2))
            assertTrue(curseur.isNull(3))
        }
        db.query("SELECT * FROM `types_intervention`").use { curseur ->
            assertEquals("la liste des types arrive vide", 0, curseur.count)
        }
        db.query("SELECT `nom`, `adresse` FROM `clients`").use { curseur ->
            assertTrue("la ligne attendue a disparu de la table", curseur.moveToFirst())
            assertEquals("le carnet n'est pas touché", "Primeur Vasseur", curseur.getString(0))
            assertEquals("3 place du Marché", curseur.getString(1))
        }
        assertEquals(VERSION_COURANTE, db.version)
    }

    /**
     * La reconstruction détruit la table : sans reposer l'index, le
     * `WHERE date = :date` du DAO repartirait en parcours complet, et Room
     * refuserait d'ouvrir une base dont le schéma ne correspond plus.
     */
    @Test
    fun `l'index sur la date survit a la reconstruction`() {
        creerBase(
            version = 4,
            empreinte = EMPREINTE_V4,
            ddl = listOf(DDL_INTERVENTIONS_V4, DDL_CLIENTS_V4, DDL_INDEX_DATE),
            insertions = emptyList(),
        )

        val db = ouvrirEtMigrer()

        db.query(
            "SELECT `name` FROM `sqlite_master` WHERE `type` = 'index' AND `tbl_name` = 'interventions'",
        ).use { curseur ->
            val noms = buildList {
                while (curseur.moveToNext()) add(curseur.getString(0))
            }
            assertTrue("index_interventions_date attendu, trouvé $noms", noms.contains("index_interventions_date"))
        }
    }

    /**
     * Le parc arrive vide, et c'est exact : les interventions déjà saisies ne
     * pouvaient désigner aucune machine. Ce qu'elles portaient doit en revanche
     * traverser l'ajout des deux colonnes sans une égratignure.
     */
    @Test
    fun `une base version 5 recoit le parc de machines sans rien perdre`() {
        creerBase(
            version = 5,
            empreinte = EMPREINTE_V5,
            ddl = listOf(DDL_INTERVENTIONS_V5, DDL_CLIENTS_V5, DDL_TYPES_V5, DDL_INDEX_DATE),
            insertions = listOf(
                "INSERT INTO `types_intervention` (`id`, `libelle`, `modifieLe`) " +
                    "VALUES ('typ-1', 'Entretien préventif', 7)",
                "INSERT INTO `clients` (`id`, `nom`, `ville`, `adresse`, `telephone`, `modifieLe`) " +
                    "VALUES ('cli-1', 'Primeur Vasseur', 'Elbeuf', '3 place du Marché', '0235000000', 7)",
                "INSERT INTO `interventions` " +
                    "(`id`, `date`, `heure`, `client`, `ville`, `typeId`, `typeLibelle`, " +
                    "`clientId`, `statut`, `notes`, `modifieLe`) " +
                    "VALUES ('id-1', '2026-03-09', '09:15', 'Primeur Vasseur', 'Elbeuf', " +
                    "'typ-1', 'Entretien préventif', 'cli-1', 'EN_COURS', 'Groupe revu.', 7)",
            ),
        )

        val db = ouvrirEtMigrer()

        db.query(
            "SELECT `typeId`, `typeLibelle`, `clientId`, `equipementId`, `equipementNom`, " +
                "`notes`, `modifieLe` FROM `interventions`",
        ).use { curseur ->
            assertEquals(1, curseur.count)
            assertTrue("la ligne attendue a disparu de la table", curseur.moveToFirst())
            assertEquals("le lien vers le type doit survivre", "typ-1", curseur.getString(0))
            assertEquals("Entretien préventif", curseur.getString(1))
            assertEquals("cli-1", curseur.getString(2))
            assertTrue("le parc n'existait pas : aucune machine désignée", curseur.isNull(3))
            assertEquals("et donc aucun nom à afficher", "", curseur.getString(4))
            assertEquals("Groupe revu.", curseur.getString(5))
            assertEquals("l'horodatage ne bouge pas", 7L, curseur.getLong(6))
        }
        db.query("SELECT * FROM `equipements`").use { curseur ->
            assertEquals("le parc arrive vide", 0, curseur.count)
        }
        db.query("SELECT * FROM `photos`").use { curseur ->
            assertEquals(0, curseur.count)
        }
        db.query("SELECT `libelle` FROM `types_intervention`").use { curseur ->
            assertTrue("la ligne attendue a disparu de la table", curseur.moveToFirst())
            assertEquals("la liste des types n'est pas touchée", "Entretien préventif", curseur.getString(0))
        }
        assertEquals(VERSION_COURANTE, db.version)
    }

    /**
     * Room refuse d'ouvrir une base dont le schéma ne correspond pas : l'index
     * des deux tables neuves est donc aussi obligatoire que les tables.
     */
    @Test
    fun `les tables du parc arrivent avec leurs index`() {
        creerBase(
            version = 5,
            empreinte = EMPREINTE_V5,
            ddl = listOf(DDL_INTERVENTIONS_V5, DDL_CLIENTS_V5, DDL_TYPES_V5, DDL_INDEX_DATE),
            insertions = emptyList(),
        )

        val db = ouvrirEtMigrer()

        val index = buildList {
            db.query("SELECT `name` FROM `sqlite_master` WHERE `type` = 'index'").use { curseur ->
                while (curseur.moveToNext()) add(curseur.getString(0))
            }
        }
        assertTrue("index_equipements_clientId attendu, trouvé $index", index.contains("index_equipements_clientId"))
        assertTrue("index_photos_equipementId attendu, trouvé $index", index.contains("index_photos_equipementId"))
    }

    @Test
    fun `une base neuve s'ouvre directement en version courante`() {
        val db = ouvrirEtMigrer()

        assertEquals(VERSION_COURANTE, db.version)
        db.query("SELECT `typeId`, `typeLibelle` FROM `interventions`").use { assertEquals(0, it.count) }
        db.query("SELECT `equipementId`, `equipementNom` FROM `interventions`").use { assertEquals(0, it.count) }
        db.query("SELECT `nom`, `ville`, `adresse`, `telephone` FROM `clients`").use { assertEquals(0, it.count) }
        db.query("SELECT `libelle` FROM `types_intervention`").use { assertEquals(0, it.count) }
        db.query("SELECT `clientId`, `nom` FROM `equipements`").use { assertEquals(0, it.count) }
        db.query("SELECT `equipementId`, `categorie`, `fichier` FROM `photos`").use { assertEquals(0, it.count) }
        db.query("SELECT `dureeMin`, `technicienId`, `technicienNom` FROM `interventions`").use {
            assertEquals(0, it.count)
        }
        db.query("SELECT `nom` FROM `techniciens`").use { assertEquals(0, it.count) }
        db.query("SELECT `libelle`, `fait`, `rang` FROM `points_checklist`").use { assertEquals(0, it.count) }
        // Une base neuve ne passe par aucune migration : c'est le `onCreate` de
        // [FrigoProDatabase] qui doit lui garnir le même catalogue, faute de quoi
        // un téléphone neuf et un téléphone mis à jour n'auraient pas la même
        // application.
        db.query("SELECT `designation`, `categorie` FROM `prestations`").use { assertEquals(21, it.count) }
        db.query("SELECT `parentId` FROM `equipements`").use { assertEquals(0, it.count) }
        db.query("SELECT `offerte` FROM `lignes_devis`").use { assertEquals(0, it.count) }
        db.query("SELECT `tvaOfferte`, `assujettiTva` FROM `devis`").use { assertEquals(0, it.count) }
        db.query("SELECT `fluide`, `verifieLe` FROM `verifications_fluide`").use { assertEquals(0, it.count) }
    }

    /**
     * L'ouverture déclenche les migrations puis la validation du schéma : une
     * migration incohérente fait échouer cette ligne, pas une assertion.
     */
    private fun ouvrirEtMigrer(): SupportSQLiteDatabase {
        val ouverte = FrigoProDatabase.creer(contexte)
        base = ouverte
        return ouverte.openHelper.writableDatabase
    }

    private fun creerBase(version: Int, empreinte: String, ddl: List<String>, insertions: List<String>) {
        contexte.openOrCreateDatabase(FrigoProDatabase.NOM, Context.MODE_PRIVATE, null).use { db ->
            ddl.forEach { db.execSQL(it) }
            db.execSQL("CREATE TABLE IF NOT EXISTS room_master_table (id INTEGER PRIMARY KEY, identity_hash TEXT)")
            db.execSQL("INSERT OR REPLACE INTO room_master_table (id, identity_hash) VALUES (42, ?)", arrayOf(empreinte))
            insertions.forEach { db.execSQL(it) }
            db.version = version
        }
    }

    /**
     * Le cas le plus délicat du projet : la table des photos est **détruite et
     * reconstruite** pour que `equipementId` puisse devenir nullable, SQLite ne
     * sachant pas relâcher un `NOT NULL` par `ALTER TABLE`.
     *
     * Deux choses doivent survivre à l'opération — les photos déjà prises, et
     * les index, qui suivent la table détruite. Room refuse d'ouvrir une base
     * dont un index manque, si bien que l'ouverture par [FrigoProDatabase.creer]
     * vérifie le second point à elle seule.
     */
    @Test
    fun `une base version 6 recoit le suivi d'intervention sans perdre ses photos`() {
        creerBase(
            version = 6,
            empreinte = EMPREINTE_V6,
            ddl = listOf(
                DDL_INTERVENTIONS_V6,
                DDL_INDEX_DATE,
                DDL_CLIENTS_V6,
                DDL_TYPES_V6,
                DDL_EQUIPEMENTS_V6,
                DDL_INDEX_EQUIPEMENTS_CLIENT,
                DDL_PHOTOS_V6,
                DDL_INDEX_PHOTOS_EQUIPEMENT,
            ),
            insertions = listOf(
                "INSERT INTO `interventions` " +
                    "(`id`, `date`, `heure`, `client`, `ville`, `typeId`, `typeLibelle`, " +
                    "`clientId`, `equipementId`, `equipementNom`, `statut`, `notes`, `modifieLe`) " +
                    "VALUES ('id-1', '2026-03-09', '08:30', 'Boucherie Lemoine', 'Rouen', " +
                    "NULL, 'Fuite de fluide', 'cl-1', 'eq-1', 'Vitrine salle 2', 'A_FAIRE', '', 0)",
                "INSERT INTO `equipements` (`id`, `clientId`, `nom`, `modifieLe`) " +
                    "VALUES ('eq-1', 'cl-1', 'Vitrine salle 2', 0)",
                "INSERT INTO `photos` (`id`, `equipementId`, `categorie`, `fichier`, `priseLe`) " +
                    "VALUES ('ph-1', 'eq-1', 'PLAQUE', 'plaque.jpg', 1700000000000)",
            ),
        )

        val db = ouvrirEtMigrer()

        db.query(
            "SELECT `equipementId`, `interventionId`, `categorie`, `fichier`, `legende`, `priseLe` " +
                "FROM `photos`",
        ).use { curseur ->
            assertEquals("la photo doit survivre à la reconstruction", 1, curseur.count)
            assertTrue("la ligne attendue a disparu de la table", curseur.moveToFirst())
            assertEquals("eq-1", curseur.getString(0))
            assertTrue("elle n'appartient à aucune intervention", curseur.isNull(1))
            assertEquals("PLAQUE", curseur.getString(2))
            assertEquals("plaque.jpg", curseur.getString(3))
            assertEquals("", curseur.getString(4))
            assertEquals(1700000000000L, curseur.getLong(5))
        }

        // Le chronomètre part à zéro, ce qui décrit exactement l'état d'avant :
        // aucune intervention n'avait été chronométrée.
        db.query(
            "SELECT `urgente`, `arriveeLe`, `demarreLe`, `cumuleS`, `numero` FROM `interventions`",
        ).use { curseur ->
            assertTrue("la ligne attendue a disparu de la table", curseur.moveToFirst())
            assertEquals(0, curseur.getInt(0))
            assertTrue(curseur.isNull(1))
            assertTrue(curseur.isNull(2))
            assertEquals(0L, curseur.getLong(3))
            assertEquals("", curseur.getString(4))
        }

        // La machine reçoit ses champs de plaque, vides faute de les connaître.
        db.query("SELECT `marque`, `fluide`, `chargeKg` FROM `equipements`").use { curseur ->
            assertTrue("la ligne attendue a disparu de la table", curseur.moveToFirst())
            assertEquals("", curseur.getString(0))
            assertEquals("", curseur.getString(1))
            assertTrue(curseur.isNull(2))
        }

        // La ligne unique des réglages doit exister dès la migration passée.
        db.query("SELECT `themeSombre`, `tauxTva` FROM `parametres`").use { curseur ->
            assertEquals(1, curseur.count)
            assertTrue("la ligne attendue a disparu de la table", curseur.moveToFirst())
            assertEquals("sombre par défaut", 1, curseur.getInt(0))
            assertEquals(20.0, curseur.getDouble(1), 0.001)
        }

        assertEquals(VERSION_COURANTE, db.version)
    }

    /**
     * La version 8 renomme un statut et ajoute quatre choses : la durée, le
     * technicien, la checklist et le catalogue.
     *
     * Le renommage est le seul point qui puisse abîmer une tournée déjà saisie :
     * un `A_FAIRE` resté en base ferait échouer la lecture de l'énumération, et
     * l'intervention disparaîtrait de l'écran sans que rien ne le signale.
     */
    @Test
    fun `une base version 7 renomme ses statuts et recoit durees et technicien`() {
        creerBase(
            version = 7,
            empreinte = EMPREINTE_V7,
            ddl = DDL_V7,
            insertions = listOf(
                "INSERT INTO `interventions` " +
                    "(`id`, `date`, `heure`, `client`, `ville`, `typeId`, `typeLibelle`, " +
                    "`clientId`, `equipementId`, `equipementNom`, `statut`, `notes`, `urgente`, " +
                    "`numero`, `signatureFichier`, `signeeLe`, `modifieLe`, `arriveeLe`, " +
                    "`demarreLe`, `cumuleS`) " +
                    "VALUES ('id-1', '2026-03-09', '08:30', 'Boucherie Lemoine', 'Rouen', " +
                    "NULL, 'Fuite de fluide', 'cl-1', NULL, '', 'A_FAIRE', 'À reprendre.', 1, " +
                    "'', NULL, NULL, 7, NULL, NULL, 0)",
                "INSERT INTO `interventions` " +
                    "(`id`, `date`, `heure`, `client`, `ville`, `typeId`, `typeLibelle`, " +
                    "`clientId`, `equipementId`, `equipementNom`, `statut`, `notes`, `urgente`, " +
                    "`numero`, `signatureFichier`, `signeeLe`, `modifieLe`, `arriveeLe`, " +
                    "`demarreLe`, `cumuleS`) " +
                    "VALUES ('id-2', '2026-03-09', '11:00', 'Traiteur Delaunay', 'Barentin', " +
                    "NULL, 'Entretien préventif', NULL, NULL, '', 'TERMINEE', '', 0, " +
                    "'INT-2603-001', 'sig.png', 9, 7, NULL, NULL, 1800)",
            ),
        )

        val db = ouvrirEtMigrer()

        db.query(
            "SELECT `id`, `statut`, `notes`, `urgente`, `dureeMin`, `technicienId`, " +
                "`technicienNom`, `cumuleS`, `numero`, `modifieLe` " +
                "FROM `interventions` ORDER BY `id`",
        ).use { curseur ->
            assertEquals(2, curseur.count)

            assertTrue("la ligne attendue a disparu de la table", curseur.moveToFirst())
            assertEquals("id-1", curseur.getString(0))
            assertEquals("« à faire » devient « planifié », et reste le même état", "PLANIFIEE", curseur.getString(1))
            assertEquals("À reprendre.", curseur.getString(2))
            assertEquals("l'urgence n'est pas un statut : elle survit telle quelle", 1, curseur.getInt(3))
            assertEquals("une heure, faute de mieux", 60, curseur.getInt(4))
            assertTrue("aucun technicien n'existait", curseur.isNull(5))
            assertEquals("", curseur.getString(6))

            assertTrue(curseur.moveToNext())
            assertEquals("un statut déjà bon n'est pas touché", "TERMINEE", curseur.getString(1))
            assertEquals("le temps chronométré doit survivre", 1800L, curseur.getLong(7))
            assertEquals("et le numéro attribué aussi", "INT-2603-001", curseur.getString(8))
            assertEquals(7L, curseur.getLong(9))
        }

        db.query("SELECT * FROM `techniciens`").use { curseur ->
            assertEquals("la liste des techniciens arrive vide", 0, curseur.count)
        }
        db.query("SELECT * FROM `points_checklist`").use { curseur ->
            assertEquals("la checklist se recopie à l'ouverture d'une intervention", 0, curseur.count)
        }
        assertEquals(VERSION_COURANTE, db.version)
    }

    /**
     * Le catalogue arrive garni d'intitulés de métier mais **sans prix** : ceux
     * de la maquette sont ceux d'une entreprise imaginaire, et un prix faux
     * partirait chez un vrai client sans que personne ne l'ait relu. Un zéro se
     * voit, et appelle la correction.
     */
    @Test
    fun `le catalogue arrive garni et sans prix`() {
        creerBase(version = 7, empreinte = EMPREINTE_V7, ddl = DDL_V7, insertions = emptyList())

        val db = ouvrirEtMigrer()

        db.query("SELECT COUNT(*), SUM(`prixUnitaire`) FROM `prestations`").use { curseur ->
            assertTrue("la ligne attendue a disparu de la table", curseur.moveToFirst())
            assertEquals(21, curseur.getInt(0))
            assertEquals("aucun prix inventé", 0.0, curseur.getDouble(1), 0.001)
        }
        db.query(
            "SELECT `designation`, `categorie`, `unite` FROM `prestations` ORDER BY `rang` LIMIT 1",
        ).use { curseur ->
            assertTrue("la ligne attendue a disparu de la table", curseur.moveToFirst())
            assertEquals("Dépannage froid commercial", curseur.getString(0))
            assertEquals("DEPANNAGE", curseur.getString(1))
            assertEquals("forfait", curseur.getString(2))
        }
        db.query(
            "SELECT COUNT(DISTINCT `categorie`) FROM `prestations`",
        ).use { curseur ->
            assertTrue("la ligne attendue a disparu de la table", curseur.moveToFirst())
            assertEquals("les cinq rayons du catalogue", 5, curseur.getInt(0))
        }
    }

    /**
     * La version 9 apporte les gestes commerciaux, le multi-split, le régime de
     * TVA et l'en-tête de l'entreprise. Que de l'ajout — donc ce qui doit être
     * vérifié, c'est que les valeurs par défaut décrivent bien l'état d'avant.
     */
    @Test
    fun `une base version 8 recoit les gestes commerciaux et le multi-split`() {
        creerBase(
            version = 8,
            empreinte = EMPREINTE_V8,
            ddl = DDL_V8,
            insertions = listOf(
                "INSERT INTO `equipements` (`id`, `clientId`, `nom`, `marque`, `modele`, " +
                    "`numeroSerie`, `fluide`, `chargeKg`, `misEnServiceLe`, `dernierControleLe`, " +
                    "`modifieLe`) VALUES ('eq-1', 'cl-1', 'Split salon', 'Daikin', 'FTXM50', " +
                    "'', 'R32', 1.2, NULL, NULL, 7)",
                "INSERT INTO `prestations` (`id`, `designation`, `categorie`, `prixUnitaire`, " +
                    "`unite`, `rang`, `modifieLe`) " +
                    "VALUES ('presta-18', 'Installation split mural', 'INSTALLATION', 1450.0, " +
                    "'unité', 18, 7)",
                "INSERT INTO `devis` (`id`, `numero`, `clientId`, `clientNom`, `equipementId`, " +
                    "`equipementNom`, `objet`, `statut`, `tauxTva`, `creeLe`, `valableJusquau`, " +
                    "`modifieLe`) VALUES ('dev-1', 'DEV-2609-001', 'cl-1', 'Hôtel Bellevue', " +
                    "NULL, '', 'Pose split', 'ENVOYE', 20.0, '2026-09-10', NULL, 7)",
                "INSERT INTO `lignes_devis` (`id`, `devisId`, `designation`, `quantite`, " +
                    "`unite`, `prixUnitaire`, `rang`) " +
                    "VALUES ('lig-1', 'dev-1', 'Installation split mural', 1.0, 'unité', 1450.0, 0)",
                // Une vraie base de la version 8 porte la ligne unique des
                // réglages : MIGRATION_6_7 l'y a insérée. Sans elle, le test
                // interrogerait une table vide et échouerait pour une raison qui
                // n'a rien à voir avec la migration éprouvée.
                "INSERT INTO `parametres` " +
                    "(`id`, `technicien`, `attestation`, `themeSombre`, `modeGants`, " +
                    "`chronoAuto`, `tauxHoraire`, `tauxTva`, `derniereSauvegardeLe`, `modifieLe`) " +
                    "VALUES (1, 'Anthony Ouvrard', 'ATT-2024-118', 1, 0, 0, 68.0, 20.0, NULL, 7)",
            ),
        )

        val db = ouvrirEtMigrer()

        db.query("SELECT `nom`, `parentId`, `fluide` FROM `equipements`").use { curseur ->
            assertTrue("la ligne attendue a disparu de la table", curseur.moveToFirst())
            assertEquals("Split salon", curseur.getString(0))
            assertTrue("une machine d'avant le multi-split n'est l'unité de personne", curseur.isNull(1))
            assertEquals("R32", curseur.getString(2))
        }

        db.query("SELECT `prixUnitaire`, `parUnite` FROM `prestations`").use { curseur ->
            assertTrue("la ligne attendue a disparu de la table", curseur.moveToFirst())
            assertEquals("le prix déjà saisi survit", 1450.0, curseur.getDouble(0), 0.001)
            assertEquals("rien ne se compte par unité sans qu'on l'ait dit", 0, curseur.getInt(1))
        }

        db.query("SELECT `tauxTva`, `tvaOfferte`, `assujettiTva` FROM `devis`").use { curseur ->
            assertTrue("la ligne attendue a disparu de la table", curseur.moveToFirst())
            assertEquals(20.0, curseur.getDouble(0), 0.001)
            assertEquals("aucun geste commercial rétroactif", 0, curseur.getInt(1))
            assertEquals(
                "un devis d'alors a été fait sous TVA : le régime n'existait pas",
                1,
                curseur.getInt(2),
            )
        }

        db.query("SELECT `designation`, `prixUnitaire`, `offerte` FROM `lignes_devis`").use { curseur ->
            assertTrue("la ligne attendue a disparu de la table", curseur.moveToFirst())
            assertEquals("Installation split mural", curseur.getString(0))
            assertEquals(1450.0, curseur.getDouble(1), 0.001)
            assertEquals("une ligne déjà envoyée n'était pas offerte", 0, curseur.getInt(2))
        }

        db.query(
            "SELECT `assujettiTva`, `entreprise`, `entrepriseSiret`, `logoFichier` FROM `parametres`",
        ).use { curseur ->
            assertTrue("la ligne attendue a disparu de la table", curseur.moveToFirst())
            assertEquals(
                "assujetti par défaut : le contraire ferait disparaître la TVA des devis",
                1,
                curseur.getInt(0),
            )
            assertEquals("une entreprise non renseignée reste vide", "", curseur.getString(1))
            assertEquals("", curseur.getString(2))
            assertTrue("et aucun logo", curseur.isNull(3))
        }

        db.query("SELECT `technicien`, `tauxHoraire` FROM `parametres`").use { curseur ->
            assertTrue("la ligne attendue a disparu de la table", curseur.moveToFirst())
            assertEquals("les réglages déjà saisis survivent", "Anthony Ouvrard", curseur.getString(0))
            assertEquals(68.0, curseur.getDouble(1), 0.001)
        }

        db.query("SELECT * FROM `verifications_fluide`").use { curseur ->
            assertEquals("aucune courbe n'est vérifiée d'avance", 0, curseur.count)
        }

        assertEquals(VERSION_COURANTE, db.version)
    }

    /** Room refuse une base dont un index manque : celui des unités aussi. */
    @Test
    fun `l'index des unites interieures arrive avec la colonne`() {
        creerBase(version = 8, empreinte = EMPREINTE_V8, ddl = DDL_V8, insertions = emptyList())

        val db = ouvrirEtMigrer()

        val index = buildList {
            db.query("SELECT `name` FROM `sqlite_master` WHERE `type` = 'index'").use { curseur ->
                while (curseur.moveToNext()) add(curseur.getString(0))
            }
        }
        assertTrue(
            "index_equipements_parentId attendu, trouvé $index",
            index.contains("index_equipements_parentId"),
        )
    }

    @Test
    fun `une base version 9 recoit la facturation du deplacement`() {
        creerBase(
            version = 9,
            empreinte = EMPREINTE_V9,
            ddl = DDL_V9,
            insertions = listOf(
                "INSERT INTO `devis` (`id`, `numero`, `clientId`, `clientNom`, `equipementId`, " +
                    "`equipementNom`, `objet`, `statut`, `tauxTva`, `tvaOfferte`, `assujettiTva`, " +
                    "`creeLe`, `valableJusquau`, `modifieLe`) " +
                    "VALUES ('dev-1', 'DEV-2609-004', 'cl-1', 'Hôtel Bellevue', NULL, '', " +
                    "'Remplacement compresseur', 'ENVOYE', 20.0, 0, 1, '2026-09-11', NULL, 9)",
                "INSERT INTO `lignes_devis` (`id`, `devisId`, `designation`, `quantite`, " +
                    "`unite`, `prixUnitaire`, `offerte`, `rang`) " +
                    "VALUES ('lig-1', 'dev-1', 'Compresseur Copeland', 1.0, 'unité', 980.0, 0, 0)",
                "INSERT INTO `parametres` (`id`, `technicien`, `attestation`, `themeSombre`, " +
                    "`modeGants`, `chronoAuto`, `tauxHoraire`, `tauxTva`, `assujettiTva`, " +
                    "`entreprise`, `entrepriseAdresse`, `entrepriseTelephone`, `entrepriseEmail`, " +
                    "`entrepriseSiret`, `logoFichier`, `derniereSauvegardeLe`, `modifieLe`) " +
                    "VALUES (1, 'Anthony Ouvrard', 'ATT-2024-118', 1, 0, 0, 68.0, 20.0, 1, " +
                    "'FrigoPro', '12 rue des Lilas, Lyon', '0472000000', '', '', NULL, NULL, 9)",
            ),
        )

        val db = ouvrirEtMigrer()

        db.query("SELECT * FROM `trajets`").use { curseur ->
            assertEquals("aucun déplacement ne s'invente sur les devis passés", 0, curseur.count)
        }

        db.query("SELECT `designation`, `prixUnitaire`, `deplacement` FROM `lignes_devis`").use { curseur ->
            assertTrue("la ligne attendue a disparu de la table", curseur.moveToFirst())
            assertEquals("Compresseur Copeland", curseur.getString(0))
            assertEquals(980.0, curseur.getDouble(1), 0.001)
            assertEquals(
                "une ligne d'avant le déplacement n'en vient pas : sinon le premier " +
                    "recalcul l'effacerait",
                0,
                curseur.getInt(2),
            )
        }

        // La base est migrée jusqu'à la version courante, où `cleItineraire`
        // n'existe plus : c'est [MIGRATION_10_11] qui l'a retirée, et c'est son
        // propre cas qui le vérifie.
        db.query(
            "SELECT `adresseDepart`, `modeDeplacement`, `prixKm`, `prixHeureTrajet`, " +
                "`minimumDeplacement`, `refacturerPeages` FROM `parametres`",
        ).use { curseur ->
            assertTrue("la ligne attendue a disparu de la table", curseur.moveToFirst())
            assertEquals("aucune adresse de départ n'est devinée", "", curseur.getString(0))
            assertEquals("KM", curseur.getString(1))
            assertEquals(
                "un tarif kilométrique inventé partirait chez un vrai client",
                0.0,
                curseur.getDouble(2),
                0.001,
            )
            assertEquals(0.0, curseur.getDouble(3), 0.001)
            assertEquals("et sans plancher", 0.0, curseur.getDouble(4), 0.001)
            assertEquals(
                "qui a avancé un péage s'attend à le récupérer",
                1,
                curseur.getInt(5),
            )
        }

        db.query("SELECT `technicien`, `entreprise`, `tauxHoraire` FROM `parametres`").use { curseur ->
            assertTrue("la ligne attendue a disparu de la table", curseur.moveToFirst())
            assertEquals("les réglages déjà saisis survivent", "Anthony Ouvrard", curseur.getString(0))
            assertEquals("FrigoPro", curseur.getString(1))
            assertEquals(68.0, curseur.getDouble(2), 0.001)
        }

        assertEquals(VERSION_COURANTE, db.version)
    }

    /** Room refuse d'ouvrir une base dont un index manque : celui des trajets aussi. */
    @Test
    fun `la table des trajets arrive avec son index`() {
        creerBase(version = 9, empreinte = EMPREINTE_V9, ddl = DDL_V9, insertions = emptyList())

        val db = ouvrirEtMigrer()

        val index = buildList {
            db.query("SELECT `name` FROM `sqlite_master` WHERE `type` = 'index'").use { curseur ->
                while (curseur.moveToNext()) add(curseur.getString(0))
            }
        }
        assertTrue(
            "index_trajets_devisId attendu, trouvé $index",
            index.contains("index_trajets_devisId"),
        )
    }

    /**
     * La clé d'itinéraire quitte les réglages : le calcul passe par un relais, et
     * l'utilisateur n'a plus rien à saisir. C'est une colonne qui **disparaît**,
     * donc une table reconstruite — et tout le reste des réglages doit survivre.
     */
    @Test
    fun `une base version 10 perd sa cle d'itineraire sans perdre ses reglages`() {
        creerBase(
            version = 10,
            empreinte = EMPREINTE_V10,
            ddl = DDL_V10,
            insertions = listOf(
                "INSERT INTO `parametres` (`id`, `technicien`, `attestation`, `themeSombre`, " +
                    "`modeGants`, `chronoAuto`, `tauxHoraire`, `tauxTva`, `assujettiTva`, " +
                    "`entreprise`, `entrepriseAdresse`, `entrepriseTelephone`, " +
                    "`entrepriseEmail`, `entrepriseSiret`, `logoFichier`, `adresseDepart`, " +
                    "`modeDeplacement`, `prixKm`, `prixHeureTrajet`, `minimumDeplacement`, " +
                    "`refacturerPeages`, `cleItineraire`, `derniereSauvegardeLe`, `modifieLe`) " +
                    "VALUES (1, 'Anthony Ouvrard', 'ATT-2024-118', 1, 0, 0, 68.0, 20.0, 1, " +
                    "'FrigoPro', '12 rue des Lilas, Lyon', '0472000000', '', '', " +
                    "'logo-1.jpg', '12 rue des Lilas, Lyon', 'KM_ET_HEURE', 0.45, 35.0, " +
                    "25.0, 1, 'une-cle-qui-ne-doit-pas-survivre', NULL, 10)",
            ),
        )

        val db = ouvrirEtMigrer()

        db.query(
            "SELECT `technicien`, `entreprise`, `logoFichier`, `adresseDepart`, " +
                "`modeDeplacement`, `prixKm`, `prixHeureTrajet`, `minimumDeplacement`, " +
                "`refacturerPeages`, `tauxHoraire` FROM `parametres`",
        ).use { curseur ->
            assertTrue("la ligne attendue a disparu de la table", curseur.moveToFirst())
            assertEquals("Anthony Ouvrard", curseur.getString(0))
            assertEquals("FrigoPro", curseur.getString(1))
            assertEquals("le logo survit à la reconstruction", "logo-1.jpg", curseur.getString(2))
            assertEquals("12 rue des Lilas, Lyon", curseur.getString(3))
            assertEquals("KM_ET_HEURE", curseur.getString(4))
            assertEquals(0.45, curseur.getDouble(5), 0.001)
            assertEquals(35.0, curseur.getDouble(6), 0.001)
            assertEquals(25.0, curseur.getDouble(7), 0.001)
            assertEquals(1, curseur.getInt(8))
            assertEquals(68.0, curseur.getDouble(9), 0.001)
            assertEquals("la ligne des réglages reste unique", 1, curseur.count)
        }

        // La colonne doit avoir réellement disparu : une clé oubliée dans une
        // colonne morte est une clé qui traîne.
        val colonnes = buildList {
            db.query("SELECT * FROM `parametres` LIMIT 0").use { curseur ->
                for (rang in 0 until curseur.columnCount) add(curseur.getColumnName(rang))
            }
        }
        assertTrue(
            "cleItineraire ne doit plus exister, trouvé $colonnes",
            !colonnes.contains("cleItineraire"),
        )

        assertEquals(VERSION_COURANTE, db.version)
    }

    /**
     * La facturation arrive : deux tables neuves, deux colonnes sur les réglages,
     * et rien de ce qui existait ne doit bouger.
     *
     * Le test porte surtout sur les **défauts** posés par la migration. Ils ne
     * sont pas cosmétiques : un délai de paiement absent rendrait toute échéance
     * incalculable sur un téléphone déjà garni, et un taux de pénalités inventé
     * partirait sur une vraie facture.
     */
    @Test
    fun `une base version 11 recoit la facturation sans rien perdre`() {
        creerBase(
            version = 11,
            empreinte = EMPREINTE_V11,
            ddl = DDL_V11,
            insertions = listOf(
                "INSERT INTO `parametres` (`id`, `technicien`, `attestation`, `themeSombre`, " +
                    "`modeGants`, `chronoAuto`, `tauxHoraire`, `tauxTva`, `assujettiTva`, " +
                    "`entreprise`, `entrepriseAdresse`, `entrepriseTelephone`, " +
                    "`entrepriseEmail`, `entrepriseSiret`, `logoFichier`, `adresseDepart`, " +
                    "`modeDeplacement`, `prixKm`, `prixHeureTrajet`, `minimumDeplacement`, " +
                    "`refacturerPeages`, `derniereSauvegardeLe`, `modifieLe`) " +
                    "VALUES (1, 'Anthony Ouvrard', 'ATT-2024-118', 1, 0, 0, 68.0, 20.0, 1, " +
                    "'FrigoPro', '12 rue des Lilas, Lyon', '0472000000', '', '', " +
                    "'logo-1.jpg', '12 rue des Lilas, Lyon', 'KM_ET_HEURE', 0.45, 35.0, " +
                    "25.0, 1, NULL, 11)",
                "INSERT INTO `interventions` (`id`, `date`, `heure`, `client`, `ville`, " +
                    "`typeId`, `typeLibelle`, `clientId`, `equipementId`, `equipementNom`, " +
                    "`statut`, `notes`, `urgente`, `dureeMin`, `technicienId`, " +
                    "`technicienNom`, `arriveeLe`, `demarreLe`, `cumuleS`, `numero`, " +
                    "`signatureFichier`, `signeeLe`, `modifieLe`) " +
                    "VALUES ('int-1', '2026-03-10', '09:00', 'Boucherie Morel', 'Lyon', " +
                    "NULL, 'Fuite de fluide', NULL, NULL, '', 'TERMINEE', '', 0, 60, " +
                    "NULL, '', NULL, NULL, 5400, 'INT-2603-001', NULL, NULL, 11)",
            ),
        )

        val db = ouvrirEtMigrer()

        db.query("SELECT `delaiPaiementJours`, `tauxPenalitesRetard` FROM `parametres`")
            .use { curseur ->
                assertTrue("la ligne attendue a disparu de la table", curseur.moveToFirst())
                assertEquals(
                    "le délai supplétif du code de commerce, pas un chiffre inventé",
                    30,
                    curseur.getInt(0),
                )
                assertEquals(
                    "zéro veut dire « non fixé » : c'est alors le taux légal qui s'applique",
                    0.0,
                    curseur.getDouble(1),
                    0.001,
                )
            }

        db.query("SELECT `technicien`, `prixKm`, `logoFichier` FROM `parametres`")
            .use { curseur ->
                assertTrue("la ligne attendue a disparu de la table", curseur.moveToFirst())
                assertEquals("les réglages déjà saisis survivent", "Anthony Ouvrard", curseur.getString(0))
                assertEquals(0.45, curseur.getDouble(1), 0.001)
                assertEquals("logo-1.jpg", curseur.getString(2))
            }

        db.query("SELECT `numero`, `cumuleS` FROM `interventions`").use { curseur ->
            assertTrue("la tournée déjà saisie est intacte", curseur.moveToFirst())
            assertEquals("INT-2603-001", curseur.getString(0))
            assertEquals(5400, curseur.getInt(1))
        }

        // Les deux tables neuves doivent être vides et utilisables.
        db.query("SELECT COUNT(*) FROM `factures`").use { curseur ->
            assertTrue("la ligne attendue a disparu de la table", curseur.moveToFirst())
            assertEquals(0, curseur.getInt(0))
        }
        db.query("SELECT COUNT(*) FROM `lignes_facture`").use { curseur ->
            assertTrue("la ligne attendue a disparu de la table", curseur.moveToFirst())
            assertEquals(0, curseur.getInt(0))
        }

        assertEquals(VERSION_COURANTE, db.version)
    }

    /**
     * Room refuse d'ouvrir une base dont un index manque, et les trois index des
     * factures sont dans ce cas : sans eux, la migration passe et l'ouverture
     * suivante échoue.
     */
    @Test
    fun `les tables de facturation arrivent avec leurs index`() {
        creerBase(version = 11, empreinte = EMPREINTE_V11, ddl = DDL_V11, insertions = emptyList())

        val db = ouvrirEtMigrer()

        val index = buildList {
            db.query("SELECT `name` FROM `sqlite_master` WHERE `type` = 'index'").use { curseur ->
                while (curseur.moveToNext()) add(curseur.getString(0))
            }
        }
        listOf(
            "index_factures_clientId",
            "index_factures_interventionId",
            "index_factures_devisId",
            "index_lignes_facture_factureId",
        ).forEach { attendu ->
            assertTrue("$attendu attendu, trouvé $index", index.contains(attendu))
        }
    }

    /**
     * Les sites et la sous-traitance arrivent sans rien supposer.
     *
     * Le point du test est le **défaut nul** de `clientFactureId` : il veut dire
     * « facturé à celui chez qui on est allé », qui est ce que disaient déjà
     * toutes les tournées saisies. Un défaut non nul — l'identifiant du client,
     * par exemple — aurait fait passer chaque intervention passée pour de la
     * sous-traitance d'elle-même.
     */
    @Test
    fun `une base version 12 recoit les sites sans requalifier les tournees`() {
        creerBase(
            version = 12,
            empreinte = EMPREINTE_V12,
            ddl = DDL_V12,
            insertions = listOf(
                "INSERT INTO `clients` (`id`, `nom`, `ville`, `adresse`, `telephone`, " +
                    "`modifieLe`) VALUES ('cl-1', 'Boucherie Morel', 'Lyon', " +
                    "'3 rue Garibaldi', '0478000000', 12)",
                "INSERT INTO `interventions` (`id`, `date`, `heure`, `client`, `ville`, " +
                    "`typeId`, `typeLibelle`, `clientId`, `equipementId`, `equipementNom`, " +
                    "`statut`, `notes`, `urgente`, `dureeMin`, `technicienId`, " +
                    "`technicienNom`, `numero`, `signatureFichier`, `signeeLe`, " +
                    "`modifieLe`, `arriveeLe`, `demarreLe`, `cumuleS`) " +
                    "VALUES ('int-1', '2026-03-10', '09:00', 'Boucherie Morel', 'Lyon', " +
                    "NULL, 'Fuite de fluide', 'cl-1', NULL, '', 'TERMINEE', '', 0, 60, " +
                    "NULL, '', 'INT-2603-001', NULL, NULL, 12, NULL, NULL, 5400)",
            ),
        )

        val db = ouvrirEtMigrer()

        db.query("SELECT `nom`, `parentId` FROM `clients`").use { curseur ->
            assertTrue("le carnet est intact", curseur.moveToFirst())
            assertEquals("Boucherie Morel", curseur.getString(0))
            assertTrue("un client d'avant n'est le site de personne", curseur.isNull(1))
        }

        db.query(
            "SELECT `clientFactureId`, `clientFactureNom`, `numero` FROM `interventions`",
        ).use { curseur ->
            assertTrue("la ligne attendue a disparu de la table", curseur.moveToFirst())
            assertTrue(
                "nul veut dire « facturé à celui chez qui on est allé »",
                curseur.isNull(0),
            )
            assertEquals("", curseur.getString(1))
            assertEquals("la tournée déjà saisie est intacte", "INT-2603-001", curseur.getString(2))
        }

        assertEquals(VERSION_COURANTE, db.version)
    }

    /**
     * L'index de `parentId` est aussi obligatoire que la colonne : l'entité le
     * déclare, et Room refuse d'ouvrir une base dont le schéma ne correspond pas.
     */
    @Test
    fun `le rattachement des sites arrive avec son index`() {
        creerBase(version = 12, empreinte = EMPREINTE_V12, ddl = DDL_V12, insertions = emptyList())

        val db = ouvrirEtMigrer()

        val index = buildList {
            db.query("SELECT `name` FROM `sqlite_master` WHERE `type` = 'index'").use { curseur ->
                while (curseur.moveToNext()) add(curseur.getString(0))
            }
        }
        assertTrue("index_clients_parentId attendu, trouvé $index", index.contains("index_clients_parentId"))
    }

    /**
     * Le magasin arrive : trois tables, et rien de ce qui existait ne bouge.
     *
     * Le test porte sur la **contrainte d'unicité** autant que sur les tables.
     * Deux lignes « atelier » pour le même article donneraient deux comptes
     * contradictoires, et rien à l'écran ne dirait lequel est le bon : c'est la
     * base qui doit le refuser, pas le dépôt qui doit y penser.
     */
    @Test
    fun `une base version 13 recoit le magasin sans rien perdre`() {
        creerBase(
            version = 13,
            empreinte = EMPREINTE_V13,
            ddl = DDL_V13,
            insertions = listOf(
                "INSERT INTO `clients` (`id`, `nom`, `ville`, `adresse`, `telephone`, " +
                    "`parentId`, `modifieLe`) VALUES ('cl-1', 'Boucherie Morel', 'Lyon', " +
                    "'3 rue Garibaldi', '0478000000', NULL, 13)",
            ),
        )

        val db = ouvrirEtMigrer()

        db.query("SELECT `nom` FROM `clients`").use { curseur ->
            assertTrue("le carnet est intact", curseur.moveToFirst())
            assertEquals("Boucherie Morel", curseur.getString(0))
        }

        // Les trois tables neuves doivent être lisibles, et ne rien porter que
        // la migration n'ait voulu y mettre. Elles ne sont plus vides pour
        // autant : la chaîne passe désormais par [MIGRATION_19_20], qui garnit
        // les fournisseurs et les articles du catalogue d'accessoires. Le
        // décompte exact de ce catalogue appartient au test de cette
        // migration ; ici on vérifie qu'il n'est rien arrivé **d'autre** —
        // formulation qui reste juste le jour où un accessoire s'ajoute.
        listOf(
            "SELECT COUNT(*) FROM `stocks`",
            "SELECT COUNT(*) FROM `articles` WHERE `id` NOT LIKE 'acc-%'",
            "SELECT COUNT(*) FROM `fournisseurs` WHERE `id` NOT LIKE 'four-%'",
        ).forEach { requete ->
            db.query(requete).use { curseur ->
                assertTrue("la ligne attendue a disparu de la table", curseur.moveToFirst())
                assertEquals("$requete doit rendre zéro", 0, curseur.getInt(0))
            }
        }

        db.execSQL(
            "INSERT INTO `articles` (`id`, `reference`, `designation`, `fournisseurId`, " +
                "`fournisseurNom`, `prixAchat`, `prixVente`, `unite`, `modifieLe`) " +
                "VALUES ('a-1', 'DET-42', 'Détendeur', NULL, '', 40.0, 90.0, 'u', 14)",
        )
        db.execSQL(
            "INSERT INTO `stocks` (`id`, `articleId`, `lieu`, `quantite`, `minimum`, " +
                "`modifieLe`) VALUES ('s-1', 'a-1', 'ATELIER', 3.0, 1.0, 14)",
        )
        val doublon = runCatching {
            db.execSQL(
                "INSERT INTO `stocks` (`id`, `articleId`, `lieu`, `quantite`, `minimum`, " +
                    "`modifieLe`) VALUES ('s-2', 'a-1', 'ATELIER', 9.0, 1.0, 14)",
            )
        }
        assertTrue(
            "un article ne peut avoir qu'une ligne de stock par endroit",
            doublon.isFailure,
        )

        assertEquals(VERSION_COURANTE, db.version)
    }

    /**
     * Les cinq index du magasin sont aussi obligatoires que ses tables : Room
     * valide le schéma entier à l'ouverture, et une migration qui passe sans eux
     * ferait échouer le démarrage suivant.
     */
    @Test
    fun `le magasin arrive avec ses cinq index`() {
        creerBase(version = 13, empreinte = EMPREINTE_V13, ddl = DDL_V13, insertions = emptyList())

        val db = ouvrirEtMigrer()

        val index = buildList {
            db.query("SELECT `name` FROM `sqlite_master` WHERE `type` = 'index'").use { curseur ->
                while (curseur.moveToNext()) add(curseur.getString(0))
            }
        }
        listOf(
            "index_fournisseurs_categorie",
            "index_articles_fournisseurId",
            "index_articles_reference",
            "index_stocks_articleId_lieu",
            "index_stocks_articleId",
        ).forEach { attendu ->
            assertTrue("$attendu attendu, trouvé $index", index.contains(attendu))
        }
    }

    /**
     * Les paliers dégressifs arrivent : une table, un index, rien d'autre.
     *
     * Le catalogue déjà tarifé ne doit pas bouger — un palier n'est pas une
     * remise rétroactive, et une prestation sans palier reste au plein tarif.
     */
    @Test
    fun `une base version 14 recoit les paliers sans retarifer le catalogue`() {
        creerBase(
            version = 14,
            empreinte = EMPREINTE_V14,
            ddl = DDL_V14,
            insertions = listOf(
                "INSERT INTO `prestations` (`id`, `designation`, `categorie`, " +
                    "`prixUnitaire`, `unite`, `parUnite`, `rang`, `modifieLe`) " +
                    "VALUES ('p-1', 'Maintenance split', 'MAINTENANCE', 100.0, 'u', 1, 1, 14)",
            ),
        )

        val db = ouvrirEtMigrer()

        db.query("SELECT `designation`, `prixUnitaire` FROM `prestations`").use { curseur ->
            assertTrue("le catalogue est intact", curseur.moveToFirst())
            assertEquals("Maintenance split", curseur.getString(0))
            assertEquals(100.0, curseur.getDouble(1), 0.001)
        }

        db.query("SELECT COUNT(*) FROM `paliers_prestation`").use { curseur ->
            assertTrue("la ligne attendue a disparu de la table", curseur.moveToFirst())
            assertEquals("aucune dégression n'est inventée", 0, curseur.getInt(0))
        }

        val index = buildList {
            db.query("SELECT `name` FROM `sqlite_master` WHERE `type` = 'index'").use { curseur ->
                while (curseur.moveToNext()) add(curseur.getString(0))
            }
        }
        assertTrue(
            "index_paliers_prestation_prestationId attendu, trouvé $index",
            index.contains("index_paliers_prestation_prestationId"),
        )

        assertEquals(VERSION_COURANTE, db.version)
    }

    /**
     * Ce qu'une intervention coûte : trois colonnes, et rien qui bouge.
     *
     * Le point du test est le **défaut à zéro** de `coutHoraireInterne`. Zéro
     * veut dire « non renseigné » et non « une heure ne coûte rien » : une
     * valeur inventée ici donnerait une marge fausse, et une marge fausse se
     * paie sur la tarification de l'année suivante.
     */
    @Test
    fun `une base version 15 recoit les couts sans en inventer`() {
        creerBase(
            version = 15,
            empreinte = EMPREINTE_V15,
            ddl = DDL_V15,
            insertions = listOf(
                "INSERT INTO `pieces_posees` (`id`, `interventionId`, `designation`, " +
                    "`reference`, `quantite`, `prixUnitaire`, `modifieLe`) " +
                    "VALUES ('pp-1', 'int-1', 'Détendeur', 'DET-42', 1.0, 90.0, 15)",
                "INSERT INTO `mouvements_fluide` (`id`, `interventionId`, `equipementId`, " +
                    "`fluide`, `sens`, `masseKg`, `le`, `modifieLe`) " +
                    "VALUES ('mf-1', 'int-1', NULL, 'R449A', 'AJOUT', 1.5, 15, 15)",
                // La ligne unique des réglages est posée par `MIGRATION_6_7` ;
                // une base fabriquée directement en version 15 n'en a pas, et
                // interroger une table vide ne dit rien de la colonne ajoutée.
                "INSERT INTO `parametres` (`id`, `technicien`, `attestation`, `themeSombre`, " +
                    "`modeGants`, `chronoAuto`, `tauxHoraire`, `tauxTva`, `assujettiTva`, " +
                    "`entreprise`, `entrepriseAdresse`, `entrepriseTelephone`, " +
                    "`entrepriseEmail`, `entrepriseSiret`, `logoFichier`, `adresseDepart`, " +
                    "`modeDeplacement`, `prixKm`, `prixHeureTrajet`, `minimumDeplacement`, " +
                    "`refacturerPeages`, `delaiPaiementJours`, `tauxPenalitesRetard`, " +
                    "`derniereSauvegardeLe`, `modifieLe`) " +
                    "VALUES (1, 'Anthony Ouvrard', '', 1, 0, 0, 68.0, 20.0, 1, '', '', '', " +
                    "'', '', NULL, '', 'KM_ET_HEURE', 0.45, 35.0, 25.0, 1, 30, 0.0, NULL, 15)",
            ),
        )

        val db = ouvrirEtMigrer()

        db.query("SELECT `prixUnitaire`, `prixAchat` FROM `pieces_posees`").use { curseur ->
            assertTrue("la pièce déjà posée est intacte", curseur.moveToFirst())
            assertEquals(90.0, curseur.getDouble(0), 0.001)
            assertEquals(
                "le prix d'achat n'est pas déduit du prix de vente",
                0.0,
                curseur.getDouble(1),
                0.001,
            )
        }

        db.query("SELECT `masseKg`, `prixAchatKg` FROM `mouvements_fluide`").use { curseur ->
            assertTrue("le mouvement déjà consigné est intact", curseur.moveToFirst())
            assertEquals(1.5, curseur.getDouble(0), 0.001)
            assertEquals(
                "le prix du kilo n'est pas deviné",
                0.0,
                curseur.getDouble(1),
                0.001,
            )
        }

        db.query("SELECT `coutHoraireInterne`, `tauxHoraire` FROM `parametres`").use { curseur ->
            assertTrue("les réglages déjà saisis survivent", curseur.moveToFirst())
            assertEquals(
                "zéro veut dire « non renseigné », pas « une heure est gratuite »",
                0.0,
                curseur.getDouble(0),
                0.001,
            )
            assertEquals(
                "et le taux facturé n'a pas bougé : les deux sont bien distincts",
                68.0,
                curseur.getDouble(1),
                0.001,
            )
        }

        assertEquals(VERSION_COURANTE, db.version)
    }

    /**
     * Une base garnie reçoit le plan de maintenance préventive sans que rien de
     * ce qu'elle portait ne bouge, et les quatre tables arrivent **vides** : des
     * gammes livrées d'office auraient fait cocher des points que personne n'a
     * relus, exactement comme un tarif inventé part chez un vrai client.
     */
    @Test
    fun `une base version 17 recoit le plan de maintenance, vide`() {
        creerBase(
            version = 17,
            empreinte = EMPREINTE_V17,
            ddl = DDL_V17,
            insertions = listOf(
                "INSERT INTO `clients` (`id`, `nom`, `ville`, `adresse`, `telephone`, " +
                    "`parentId`, `modifieLe`) " +
                    "VALUES ('c-1', 'Carrefour Market', 'Rouen', '', '', NULL, 17)",
                "INSERT INTO `equipements` (`id`, `clientId`, `nom`, `parentId`, `marque`, " +
                    "`modele`, `numeroSerie`, `fluide`, `chargeKg`, `misEnServiceLe`, " +
                    "`dernierControleLe`, `modifieLe`) " +
                    "VALUES ('e-1', 'c-1', 'Centrale négatif', NULL, '', '', '', 'R-449A', " +
                    "42.0, '2019-05-02', '2026-01-15', 17)",
            ),
        )

        val db = ouvrirEtMigrer()

        // Ce qui était là n'a pas bougé.
        db.query("SELECT `nom`, `fluide`, `dernierControleLe` FROM `equipements`").use { curseur ->
            assertTrue("la machine est intacte", curseur.moveToFirst())
            assertEquals("Centrale négatif", curseur.getString(0))
            assertEquals("R-449A", curseur.getString(1))
            assertEquals("2026-01-15", curseur.getString(2))
        }

        // Les quatre tables du plan existent, et sont vides.
        listOf("gammes", "points_gamme", "affectations_gamme", "releves_gamme").forEach { table ->
            db.query("SELECT COUNT(*) FROM `$table`").use { curseur ->
                assertTrue("la table $table doit exister", curseur.moveToFirst())
                assertEquals("la table $table arrive vide", 0, curseur.getInt(0))
            }
        }

        assertEquals(VERSION_COURANTE, db.version)
    }

    /**
     * La zone arrive **vide sur tout parc déjà saisi**, et c'est ce qui rend la
     * migration juste sans toucher une ligne.
     *
     * Vide veut dire « non rangée » et non « zone sans nom » : une machine
     * d'avant la migration n'est dans aucune zone, et c'est l'écran qui la range
     * sous « Sans zone » plutôt que de la perdre. Un défaut inventé — « Site »,
     * « Général » — aurait fait croire à un rangement que personne n'a fait, et
     * se serait répandu dans chaque sauvegarde.
     */
    @Test
    fun `une base version 18 recoit la zone, vide sur tout son parc`() {
        creerBase(
            version = 18,
            empreinte = EMPREINTE_V18,
            ddl = DDL_V18,
            insertions = listOf(
                "INSERT INTO `clients` (`id`, `nom`, `ville`, `adresse`, `telephone`, " +
                    "`parentId`, `modifieLe`) " +
                    "VALUES ('c-1', 'Carrefour Market', 'Rouen', '', '', NULL, 18)",
                "INSERT INTO `equipements` (`id`, `clientId`, `nom`, `parentId`, `marque`, " +
                    "`modele`, `numeroSerie`, `fluide`, `chargeKg`, `misEnServiceLe`, " +
                    "`dernierControleLe`, `modifieLe`) " +
                    "VALUES ('e-1', 'c-1', 'Centrale négatif', NULL, 'Bitzer', '4FES-3Y', " +
                    "'4821007', 'R-449A', 42.0, '2019-05-02', '2026-01-15', 18)",
                // Une unité intérieure : elle reçoit la colonne comme son groupe.
                "INSERT INTO `equipements` (`id`, `clientId`, `nom`, `parentId`, `marque`, " +
                    "`modele`, `numeroSerie`, `fluide`, `chargeKg`, `misEnServiceLe`, " +
                    "`dernierControleLe`, `modifieLe`) " +
                    "VALUES ('u-1', 'c-1', 'Salon', 'e-1', '', '', '', '', NULL, NULL, NULL, 18)",
            ),
        )

        val db = ouvrirEtMigrer()

        db.query("SELECT `nom`, `zone`, `numeroSerie` FROM `equipements` ORDER BY `nom`")
            .use { curseur ->
                assertTrue(curseur.moveToFirst())
                assertEquals("Centrale négatif", curseur.getString(0))
                assertEquals("la zone arrive vide", "", curseur.getString(1))
                assertEquals("et la plaque n'a pas bougé", "4821007", curseur.getString(2))
                assertTrue("l'unité est là aussi", curseur.moveToNext())
                assertEquals("Salon", curseur.getString(0))
                assertEquals("", curseur.getString(1))
            }

        // Et elle s'écrit : c'est une colonne ordinaire, pas un champ figé.
        db.execSQL("UPDATE `equipements` SET `zone` = 'Toiture' WHERE `id` = 'e-1'")
        db.query("SELECT `zone` FROM `equipements` WHERE `id` = 'e-1'").use { curseur ->
            assertTrue(curseur.moveToFirst())
            assertEquals("Toiture", curseur.getString(0))
        }

        assertEquals(VERSION_COURANTE, db.version)
    }

    /**
     * Le catalogue d'accessoires : la première migration du projet qui
     * n'apporte **que des lignes**, aucune colonne et aucune table.
     *
     * Trois propriétés comptent, et aucune ne se lit dans le SQL.
     *
     * Les lignes arrivent **sans prix, sans référence et sans fournisseur** :
     * c'est tout l'objet de ce catalogue, un prix de distributeur n'étant pas
     * une donnée publique, et un chiffre qui se serait glissé là partirait sur
     * un devis chez un vrai client. Même contrôle que pour les prestations de
     * [MIGRATION_7_8], et par la même somme — un prix inventé sur une seule des
     * trente-huit lignes la ferait sortir de zéro.
     *
     * L'insertion est **rejouable** : `INSERT OR IGNORE` sur des identifiants
     * stables laisse en place un prix que le technicien aurait déjà posé. Sans
     * cela, la migration effacerait exactement ce qu'elle sert à recevoir.
     *
     * Et un article **saisi à la main survit** : la migration ne touche qu'aux
     * lignes qu'elle apporte.
     */
    @Test
    fun `une base version 19 recoit le catalogue d'accessoires, sans aucun prix`() {
        creerBase(
            version = 19,
            empreinte = EMPREINTE_V19,
            ddl = DDL_V19,
            insertions = listOf(
                "INSERT INTO `articles` (`id`, `reference`, `designation`, `fournisseurId`, " +
                    "`fournisseurNom`, `prixAchat`, `prixVente`, `unite`, `modifieLe`) " +
                    "VALUES ('a-1', 'REF-77', 'Détendeur TUB', NULL, 'CGF', 48.5, 92.0, 'u', 19)",
            ),
        )

        val db = ouvrirEtMigrer()

        // Les deux fournisseurs nommés, avec l'adresse de leur catalogue : c'est
        // le lien qui porte le prix du jour, là où une copie serait fausse au
        // premier changement de tarif.
        db.query("SELECT `nom`, `siteCatalogue`, `categorie` FROM `fournisseurs` ORDER BY `nom`")
            .use { curseur ->
                assertTrue("la ligne attendue a disparu de la table", curseur.moveToFirst())
                assertEquals("GFF", curseur.getString(0))
                assertEquals("https://www.gff.fr", curseur.getString(1))
                assertEquals("MATERIEL", curseur.getString(2))
                assertTrue(curseur.moveToNext())
                assertEquals("Richardson", curseur.getString(0))
                assertEquals("https://www.richardson.fr", curseur.getString(1))
            }

        // Les trente-huit accessoires, et pas un centime.
        db.query(
            "SELECT COUNT(*), SUM(`prixAchat`), SUM(`prixVente`), SUM(LENGTH(`reference`)), " +
                "SUM(LENGTH(`fournisseurNom`)), COUNT(`fournisseurId`) " +
                "FROM `articles` WHERE `id` LIKE 'acc-%'",
        ).use { curseur ->
            assertTrue("la ligne attendue a disparu de la table", curseur.moveToFirst())
            assertEquals(38, curseur.getInt(0))
            assertEquals("aucun prix d'achat inventé", 0.0, curseur.getDouble(1), 0.001)
            assertEquals("aucun prix de vente inventé", 0.0, curseur.getDouble(2), 0.001)
            assertEquals("aucune référence inventée", 0, curseur.getInt(3))
            assertEquals("aucun fournisseur inventé", 0, curseur.getInt(4))
            assertEquals("ni par son lien", 0, curseur.getInt(5))
        }

        // Les familles que le métier demandait, chacune dans sa désignation.
        listOf("Goulotte clim", "Cuivre frigorifique", "Pompe de relevage", "Support groupe")
            .forEach { famille ->
                db.query(
                    "SELECT COUNT(*) FROM `articles` WHERE `designation` LIKE '$famille%'",
                ).use { curseur ->
                    assertTrue(curseur.moveToFirst())
                    assertTrue("la famille « $famille » manque", curseur.getInt(0) > 0)
                }
            }

        // L'article saisi à la main n'a pas bougé.
        db.query("SELECT `prixAchat`, `fournisseurNom` FROM `articles` WHERE `id` = 'a-1'")
            .use { curseur ->
                assertTrue("l'article saisi a disparu", curseur.moveToFirst())
                assertEquals(48.5, curseur.getDouble(0), 0.001)
                assertEquals("CGF", curseur.getString(1))
            }

        // Rejouable : un prix posé par le technicien survit à un second passage.
        db.execSQL("UPDATE `articles` SET `prixAchat` = 12.4 WHERE `id` = 'acc-01'")
        db.execSQL(SQL_FOURNISSEURS_ACCESSOIRES)
        db.execSQL(SQL_ACCESSOIRES_INITIAUX)
        db.query(
            "SELECT COUNT(*), SUM(`prixAchat`) FROM `articles` WHERE `id` LIKE 'acc-%'",
        ).use { curseur ->
            assertTrue(curseur.moveToFirst())
            assertEquals("aucun doublon", 38, curseur.getInt(0))
            assertEquals("le prix posé n'a pas été effacé", 12.4, curseur.getDouble(1), 0.001)
        }

        assertEquals(VERSION_COURANTE, db.version)
    }

    /**
     * Le détecteur de fuite fixe : une colonne, le même cas exact que la zone.
     *
     * Le défaut doit dire **sans détecteur** sur tout un parc déjà saisi : le
     * défaut inverse ferait reculer d'un an, d'un seul coup, toutes ses
     * échéances d'étanchéité. La base part de la version 20, dont le schéma est
     * celui de 19 — [MIGRATION_19_20] n'apporte que des lignes —, d'où [DDL_V19]
     * et une empreinte de 20 égale à celle de 19.
     */
    @Test
    fun `une base version 20 recoit le detecteur de fuite, absent de tout son parc`() {
        creerBase(
            version = 20,
            empreinte = EMPREINTE_V20,
            ddl = DDL_V19,
            insertions = listOf(
                "INSERT INTO `equipements` (`id`, `clientId`, `nom`, `parentId`, `marque`, " +
                    "`modele`, `numeroSerie`, `fluide`, `chargeKg`, `misEnServiceLe`, " +
                    "`dernierControleLe`, `zone`, `modifieLe`) " +
                    "VALUES ('e-1', 'c-1', 'Centrale négatif', NULL, 'Bitzer', '4FES-3Y', " +
                    "'4821007', 'R-449A', 42.0, '2019-05-02', '2026-01-15', 'Toiture', 20)",
            ),
        )

        val db = ouvrirEtMigrer()

        db.query("SELECT `detecteurFuite`, `zone`, `dernierControleLe` FROM `equipements`")
            .use { curseur ->
                assertTrue("la ligne attendue a disparu de la table", curseur.moveToFirst())
                assertEquals("sans détecteur tant que personne ne l'a dit", 0, curseur.getInt(0))
                assertEquals("et la zone n'a pas bougé", "Toiture", curseur.getString(1))
                assertEquals("ni le dernier contrôle", "2026-01-15", curseur.getString(2))
            }

        // Et elle s'écrit : c'est une colonne ordinaire.
        db.execSQL("UPDATE `equipements` SET `detecteurFuite` = 1 WHERE `id` = 'e-1'")
        db.query("SELECT `detecteurFuite` FROM `equipements`").use { curseur ->
            assertTrue(curseur.moveToFirst())
            assertEquals(1, curseur.getInt(0))
        }

        assertEquals(VERSION_COURANTE, db.version)
    }

    /**
     * L'avoir : quatre colonnes et un index sur `factures`.
     *
     * Toute ligne déjà en base doit ressortir **facture** et ne corriger rien :
     * il n'existait que des factures, et une nature vide ferait refuser la ligne
     * à la relecture. L'index du lien d'origine est vérifié comme les autres —
     * Room refuse d'ouvrir une base dont un index manque.
     */
    @Test
    fun `une base version 21 recoit l'avoir, et ses factures restent des factures`() {
        creerBase(
            version = 21,
            empreinte = EMPREINTE_V21,
            ddl = DDL_V21,
            insertions = listOf(
                "INSERT INTO `factures` (`id`, `numero`, `clientId`, `clientNom`, " +
                    "`clientAdresse`, `interventionId`, `devisId`, `equipementNom`, `objet`, " +
                    "`statut`, `tauxTva`, `tvaOfferte`, `assujettiTva`, `emiseLe`, " +
                    "`echeanceLe`, `tauxPenalites`, `payeeLe`, `relanceeLe`, `modifieLe`) " +
                    "VALUES ('f-1', 'FAC-2026-0007', NULL, 'Boucherie Morel', " +
                    "'3 rue Garibaldi, Lyon', NULL, NULL, '', 'Dépannage', 'EMISE', 20.0, 0, 1, " +
                    "'2026-03-02', '2026-04-01', 0.0, NULL, NULL, 21)",
            ),
        )

        val db = ouvrirEtMigrer()

        db.query(
            "SELECT `numero`, `nature`, `factureOrigineId`, `factureOrigineNumero`, " +
                "`factureOrigineEmiseLe` FROM `factures`",
        ).use { curseur ->
            assertTrue("la ligne attendue a disparu de la table", curseur.moveToFirst())
            assertEquals("FAC-2026-0007", curseur.getString(0))
            assertEquals("il n'existait que des factures", "FACTURE", curseur.getString(1))
            assertTrue("elle ne corrige aucune facture", curseur.isNull(2))
            assertEquals("", curseur.getString(3))
            assertTrue(curseur.isNull(4))
        }

        val index = buildList {
            db.query("SELECT `name` FROM `sqlite_master` WHERE `type` = 'index'").use { curseur ->
                while (curseur.moveToNext()) add(curseur.getString(0))
            }
        }
        assertTrue("l'index du lien d'origine est posé", "index_factures_factureOrigineId" in index)

        assertEquals(VERSION_COURANTE, db.version)
    }

    /**
     * Le chiffrage HT ou TTC arrive **sans rien changer** à une base en service :
     * le coût d'achat suit le régime — elle était assujettie, elle reste au coût
     * HT —, et les trois cases sont décochées, si bien que les devis se saisissent
     * et s'affichent comme la veille.
     */
    @Test
    fun `une base version 22 recoit le chiffrage TTC sans rien changer`() {
        creerBase(
            version = 22,
            empreinte = EMPREINTE_V22,
            ddl = DDL_V22,
            insertions = listOf(
                "INSERT INTO `parametres` (`id`, `technicien`, `attestation`, `themeSombre`, " +
                    "`modeGants`, `chronoAuto`, `tauxHoraire`, `coutHoraireInterne`, `tauxTva`, " +
                    "`assujettiTva`, `entreprise`, `entrepriseAdresse`, `entrepriseTelephone`, " +
                    "`entrepriseEmail`, `entrepriseSiret`, `logoFichier`, `adresseDepart`, " +
                    "`modeDeplacement`, `prixKm`, `prixHeureTrajet`, `minimumDeplacement`, " +
                    "`refacturerPeages`, `delaiPaiementJours`, `tauxPenalitesRetard`, " +
                    "`derniereSauvegardeLe`, `modifieLe`, `coefficientMateriel`) VALUES " +
                    "(1, 'Karim', '', 1, 0, 0, 55.0, 0.0, 20.0, 1, '', '', '', '', '', NULL, '', " +
                    "'KM', 0.0, 0.0, 0.0, 1, 30, 0.0, NULL, 22, 1.4)",
            ),
        )

        val db = ouvrirEtMigrer()

        db.query(
            "SELECT `technicien`, `coefficientMateriel`, `coutAchat`, `saisieTtc`, " +
                "`ttcParLigne`, `sousTotaux` FROM `parametres`",
        ).use { curseur ->
            assertTrue("la ligne des réglages a disparu", curseur.moveToFirst())
            assertEquals("Karim", curseur.getString(0))
            assertEquals(1.4, curseur.getDouble(1), 0.0)
            assertEquals("le coût suit le régime", "SELON_REGIME", curseur.getString(2))
            assertEquals(0, curseur.getInt(3))
            assertEquals(0, curseur.getInt(4))
            assertEquals(0, curseur.getInt(5))
        }

        assertEquals(VERSION_COURANTE, db.version)
    }

    /**
     * Les mesures enregistrées arrivent dans **une table vide**, sans toucher aux
     * tournées : il n'y avait pas de mesures gardées. La table accepte ensuite une
     * mesure sans lieu ni météo — tous ces champs sont nullables, parce qu'une
     * mesure prise sans réseau doit s'écrire quand même.
     */
    @Test
    fun `une base version 23 recoit la table des mesures sans rien perdre`() {
        creerBase(
            version = 23,
            empreinte = EMPREINTE_V23,
            ddl = DDL_V23,
            insertions = listOf(
                "INSERT INTO `interventions` (`id`, `date`, `heure`, `client`, `ville`, `typeId`, " +
                    "`typeLibelle`, `clientId`, `clientFactureId`, `clientFactureNom`, `equipementId`, " +
                    "`equipementNom`, `statut`, `notes`, `urgente`, `dureeMin`, `technicienId`, " +
                    "`technicienNom`, `numero`, `signatureFichier`, `signeeLe`, `modifieLe`, " +
                    "`arriveeLe`, `demarreLe`, `cumuleS`) VALUES ('i-1', '2026-12-18', '09:00', " +
                    "'Boulangerie Péan', 'Lyon', NULL, 'Dépannage', NULL, NULL, '', NULL, '', " +
                    "'PLANIFIEE', '', 0, 60, NULL, '', '', NULL, NULL, 23, NULL, NULL, 0)",
            ),
        )

        val db = ouvrirEtMigrer()

        db.query("SELECT `client` FROM `interventions`").use {
            assertTrue("l'intervention a disparu", it.moveToFirst())
            assertEquals("Boulangerie Péan", it.getString(0))
        }
        db.query("SELECT * FROM `mesures_enregistrees`").use { assertEquals(0, it.count) }
        db.execSQL(
            "INSERT INTO `mesures_enregistrees` (`id`, `prisLe`, `fluide`, `mode`, `application`, " +
                "`detendeur`, `saisiesManuelles`, `interventionLibelle`, `equipementNom`, `clientNom`, " +
                "`notes`, `lieu`, `origineLieu`, `meteoSymbole`, `meteoSource`, `serie`, `modifieLe`) " +
                "VALUES ('m-1', 1, 'R32', 'Froid', '', '', '', '', '', '', '', '', 'AUCUN', '', '', '', 1)",
        )
        db.query("SELECT `bpBar`, `meteoTemperatureC` FROM `mesures_enregistrees`").use {
            assertTrue(it.moveToFirst())
            assertTrue("une pression non mesurée reste nulle", it.isNull(0))
            assertTrue("une météo absente reste nulle", it.isNull(1))
        }
        val index = mutableListOf<String>()
        db.query("SELECT name FROM sqlite_master WHERE type = 'index' AND tbl_name = 'mesures_enregistrees'").use {
            while (it.moveToNext()) index += it.getString(0)
        }
        assertTrue("index_mesures_enregistrees_prisLe" in index)

        assertEquals(VERSION_COURANTE, db.version)
    }

    /**
     * **L'index unique des affectations est une règle, pas une optimisation** :
     * deux affectations de la même gamme à la même machine donneraient deux
     * échéances contradictoires sans que rien ne dise laquelle est bonne. Le test
     * vérifie que la base le refuse — c'est tout l'intérêt de le porter là plutôt
     * que de compter sur le dépôt pour y penser.
     */
    @Test
    fun `la base refuse deux affectations de la meme gamme a la meme machine`() {
        creerBase(version = 17, empreinte = EMPREINTE_V17, ddl = DDL_V17, insertions = emptyList())

        val db = ouvrirEtMigrer()
        db.execSQL(
            "INSERT INTO `gammes` (`id`, `libelle`, `periodicite`, `rang`, `modifieLe`) " +
                "VALUES ('g-1', 'Visite mensuelle', 'MENSUEL', 0, 18)",
        )
        db.execSQL(
            "INSERT INTO `affectations_gamme` (`id`, `equipementId`, `gammeId`, `depuisLe`, " +
                "`modifieLe`) VALUES ('a-1', 'e-1', 'g-1', '2026-06-01', 18)",
        )

        val refus = runCatching {
            db.execSQL(
                "INSERT INTO `affectations_gamme` (`id`, `equipementId`, `gammeId`, " +
                    "`depuisLe`, `modifieLe`) " +
                    "VALUES ('a-2', 'e-1', 'g-1', '2026-07-01', 18)",
            )
        }

        assertTrue("la base doit refuser le doublon", refus.isFailure)
        db.query("SELECT COUNT(*) FROM `affectations_gamme`").use { curseur ->
            curseur.moveToFirst()
            assertEquals(1, curseur.getInt(0))
        }
    }

    @Test
    fun `une base version 16 recoit le cout du materiel sans l'inventer`() {
        creerBase(
            version = 16,
            empreinte = EMPREINTE_V16,
            ddl = DDL_V16,
            insertions = listOf(
                "INSERT INTO `devis` (`id`, `numero`, `clientId`, `clientNom`, `equipementId`, " +
                    "`equipementNom`, `objet`, `statut`, `tauxTva`, `tvaOfferte`, " +
                    "`assujettiTva`, `creeLe`, `valableJusquau`, `modifieLe`) " +
                    "VALUES ('d-1', 'DEV-2603-007', NULL, 'Boucherie Morel', NULL, '', " +
                    "'Pose clim', 'ACCEPTE', 20.0, 0, 1, '2026-03-12', '2026-04-12', 16)",
                "INSERT INTO `lignes_devis` (`id`, `devisId`, `designation`, `quantite`, " +
                    "`unite`, `prixUnitaire`, `offerte`, `deplacement`, `rang`) " +
                    "VALUES ('ld-1', 'd-1', 'Split mural 3,5 kW', 1.0, 'u', 890.0, 0, 0, 0)",
                "INSERT INTO `factures` (`id`, `numero`, `clientId`, `clientNom`, " +
                    "`clientAdresse`, `devisId`, `interventionId`, `equipementNom`, `objet`, " +
                    "`statut`, `tauxTva`, `tvaOfferte`, `assujettiTva`, `tauxPenalites`, " +
                    "`emiseLe`, `echeanceLe`, `payeeLe`, `relanceeLe`, `modifieLe`) " +
                    "VALUES ('f-1', 'FAC-2026-0001', NULL, 'Boucherie Morel', '', NULL, NULL, " +
                    "'', 'Pose clim', 'EMISE', 20.0, 0, 1, 0.0, '2026-03-12', '2026-04-11', " +
                    "NULL, NULL, 16)",
                "INSERT INTO `lignes_facture` (`id`, `factureId`, `designation`, `quantite`, " +
                    "`unite`, `prixUnitaire`, `offerte`, `rang`) " +
                    "VALUES ('lf-1', 'f-1', 'Split mural 3,5 kW', 1.0, 'u', 890.0, 0, 0)",
                // La ligne unique des réglages : même raison qu'en version 15,
                // interroger une table vide ne dirait rien de la colonne ajoutée.
                "INSERT INTO `parametres` (`id`, `technicien`, `attestation`, `themeSombre`, " +
                    "`modeGants`, `chronoAuto`, `tauxHoraire`, `coutHoraireInterne`, " +
                    "`tauxTva`, `assujettiTva`, `entreprise`, `entrepriseAdresse`, " +
                    "`entrepriseTelephone`, `entrepriseEmail`, `entrepriseSiret`, " +
                    "`logoFichier`, `adresseDepart`, `modeDeplacement`, `prixKm`, " +
                    "`prixHeureTrajet`, `minimumDeplacement`, `refacturerPeages`, " +
                    "`delaiPaiementJours`, `tauxPenalitesRetard`, `derniereSauvegardeLe`, " +
                    "`modifieLe`) " +
                    "VALUES (1, 'Anthony Ouvrard', '', 1, 0, 0, 68.0, 42.0, 20.0, 1, '', '', " +
                    "'', '', '', NULL, '', 'KM_ET_HEURE', 0.45, 35.0, 25.0, 1, 30, 0.0, " +
                    "NULL, 16)",
            ),
        )

        val db = ouvrirEtMigrer()

        db.query("SELECT `prixUnitaire`, `prixAchat` FROM `lignes_devis`").use { curseur ->
            assertTrue("la ligne déjà chiffrée est intacte", curseur.moveToFirst())
            assertEquals(890.0, curseur.getDouble(0), 0.001)
            assertEquals(
                "le coût n'est pas déduit du prix de vente",
                0.0,
                curseur.getDouble(1),
                0.001,
            )
        }

        db.query("SELECT `prixUnitaire`, `prixAchat` FROM `lignes_facture`").use { curseur ->
            assertTrue("la facture émise ne bouge pas", curseur.moveToFirst())
            assertEquals(890.0, curseur.getDouble(0), 0.001)
            assertEquals(0.0, curseur.getDouble(1), 0.001)
        }

        db.query(
            "SELECT `coefficientMateriel`, `coutHoraireInterne` FROM `parametres`",
        ).use { curseur ->
            assertTrue("les réglages déjà saisis survivent", curseur.moveToFirst())
            assertEquals(
                "zéro veut dire « non réglé », et non un coefficient qui viderait les prix",
                0.0,
                curseur.getDouble(0),
                0.001,
            )
            assertEquals(
                "et le coût horaire n'a pas bougé",
                42.0,
                curseur.getDouble(1),
                0.001,
            )
        }

        assertEquals(VERSION_COURANTE, db.version)
    }

    private companion object {

        const val VERSION_COURANTE = 24

        /** Empreintes et DDL repris mot pour mot des schémas exportés dans `app/schemas`. */
        const val EMPREINTE_V1 = "576bb93c8e6bdad21224e8d0898547f0"
        const val EMPREINTE_V2 = "fdbe212c83828e74d0d0625614cce133"
        const val EMPREINTE_V3 = "5b3449dffc8764d2688a1d5b0190a516"
        const val EMPREINTE_V4 = "670f8966c393d071075ec34e7240726e"
        const val EMPREINTE_V5 = "2fea87f26cb4e3f690878aad5160618d"
        const val EMPREINTE_V6 = "3693966e2dd927510a3eecb627dbd8e6"
        const val EMPREINTE_V7 = "c820db45f9ff53441090ae6e040433ab"
        const val EMPREINTE_V8 = "d5ba8b1487006ccbef5d9ba7bba67b7e"
        const val EMPREINTE_V9 = "b9b8a5d35a6d5f46228c61353b2672ad"
        const val EMPREINTE_V11 = "fe91b6c64be5730b0e912ecbbe862394"
        const val EMPREINTE_V10 = "bb84c57ef7d49d249f5f6f978b9a0162"
        const val EMPREINTE_V12 = "23ecfb4c23ccb44fb9fc68c9d2d193b2"
        const val EMPREINTE_V13 = "5867beeef8a4e189af18e6bffbf06967"
        const val EMPREINTE_V14 = "fecaf2c039549abea1bc82f1ea7dccda"
        const val EMPREINTE_V15 = "370fe6ae1c3555a4ec2f9c7dc26648e5"
        const val EMPREINTE_V16 = "19630fec853f48d148ecf629541758a7"
        const val EMPREINTE_V17 = "36df508fe18dfeb62da2c1a94f045077"
        const val EMPREINTE_V18 = "4ce04138baa0905f5306426d07e668f8"
        const val EMPREINTE_V19 = "1dd6c62b4554aa34a9832d61ce4463db"
        // La même que 19 : MIGRATION_19_20 n'apporte que des lignes.
        const val EMPREINTE_V20 = "1dd6c62b4554aa34a9832d61ce4463db"
        const val EMPREINTE_V21 = "a4292aa74a81e3ecacf8a64a627d3688"
        const val EMPREINTE_V22 = "f0e90831f7a04b55dd0a6ea97f77c146"
        const val EMPREINTE_V23 = "467abe9729fc8995c059185b261f19dc"

        const val DDL_INTERVENTIONS_V1 =
            "CREATE TABLE IF NOT EXISTS `interventions` (`id` TEXT NOT NULL, `date` TEXT NOT NULL, " +
                "`heure` TEXT NOT NULL, `client` TEXT NOT NULL, `ville` TEXT NOT NULL, " +
                "`typePanne` TEXT NOT NULL, `modifieLe` INTEGER NOT NULL, PRIMARY KEY(`id`))"

        const val DDL_INTERVENTIONS_V2 =
            "CREATE TABLE IF NOT EXISTS `interventions` (`id` TEXT NOT NULL, `date` TEXT NOT NULL, " +
                "`heure` TEXT NOT NULL, `client` TEXT NOT NULL, `ville` TEXT NOT NULL, " +
                "`typePanne` TEXT NOT NULL, `statut` TEXT NOT NULL, `notes` TEXT NOT NULL, " +
                "`modifieLe` INTEGER NOT NULL, PRIMARY KEY(`id`))"

        const val DDL_INTERVENTIONS_V3 =
            "CREATE TABLE IF NOT EXISTS `interventions` (`id` TEXT NOT NULL, `date` TEXT NOT NULL, " +
                "`heure` TEXT NOT NULL, `client` TEXT NOT NULL, `ville` TEXT NOT NULL, " +
                "`typePanne` TEXT NOT NULL, `clientId` TEXT, `statut` TEXT NOT NULL, " +
                "`notes` TEXT NOT NULL, `modifieLe` INTEGER NOT NULL, PRIMARY KEY(`id`))"

        const val DDL_CLIENTS_V3 =
            "CREATE TABLE IF NOT EXISTS `clients` (`id` TEXT NOT NULL, `nom` TEXT NOT NULL, " +
                "`ville` TEXT NOT NULL, `modifieLe` INTEGER NOT NULL, PRIMARY KEY(`id`))"

        const val DDL_INTERVENTIONS_V4 = DDL_INTERVENTIONS_V3

        const val DDL_CLIENTS_V4 =
            "CREATE TABLE IF NOT EXISTS `clients` (`id` TEXT NOT NULL, `nom` TEXT NOT NULL, " +
                "`ville` TEXT NOT NULL, `adresse` TEXT NOT NULL, `telephone` TEXT NOT NULL, " +
                "`modifieLe` INTEGER NOT NULL, PRIMARY KEY(`id`))"

        const val DDL_INTERVENTIONS_V5 =
            "CREATE TABLE IF NOT EXISTS `interventions` (`id` TEXT NOT NULL, `date` TEXT NOT NULL, " +
                "`heure` TEXT NOT NULL, `client` TEXT NOT NULL, `ville` TEXT NOT NULL, " +
                "`typeId` TEXT, `typeLibelle` TEXT NOT NULL, `clientId` TEXT, " +
                "`statut` TEXT NOT NULL, `notes` TEXT NOT NULL, `modifieLe` INTEGER NOT NULL, " +
                "PRIMARY KEY(`id`))"

        const val DDL_CLIENTS_V5 = DDL_CLIENTS_V4

        const val DDL_TYPES_V5 =
            "CREATE TABLE IF NOT EXISTS `types_intervention` (`id` TEXT NOT NULL, " +
                "`libelle` TEXT NOT NULL, `modifieLe` INTEGER NOT NULL, PRIMARY KEY(`id`))"

        const val DDL_INTERVENTIONS_V6 =
            "CREATE TABLE IF NOT EXISTS `interventions` (`id` TEXT NOT NULL, `date` TEXT NOT NULL, " +
                "`heure` TEXT NOT NULL, `client` TEXT NOT NULL, `ville` TEXT NOT NULL, " +
                "`typeId` TEXT, `typeLibelle` TEXT NOT NULL, `clientId` TEXT, " +
                "`equipementId` TEXT, `equipementNom` TEXT NOT NULL, `statut` TEXT NOT NULL, " +
                "`notes` TEXT NOT NULL, `modifieLe` INTEGER NOT NULL, PRIMARY KEY(`id`))"

        const val DDL_CLIENTS_V6 = DDL_CLIENTS_V4

        const val DDL_TYPES_V6 = DDL_TYPES_V5

        const val DDL_EQUIPEMENTS_V6 =
            "CREATE TABLE IF NOT EXISTS `equipements` (`id` TEXT NOT NULL, " +
                "`clientId` TEXT NOT NULL, `nom` TEXT NOT NULL, `modifieLe` INTEGER NOT NULL, " +
                "PRIMARY KEY(`id`))"

        const val DDL_INDEX_EQUIPEMENTS_CLIENT =
            "CREATE INDEX IF NOT EXISTS `index_equipements_clientId` ON `equipements` (`clientId`)"

        /** `equipementId` y est encore `NOT NULL` : c'est ce que la migration relâche. */
        const val DDL_PHOTOS_V6 =
            "CREATE TABLE IF NOT EXISTS `photos` (`id` TEXT NOT NULL, " +
                "`equipementId` TEXT NOT NULL, `categorie` TEXT NOT NULL, " +
                "`fichier` TEXT NOT NULL, `priseLe` INTEGER NOT NULL, PRIMARY KEY(`id`))"

        const val DDL_INDEX_PHOTOS_EQUIPEMENT =
            "CREATE INDEX IF NOT EXISTS `index_photos_equipementId` ON `photos` (`equipementId`)"

        const val DDL_INDEX_DATE =
            "CREATE INDEX IF NOT EXISTS `index_interventions_date` ON `interventions` (`date`)"

        /**
         * Le schéma de la version 8 au complet, repris du schéma exporté.
         *
         * Comme pour la version 7 : la migration 8 → 9 ne touche qu'une partie de
         * ces tables, mais Room valide le schéma **entier** à l'ouverture.
         */
        val DDL_V8 = listOf(
            "CREATE TABLE IF NOT EXISTS `interventions` (`id` TEXT NOT NULL, `date` TEXT NOT " +
                "NULL, `heure` TEXT NOT NULL, `client` TEXT NOT NULL, `ville` TEXT NOT NULL, `typeId` " +
                "TEXT, `typeLibelle` TEXT NOT NULL, `clientId` TEXT, `equipementId` TEXT, " +
                "`equipementNom` TEXT NOT NULL, `statut` TEXT NOT NULL, `notes` TEXT NOT NULL, " +
                "`urgente` INTEGER NOT NULL, `dureeMin` INTEGER NOT NULL, `technicienId` TEXT, " +
                "`technicienNom` TEXT NOT NULL, `numero` TEXT NOT NULL, `signatureFichier` TEXT, " +
                "`signeeLe` INTEGER, `modifieLe` INTEGER NOT NULL, `arriveeLe` INTEGER, `demarreLe` " +
                "INTEGER, `cumuleS` INTEGER NOT NULL, PRIMARY KEY(`id`))",
            "CREATE INDEX IF NOT EXISTS `index_interventions_date` ON `interventions` (`date`)",
            "CREATE INDEX IF NOT EXISTS `index_interventions_technicienId` ON `interventions` " +
                "(`technicienId`)",
            "CREATE TABLE IF NOT EXISTS `clients` (`id` TEXT NOT NULL, `nom` TEXT NOT NULL, " +
                "`ville` TEXT NOT NULL, `adresse` TEXT NOT NULL, `telephone` TEXT NOT NULL, " +
                "`modifieLe` INTEGER NOT NULL, PRIMARY KEY(`id`))",
            "CREATE TABLE IF NOT EXISTS `types_intervention` (`id` TEXT NOT NULL, `libelle` TEXT " +
                "NOT NULL, `modifieLe` INTEGER NOT NULL, PRIMARY KEY(`id`))",
            "CREATE TABLE IF NOT EXISTS `equipements` (`id` TEXT NOT NULL, `clientId` TEXT NOT " +
                "NULL, `nom` TEXT NOT NULL, `marque` TEXT NOT NULL, `modele` TEXT NOT NULL, " +
                "`numeroSerie` TEXT NOT NULL, `fluide` TEXT NOT NULL, `chargeKg` REAL, " +
                "`misEnServiceLe` TEXT, `dernierControleLe` TEXT, `modifieLe` INTEGER NOT NULL, " +
                "PRIMARY KEY(`id`))",
            "CREATE INDEX IF NOT EXISTS `index_equipements_clientId` ON `equipements` " +
                "(`clientId`)",
            "CREATE TABLE IF NOT EXISTS `photos` (`id` TEXT NOT NULL, `equipementId` TEXT, " +
                "`interventionId` TEXT, `categorie` TEXT NOT NULL, `fichier` TEXT NOT NULL, `legende` " +
                "TEXT NOT NULL, `priseLe` INTEGER NOT NULL, PRIMARY KEY(`id`))",
            "CREATE INDEX IF NOT EXISTS `index_photos_equipementId` ON `photos` (`equipementId`)",
            "CREATE INDEX IF NOT EXISTS `index_photos_interventionId` ON `photos` " +
                "(`interventionId`)",
            "CREATE TABLE IF NOT EXISTS `releves` (`id` TEXT NOT NULL, `interventionId` TEXT NOT " +
                "NULL, `equipementId` TEXT, `bpBar` REAL, `hpBar` REAL, `surchauffeK` REAL, " +
                "`sousRefroidissementK` REAL, `releveLe` INTEGER NOT NULL, `modifieLe` INTEGER NOT " +
                "NULL, PRIMARY KEY(`id`))",
            "CREATE INDEX IF NOT EXISTS `index_releves_interventionId` ON `releves` " +
                "(`interventionId`)",
            "CREATE INDEX IF NOT EXISTS `index_releves_equipementId` ON `releves` " +
                "(`equipementId`)",
            "CREATE TABLE IF NOT EXISTS `mouvements_fluide` (`id` TEXT NOT NULL, `interventionId` " +
                "TEXT NOT NULL, `equipementId` TEXT, `fluide` TEXT NOT NULL, `sens` TEXT NOT NULL, " +
                "`masseKg` REAL NOT NULL, `le` INTEGER NOT NULL, `modifieLe` INTEGER NOT NULL, " +
                "PRIMARY KEY(`id`))",
            "CREATE INDEX IF NOT EXISTS `index_mouvements_fluide_interventionId` ON " +
                "`mouvements_fluide` (`interventionId`)",
            "CREATE INDEX IF NOT EXISTS `index_mouvements_fluide_equipementId` ON " +
                "`mouvements_fluide` (`equipementId`)",
            "CREATE TABLE IF NOT EXISTS `pieces_posees` (`id` TEXT NOT NULL, `interventionId` " +
                "TEXT NOT NULL, `designation` TEXT NOT NULL, `reference` TEXT NOT NULL, `quantite` " +
                "REAL NOT NULL, `prixUnitaire` REAL, `modifieLe` INTEGER NOT NULL, PRIMARY KEY(`id`))",
            "CREATE INDEX IF NOT EXISTS `index_pieces_posees_interventionId` ON `pieces_posees` " +
                "(`interventionId`)",
            "CREATE TABLE IF NOT EXISTS `devis` (`id` TEXT NOT NULL, `numero` TEXT NOT NULL, " +
                "`clientId` TEXT, `clientNom` TEXT NOT NULL, `equipementId` TEXT, `equipementNom` " +
                "TEXT NOT NULL, `objet` TEXT NOT NULL, `statut` TEXT NOT NULL, `tauxTva` REAL NOT " +
                "NULL, `creeLe` TEXT, `valableJusquau` TEXT, `modifieLe` INTEGER NOT NULL, PRIMARY " +
                "KEY(`id`))",
            "CREATE INDEX IF NOT EXISTS `index_devis_clientId` ON `devis` (`clientId`)",
            "CREATE INDEX IF NOT EXISTS `index_devis_equipementId` ON `devis` (`equipementId`)",
            "CREATE TABLE IF NOT EXISTS `lignes_devis` (`id` TEXT NOT NULL, `devisId` TEXT NOT " +
                "NULL, `designation` TEXT NOT NULL, `quantite` REAL NOT NULL, `unite` TEXT NOT NULL, " +
                "`prixUnitaire` REAL NOT NULL, `rang` INTEGER NOT NULL, PRIMARY KEY(`id`))",
            "CREATE INDEX IF NOT EXISTS `index_lignes_devis_devisId` ON `lignes_devis` " +
                "(`devisId`)",
            "CREATE TABLE IF NOT EXISTS `parametres` (`id` INTEGER NOT NULL, `technicien` TEXT " +
                "NOT NULL, `attestation` TEXT NOT NULL, `themeSombre` INTEGER NOT NULL, `modeGants` " +
                "INTEGER NOT NULL, `chronoAuto` INTEGER NOT NULL, `tauxHoraire` REAL NOT NULL, " +
                "`tauxTva` REAL NOT NULL, `derniereSauvegardeLe` INTEGER, `modifieLe` INTEGER NOT " +
                "NULL, PRIMARY KEY(`id`))",
            "CREATE TABLE IF NOT EXISTS `techniciens` (`id` TEXT NOT NULL, `nom` TEXT NOT NULL, " +
                "`modifieLe` INTEGER NOT NULL, PRIMARY KEY(`id`))",
            "CREATE TABLE IF NOT EXISTS `points_checklist` (`id` TEXT NOT NULL, `interventionId` " +
                "TEXT NOT NULL, `libelle` TEXT NOT NULL, `fait` INTEGER NOT NULL, `rang` INTEGER NOT " +
                "NULL, `modifieLe` INTEGER NOT NULL, PRIMARY KEY(`id`))",
            "CREATE INDEX IF NOT EXISTS `index_points_checklist_interventionId` ON " +
                "`points_checklist` (`interventionId`)",
            "CREATE TABLE IF NOT EXISTS `prestations` (`id` TEXT NOT NULL, `designation` TEXT NOT " +
                "NULL, `categorie` TEXT NOT NULL, `prixUnitaire` REAL NOT NULL, `unite` TEXT NOT " +
                "NULL, `rang` INTEGER NOT NULL, `modifieLe` INTEGER NOT NULL, PRIMARY KEY(`id`))",
            "CREATE INDEX IF NOT EXISTS `index_prestations_categorie` ON `prestations` " +
                "(`categorie`)",
        )

        /**
         * Le schéma de la version 7 au complet : la migration 7 → 8 ne touche
         * qu'une partie de ces tables, mais Room valide le schéma **entier** à
         * l'ouverture et refuserait une base amputée du reste.
         */
        val DDL_V7 = listOf(
            "CREATE TABLE IF NOT EXISTS `interventions` (`id` TEXT NOT NULL, `date` TEXT NOT NULL, " +
                "`heure` TEXT NOT NULL, `client` TEXT NOT NULL, `ville` TEXT NOT NULL, " +
                "`typeId` TEXT, `typeLibelle` TEXT NOT NULL, `clientId` TEXT, " +
                "`equipementId` TEXT, `equipementNom` TEXT NOT NULL, `statut` TEXT NOT NULL, " +
                "`notes` TEXT NOT NULL, `urgente` INTEGER NOT NULL, `numero` TEXT NOT NULL, " +
                "`signatureFichier` TEXT, `signeeLe` INTEGER, `modifieLe` INTEGER NOT NULL, " +
                "`arriveeLe` INTEGER, `demarreLe` INTEGER, `cumuleS` INTEGER NOT NULL, " +
                "PRIMARY KEY(`id`))",
            DDL_INDEX_DATE,
            DDL_CLIENTS_V4,
            DDL_TYPES_V5,
            "CREATE TABLE IF NOT EXISTS `equipements` (`id` TEXT NOT NULL, `clientId` TEXT NOT NULL, " +
                "`nom` TEXT NOT NULL, `marque` TEXT NOT NULL, `modele` TEXT NOT NULL, " +
                "`numeroSerie` TEXT NOT NULL, `fluide` TEXT NOT NULL, `chargeKg` REAL, " +
                "`misEnServiceLe` TEXT, `dernierControleLe` TEXT, `modifieLe` INTEGER NOT NULL, " +
                "PRIMARY KEY(`id`))",
            DDL_INDEX_EQUIPEMENTS_CLIENT,
            "CREATE TABLE IF NOT EXISTS `photos` (`id` TEXT NOT NULL, `equipementId` TEXT, " +
                "`interventionId` TEXT, `categorie` TEXT NOT NULL, `fichier` TEXT NOT NULL, " +
                "`legende` TEXT NOT NULL, `priseLe` INTEGER NOT NULL, PRIMARY KEY(`id`))",
            DDL_INDEX_PHOTOS_EQUIPEMENT,
            "CREATE INDEX IF NOT EXISTS `index_photos_interventionId` ON `photos` (`interventionId`)",
            "CREATE TABLE IF NOT EXISTS `releves` (`id` TEXT NOT NULL, `interventionId` TEXT NOT NULL, " +
                "`equipementId` TEXT, `bpBar` REAL, `hpBar` REAL, `surchauffeK` REAL, " +
                "`sousRefroidissementK` REAL, `releveLe` INTEGER NOT NULL, " +
                "`modifieLe` INTEGER NOT NULL, PRIMARY KEY(`id`))",
            "CREATE INDEX IF NOT EXISTS `index_releves_interventionId` ON `releves` (`interventionId`)",
            "CREATE INDEX IF NOT EXISTS `index_releves_equipementId` ON `releves` (`equipementId`)",
            "CREATE TABLE IF NOT EXISTS `mouvements_fluide` (`id` TEXT NOT NULL, " +
                "`interventionId` TEXT NOT NULL, `equipementId` TEXT, `fluide` TEXT NOT NULL, " +
                "`sens` TEXT NOT NULL, `masseKg` REAL NOT NULL, `le` INTEGER NOT NULL, " +
                "`modifieLe` INTEGER NOT NULL, PRIMARY KEY(`id`))",
            "CREATE INDEX IF NOT EXISTS `index_mouvements_fluide_interventionId` " +
                "ON `mouvements_fluide` (`interventionId`)",
            "CREATE INDEX IF NOT EXISTS `index_mouvements_fluide_equipementId` " +
                "ON `mouvements_fluide` (`equipementId`)",
            "CREATE TABLE IF NOT EXISTS `pieces_posees` (`id` TEXT NOT NULL, " +
                "`interventionId` TEXT NOT NULL, `designation` TEXT NOT NULL, " +
                "`reference` TEXT NOT NULL, `quantite` REAL NOT NULL, `prixUnitaire` REAL, " +
                "`modifieLe` INTEGER NOT NULL, PRIMARY KEY(`id`))",
            "CREATE INDEX IF NOT EXISTS `index_pieces_posees_interventionId` " +
                "ON `pieces_posees` (`interventionId`)",
            "CREATE TABLE IF NOT EXISTS `devis` (`id` TEXT NOT NULL, `numero` TEXT NOT NULL, " +
                "`clientId` TEXT, `clientNom` TEXT NOT NULL, `equipementId` TEXT, " +
                "`equipementNom` TEXT NOT NULL, `objet` TEXT NOT NULL, `statut` TEXT NOT NULL, " +
                "`tauxTva` REAL NOT NULL, `creeLe` TEXT, `valableJusquau` TEXT, " +
                "`modifieLe` INTEGER NOT NULL, PRIMARY KEY(`id`))",
            "CREATE INDEX IF NOT EXISTS `index_devis_clientId` ON `devis` (`clientId`)",
            "CREATE INDEX IF NOT EXISTS `index_devis_equipementId` ON `devis` (`equipementId`)",
            "CREATE TABLE IF NOT EXISTS `lignes_devis` (`id` TEXT NOT NULL, `devisId` TEXT NOT NULL, " +
                "`designation` TEXT NOT NULL, `quantite` REAL NOT NULL, `unite` TEXT NOT NULL, " +
                "`prixUnitaire` REAL NOT NULL, `rang` INTEGER NOT NULL, PRIMARY KEY(`id`))",
            "CREATE INDEX IF NOT EXISTS `index_lignes_devis_devisId` ON `lignes_devis` (`devisId`)",
            "CREATE TABLE IF NOT EXISTS `parametres` (`id` INTEGER NOT NULL, " +
                "`technicien` TEXT NOT NULL, `attestation` TEXT NOT NULL, " +
                "`themeSombre` INTEGER NOT NULL, `modeGants` INTEGER NOT NULL, " +
                "`chronoAuto` INTEGER NOT NULL, `tauxHoraire` REAL NOT NULL, " +
                "`tauxTva` REAL NOT NULL, `derniereSauvegardeLe` INTEGER, " +
                "`modifieLe` INTEGER NOT NULL, PRIMARY KEY(`id`))",
        )

        val DDL_V9: List<String> = listOf(
            "CREATE TABLE IF NOT EXISTS `interventions` (`id` TEXT NOT NULL, `date` TEXT NOT " +
                "NULL, `heure` TEXT NOT NULL, `client` TEXT NOT NULL, `ville` TEXT NOT NULL, " +
                "`typeId` TEXT, `typeLibelle` TEXT NOT NULL, `clientId` TEXT, `equipementId` TEXT, " +
                "`equipementNom` TEXT NOT NULL, `statut` TEXT NOT NULL, `notes` TEXT NOT NULL, " +
                "`urgente` INTEGER NOT NULL, `dureeMin` INTEGER NOT NULL, `technicienId` TEXT, " +
                "`technicienNom` TEXT NOT NULL, `numero` TEXT NOT NULL, `signatureFichier` TEXT, " +
                "`signeeLe` INTEGER, `modifieLe` INTEGER NOT NULL, `arriveeLe` INTEGER, `demarreLe` " +
                "INTEGER, `cumuleS` INTEGER NOT NULL, PRIMARY KEY(`id`))",
            "CREATE INDEX IF NOT EXISTS `index_interventions_date` ON `interventions` (`date`)",
            "CREATE INDEX IF NOT EXISTS `index_interventions_technicienId` ON `interventions` " +
                "(`technicienId`)",
            "CREATE TABLE IF NOT EXISTS `clients` (`id` TEXT NOT NULL, `nom` TEXT NOT NULL, " +
                "`ville` TEXT NOT NULL, `adresse` TEXT NOT NULL, `telephone` TEXT NOT NULL, " +
                "`modifieLe` INTEGER NOT NULL, PRIMARY KEY(`id`))",
            "CREATE TABLE IF NOT EXISTS `types_intervention` (`id` TEXT NOT NULL, `libelle` " +
                "TEXT NOT NULL, `modifieLe` INTEGER NOT NULL, PRIMARY KEY(`id`))",
            "CREATE TABLE IF NOT EXISTS `equipements` (`id` TEXT NOT NULL, `clientId` TEXT NOT " +
                "NULL, `nom` TEXT NOT NULL, `parentId` TEXT, `marque` TEXT NOT NULL, `modele` TEXT " +
                "NOT NULL, `numeroSerie` TEXT NOT NULL, `fluide` TEXT NOT NULL, `chargeKg` REAL, " +
                "`misEnServiceLe` TEXT, `dernierControleLe` TEXT, `modifieLe` INTEGER NOT NULL, " +
                "PRIMARY KEY(`id`))",
            "CREATE INDEX IF NOT EXISTS `index_equipements_clientId` ON `equipements` " +
                "(`clientId`)",
            "CREATE INDEX IF NOT EXISTS `index_equipements_parentId` ON `equipements` " +
                "(`parentId`)",
            "CREATE TABLE IF NOT EXISTS `photos` (`id` TEXT NOT NULL, `equipementId` TEXT, " +
                "`interventionId` TEXT, `categorie` TEXT NOT NULL, `fichier` TEXT NOT NULL, " +
                "`legende` TEXT NOT NULL, `priseLe` INTEGER NOT NULL, PRIMARY KEY(`id`))",
            "CREATE INDEX IF NOT EXISTS `index_photos_equipementId` ON `photos` " +
                "(`equipementId`)",
            "CREATE INDEX IF NOT EXISTS `index_photos_interventionId` ON `photos` " +
                "(`interventionId`)",
            "CREATE TABLE IF NOT EXISTS `releves` (`id` TEXT NOT NULL, `interventionId` TEXT " +
                "NOT NULL, `equipementId` TEXT, `bpBar` REAL, `hpBar` REAL, `surchauffeK` REAL, " +
                "`sousRefroidissementK` REAL, `releveLe` INTEGER NOT NULL, `modifieLe` INTEGER NOT " +
                "NULL, PRIMARY KEY(`id`))",
            "CREATE INDEX IF NOT EXISTS `index_releves_interventionId` ON `releves` " +
                "(`interventionId`)",
            "CREATE INDEX IF NOT EXISTS `index_releves_equipementId` ON `releves` " +
                "(`equipementId`)",
            "CREATE TABLE IF NOT EXISTS `mouvements_fluide` (`id` TEXT NOT NULL, " +
                "`interventionId` TEXT NOT NULL, `equipementId` TEXT, `fluide` TEXT NOT NULL, " +
                "`sens` TEXT NOT NULL, `masseKg` REAL NOT NULL, `le` INTEGER NOT NULL, `modifieLe` " +
                "INTEGER NOT NULL, PRIMARY KEY(`id`))",
            "CREATE INDEX IF NOT EXISTS `index_mouvements_fluide_interventionId` ON " +
                "`mouvements_fluide` (`interventionId`)",
            "CREATE INDEX IF NOT EXISTS `index_mouvements_fluide_equipementId` ON " +
                "`mouvements_fluide` (`equipementId`)",
            "CREATE TABLE IF NOT EXISTS `pieces_posees` (`id` TEXT NOT NULL, `interventionId` " +
                "TEXT NOT NULL, `designation` TEXT NOT NULL, `reference` TEXT NOT NULL, `quantite` " +
                "REAL NOT NULL, `prixUnitaire` REAL, `modifieLe` INTEGER NOT NULL, PRIMARY " +
                "KEY(`id`))",
            "CREATE INDEX IF NOT EXISTS `index_pieces_posees_interventionId` ON `pieces_posees` " +
                "(`interventionId`)",
            "CREATE TABLE IF NOT EXISTS `devis` (`id` TEXT NOT NULL, `numero` TEXT NOT NULL, " +
                "`clientId` TEXT, `clientNom` TEXT NOT NULL, `equipementId` TEXT, `equipementNom` " +
                "TEXT NOT NULL, `objet` TEXT NOT NULL, `statut` TEXT NOT NULL, `tauxTva` REAL NOT " +
                "NULL, `tvaOfferte` INTEGER NOT NULL, `assujettiTva` INTEGER NOT NULL, `creeLe` " +
                "TEXT, `valableJusquau` TEXT, `modifieLe` INTEGER NOT NULL, PRIMARY KEY(`id`))",
            "CREATE INDEX IF NOT EXISTS `index_devis_clientId` ON `devis` (`clientId`)",
            "CREATE INDEX IF NOT EXISTS `index_devis_equipementId` ON `devis` (`equipementId`)",
            "CREATE TABLE IF NOT EXISTS `lignes_devis` (`id` TEXT NOT NULL, `devisId` TEXT NOT " +
                "NULL, `designation` TEXT NOT NULL, `quantite` REAL NOT NULL, `unite` TEXT NOT " +
                "NULL, `prixUnitaire` REAL NOT NULL, `offerte` INTEGER NOT NULL, `rang` INTEGER NOT " +
                "NULL, PRIMARY KEY(`id`))",
            "CREATE INDEX IF NOT EXISTS `index_lignes_devis_devisId` ON `lignes_devis` " +
                "(`devisId`)",
            "CREATE TABLE IF NOT EXISTS `parametres` (`id` INTEGER NOT NULL, `technicien` TEXT " +
                "NOT NULL, `attestation` TEXT NOT NULL, `themeSombre` INTEGER NOT NULL, `modeGants` " +
                "INTEGER NOT NULL, `chronoAuto` INTEGER NOT NULL, `tauxHoraire` REAL NOT NULL, " +
                "`tauxTva` REAL NOT NULL, `assujettiTva` INTEGER NOT NULL, `entreprise` TEXT NOT " +
                "NULL, `entrepriseAdresse` TEXT NOT NULL, `entrepriseTelephone` TEXT NOT NULL, " +
                "`entrepriseEmail` TEXT NOT NULL, `entrepriseSiret` TEXT NOT NULL, `logoFichier` " +
                "TEXT, `derniereSauvegardeLe` INTEGER, `modifieLe` INTEGER NOT NULL, PRIMARY " +
                "KEY(`id`))",
            "CREATE TABLE IF NOT EXISTS `techniciens` (`id` TEXT NOT NULL, `nom` TEXT NOT NULL, " +
                "`modifieLe` INTEGER NOT NULL, PRIMARY KEY(`id`))",
            "CREATE TABLE IF NOT EXISTS `points_checklist` (`id` TEXT NOT NULL, " +
                "`interventionId` TEXT NOT NULL, `libelle` TEXT NOT NULL, `fait` INTEGER NOT NULL, " +
                "`rang` INTEGER NOT NULL, `modifieLe` INTEGER NOT NULL, PRIMARY KEY(`id`))",
            "CREATE INDEX IF NOT EXISTS `index_points_checklist_interventionId` ON " +
                "`points_checklist` (`interventionId`)",
            "CREATE TABLE IF NOT EXISTS `prestations` (`id` TEXT NOT NULL, `designation` TEXT " +
                "NOT NULL, `categorie` TEXT NOT NULL, `prixUnitaire` REAL NOT NULL, `unite` TEXT " +
                "NOT NULL, `parUnite` INTEGER NOT NULL DEFAULT 0, `rang` INTEGER NOT NULL, " +
                "`modifieLe` INTEGER NOT NULL, PRIMARY KEY(`id`))",
            "CREATE INDEX IF NOT EXISTS `index_prestations_categorie` ON `prestations` " +
                "(`categorie`)",
            "CREATE TABLE IF NOT EXISTS `verifications_fluide` (`fluide` TEXT NOT NULL, " +
                "`verifieLe` INTEGER NOT NULL, `par` TEXT NOT NULL, PRIMARY KEY(`fluide`))",
        )

        val DDL_V10: List<String> = listOf(
            "CREATE TABLE IF NOT EXISTS `interventions` (`id` TEXT NOT NULL, `date` TEXT NOT " +
                "NULL, `heure` TEXT NOT NULL, `client` TEXT NOT NULL, `ville` TEXT NOT NULL, " +
                "`typeId` TEXT, `typeLibelle` TEXT NOT NULL, `clientId` TEXT, `equipementId` TEXT, " +
                "`equipementNom` TEXT NOT NULL, `statut` TEXT NOT NULL, `notes` TEXT NOT NULL, " +
                "`urgente` INTEGER NOT NULL, `dureeMin` INTEGER NOT NULL, `technicienId` TEXT, " +
                "`technicienNom` TEXT NOT NULL, `numero` TEXT NOT NULL, `signatureFichier` TEXT, " +
                "`signeeLe` INTEGER, `modifieLe` INTEGER NOT NULL, `arriveeLe` INTEGER, `demarreLe` " +
                "INTEGER, `cumuleS` INTEGER NOT NULL, PRIMARY KEY(`id`))",
            "CREATE INDEX IF NOT EXISTS `index_interventions_date` ON `interventions` (`date`)",
            "CREATE INDEX IF NOT EXISTS `index_interventions_technicienId` ON `interventions` " +
                "(`technicienId`)",
            "CREATE TABLE IF NOT EXISTS `clients` (`id` TEXT NOT NULL, `nom` TEXT NOT NULL, " +
                "`ville` TEXT NOT NULL, `adresse` TEXT NOT NULL, `telephone` TEXT NOT NULL, " +
                "`modifieLe` INTEGER NOT NULL, PRIMARY KEY(`id`))",
            "CREATE TABLE IF NOT EXISTS `types_intervention` (`id` TEXT NOT NULL, `libelle` " +
                "TEXT NOT NULL, `modifieLe` INTEGER NOT NULL, PRIMARY KEY(`id`))",
            "CREATE TABLE IF NOT EXISTS `equipements` (`id` TEXT NOT NULL, `clientId` TEXT NOT " +
                "NULL, `nom` TEXT NOT NULL, `parentId` TEXT, `marque` TEXT NOT NULL, `modele` TEXT " +
                "NOT NULL, `numeroSerie` TEXT NOT NULL, `fluide` TEXT NOT NULL, `chargeKg` REAL, " +
                "`misEnServiceLe` TEXT, `dernierControleLe` TEXT, `modifieLe` INTEGER NOT NULL, " +
                "PRIMARY KEY(`id`))",
            "CREATE INDEX IF NOT EXISTS `index_equipements_clientId` ON `equipements` " +
                "(`clientId`)",
            "CREATE INDEX IF NOT EXISTS `index_equipements_parentId` ON `equipements` " +
                "(`parentId`)",
            "CREATE TABLE IF NOT EXISTS `photos` (`id` TEXT NOT NULL, `equipementId` TEXT, " +
                "`interventionId` TEXT, `categorie` TEXT NOT NULL, `fichier` TEXT NOT NULL, " +
                "`legende` TEXT NOT NULL, `priseLe` INTEGER NOT NULL, PRIMARY KEY(`id`))",
            "CREATE INDEX IF NOT EXISTS `index_photos_equipementId` ON `photos` " +
                "(`equipementId`)",
            "CREATE INDEX IF NOT EXISTS `index_photos_interventionId` ON `photos` " +
                "(`interventionId`)",
            "CREATE TABLE IF NOT EXISTS `releves` (`id` TEXT NOT NULL, `interventionId` TEXT " +
                "NOT NULL, `equipementId` TEXT, `bpBar` REAL, `hpBar` REAL, `surchauffeK` REAL, " +
                "`sousRefroidissementK` REAL, `releveLe` INTEGER NOT NULL, `modifieLe` INTEGER NOT " +
                "NULL, PRIMARY KEY(`id`))",
            "CREATE INDEX IF NOT EXISTS `index_releves_interventionId` ON `releves` " +
                "(`interventionId`)",
            "CREATE INDEX IF NOT EXISTS `index_releves_equipementId` ON `releves` " +
                "(`equipementId`)",
            "CREATE TABLE IF NOT EXISTS `mouvements_fluide` (`id` TEXT NOT NULL, " +
                "`interventionId` TEXT NOT NULL, `equipementId` TEXT, `fluide` TEXT NOT NULL, " +
                "`sens` TEXT NOT NULL, `masseKg` REAL NOT NULL, `le` INTEGER NOT NULL, `modifieLe` " +
                "INTEGER NOT NULL, PRIMARY KEY(`id`))",
            "CREATE INDEX IF NOT EXISTS `index_mouvements_fluide_interventionId` ON " +
                "`mouvements_fluide` (`interventionId`)",
            "CREATE INDEX IF NOT EXISTS `index_mouvements_fluide_equipementId` ON " +
                "`mouvements_fluide` (`equipementId`)",
            "CREATE TABLE IF NOT EXISTS `pieces_posees` (`id` TEXT NOT NULL, `interventionId` " +
                "TEXT NOT NULL, `designation` TEXT NOT NULL, `reference` TEXT NOT NULL, `quantite` " +
                "REAL NOT NULL, `prixUnitaire` REAL, `modifieLe` INTEGER NOT NULL, PRIMARY " +
                "KEY(`id`))",
            "CREATE INDEX IF NOT EXISTS `index_pieces_posees_interventionId` ON `pieces_posees` " +
                "(`interventionId`)",
            "CREATE TABLE IF NOT EXISTS `devis` (`id` TEXT NOT NULL, `numero` TEXT NOT NULL, " +
                "`clientId` TEXT, `clientNom` TEXT NOT NULL, `equipementId` TEXT, `equipementNom` " +
                "TEXT NOT NULL, `objet` TEXT NOT NULL, `statut` TEXT NOT NULL, `tauxTva` REAL NOT " +
                "NULL, `tvaOfferte` INTEGER NOT NULL, `assujettiTva` INTEGER NOT NULL, `creeLe` " +
                "TEXT, `valableJusquau` TEXT, `modifieLe` INTEGER NOT NULL, PRIMARY KEY(`id`))",
            "CREATE INDEX IF NOT EXISTS `index_devis_clientId` ON `devis` (`clientId`)",
            "CREATE INDEX IF NOT EXISTS `index_devis_equipementId` ON `devis` (`equipementId`)",
            "CREATE TABLE IF NOT EXISTS `lignes_devis` (`id` TEXT NOT NULL, `devisId` TEXT NOT " +
                "NULL, `designation` TEXT NOT NULL, `quantite` REAL NOT NULL, `unite` TEXT NOT " +
                "NULL, `prixUnitaire` REAL NOT NULL, `offerte` INTEGER NOT NULL, `deplacement` " +
                "INTEGER NOT NULL, `rang` INTEGER NOT NULL, PRIMARY KEY(`id`))",
            "CREATE INDEX IF NOT EXISTS `index_lignes_devis_devisId` ON `lignes_devis` " +
                "(`devisId`)",
            "CREATE TABLE IF NOT EXISTS `parametres` (`id` INTEGER NOT NULL, `technicien` TEXT " +
                "NOT NULL, `attestation` TEXT NOT NULL, `themeSombre` INTEGER NOT NULL, `modeGants` " +
                "INTEGER NOT NULL, `chronoAuto` INTEGER NOT NULL, `tauxHoraire` REAL NOT NULL, " +
                "`tauxTva` REAL NOT NULL, `assujettiTva` INTEGER NOT NULL, `entreprise` TEXT NOT " +
                "NULL, `entrepriseAdresse` TEXT NOT NULL, `entrepriseTelephone` TEXT NOT NULL, " +
                "`entrepriseEmail` TEXT NOT NULL, `entrepriseSiret` TEXT NOT NULL, `logoFichier` " +
                "TEXT, `adresseDepart` TEXT NOT NULL, `modeDeplacement` TEXT NOT NULL, `prixKm` " +
                "REAL NOT NULL, `prixHeureTrajet` REAL NOT NULL, `minimumDeplacement` REAL NOT " +
                "NULL, `refacturerPeages` INTEGER NOT NULL, `cleItineraire` TEXT NOT NULL, " +
                "`derniereSauvegardeLe` INTEGER, `modifieLe` INTEGER NOT NULL, PRIMARY KEY(`id`))",
            "CREATE TABLE IF NOT EXISTS `techniciens` (`id` TEXT NOT NULL, `nom` TEXT NOT NULL, " +
                "`modifieLe` INTEGER NOT NULL, PRIMARY KEY(`id`))",
            "CREATE TABLE IF NOT EXISTS `points_checklist` (`id` TEXT NOT NULL, " +
                "`interventionId` TEXT NOT NULL, `libelle` TEXT NOT NULL, `fait` INTEGER NOT NULL, " +
                "`rang` INTEGER NOT NULL, `modifieLe` INTEGER NOT NULL, PRIMARY KEY(`id`))",
            "CREATE INDEX IF NOT EXISTS `index_points_checklist_interventionId` ON " +
                "`points_checklist` (`interventionId`)",
            "CREATE TABLE IF NOT EXISTS `prestations` (`id` TEXT NOT NULL, `designation` TEXT " +
                "NOT NULL, `categorie` TEXT NOT NULL, `prixUnitaire` REAL NOT NULL, `unite` TEXT " +
                "NOT NULL, `parUnite` INTEGER NOT NULL DEFAULT 0, `rang` INTEGER NOT NULL, " +
                "`modifieLe` INTEGER NOT NULL, PRIMARY KEY(`id`))",
            "CREATE INDEX IF NOT EXISTS `index_prestations_categorie` ON `prestations` " +
                "(`categorie`)",
            "CREATE TABLE IF NOT EXISTS `verifications_fluide` (`fluide` TEXT NOT NULL, " +
                "`verifieLe` INTEGER NOT NULL, `par` TEXT NOT NULL, PRIMARY KEY(`fluide`))",
            "CREATE TABLE IF NOT EXISTS `trajets` (`id` TEXT NOT NULL, `devisId` TEXT NOT NULL, " +
                "`depart` TEXT NOT NULL, `arrivee` TEXT NOT NULL, `distanceKm` REAL NOT NULL, " +
                "`dureeMinutes` INTEGER NOT NULL, `peages` REAL NOT NULL, `peagesConnus` INTEGER " +
                "NOT NULL, `allerRetour` INTEGER NOT NULL, `offert` INTEGER NOT NULL, `origine` " +
                "TEXT NOT NULL, `calculeLe` INTEGER, `modifieLe` INTEGER NOT NULL, PRIMARY " +
                "KEY(`id`))",
            "CREATE INDEX IF NOT EXISTS `index_trajets_devisId` ON `trajets` (`devisId`)",
        )

        /** Le schéma complet de la version 11, repris de `app/schemas/11.json`. */
        val DDL_V15: List<String> = listOf(
            "CREATE TABLE IF NOT EXISTS `interventions` (`id` TEXT NOT NULL, `date` TEXT NOT " +
                "NULL, `heure` TEXT NOT NULL, `client` TEXT NOT NULL, `ville` TEXT NOT NULL, `typeId` " +
                "TEXT, `typeLibelle` TEXT NOT NULL, `clientId` TEXT, `clientFactureId` TEXT, " +
                "`clientFactureNom` TEXT NOT NULL, `equipementId` TEXT, `equipementNom` TEXT NOT " +
                "NULL, `statut` TEXT NOT NULL, `notes` TEXT NOT NULL, `urgente` INTEGER NOT NULL, " +
                "`dureeMin` INTEGER NOT NULL, `technicienId` TEXT, `technicienNom` TEXT NOT NULL, " +
                "`numero` TEXT NOT NULL, `signatureFichier` TEXT, `signeeLe` INTEGER, `modifieLe` " +
                "INTEGER NOT NULL, `arriveeLe` INTEGER, `demarreLe` INTEGER, `cumuleS` INTEGER NOT " +
                "NULL, PRIMARY KEY(`id`))",
            "CREATE INDEX IF NOT EXISTS `index_interventions_date` ON `interventions` (`date`)",
            "CREATE INDEX IF NOT EXISTS `index_interventions_technicienId` ON `interventions` " +
                "(`technicienId`)",
            "CREATE TABLE IF NOT EXISTS `clients` (`id` TEXT NOT NULL, `nom` TEXT NOT NULL, " +
                "`ville` TEXT NOT NULL, `adresse` TEXT NOT NULL, `telephone` TEXT NOT NULL, " +
                "`parentId` TEXT, `modifieLe` INTEGER NOT NULL, PRIMARY KEY(`id`))",
            "CREATE INDEX IF NOT EXISTS `index_clients_parentId` ON `clients` (`parentId`)",
            "CREATE TABLE IF NOT EXISTS `types_intervention` (`id` TEXT NOT NULL, `libelle` TEXT " +
                "NOT NULL, `modifieLe` INTEGER NOT NULL, PRIMARY KEY(`id`))",
            "CREATE TABLE IF NOT EXISTS `equipements` (`id` TEXT NOT NULL, `clientId` TEXT NOT " +
                "NULL, `nom` TEXT NOT NULL, `parentId` TEXT, `marque` TEXT NOT NULL, `modele` TEXT " +
                "NOT NULL, `numeroSerie` TEXT NOT NULL, `fluide` TEXT NOT NULL, `chargeKg` REAL, " +
                "`misEnServiceLe` TEXT, `dernierControleLe` TEXT, `modifieLe` INTEGER NOT NULL, " +
                "PRIMARY KEY(`id`))",
            "CREATE INDEX IF NOT EXISTS `index_equipements_clientId` ON `equipements` " +
                "(`clientId`)",
            "CREATE INDEX IF NOT EXISTS `index_equipements_parentId` ON `equipements` " +
                "(`parentId`)",
            "CREATE TABLE IF NOT EXISTS `photos` (`id` TEXT NOT NULL, `equipementId` TEXT, " +
                "`interventionId` TEXT, `categorie` TEXT NOT NULL, `fichier` TEXT NOT NULL, `legende` " +
                "TEXT NOT NULL, `priseLe` INTEGER NOT NULL, PRIMARY KEY(`id`))",
            "CREATE INDEX IF NOT EXISTS `index_photos_equipementId` ON `photos` (`equipementId`)",
            "CREATE INDEX IF NOT EXISTS `index_photos_interventionId` ON `photos` " +
                "(`interventionId`)",
            "CREATE TABLE IF NOT EXISTS `releves` (`id` TEXT NOT NULL, `interventionId` TEXT NOT " +
                "NULL, `equipementId` TEXT, `bpBar` REAL, `hpBar` REAL, `surchauffeK` REAL, " +
                "`sousRefroidissementK` REAL, `releveLe` INTEGER NOT NULL, `modifieLe` INTEGER NOT " +
                "NULL, PRIMARY KEY(`id`))",
            "CREATE INDEX IF NOT EXISTS `index_releves_interventionId` ON `releves` " +
                "(`interventionId`)",
            "CREATE INDEX IF NOT EXISTS `index_releves_equipementId` ON `releves` " +
                "(`equipementId`)",
            "CREATE TABLE IF NOT EXISTS `mouvements_fluide` (`id` TEXT NOT NULL, `interventionId` " +
                "TEXT NOT NULL, `equipementId` TEXT, `fluide` TEXT NOT NULL, `sens` TEXT NOT NULL, " +
                "`masseKg` REAL NOT NULL, `le` INTEGER NOT NULL, `modifieLe` INTEGER NOT NULL, " +
                "PRIMARY KEY(`id`))",
            "CREATE INDEX IF NOT EXISTS `index_mouvements_fluide_interventionId` ON " +
                "`mouvements_fluide` (`interventionId`)",
            "CREATE INDEX IF NOT EXISTS `index_mouvements_fluide_equipementId` ON " +
                "`mouvements_fluide` (`equipementId`)",
            "CREATE TABLE IF NOT EXISTS `pieces_posees` (`id` TEXT NOT NULL, `interventionId` " +
                "TEXT NOT NULL, `designation` TEXT NOT NULL, `reference` TEXT NOT NULL, `quantite` " +
                "REAL NOT NULL, `prixUnitaire` REAL, `modifieLe` INTEGER NOT NULL, PRIMARY KEY(`id`))",
            "CREATE INDEX IF NOT EXISTS `index_pieces_posees_interventionId` ON `pieces_posees` " +
                "(`interventionId`)",
            "CREATE TABLE IF NOT EXISTS `devis` (`id` TEXT NOT NULL, `numero` TEXT NOT NULL, " +
                "`clientId` TEXT, `clientNom` TEXT NOT NULL, `equipementId` TEXT, `equipementNom` " +
                "TEXT NOT NULL, `objet` TEXT NOT NULL, `statut` TEXT NOT NULL, `tauxTva` REAL NOT " +
                "NULL, `tvaOfferte` INTEGER NOT NULL, `assujettiTva` INTEGER NOT NULL, `creeLe` TEXT, " +
                "`valableJusquau` TEXT, `modifieLe` INTEGER NOT NULL, PRIMARY KEY(`id`))",
            "CREATE INDEX IF NOT EXISTS `index_devis_clientId` ON `devis` (`clientId`)",
            "CREATE INDEX IF NOT EXISTS `index_devis_equipementId` ON `devis` (`equipementId`)",
            "CREATE TABLE IF NOT EXISTS `lignes_devis` (`id` TEXT NOT NULL, `devisId` TEXT NOT " +
                "NULL, `designation` TEXT NOT NULL, `quantite` REAL NOT NULL, `unite` TEXT NOT NULL, " +
                "`prixUnitaire` REAL NOT NULL, `offerte` INTEGER NOT NULL, `deplacement` INTEGER NOT " +
                "NULL, `rang` INTEGER NOT NULL, PRIMARY KEY(`id`))",
            "CREATE INDEX IF NOT EXISTS `index_lignes_devis_devisId` ON `lignes_devis` " +
                "(`devisId`)",
            "CREATE TABLE IF NOT EXISTS `parametres` (`id` INTEGER NOT NULL, `technicien` TEXT " +
                "NOT NULL, `attestation` TEXT NOT NULL, `themeSombre` INTEGER NOT NULL, `modeGants` " +
                "INTEGER NOT NULL, `chronoAuto` INTEGER NOT NULL, `tauxHoraire` REAL NOT NULL, " +
                "`tauxTva` REAL NOT NULL, `assujettiTva` INTEGER NOT NULL, `entreprise` TEXT NOT " +
                "NULL, `entrepriseAdresse` TEXT NOT NULL, `entrepriseTelephone` TEXT NOT NULL, " +
                "`entrepriseEmail` TEXT NOT NULL, `entrepriseSiret` TEXT NOT NULL, `logoFichier` " +
                "TEXT, `adresseDepart` TEXT NOT NULL, `modeDeplacement` TEXT NOT NULL, `prixKm` REAL " +
                "NOT NULL, `prixHeureTrajet` REAL NOT NULL, `minimumDeplacement` REAL NOT NULL, " +
                "`refacturerPeages` INTEGER NOT NULL, `delaiPaiementJours` INTEGER NOT NULL, " +
                "`tauxPenalitesRetard` REAL NOT NULL, `derniereSauvegardeLe` INTEGER, `modifieLe` " +
                "INTEGER NOT NULL, PRIMARY KEY(`id`))",
            "CREATE TABLE IF NOT EXISTS `techniciens` (`id` TEXT NOT NULL, `nom` TEXT NOT NULL, " +
                "`modifieLe` INTEGER NOT NULL, PRIMARY KEY(`id`))",
            "CREATE TABLE IF NOT EXISTS `points_checklist` (`id` TEXT NOT NULL, `interventionId` " +
                "TEXT NOT NULL, `libelle` TEXT NOT NULL, `fait` INTEGER NOT NULL, `rang` INTEGER NOT " +
                "NULL, `modifieLe` INTEGER NOT NULL, PRIMARY KEY(`id`))",
            "CREATE INDEX IF NOT EXISTS `index_points_checklist_interventionId` ON " +
                "`points_checklist` (`interventionId`)",
            "CREATE TABLE IF NOT EXISTS `prestations` (`id` TEXT NOT NULL, `designation` TEXT NOT " +
                "NULL, `categorie` TEXT NOT NULL, `prixUnitaire` REAL NOT NULL, `unite` TEXT NOT " +
                "NULL, `parUnite` INTEGER NOT NULL DEFAULT 0, `rang` INTEGER NOT NULL, `modifieLe` " +
                "INTEGER NOT NULL, PRIMARY KEY(`id`))",
            "CREATE INDEX IF NOT EXISTS `index_prestations_categorie` ON `prestations` " +
                "(`categorie`)",
            "CREATE TABLE IF NOT EXISTS `verifications_fluide` (`fluide` TEXT NOT NULL, " +
                "`verifieLe` INTEGER NOT NULL, `par` TEXT NOT NULL, PRIMARY KEY(`fluide`))",
            "CREATE TABLE IF NOT EXISTS `trajets` (`id` TEXT NOT NULL, `devisId` TEXT NOT NULL, " +
                "`depart` TEXT NOT NULL, `arrivee` TEXT NOT NULL, `distanceKm` REAL NOT NULL, " +
                "`dureeMinutes` INTEGER NOT NULL, `peages` REAL NOT NULL, `peagesConnus` INTEGER NOT " +
                "NULL, `allerRetour` INTEGER NOT NULL, `offert` INTEGER NOT NULL, `origine` TEXT NOT " +
                "NULL, `calculeLe` INTEGER, `modifieLe` INTEGER NOT NULL, PRIMARY KEY(`id`))",
            "CREATE INDEX IF NOT EXISTS `index_trajets_devisId` ON `trajets` (`devisId`)",
            "CREATE TABLE IF NOT EXISTS `factures` (`id` TEXT NOT NULL, `numero` TEXT NOT NULL, " +
                "`clientId` TEXT, `clientNom` TEXT NOT NULL, `clientAdresse` TEXT NOT NULL, " +
                "`interventionId` TEXT, `devisId` TEXT, `equipementNom` TEXT NOT NULL, `objet` TEXT " +
                "NOT NULL, `statut` TEXT NOT NULL, `tauxTva` REAL NOT NULL, `tvaOfferte` INTEGER NOT " +
                "NULL, `assujettiTva` INTEGER NOT NULL, `emiseLe` TEXT, `echeanceLe` TEXT, " +
                "`tauxPenalites` REAL NOT NULL, `payeeLe` TEXT, `relanceeLe` TEXT, `modifieLe` " +
                "INTEGER NOT NULL, PRIMARY KEY(`id`))",
            "CREATE INDEX IF NOT EXISTS `index_factures_clientId` ON `factures` (`clientId`)",
            "CREATE INDEX IF NOT EXISTS `index_factures_interventionId` ON `factures` " +
                "(`interventionId`)",
            "CREATE INDEX IF NOT EXISTS `index_factures_devisId` ON `factures` (`devisId`)",
            "CREATE TABLE IF NOT EXISTS `lignes_facture` (`id` TEXT NOT NULL, `factureId` TEXT " +
                "NOT NULL, `designation` TEXT NOT NULL, `quantite` REAL NOT NULL, `unite` TEXT NOT " +
                "NULL, `prixUnitaire` REAL NOT NULL, `offerte` INTEGER NOT NULL, `rang` INTEGER NOT " +
                "NULL, PRIMARY KEY(`id`))",
            "CREATE INDEX IF NOT EXISTS `index_lignes_facture_factureId` ON `lignes_facture` " +
                "(`factureId`)",
            "CREATE TABLE IF NOT EXISTS `fournisseurs` (`id` TEXT NOT NULL, `nom` TEXT NOT NULL, " +
                "`categorie` TEXT NOT NULL, `telephone` TEXT NOT NULL, `email` TEXT NOT NULL, " +
                "`adresse` TEXT NOT NULL, `ville` TEXT NOT NULL, `siteCatalogue` TEXT NOT NULL, " +
                "`prefere` INTEGER NOT NULL, `notes` TEXT NOT NULL, `modifieLe` INTEGER NOT NULL, " +
                "PRIMARY KEY(`id`))",
            "CREATE INDEX IF NOT EXISTS `index_fournisseurs_categorie` ON `fournisseurs` " +
                "(`categorie`)",
            "CREATE TABLE IF NOT EXISTS `articles` (`id` TEXT NOT NULL, `reference` TEXT NOT " +
                "NULL, `designation` TEXT NOT NULL, `fournisseurId` TEXT, `fournisseurNom` TEXT NOT " +
                "NULL, `prixAchat` REAL NOT NULL, `prixVente` REAL NOT NULL, `unite` TEXT NOT NULL, " +
                "`modifieLe` INTEGER NOT NULL, PRIMARY KEY(`id`))",
            "CREATE INDEX IF NOT EXISTS `index_articles_fournisseurId` ON `articles` " +
                "(`fournisseurId`)",
            "CREATE INDEX IF NOT EXISTS `index_articles_reference` ON `articles` (`reference`)",
            "CREATE TABLE IF NOT EXISTS `stocks` (`id` TEXT NOT NULL, `articleId` TEXT NOT NULL, " +
                "`lieu` TEXT NOT NULL, `quantite` REAL NOT NULL, `minimum` REAL NOT NULL, `modifieLe` " +
                "INTEGER NOT NULL, PRIMARY KEY(`id`))",
            "CREATE UNIQUE INDEX IF NOT EXISTS `index_stocks_articleId_lieu` ON `stocks` " +
                "(`articleId`, `lieu`)",
            "CREATE INDEX IF NOT EXISTS `index_stocks_articleId` ON `stocks` (`articleId`)",
            "CREATE TABLE IF NOT EXISTS `paliers_prestation` (`id` TEXT NOT NULL, `prestationId` " +
                "TEXT NOT NULL, `aPartirDe` INTEGER NOT NULL, `prixUnitaire` REAL NOT NULL, " +
                "`modifieLe` INTEGER NOT NULL, PRIMARY KEY(`id`))",
            "CREATE INDEX IF NOT EXISTS `index_paliers_prestation_prestationId` ON " +
                "`paliers_prestation` (`prestationId`)",
        )

        /**
         * Le schéma de la version 18, tel que Room l'écrivait : vingt-six tables et
         * leurs index, engendrés depuis `18.json` plutôt que recopiés à la main. Une
         * colonne oubliée ici ferait passer la migration pour juste.
         */
        val DDL_V21: List<String> = listOf(
            "CREATE TABLE IF NOT EXISTS `interventions` (`id` TEXT NOT NULL, `date` TEXT " +
                "NOT NULL, `heure` TEXT NOT NULL, `client` TEXT NOT NULL, `ville` TEXT NOT " +
                "NULL, `typeId` TEXT, `typeLibelle` TEXT NOT NULL, `clientId` TEXT, " +
                "`clientFactureId` TEXT, `clientFactureNom` TEXT NOT NULL, `equipementId` TEXT, " +
                "`equipementNom` TEXT NOT NULL, `statut` TEXT NOT NULL, `notes` TEXT NOT NULL, " +
                "`urgente` INTEGER NOT NULL, `dureeMin` INTEGER NOT NULL, `technicienId` TEXT, " +
                "`technicienNom` TEXT NOT NULL, `numero` TEXT NOT NULL, `signatureFichier` " +
                "TEXT, `signeeLe` INTEGER, `modifieLe` INTEGER NOT NULL, `arriveeLe` INTEGER, " +
                "`demarreLe` INTEGER, `cumuleS` INTEGER NOT NULL, PRIMARY KEY(`id`))",
            "CREATE INDEX IF NOT EXISTS `index_interventions_date` ON `interventions` " +
                "(`date`)",
            "CREATE INDEX IF NOT EXISTS `index_interventions_technicienId` ON " +
                "`interventions` (`technicienId`)",
            "CREATE TABLE IF NOT EXISTS `clients` (`id` TEXT NOT NULL, `nom` TEXT NOT NULL, " +
                "`ville` TEXT NOT NULL, `adresse` TEXT NOT NULL, `telephone` TEXT NOT NULL, " +
                "`parentId` TEXT, `modifieLe` INTEGER NOT NULL, PRIMARY KEY(`id`))",
            "CREATE INDEX IF NOT EXISTS `index_clients_parentId` ON `clients` (`parentId`)",
            "CREATE TABLE IF NOT EXISTS `types_intervention` (`id` TEXT NOT NULL, `libelle` " +
                "TEXT NOT NULL, `modifieLe` INTEGER NOT NULL, PRIMARY KEY(`id`))",
            "CREATE TABLE IF NOT EXISTS `equipements` (`id` TEXT NOT NULL, `clientId` TEXT " +
                "NOT NULL, `nom` TEXT NOT NULL, `parentId` TEXT, `marque` TEXT NOT NULL, " +
                "`modele` TEXT NOT NULL, `numeroSerie` TEXT NOT NULL, `fluide` TEXT NOT NULL, " +
                "`chargeKg` REAL, `misEnServiceLe` TEXT, `dernierControleLe` TEXT, `zone` TEXT " +
                "NOT NULL, `detecteurFuite` INTEGER NOT NULL, `modifieLe` INTEGER NOT NULL, " +
                "PRIMARY KEY(`id`))",
            "CREATE INDEX IF NOT EXISTS `index_equipements_clientId` ON `equipements` " +
                "(`clientId`)",
            "CREATE INDEX IF NOT EXISTS `index_equipements_parentId` ON `equipements` " +
                "(`parentId`)",
            "CREATE TABLE IF NOT EXISTS `photos` (`id` TEXT NOT NULL, `equipementId` TEXT, " +
                "`interventionId` TEXT, `categorie` TEXT NOT NULL, `fichier` TEXT NOT NULL, " +
                "`legende` TEXT NOT NULL, `priseLe` INTEGER NOT NULL, PRIMARY KEY(`id`))",
            "CREATE INDEX IF NOT EXISTS `index_photos_equipementId` ON `photos` " +
                "(`equipementId`)",
            "CREATE INDEX IF NOT EXISTS `index_photos_interventionId` ON `photos` " +
                "(`interventionId`)",
            "CREATE TABLE IF NOT EXISTS `releves` (`id` TEXT NOT NULL, `interventionId` " +
                "TEXT NOT NULL, `equipementId` TEXT, `bpBar` REAL, `hpBar` REAL, `surchauffeK` " +
                "REAL, `sousRefroidissementK` REAL, `releveLe` INTEGER NOT NULL, `modifieLe` " +
                "INTEGER NOT NULL, PRIMARY KEY(`id`))",
            "CREATE INDEX IF NOT EXISTS `index_releves_interventionId` ON `releves` " +
                "(`interventionId`)",
            "CREATE INDEX IF NOT EXISTS `index_releves_equipementId` ON `releves` " +
                "(`equipementId`)",
            "CREATE TABLE IF NOT EXISTS `mouvements_fluide` (`id` TEXT NOT NULL, " +
                "`interventionId` TEXT NOT NULL, `equipementId` TEXT, `fluide` TEXT NOT NULL, " +
                "`sens` TEXT NOT NULL, `masseKg` REAL NOT NULL, `prixAchatKg` REAL NOT NULL, " +
                "`le` INTEGER NOT NULL, `modifieLe` INTEGER NOT NULL, PRIMARY KEY(`id`))",
            "CREATE INDEX IF NOT EXISTS `index_mouvements_fluide_interventionId` ON " +
                "`mouvements_fluide` (`interventionId`)",
            "CREATE INDEX IF NOT EXISTS `index_mouvements_fluide_equipementId` ON " +
                "`mouvements_fluide` (`equipementId`)",
            "CREATE TABLE IF NOT EXISTS `pieces_posees` (`id` TEXT NOT NULL, " +
                "`interventionId` TEXT NOT NULL, `designation` TEXT NOT NULL, `reference` TEXT " +
                "NOT NULL, `quantite` REAL NOT NULL, `prixUnitaire` REAL, `prixAchat` REAL NOT " +
                "NULL, `modifieLe` INTEGER NOT NULL, PRIMARY KEY(`id`))",
            "CREATE INDEX IF NOT EXISTS `index_pieces_posees_interventionId` ON " +
                "`pieces_posees` (`interventionId`)",
            "CREATE TABLE IF NOT EXISTS `devis` (`id` TEXT NOT NULL, `numero` TEXT NOT " +
                "NULL, `clientId` TEXT, `clientNom` TEXT NOT NULL, `equipementId` TEXT, " +
                "`equipementNom` TEXT NOT NULL, `objet` TEXT NOT NULL, `statut` TEXT NOT NULL, " +
                "`tauxTva` REAL NOT NULL, `tvaOfferte` INTEGER NOT NULL, `assujettiTva` INTEGER " +
                "NOT NULL, `creeLe` TEXT, `valableJusquau` TEXT, `modifieLe` INTEGER NOT NULL, " +
                "PRIMARY KEY(`id`))",
            "CREATE INDEX IF NOT EXISTS `index_devis_clientId` ON `devis` (`clientId`)",
            "CREATE INDEX IF NOT EXISTS `index_devis_equipementId` ON `devis` " +
                "(`equipementId`)",
            "CREATE TABLE IF NOT EXISTS `lignes_devis` (`id` TEXT NOT NULL, `devisId` TEXT " +
                "NOT NULL, `designation` TEXT NOT NULL, `quantite` REAL NOT NULL, `unite` TEXT " +
                "NOT NULL, `prixUnitaire` REAL NOT NULL, `offerte` INTEGER NOT NULL, " +
                "`deplacement` INTEGER NOT NULL, `rang` INTEGER NOT NULL, `prixAchat` REAL NOT " +
                "NULL, PRIMARY KEY(`id`))",
            "CREATE INDEX IF NOT EXISTS `index_lignes_devis_devisId` ON `lignes_devis` " +
                "(`devisId`)",
            "CREATE TABLE IF NOT EXISTS `parametres` (`id` INTEGER NOT NULL, `technicien` " +
                "TEXT NOT NULL, `attestation` TEXT NOT NULL, `themeSombre` INTEGER NOT NULL, " +
                "`modeGants` INTEGER NOT NULL, `chronoAuto` INTEGER NOT NULL, `tauxHoraire` " +
                "REAL NOT NULL, `coutHoraireInterne` REAL NOT NULL, `tauxTva` REAL NOT NULL, " +
                "`assujettiTva` INTEGER NOT NULL, `entreprise` TEXT NOT NULL, " +
                "`entrepriseAdresse` TEXT NOT NULL, `entrepriseTelephone` TEXT NOT NULL, " +
                "`entrepriseEmail` TEXT NOT NULL, `entrepriseSiret` TEXT NOT NULL, " +
                "`logoFichier` TEXT, `adresseDepart` TEXT NOT NULL, `modeDeplacement` TEXT NOT " +
                "NULL, `prixKm` REAL NOT NULL, `prixHeureTrajet` REAL NOT NULL, " +
                "`minimumDeplacement` REAL NOT NULL, `refacturerPeages` INTEGER NOT NULL, " +
                "`delaiPaiementJours` INTEGER NOT NULL, `tauxPenalitesRetard` REAL NOT NULL, " +
                "`derniereSauvegardeLe` INTEGER, `modifieLe` INTEGER NOT NULL, " +
                "`coefficientMateriel` REAL NOT NULL, PRIMARY KEY(`id`))",
            "CREATE TABLE IF NOT EXISTS `techniciens` (`id` TEXT NOT NULL, `nom` TEXT NOT " +
                "NULL, `modifieLe` INTEGER NOT NULL, PRIMARY KEY(`id`))",
            "CREATE TABLE IF NOT EXISTS `points_checklist` (`id` TEXT NOT NULL, " +
                "`interventionId` TEXT NOT NULL, `libelle` TEXT NOT NULL, `fait` INTEGER NOT " +
                "NULL, `rang` INTEGER NOT NULL, `modifieLe` INTEGER NOT NULL, PRIMARY " +
                "KEY(`id`))",
            "CREATE INDEX IF NOT EXISTS `index_points_checklist_interventionId` ON " +
                "`points_checklist` (`interventionId`)",
            "CREATE TABLE IF NOT EXISTS `prestations` (`id` TEXT NOT NULL, `designation` " +
                "TEXT NOT NULL, `categorie` TEXT NOT NULL, `prixUnitaire` REAL NOT NULL, " +
                "`unite` TEXT NOT NULL, `parUnite` INTEGER NOT NULL DEFAULT 0, `rang` INTEGER " +
                "NOT NULL, `modifieLe` INTEGER NOT NULL, PRIMARY KEY(`id`))",
            "CREATE INDEX IF NOT EXISTS `index_prestations_categorie` ON `prestations` " +
                "(`categorie`)",
            "CREATE TABLE IF NOT EXISTS `verifications_fluide` (`fluide` TEXT NOT NULL, " +
                "`verifieLe` INTEGER NOT NULL, `par` TEXT NOT NULL, PRIMARY KEY(`fluide`))",
            "CREATE TABLE IF NOT EXISTS `trajets` (`id` TEXT NOT NULL, `devisId` TEXT NOT " +
                "NULL, `depart` TEXT NOT NULL, `arrivee` TEXT NOT NULL, `distanceKm` REAL NOT " +
                "NULL, `dureeMinutes` INTEGER NOT NULL, `peages` REAL NOT NULL, `peagesConnus` " +
                "INTEGER NOT NULL, `allerRetour` INTEGER NOT NULL, `offert` INTEGER NOT NULL, " +
                "`origine` TEXT NOT NULL, `calculeLe` INTEGER, `modifieLe` INTEGER NOT NULL, " +
                "PRIMARY KEY(`id`))",
            "CREATE INDEX IF NOT EXISTS `index_trajets_devisId` ON `trajets` (`devisId`)",
            "CREATE TABLE IF NOT EXISTS `factures` (`id` TEXT NOT NULL, `numero` TEXT NOT " +
                "NULL, `clientId` TEXT, `clientNom` TEXT NOT NULL, `clientAdresse` TEXT NOT " +
                "NULL, `interventionId` TEXT, `devisId` TEXT, `equipementNom` TEXT NOT NULL, " +
                "`objet` TEXT NOT NULL, `statut` TEXT NOT NULL, `tauxTva` REAL NOT NULL, " +
                "`tvaOfferte` INTEGER NOT NULL, `assujettiTva` INTEGER NOT NULL, `emiseLe` " +
                "TEXT, `echeanceLe` TEXT, `tauxPenalites` REAL NOT NULL, `payeeLe` TEXT, " +
                "`relanceeLe` TEXT, `modifieLe` INTEGER NOT NULL, PRIMARY KEY(`id`))",
            "CREATE INDEX IF NOT EXISTS `index_factures_clientId` ON `factures` " +
                "(`clientId`)",
            "CREATE INDEX IF NOT EXISTS `index_factures_interventionId` ON `factures` " +
                "(`interventionId`)",
            "CREATE INDEX IF NOT EXISTS `index_factures_devisId` ON `factures` (`devisId`)",
            "CREATE TABLE IF NOT EXISTS `lignes_facture` (`id` TEXT NOT NULL, `factureId` " +
                "TEXT NOT NULL, `designation` TEXT NOT NULL, `quantite` REAL NOT NULL, `unite` " +
                "TEXT NOT NULL, `prixUnitaire` REAL NOT NULL, `offerte` INTEGER NOT NULL, " +
                "`rang` INTEGER NOT NULL, `prixAchat` REAL NOT NULL, PRIMARY KEY(`id`))",
            "CREATE INDEX IF NOT EXISTS `index_lignes_facture_factureId` ON " +
                "`lignes_facture` (`factureId`)",
            "CREATE TABLE IF NOT EXISTS `fournisseurs` (`id` TEXT NOT NULL, `nom` TEXT NOT " +
                "NULL, `categorie` TEXT NOT NULL, `telephone` TEXT NOT NULL, `email` TEXT NOT " +
                "NULL, `adresse` TEXT NOT NULL, `ville` TEXT NOT NULL, `siteCatalogue` TEXT NOT " +
                "NULL, `prefere` INTEGER NOT NULL, `notes` TEXT NOT NULL, `modifieLe` INTEGER " +
                "NOT NULL, PRIMARY KEY(`id`))",
            "CREATE INDEX IF NOT EXISTS `index_fournisseurs_categorie` ON `fournisseurs` " +
                "(`categorie`)",
            "CREATE TABLE IF NOT EXISTS `articles` (`id` TEXT NOT NULL, `reference` TEXT " +
                "NOT NULL, `designation` TEXT NOT NULL, `fournisseurId` TEXT, `fournisseurNom` " +
                "TEXT NOT NULL, `prixAchat` REAL NOT NULL, `prixVente` REAL NOT NULL, `unite` " +
                "TEXT NOT NULL, `modifieLe` INTEGER NOT NULL, PRIMARY KEY(`id`))",
            "CREATE INDEX IF NOT EXISTS `index_articles_fournisseurId` ON `articles` " +
                "(`fournisseurId`)",
            "CREATE INDEX IF NOT EXISTS `index_articles_reference` ON `articles` " +
                "(`reference`)",
            "CREATE TABLE IF NOT EXISTS `stocks` (`id` TEXT NOT NULL, `articleId` TEXT NOT " +
                "NULL, `lieu` TEXT NOT NULL, `quantite` REAL NOT NULL, `minimum` REAL NOT NULL, " +
                "`modifieLe` INTEGER NOT NULL, PRIMARY KEY(`id`))",
            "CREATE UNIQUE INDEX IF NOT EXISTS `index_stocks_articleId_lieu` ON `stocks` " +
                "(`articleId`, `lieu`)",
            "CREATE INDEX IF NOT EXISTS `index_stocks_articleId` ON `stocks` (`articleId`)",
            "CREATE TABLE IF NOT EXISTS `paliers_prestation` (`id` TEXT NOT NULL, " +
                "`prestationId` TEXT NOT NULL, `aPartirDe` INTEGER NOT NULL, `prixUnitaire` " +
                "REAL NOT NULL, `modifieLe` INTEGER NOT NULL, PRIMARY KEY(`id`))",
            "CREATE INDEX IF NOT EXISTS `index_paliers_prestation_prestationId` ON " +
                "`paliers_prestation` (`prestationId`)",
            "CREATE TABLE IF NOT EXISTS `gammes` (`id` TEXT NOT NULL, `libelle` TEXT NOT " +
                "NULL, `periodicite` TEXT NOT NULL, `rang` INTEGER NOT NULL, `modifieLe` " +
                "INTEGER NOT NULL, PRIMARY KEY(`id`))",
            "CREATE TABLE IF NOT EXISTS `points_gamme` (`id` TEXT NOT NULL, `gammeId` TEXT " +
                "NOT NULL, `libelle` TEXT NOT NULL, `rang` INTEGER NOT NULL, `modifieLe` " +
                "INTEGER NOT NULL, PRIMARY KEY(`id`))",
            "CREATE INDEX IF NOT EXISTS `index_points_gamme_gammeId` ON `points_gamme` " +
                "(`gammeId`)",
            "CREATE TABLE IF NOT EXISTS `affectations_gamme` (`id` TEXT NOT NULL, " +
                "`equipementId` TEXT NOT NULL, `gammeId` TEXT NOT NULL, `depuisLe` TEXT NOT " +
                "NULL, `modifieLe` INTEGER NOT NULL, PRIMARY KEY(`id`))",
            "CREATE UNIQUE INDEX IF NOT EXISTS " +
                "`index_affectations_gamme_equipementId_gammeId` ON `affectations_gamme` " +
                "(`equipementId`, `gammeId`)",
            "CREATE INDEX IF NOT EXISTS `index_affectations_gamme_gammeId` ON " +
                "`affectations_gamme` (`gammeId`)",
            "CREATE TABLE IF NOT EXISTS `releves_gamme` (`id` TEXT NOT NULL, `equipementId` " +
                "TEXT, `equipementNom` TEXT NOT NULL, `gammeId` TEXT, `gammeLibelle` TEXT NOT " +
                "NULL, `periodicite` TEXT NOT NULL, `faitLe` TEXT NOT NULL, `technicienId` " +
                "TEXT, `technicienNom` TEXT NOT NULL, `notes` TEXT NOT NULL, `interventionId` " +
                "TEXT, `modifieLe` INTEGER NOT NULL, PRIMARY KEY(`id`))",
            "CREATE INDEX IF NOT EXISTS `index_releves_gamme_equipementId` ON " +
                "`releves_gamme` (`equipementId`)",
            "CREATE INDEX IF NOT EXISTS `index_releves_gamme_gammeId` ON `releves_gamme` " +
                "(`gammeId`)",
            "CREATE INDEX IF NOT EXISTS `index_releves_gamme_faitLe` ON `releves_gamme` " +
                "(`faitLe`)",
        )

        /** Le schéma de la version 22, engendré depuis `22.json` comme les précédents. */
        val DDL_V22: List<String> = listOf(
            "CREATE TABLE IF NOT EXISTS `interventions` (`id` TEXT NOT NULL, `date` " +
                "TEXT NOT NULL, `heure` TEXT NOT NULL, `client` TEXT NOT NULL, `ville` TEXT" +
                " NOT NULL, `typeId` TEXT, `typeLibelle` TEXT NOT NULL, `clientId` TEXT, " +
                "`clientFactureId` TEXT, `clientFactureNom` TEXT NOT NULL, `equipementId` " +
                "TEXT, `equipementNom` TEXT NOT NULL, `statut` TEXT NOT NULL, `notes` TEXT " +
                "NOT NULL, `urgente` INTEGER NOT NULL, `dureeMin` INTEGER NOT NULL, " +
                "`technicienId` TEXT, `technicienNom` TEXT NOT NULL, `numero` TEXT NOT " +
                "NULL, `signatureFichier` TEXT, `signeeLe` INTEGER, `modifieLe` INTEGER NOT" +
                " NULL, `arriveeLe` INTEGER, `demarreLe` INTEGER, `cumuleS` INTEGER NOT " +
                "NULL, PRIMARY KEY(`id`))",
            "CREATE INDEX IF NOT EXISTS `index_interventions_date` ON `interventions` " +
                "(`date`)",
            "CREATE INDEX IF NOT EXISTS `index_interventions_technicienId` ON " +
                "`interventions` (`technicienId`)",
            "CREATE TABLE IF NOT EXISTS `clients` (`id` TEXT NOT NULL, `nom` TEXT NOT " +
                "NULL, `ville` TEXT NOT NULL, `adresse` TEXT NOT NULL, `telephone` TEXT NOT" +
                " NULL, `parentId` TEXT, `modifieLe` INTEGER NOT NULL, PRIMARY KEY(`id`))",
            "CREATE INDEX IF NOT EXISTS `index_clients_parentId` ON `clients` " +
                "(`parentId`)",
            "CREATE TABLE IF NOT EXISTS `types_intervention` (`id` TEXT NOT NULL, " +
                "`libelle` TEXT NOT NULL, `modifieLe` INTEGER NOT NULL, PRIMARY KEY(`id`))",
            "CREATE TABLE IF NOT EXISTS `equipements` (`id` TEXT NOT NULL, `clientId` " +
                "TEXT NOT NULL, `nom` TEXT NOT NULL, `parentId` TEXT, `marque` TEXT NOT " +
                "NULL, `modele` TEXT NOT NULL, `numeroSerie` TEXT NOT NULL, `fluide` TEXT " +
                "NOT NULL, `chargeKg` REAL, `misEnServiceLe` TEXT, `dernierControleLe` " +
                "TEXT, `zone` TEXT NOT NULL, `detecteurFuite` INTEGER NOT NULL, `modifieLe`" +
                " INTEGER NOT NULL, PRIMARY KEY(`id`))",
            "CREATE INDEX IF NOT EXISTS `index_equipements_clientId` ON `equipements` " +
                "(`clientId`)",
            "CREATE INDEX IF NOT EXISTS `index_equipements_parentId` ON `equipements` " +
                "(`parentId`)",
            "CREATE TABLE IF NOT EXISTS `photos` (`id` TEXT NOT NULL, `equipementId` " +
                "TEXT, `interventionId` TEXT, `categorie` TEXT NOT NULL, `fichier` TEXT NOT" +
                " NULL, `legende` TEXT NOT NULL, `priseLe` INTEGER NOT NULL, PRIMARY " +
                "KEY(`id`))",
            "CREATE INDEX IF NOT EXISTS `index_photos_equipementId` ON `photos` " +
                "(`equipementId`)",
            "CREATE INDEX IF NOT EXISTS `index_photos_interventionId` ON `photos` " +
                "(`interventionId`)",
            "CREATE TABLE IF NOT EXISTS `releves` (`id` TEXT NOT NULL, `interventionId`" +
                " TEXT NOT NULL, `equipementId` TEXT, `bpBar` REAL, `hpBar` REAL, " +
                "`surchauffeK` REAL, `sousRefroidissementK` REAL, `releveLe` INTEGER NOT " +
                "NULL, `modifieLe` INTEGER NOT NULL, PRIMARY KEY(`id`))",
            "CREATE INDEX IF NOT EXISTS `index_releves_interventionId` ON `releves` " +
                "(`interventionId`)",
            "CREATE INDEX IF NOT EXISTS `index_releves_equipementId` ON `releves` " +
                "(`equipementId`)",
            "CREATE TABLE IF NOT EXISTS `mouvements_fluide` (`id` TEXT NOT NULL, " +
                "`interventionId` TEXT NOT NULL, `equipementId` TEXT, `fluide` TEXT NOT " +
                "NULL, `sens` TEXT NOT NULL, `masseKg` REAL NOT NULL, `prixAchatKg` REAL " +
                "NOT NULL, `le` INTEGER NOT NULL, `modifieLe` INTEGER NOT NULL, PRIMARY " +
                "KEY(`id`))",
            "CREATE INDEX IF NOT EXISTS `index_mouvements_fluide_interventionId` ON " +
                "`mouvements_fluide` (`interventionId`)",
            "CREATE INDEX IF NOT EXISTS `index_mouvements_fluide_equipementId` ON " +
                "`mouvements_fluide` (`equipementId`)",
            "CREATE TABLE IF NOT EXISTS `pieces_posees` (`id` TEXT NOT NULL, " +
                "`interventionId` TEXT NOT NULL, `designation` TEXT NOT NULL, `reference` " +
                "TEXT NOT NULL, `quantite` REAL NOT NULL, `prixUnitaire` REAL, `prixAchat` " +
                "REAL NOT NULL, `modifieLe` INTEGER NOT NULL, PRIMARY KEY(`id`))",
            "CREATE INDEX IF NOT EXISTS `index_pieces_posees_interventionId` ON " +
                "`pieces_posees` (`interventionId`)",
            "CREATE TABLE IF NOT EXISTS `devis` (`id` TEXT NOT NULL, `numero` TEXT NOT " +
                "NULL, `clientId` TEXT, `clientNom` TEXT NOT NULL, `equipementId` TEXT, " +
                "`equipementNom` TEXT NOT NULL, `objet` TEXT NOT NULL, `statut` TEXT NOT " +
                "NULL, `tauxTva` REAL NOT NULL, `tvaOfferte` INTEGER NOT NULL, " +
                "`assujettiTva` INTEGER NOT NULL, `creeLe` TEXT, `valableJusquau` TEXT, " +
                "`modifieLe` INTEGER NOT NULL, PRIMARY KEY(`id`))",
            "CREATE INDEX IF NOT EXISTS `index_devis_clientId` ON `devis` (`clientId`)",
            "CREATE INDEX IF NOT EXISTS `index_devis_equipementId` ON `devis` " +
                "(`equipementId`)",
            "CREATE TABLE IF NOT EXISTS `lignes_devis` (`id` TEXT NOT NULL, `devisId` " +
                "TEXT NOT NULL, `designation` TEXT NOT NULL, `quantite` REAL NOT NULL, " +
                "`unite` TEXT NOT NULL, `prixUnitaire` REAL NOT NULL, `offerte` INTEGER NOT" +
                " NULL, `deplacement` INTEGER NOT NULL, `rang` INTEGER NOT NULL, " +
                "`prixAchat` REAL NOT NULL, PRIMARY KEY(`id`))",
            "CREATE INDEX IF NOT EXISTS `index_lignes_devis_devisId` ON `lignes_devis` " +
                "(`devisId`)",
            "CREATE TABLE IF NOT EXISTS `parametres` (`id` INTEGER NOT NULL, " +
                "`technicien` TEXT NOT NULL, `attestation` TEXT NOT NULL, `themeSombre` " +
                "INTEGER NOT NULL, `modeGants` INTEGER NOT NULL, `chronoAuto` INTEGER NOT " +
                "NULL, `tauxHoraire` REAL NOT NULL, `coutHoraireInterne` REAL NOT NULL, " +
                "`tauxTva` REAL NOT NULL, `assujettiTva` INTEGER NOT NULL, `entreprise` " +
                "TEXT NOT NULL, `entrepriseAdresse` TEXT NOT NULL, `entrepriseTelephone` " +
                "TEXT NOT NULL, `entrepriseEmail` TEXT NOT NULL, `entrepriseSiret` TEXT NOT" +
                " NULL, `logoFichier` TEXT, `adresseDepart` TEXT NOT NULL, " +
                "`modeDeplacement` TEXT NOT NULL, `prixKm` REAL NOT NULL, `prixHeureTrajet`" +
                " REAL NOT NULL, `minimumDeplacement` REAL NOT NULL, `refacturerPeages` " +
                "INTEGER NOT NULL, `delaiPaiementJours` INTEGER NOT NULL, " +
                "`tauxPenalitesRetard` REAL NOT NULL, `derniereSauvegardeLe` INTEGER, " +
                "`modifieLe` INTEGER NOT NULL, `coefficientMateriel` REAL NOT NULL, PRIMARY" +
                " KEY(`id`))",
            "CREATE TABLE IF NOT EXISTS `techniciens` (`id` TEXT NOT NULL, `nom` TEXT " +
                "NOT NULL, `modifieLe` INTEGER NOT NULL, PRIMARY KEY(`id`))",
            "CREATE TABLE IF NOT EXISTS `points_checklist` (`id` TEXT NOT NULL, " +
                "`interventionId` TEXT NOT NULL, `libelle` TEXT NOT NULL, `fait` INTEGER " +
                "NOT NULL, `rang` INTEGER NOT NULL, `modifieLe` INTEGER NOT NULL, PRIMARY " +
                "KEY(`id`))",
            "CREATE INDEX IF NOT EXISTS `index_points_checklist_interventionId` ON " +
                "`points_checklist` (`interventionId`)",
            "CREATE TABLE IF NOT EXISTS `prestations` (`id` TEXT NOT NULL, " +
                "`designation` TEXT NOT NULL, `categorie` TEXT NOT NULL, `prixUnitaire` " +
                "REAL NOT NULL, `unite` TEXT NOT NULL, `parUnite` INTEGER NOT NULL DEFAULT " +
                "0, `rang` INTEGER NOT NULL, `modifieLe` INTEGER NOT NULL, PRIMARY " +
                "KEY(`id`))",
            "CREATE INDEX IF NOT EXISTS `index_prestations_categorie` ON `prestations` " +
                "(`categorie`)",
            "CREATE TABLE IF NOT EXISTS `verifications_fluide` (`fluide` TEXT NOT NULL," +
                " `verifieLe` INTEGER NOT NULL, `par` TEXT NOT NULL, PRIMARY KEY(`fluide`))",
            "CREATE TABLE IF NOT EXISTS `trajets` (`id` TEXT NOT NULL, `devisId` TEXT " +
                "NOT NULL, `depart` TEXT NOT NULL, `arrivee` TEXT NOT NULL, `distanceKm` " +
                "REAL NOT NULL, `dureeMinutes` INTEGER NOT NULL, `peages` REAL NOT NULL, " +
                "`peagesConnus` INTEGER NOT NULL, `allerRetour` INTEGER NOT NULL, `offert` " +
                "INTEGER NOT NULL, `origine` TEXT NOT NULL, `calculeLe` INTEGER, " +
                "`modifieLe` INTEGER NOT NULL, PRIMARY KEY(`id`))",
            "CREATE INDEX IF NOT EXISTS `index_trajets_devisId` ON `trajets` " +
                "(`devisId`)",
            "CREATE TABLE IF NOT EXISTS `factures` (`id` TEXT NOT NULL, `numero` TEXT " +
                "NOT NULL, `clientId` TEXT, `clientNom` TEXT NOT NULL, `clientAdresse` TEXT" +
                " NOT NULL, `interventionId` TEXT, `devisId` TEXT, `equipementNom` TEXT NOT" +
                " NULL, `objet` TEXT NOT NULL, `statut` TEXT NOT NULL, `tauxTva` REAL NOT " +
                "NULL, `tvaOfferte` INTEGER NOT NULL, `assujettiTva` INTEGER NOT NULL, " +
                "`emiseLe` TEXT, `echeanceLe` TEXT, `tauxPenalites` REAL NOT NULL, " +
                "`payeeLe` TEXT, `relanceeLe` TEXT, `nature` TEXT NOT NULL, " +
                "`factureOrigineId` TEXT, `factureOrigineNumero` TEXT NOT NULL, " +
                "`factureOrigineEmiseLe` TEXT, `modifieLe` INTEGER NOT NULL, PRIMARY " +
                "KEY(`id`))",
            "CREATE INDEX IF NOT EXISTS `index_factures_clientId` ON `factures` " +
                "(`clientId`)",
            "CREATE INDEX IF NOT EXISTS `index_factures_interventionId` ON `factures` " +
                "(`interventionId`)",
            "CREATE INDEX IF NOT EXISTS `index_factures_devisId` ON `factures` " +
                "(`devisId`)",
            "CREATE INDEX IF NOT EXISTS `index_factures_factureOrigineId` ON `factures`" +
                " (`factureOrigineId`)",
            "CREATE TABLE IF NOT EXISTS `lignes_facture` (`id` TEXT NOT NULL, " +
                "`factureId` TEXT NOT NULL, `designation` TEXT NOT NULL, `quantite` REAL " +
                "NOT NULL, `unite` TEXT NOT NULL, `prixUnitaire` REAL NOT NULL, `offerte` " +
                "INTEGER NOT NULL, `rang` INTEGER NOT NULL, `prixAchat` REAL NOT NULL, " +
                "PRIMARY KEY(`id`))",
            "CREATE INDEX IF NOT EXISTS `index_lignes_facture_factureId` ON " +
                "`lignes_facture` (`factureId`)",
            "CREATE TABLE IF NOT EXISTS `fournisseurs` (`id` TEXT NOT NULL, `nom` TEXT " +
                "NOT NULL, `categorie` TEXT NOT NULL, `telephone` TEXT NOT NULL, `email` " +
                "TEXT NOT NULL, `adresse` TEXT NOT NULL, `ville` TEXT NOT NULL, " +
                "`siteCatalogue` TEXT NOT NULL, `prefere` INTEGER NOT NULL, `notes` TEXT " +
                "NOT NULL, `modifieLe` INTEGER NOT NULL, PRIMARY KEY(`id`))",
            "CREATE INDEX IF NOT EXISTS `index_fournisseurs_categorie` ON " +
                "`fournisseurs` (`categorie`)",
            "CREATE TABLE IF NOT EXISTS `articles` (`id` TEXT NOT NULL, `reference` " +
                "TEXT NOT NULL, `designation` TEXT NOT NULL, `fournisseurId` TEXT, " +
                "`fournisseurNom` TEXT NOT NULL, `prixAchat` REAL NOT NULL, `prixVente` " +
                "REAL NOT NULL, `unite` TEXT NOT NULL, `modifieLe` INTEGER NOT NULL, " +
                "PRIMARY KEY(`id`))",
            "CREATE INDEX IF NOT EXISTS `index_articles_fournisseurId` ON `articles` " +
                "(`fournisseurId`)",
            "CREATE INDEX IF NOT EXISTS `index_articles_reference` ON `articles` " +
                "(`reference`)",
            "CREATE TABLE IF NOT EXISTS `stocks` (`id` TEXT NOT NULL, `articleId` TEXT " +
                "NOT NULL, `lieu` TEXT NOT NULL, `quantite` REAL NOT NULL, `minimum` REAL " +
                "NOT NULL, `modifieLe` INTEGER NOT NULL, PRIMARY KEY(`id`))",
            "CREATE UNIQUE INDEX IF NOT EXISTS `index_stocks_articleId_lieu` ON " +
                "`stocks` (`articleId`, `lieu`)",
            "CREATE INDEX IF NOT EXISTS `index_stocks_articleId` ON `stocks` " +
                "(`articleId`)",
            "CREATE TABLE IF NOT EXISTS `paliers_prestation` (`id` TEXT NOT NULL, " +
                "`prestationId` TEXT NOT NULL, `aPartirDe` INTEGER NOT NULL, `prixUnitaire`" +
                " REAL NOT NULL, `modifieLe` INTEGER NOT NULL, PRIMARY KEY(`id`))",
            "CREATE INDEX IF NOT EXISTS `index_paliers_prestation_prestationId` ON " +
                "`paliers_prestation` (`prestationId`)",
            "CREATE TABLE IF NOT EXISTS `gammes` (`id` TEXT NOT NULL, `libelle` TEXT " +
                "NOT NULL, `periodicite` TEXT NOT NULL, `rang` INTEGER NOT NULL, " +
                "`modifieLe` INTEGER NOT NULL, PRIMARY KEY(`id`))",
            "CREATE TABLE IF NOT EXISTS `points_gamme` (`id` TEXT NOT NULL, `gammeId` " +
                "TEXT NOT NULL, `libelle` TEXT NOT NULL, `rang` INTEGER NOT NULL, " +
                "`modifieLe` INTEGER NOT NULL, PRIMARY KEY(`id`))",
            "CREATE INDEX IF NOT EXISTS `index_points_gamme_gammeId` ON `points_gamme` " +
                "(`gammeId`)",
            "CREATE TABLE IF NOT EXISTS `affectations_gamme` (`id` TEXT NOT NULL, " +
                "`equipementId` TEXT NOT NULL, `gammeId` TEXT NOT NULL, `depuisLe` TEXT NOT" +
                " NULL, `modifieLe` INTEGER NOT NULL, PRIMARY KEY(`id`))",
            "CREATE UNIQUE INDEX IF NOT EXISTS " +
                "`index_affectations_gamme_equipementId_gammeId` ON `affectations_gamme` " +
                "(`equipementId`, `gammeId`)",
            "CREATE INDEX IF NOT EXISTS `index_affectations_gamme_gammeId` ON " +
                "`affectations_gamme` (`gammeId`)",
            "CREATE TABLE IF NOT EXISTS `releves_gamme` (`id` TEXT NOT NULL, " +
                "`equipementId` TEXT, `equipementNom` TEXT NOT NULL, `gammeId` TEXT, " +
                "`gammeLibelle` TEXT NOT NULL, `periodicite` TEXT NOT NULL, `faitLe` TEXT " +
                "NOT NULL, `technicienId` TEXT, `technicienNom` TEXT NOT NULL, `notes` TEXT" +
                " NOT NULL, `interventionId` TEXT, `modifieLe` INTEGER NOT NULL, PRIMARY " +
                "KEY(`id`))",
            "CREATE INDEX IF NOT EXISTS `index_releves_gamme_equipementId` ON " +
                "`releves_gamme` (`equipementId`)",
            "CREATE INDEX IF NOT EXISTS `index_releves_gamme_gammeId` ON " +
                "`releves_gamme` (`gammeId`)",
            "CREATE INDEX IF NOT EXISTS `index_releves_gamme_faitLe` ON `releves_gamme`" +
                " (`faitLe`)",
        )

        val DDL_V19: List<String> = listOf(
            "CREATE TABLE IF NOT EXISTS `interventions` (`id` TEXT NOT NULL, `date` TEXT " +
                "NOT NULL, `heure` TEXT NOT NULL, `client` TEXT NOT NULL, `ville` TEXT NOT " +
                "NULL, `typeId` TEXT, `typeLibelle` TEXT NOT NULL, `clientId` TEXT, " +
                "`clientFactureId` TEXT, `clientFactureNom` TEXT NOT NULL, `equipementId` TEXT, " +
                "`equipementNom` TEXT NOT NULL, `statut` TEXT NOT NULL, `notes` TEXT NOT NULL, " +
                "`urgente` INTEGER NOT NULL, `dureeMin` INTEGER NOT NULL, `technicienId` TEXT, " +
                "`technicienNom` TEXT NOT NULL, `numero` TEXT NOT NULL, `signatureFichier` " +
                "TEXT, `signeeLe` INTEGER, `modifieLe` INTEGER NOT NULL, `arriveeLe` INTEGER, " +
                "`demarreLe` INTEGER, `cumuleS` INTEGER NOT NULL, PRIMARY KEY(`id`))",
            "CREATE INDEX IF NOT EXISTS `index_interventions_date` ON `interventions` " +
                "(`date`)",
            "CREATE INDEX IF NOT EXISTS `index_interventions_technicienId` ON " +
                "`interventions` (`technicienId`)",
            "CREATE TABLE IF NOT EXISTS `clients` (`id` TEXT NOT NULL, `nom` TEXT NOT NULL, " +
                "`ville` TEXT NOT NULL, `adresse` TEXT NOT NULL, `telephone` TEXT NOT NULL, " +
                "`parentId` TEXT, `modifieLe` INTEGER NOT NULL, PRIMARY KEY(`id`))",
            "CREATE INDEX IF NOT EXISTS `index_clients_parentId` ON `clients` (`parentId`)",
            "CREATE TABLE IF NOT EXISTS `types_intervention` (`id` TEXT NOT NULL, `libelle` " +
                "TEXT NOT NULL, `modifieLe` INTEGER NOT NULL, PRIMARY KEY(`id`))",
            "CREATE TABLE IF NOT EXISTS `equipements` (`id` TEXT NOT NULL, `clientId` TEXT " +
                "NOT NULL, `nom` TEXT NOT NULL, `parentId` TEXT, `marque` TEXT NOT NULL, " +
                "`modele` TEXT NOT NULL, `numeroSerie` TEXT NOT NULL, `fluide` TEXT NOT NULL, " +
                "`chargeKg` REAL, `misEnServiceLe` TEXT, `dernierControleLe` TEXT, `zone` TEXT " +
                "NOT NULL, `modifieLe` INTEGER NOT NULL, PRIMARY KEY(`id`))",
            "CREATE INDEX IF NOT EXISTS `index_equipements_clientId` ON `equipements` " +
                "(`clientId`)",
            "CREATE INDEX IF NOT EXISTS `index_equipements_parentId` ON `equipements` " +
                "(`parentId`)",
            "CREATE TABLE IF NOT EXISTS `photos` (`id` TEXT NOT NULL, `equipementId` TEXT, " +
                "`interventionId` TEXT, `categorie` TEXT NOT NULL, `fichier` TEXT NOT NULL, " +
                "`legende` TEXT NOT NULL, `priseLe` INTEGER NOT NULL, PRIMARY KEY(`id`))",
            "CREATE INDEX IF NOT EXISTS `index_photos_equipementId` ON `photos` " +
                "(`equipementId`)",
            "CREATE INDEX IF NOT EXISTS `index_photos_interventionId` ON `photos` " +
                "(`interventionId`)",
            "CREATE TABLE IF NOT EXISTS `releves` (`id` TEXT NOT NULL, `interventionId` " +
                "TEXT NOT NULL, `equipementId` TEXT, `bpBar` REAL, `hpBar` REAL, `surchauffeK` " +
                "REAL, `sousRefroidissementK` REAL, `releveLe` INTEGER NOT NULL, `modifieLe` " +
                "INTEGER NOT NULL, PRIMARY KEY(`id`))",
            "CREATE INDEX IF NOT EXISTS `index_releves_interventionId` ON `releves` " +
                "(`interventionId`)",
            "CREATE INDEX IF NOT EXISTS `index_releves_equipementId` ON `releves` " +
                "(`equipementId`)",
            "CREATE TABLE IF NOT EXISTS `mouvements_fluide` (`id` TEXT NOT NULL, " +
                "`interventionId` TEXT NOT NULL, `equipementId` TEXT, `fluide` TEXT NOT NULL, " +
                "`sens` TEXT NOT NULL, `masseKg` REAL NOT NULL, `prixAchatKg` REAL NOT NULL, " +
                "`le` INTEGER NOT NULL, `modifieLe` INTEGER NOT NULL, PRIMARY KEY(`id`))",
            "CREATE INDEX IF NOT EXISTS `index_mouvements_fluide_interventionId` ON " +
                "`mouvements_fluide` (`interventionId`)",
            "CREATE INDEX IF NOT EXISTS `index_mouvements_fluide_equipementId` ON " +
                "`mouvements_fluide` (`equipementId`)",
            "CREATE TABLE IF NOT EXISTS `pieces_posees` (`id` TEXT NOT NULL, " +
                "`interventionId` TEXT NOT NULL, `designation` TEXT NOT NULL, `reference` TEXT " +
                "NOT NULL, `quantite` REAL NOT NULL, `prixUnitaire` REAL, `prixAchat` REAL NOT " +
                "NULL, `modifieLe` INTEGER NOT NULL, PRIMARY KEY(`id`))",
            "CREATE INDEX IF NOT EXISTS `index_pieces_posees_interventionId` ON " +
                "`pieces_posees` (`interventionId`)",
            "CREATE TABLE IF NOT EXISTS `devis` (`id` TEXT NOT NULL, `numero` TEXT NOT " +
                "NULL, `clientId` TEXT, `clientNom` TEXT NOT NULL, `equipementId` TEXT, " +
                "`equipementNom` TEXT NOT NULL, `objet` TEXT NOT NULL, `statut` TEXT NOT NULL, " +
                "`tauxTva` REAL NOT NULL, `tvaOfferte` INTEGER NOT NULL, `assujettiTva` INTEGER " +
                "NOT NULL, `creeLe` TEXT, `valableJusquau` TEXT, `modifieLe` INTEGER NOT NULL, " +
                "PRIMARY KEY(`id`))",
            "CREATE INDEX IF NOT EXISTS `index_devis_clientId` ON `devis` (`clientId`)",
            "CREATE INDEX IF NOT EXISTS `index_devis_equipementId` ON `devis` " +
                "(`equipementId`)",
            "CREATE TABLE IF NOT EXISTS `lignes_devis` (`id` TEXT NOT NULL, `devisId` TEXT " +
                "NOT NULL, `designation` TEXT NOT NULL, `quantite` REAL NOT NULL, `unite` TEXT " +
                "NOT NULL, `prixUnitaire` REAL NOT NULL, `offerte` INTEGER NOT NULL, " +
                "`deplacement` INTEGER NOT NULL, `rang` INTEGER NOT NULL, `prixAchat` REAL NOT " +
                "NULL, PRIMARY KEY(`id`))",
            "CREATE INDEX IF NOT EXISTS `index_lignes_devis_devisId` ON `lignes_devis` " +
                "(`devisId`)",
            "CREATE TABLE IF NOT EXISTS `parametres` (`id` INTEGER NOT NULL, `technicien` " +
                "TEXT NOT NULL, `attestation` TEXT NOT NULL, `themeSombre` INTEGER NOT NULL, " +
                "`modeGants` INTEGER NOT NULL, `chronoAuto` INTEGER NOT NULL, `tauxHoraire` " +
                "REAL NOT NULL, `coutHoraireInterne` REAL NOT NULL, `tauxTva` REAL NOT NULL, " +
                "`assujettiTva` INTEGER NOT NULL, `entreprise` TEXT NOT NULL, " +
                "`entrepriseAdresse` TEXT NOT NULL, `entrepriseTelephone` TEXT NOT NULL, " +
                "`entrepriseEmail` TEXT NOT NULL, `entrepriseSiret` TEXT NOT NULL, " +
                "`logoFichier` TEXT, `adresseDepart` TEXT NOT NULL, `modeDeplacement` TEXT NOT " +
                "NULL, `prixKm` REAL NOT NULL, `prixHeureTrajet` REAL NOT NULL, " +
                "`minimumDeplacement` REAL NOT NULL, `refacturerPeages` INTEGER NOT NULL, " +
                "`delaiPaiementJours` INTEGER NOT NULL, `tauxPenalitesRetard` REAL NOT NULL, " +
                "`derniereSauvegardeLe` INTEGER, `modifieLe` INTEGER NOT NULL, " +
                "`coefficientMateriel` REAL NOT NULL, PRIMARY KEY(`id`))",
            "CREATE TABLE IF NOT EXISTS `techniciens` (`id` TEXT NOT NULL, `nom` TEXT NOT " +
                "NULL, `modifieLe` INTEGER NOT NULL, PRIMARY KEY(`id`))",
            "CREATE TABLE IF NOT EXISTS `points_checklist` (`id` TEXT NOT NULL, " +
                "`interventionId` TEXT NOT NULL, `libelle` TEXT NOT NULL, `fait` INTEGER NOT " +
                "NULL, `rang` INTEGER NOT NULL, `modifieLe` INTEGER NOT NULL, PRIMARY " +
                "KEY(`id`))",
            "CREATE INDEX IF NOT EXISTS `index_points_checklist_interventionId` ON " +
                "`points_checklist` (`interventionId`)",
            "CREATE TABLE IF NOT EXISTS `prestations` (`id` TEXT NOT NULL, `designation` " +
                "TEXT NOT NULL, `categorie` TEXT NOT NULL, `prixUnitaire` REAL NOT NULL, " +
                "`unite` TEXT NOT NULL, `parUnite` INTEGER NOT NULL DEFAULT 0, `rang` INTEGER " +
                "NOT NULL, `modifieLe` INTEGER NOT NULL, PRIMARY KEY(`id`))",
            "CREATE INDEX IF NOT EXISTS `index_prestations_categorie` ON `prestations` " +
                "(`categorie`)",
            "CREATE TABLE IF NOT EXISTS `verifications_fluide` (`fluide` TEXT NOT NULL, " +
                "`verifieLe` INTEGER NOT NULL, `par` TEXT NOT NULL, PRIMARY KEY(`fluide`))",
            "CREATE TABLE IF NOT EXISTS `trajets` (`id` TEXT NOT NULL, `devisId` TEXT NOT " +
                "NULL, `depart` TEXT NOT NULL, `arrivee` TEXT NOT NULL, `distanceKm` REAL NOT " +
                "NULL, `dureeMinutes` INTEGER NOT NULL, `peages` REAL NOT NULL, `peagesConnus` " +
                "INTEGER NOT NULL, `allerRetour` INTEGER NOT NULL, `offert` INTEGER NOT NULL, " +
                "`origine` TEXT NOT NULL, `calculeLe` INTEGER, `modifieLe` INTEGER NOT NULL, " +
                "PRIMARY KEY(`id`))",
            "CREATE INDEX IF NOT EXISTS `index_trajets_devisId` ON `trajets` (`devisId`)",
            "CREATE TABLE IF NOT EXISTS `factures` (`id` TEXT NOT NULL, `numero` TEXT NOT " +
                "NULL, `clientId` TEXT, `clientNom` TEXT NOT NULL, `clientAdresse` TEXT NOT " +
                "NULL, `interventionId` TEXT, `devisId` TEXT, `equipementNom` TEXT NOT NULL, " +
                "`objet` TEXT NOT NULL, `statut` TEXT NOT NULL, `tauxTva` REAL NOT NULL, " +
                "`tvaOfferte` INTEGER NOT NULL, `assujettiTva` INTEGER NOT NULL, `emiseLe` " +
                "TEXT, `echeanceLe` TEXT, `tauxPenalites` REAL NOT NULL, `payeeLe` TEXT, " +
                "`relanceeLe` TEXT, `modifieLe` INTEGER NOT NULL, PRIMARY KEY(`id`))",
            "CREATE INDEX IF NOT EXISTS `index_factures_clientId` ON `factures` " +
                "(`clientId`)",
            "CREATE INDEX IF NOT EXISTS `index_factures_interventionId` ON `factures` " +
                "(`interventionId`)",
            "CREATE INDEX IF NOT EXISTS `index_factures_devisId` ON `factures` (`devisId`)",
            "CREATE TABLE IF NOT EXISTS `lignes_facture` (`id` TEXT NOT NULL, `factureId` " +
                "TEXT NOT NULL, `designation` TEXT NOT NULL, `quantite` REAL NOT NULL, `unite` " +
                "TEXT NOT NULL, `prixUnitaire` REAL NOT NULL, `offerte` INTEGER NOT NULL, " +
                "`rang` INTEGER NOT NULL, `prixAchat` REAL NOT NULL, PRIMARY KEY(`id`))",
            "CREATE INDEX IF NOT EXISTS `index_lignes_facture_factureId` ON " +
                "`lignes_facture` (`factureId`)",
            "CREATE TABLE IF NOT EXISTS `fournisseurs` (`id` TEXT NOT NULL, `nom` TEXT NOT " +
                "NULL, `categorie` TEXT NOT NULL, `telephone` TEXT NOT NULL, `email` TEXT NOT " +
                "NULL, `adresse` TEXT NOT NULL, `ville` TEXT NOT NULL, `siteCatalogue` TEXT NOT " +
                "NULL, `prefere` INTEGER NOT NULL, `notes` TEXT NOT NULL, `modifieLe` INTEGER " +
                "NOT NULL, PRIMARY KEY(`id`))",
            "CREATE INDEX IF NOT EXISTS `index_fournisseurs_categorie` ON `fournisseurs` " +
                "(`categorie`)",
            "CREATE TABLE IF NOT EXISTS `articles` (`id` TEXT NOT NULL, `reference` TEXT " +
                "NOT NULL, `designation` TEXT NOT NULL, `fournisseurId` TEXT, `fournisseurNom` " +
                "TEXT NOT NULL, `prixAchat` REAL NOT NULL, `prixVente` REAL NOT NULL, `unite` " +
                "TEXT NOT NULL, `modifieLe` INTEGER NOT NULL, PRIMARY KEY(`id`))",
            "CREATE INDEX IF NOT EXISTS `index_articles_fournisseurId` ON `articles` " +
                "(`fournisseurId`)",
            "CREATE INDEX IF NOT EXISTS `index_articles_reference` ON `articles` " +
                "(`reference`)",
            "CREATE TABLE IF NOT EXISTS `stocks` (`id` TEXT NOT NULL, `articleId` TEXT NOT " +
                "NULL, `lieu` TEXT NOT NULL, `quantite` REAL NOT NULL, `minimum` REAL NOT NULL, " +
                "`modifieLe` INTEGER NOT NULL, PRIMARY KEY(`id`))",
            "CREATE UNIQUE INDEX IF NOT EXISTS `index_stocks_articleId_lieu` ON `stocks` " +
                "(`articleId`, `lieu`)",
            "CREATE INDEX IF NOT EXISTS `index_stocks_articleId` ON `stocks` (`articleId`)",
            "CREATE TABLE IF NOT EXISTS `paliers_prestation` (`id` TEXT NOT NULL, " +
                "`prestationId` TEXT NOT NULL, `aPartirDe` INTEGER NOT NULL, `prixUnitaire` " +
                "REAL NOT NULL, `modifieLe` INTEGER NOT NULL, PRIMARY KEY(`id`))",
            "CREATE INDEX IF NOT EXISTS `index_paliers_prestation_prestationId` ON " +
                "`paliers_prestation` (`prestationId`)",
            "CREATE TABLE IF NOT EXISTS `gammes` (`id` TEXT NOT NULL, `libelle` TEXT NOT " +
                "NULL, `periodicite` TEXT NOT NULL, `rang` INTEGER NOT NULL, `modifieLe` " +
                "INTEGER NOT NULL, PRIMARY KEY(`id`))",
            "CREATE TABLE IF NOT EXISTS `points_gamme` (`id` TEXT NOT NULL, `gammeId` TEXT " +
                "NOT NULL, `libelle` TEXT NOT NULL, `rang` INTEGER NOT NULL, `modifieLe` " +
                "INTEGER NOT NULL, PRIMARY KEY(`id`))",
            "CREATE INDEX IF NOT EXISTS `index_points_gamme_gammeId` ON `points_gamme` " +
                "(`gammeId`)",
            "CREATE TABLE IF NOT EXISTS `affectations_gamme` (`id` TEXT NOT NULL, " +
                "`equipementId` TEXT NOT NULL, `gammeId` TEXT NOT NULL, `depuisLe` TEXT NOT " +
                "NULL, `modifieLe` INTEGER NOT NULL, PRIMARY KEY(`id`))",
            "CREATE UNIQUE INDEX IF NOT EXISTS " +
                "`index_affectations_gamme_equipementId_gammeId` ON `affectations_gamme` " +
                "(`equipementId`, `gammeId`)",
            "CREATE INDEX IF NOT EXISTS `index_affectations_gamme_gammeId` ON " +
                "`affectations_gamme` (`gammeId`)",
            "CREATE TABLE IF NOT EXISTS `releves_gamme` (`id` TEXT NOT NULL, `equipementId` " +
                "TEXT, `equipementNom` TEXT NOT NULL, `gammeId` TEXT, `gammeLibelle` TEXT NOT " +
                "NULL, `periodicite` TEXT NOT NULL, `faitLe` TEXT NOT NULL, `technicienId` " +
                "TEXT, `technicienNom` TEXT NOT NULL, `notes` TEXT NOT NULL, `interventionId` " +
                "TEXT, `modifieLe` INTEGER NOT NULL, PRIMARY KEY(`id`))",
            "CREATE INDEX IF NOT EXISTS `index_releves_gamme_equipementId` ON " +
                "`releves_gamme` (`equipementId`)",
            "CREATE INDEX IF NOT EXISTS `index_releves_gamme_gammeId` ON `releves_gamme` " +
                "(`gammeId`)",
            "CREATE INDEX IF NOT EXISTS `index_releves_gamme_faitLe` ON `releves_gamme` " +
                "(`faitLe`)",
        )

        val DDL_V18: List<String> = listOf(
            "CREATE TABLE IF NOT EXISTS `interventions` (`id` TEXT NOT NULL, `date` TEXT " +
                "NOT NULL, `heure` TEXT NOT NULL, `client` TEXT NOT NULL, `ville` TEXT NOT " +
                "NULL, `typeId` TEXT, `typeLibelle` TEXT NOT NULL, `clientId` TEXT, " +
                "`clientFactureId` TEXT, `clientFactureNom` TEXT NOT NULL, `equipementId` TEXT, " +
                "`equipementNom` TEXT NOT NULL, `statut` TEXT NOT NULL, `notes` TEXT NOT NULL, " +
                "`urgente` INTEGER NOT NULL, `dureeMin` INTEGER NOT NULL, `technicienId` TEXT, " +
                "`technicienNom` TEXT NOT NULL, `numero` TEXT NOT NULL, `signatureFichier` " +
                "TEXT, `signeeLe` INTEGER, `modifieLe` INTEGER NOT NULL, `arriveeLe` INTEGER, " +
                "`demarreLe` INTEGER, `cumuleS` INTEGER NOT NULL, PRIMARY KEY(`id`))",
            "CREATE INDEX IF NOT EXISTS `index_interventions_date` ON `interventions` " +
                "(`date`)",
            "CREATE INDEX IF NOT EXISTS `index_interventions_technicienId` ON " +
                "`interventions` (`technicienId`)",
            "CREATE TABLE IF NOT EXISTS `clients` (`id` TEXT NOT NULL, `nom` TEXT NOT NULL, " +
                "`ville` TEXT NOT NULL, `adresse` TEXT NOT NULL, `telephone` TEXT NOT NULL, " +
                "`parentId` TEXT, `modifieLe` INTEGER NOT NULL, PRIMARY KEY(`id`))",
            "CREATE INDEX IF NOT EXISTS `index_clients_parentId` ON `clients` (`parentId`)",
            "CREATE TABLE IF NOT EXISTS `types_intervention` (`id` TEXT NOT NULL, `libelle` " +
                "TEXT NOT NULL, `modifieLe` INTEGER NOT NULL, PRIMARY KEY(`id`))",
            "CREATE TABLE IF NOT EXISTS `equipements` (`id` TEXT NOT NULL, `clientId` TEXT " +
                "NOT NULL, `nom` TEXT NOT NULL, `parentId` TEXT, `marque` TEXT NOT NULL, " +
                "`modele` TEXT NOT NULL, `numeroSerie` TEXT NOT NULL, `fluide` TEXT NOT NULL, " +
                "`chargeKg` REAL, `misEnServiceLe` TEXT, `dernierControleLe` TEXT, `modifieLe` " +
                "INTEGER NOT NULL, PRIMARY KEY(`id`))",
            "CREATE INDEX IF NOT EXISTS `index_equipements_clientId` ON `equipements` " +
                "(`clientId`)",
            "CREATE INDEX IF NOT EXISTS `index_equipements_parentId` ON `equipements` " +
                "(`parentId`)",
            "CREATE TABLE IF NOT EXISTS `photos` (`id` TEXT NOT NULL, `equipementId` TEXT, " +
                "`interventionId` TEXT, `categorie` TEXT NOT NULL, `fichier` TEXT NOT NULL, " +
                "`legende` TEXT NOT NULL, `priseLe` INTEGER NOT NULL, PRIMARY KEY(`id`))",
            "CREATE INDEX IF NOT EXISTS `index_photos_equipementId` ON `photos` " +
                "(`equipementId`)",
            "CREATE INDEX IF NOT EXISTS `index_photos_interventionId` ON `photos` " +
                "(`interventionId`)",
            "CREATE TABLE IF NOT EXISTS `releves` (`id` TEXT NOT NULL, `interventionId` " +
                "TEXT NOT NULL, `equipementId` TEXT, `bpBar` REAL, `hpBar` REAL, `surchauffeK` " +
                "REAL, `sousRefroidissementK` REAL, `releveLe` INTEGER NOT NULL, `modifieLe` " +
                "INTEGER NOT NULL, PRIMARY KEY(`id`))",
            "CREATE INDEX IF NOT EXISTS `index_releves_interventionId` ON `releves` " +
                "(`interventionId`)",
            "CREATE INDEX IF NOT EXISTS `index_releves_equipementId` ON `releves` " +
                "(`equipementId`)",
            "CREATE TABLE IF NOT EXISTS `mouvements_fluide` (`id` TEXT NOT NULL, " +
                "`interventionId` TEXT NOT NULL, `equipementId` TEXT, `fluide` TEXT NOT NULL, " +
                "`sens` TEXT NOT NULL, `masseKg` REAL NOT NULL, `prixAchatKg` REAL NOT NULL, " +
                "`le` INTEGER NOT NULL, `modifieLe` INTEGER NOT NULL, PRIMARY KEY(`id`))",
            "CREATE INDEX IF NOT EXISTS `index_mouvements_fluide_interventionId` ON " +
                "`mouvements_fluide` (`interventionId`)",
            "CREATE INDEX IF NOT EXISTS `index_mouvements_fluide_equipementId` ON " +
                "`mouvements_fluide` (`equipementId`)",
            "CREATE TABLE IF NOT EXISTS `pieces_posees` (`id` TEXT NOT NULL, " +
                "`interventionId` TEXT NOT NULL, `designation` TEXT NOT NULL, `reference` TEXT " +
                "NOT NULL, `quantite` REAL NOT NULL, `prixUnitaire` REAL, `prixAchat` REAL NOT " +
                "NULL, `modifieLe` INTEGER NOT NULL, PRIMARY KEY(`id`))",
            "CREATE INDEX IF NOT EXISTS `index_pieces_posees_interventionId` ON " +
                "`pieces_posees` (`interventionId`)",
            "CREATE TABLE IF NOT EXISTS `devis` (`id` TEXT NOT NULL, `numero` TEXT NOT " +
                "NULL, `clientId` TEXT, `clientNom` TEXT NOT NULL, `equipementId` TEXT, " +
                "`equipementNom` TEXT NOT NULL, `objet` TEXT NOT NULL, `statut` TEXT NOT NULL, " +
                "`tauxTva` REAL NOT NULL, `tvaOfferte` INTEGER NOT NULL, `assujettiTva` INTEGER " +
                "NOT NULL, `creeLe` TEXT, `valableJusquau` TEXT, `modifieLe` INTEGER NOT NULL, " +
                "PRIMARY KEY(`id`))",
            "CREATE INDEX IF NOT EXISTS `index_devis_clientId` ON `devis` (`clientId`)",
            "CREATE INDEX IF NOT EXISTS `index_devis_equipementId` ON `devis` " +
                "(`equipementId`)",
            "CREATE TABLE IF NOT EXISTS `lignes_devis` (`id` TEXT NOT NULL, `devisId` TEXT " +
                "NOT NULL, `designation` TEXT NOT NULL, `quantite` REAL NOT NULL, `unite` TEXT " +
                "NOT NULL, `prixUnitaire` REAL NOT NULL, `offerte` INTEGER NOT NULL, " +
                "`deplacement` INTEGER NOT NULL, `rang` INTEGER NOT NULL, `prixAchat` REAL NOT " +
                "NULL, PRIMARY KEY(`id`))",
            "CREATE INDEX IF NOT EXISTS `index_lignes_devis_devisId` ON `lignes_devis` " +
                "(`devisId`)",
            "CREATE TABLE IF NOT EXISTS `parametres` (`id` INTEGER NOT NULL, `technicien` " +
                "TEXT NOT NULL, `attestation` TEXT NOT NULL, `themeSombre` INTEGER NOT NULL, " +
                "`modeGants` INTEGER NOT NULL, `chronoAuto` INTEGER NOT NULL, `tauxHoraire` " +
                "REAL NOT NULL, `coutHoraireInterne` REAL NOT NULL, `tauxTva` REAL NOT NULL, " +
                "`assujettiTva` INTEGER NOT NULL, `entreprise` TEXT NOT NULL, " +
                "`entrepriseAdresse` TEXT NOT NULL, `entrepriseTelephone` TEXT NOT NULL, " +
                "`entrepriseEmail` TEXT NOT NULL, `entrepriseSiret` TEXT NOT NULL, " +
                "`logoFichier` TEXT, `adresseDepart` TEXT NOT NULL, `modeDeplacement` TEXT NOT " +
                "NULL, `prixKm` REAL NOT NULL, `prixHeureTrajet` REAL NOT NULL, " +
                "`minimumDeplacement` REAL NOT NULL, `refacturerPeages` INTEGER NOT NULL, " +
                "`delaiPaiementJours` INTEGER NOT NULL, `tauxPenalitesRetard` REAL NOT NULL, " +
                "`derniereSauvegardeLe` INTEGER, `modifieLe` INTEGER NOT NULL, " +
                "`coefficientMateriel` REAL NOT NULL, PRIMARY KEY(`id`))",
            "CREATE TABLE IF NOT EXISTS `techniciens` (`id` TEXT NOT NULL, `nom` TEXT NOT " +
                "NULL, `modifieLe` INTEGER NOT NULL, PRIMARY KEY(`id`))",
            "CREATE TABLE IF NOT EXISTS `points_checklist` (`id` TEXT NOT NULL, " +
                "`interventionId` TEXT NOT NULL, `libelle` TEXT NOT NULL, `fait` INTEGER NOT " +
                "NULL, `rang` INTEGER NOT NULL, `modifieLe` INTEGER NOT NULL, PRIMARY " +
                "KEY(`id`))",
            "CREATE INDEX IF NOT EXISTS `index_points_checklist_interventionId` ON " +
                "`points_checklist` (`interventionId`)",
            "CREATE TABLE IF NOT EXISTS `prestations` (`id` TEXT NOT NULL, `designation` " +
                "TEXT NOT NULL, `categorie` TEXT NOT NULL, `prixUnitaire` REAL NOT NULL, " +
                "`unite` TEXT NOT NULL, `parUnite` INTEGER NOT NULL DEFAULT 0, `rang` INTEGER " +
                "NOT NULL, `modifieLe` INTEGER NOT NULL, PRIMARY KEY(`id`))",
            "CREATE INDEX IF NOT EXISTS `index_prestations_categorie` ON `prestations` " +
                "(`categorie`)",
            "CREATE TABLE IF NOT EXISTS `verifications_fluide` (`fluide` TEXT NOT NULL, " +
                "`verifieLe` INTEGER NOT NULL, `par` TEXT NOT NULL, PRIMARY KEY(`fluide`))",
            "CREATE TABLE IF NOT EXISTS `trajets` (`id` TEXT NOT NULL, `devisId` TEXT NOT " +
                "NULL, `depart` TEXT NOT NULL, `arrivee` TEXT NOT NULL, `distanceKm` REAL NOT " +
                "NULL, `dureeMinutes` INTEGER NOT NULL, `peages` REAL NOT NULL, `peagesConnus` " +
                "INTEGER NOT NULL, `allerRetour` INTEGER NOT NULL, `offert` INTEGER NOT NULL, " +
                "`origine` TEXT NOT NULL, `calculeLe` INTEGER, `modifieLe` INTEGER NOT NULL, " +
                "PRIMARY KEY(`id`))",
            "CREATE INDEX IF NOT EXISTS `index_trajets_devisId` ON `trajets` (`devisId`)",
            "CREATE TABLE IF NOT EXISTS `factures` (`id` TEXT NOT NULL, `numero` TEXT NOT " +
                "NULL, `clientId` TEXT, `clientNom` TEXT NOT NULL, `clientAdresse` TEXT NOT " +
                "NULL, `interventionId` TEXT, `devisId` TEXT, `equipementNom` TEXT NOT NULL, " +
                "`objet` TEXT NOT NULL, `statut` TEXT NOT NULL, `tauxTva` REAL NOT NULL, " +
                "`tvaOfferte` INTEGER NOT NULL, `assujettiTva` INTEGER NOT NULL, `emiseLe` " +
                "TEXT, `echeanceLe` TEXT, `tauxPenalites` REAL NOT NULL, `payeeLe` TEXT, " +
                "`relanceeLe` TEXT, `modifieLe` INTEGER NOT NULL, PRIMARY KEY(`id`))",
            "CREATE INDEX IF NOT EXISTS `index_factures_clientId` ON `factures` " +
                "(`clientId`)",
            "CREATE INDEX IF NOT EXISTS `index_factures_interventionId` ON `factures` " +
                "(`interventionId`)",
            "CREATE INDEX IF NOT EXISTS `index_factures_devisId` ON `factures` (`devisId`)",
            "CREATE TABLE IF NOT EXISTS `lignes_facture` (`id` TEXT NOT NULL, `factureId` " +
                "TEXT NOT NULL, `designation` TEXT NOT NULL, `quantite` REAL NOT NULL, `unite` " +
                "TEXT NOT NULL, `prixUnitaire` REAL NOT NULL, `offerte` INTEGER NOT NULL, " +
                "`rang` INTEGER NOT NULL, `prixAchat` REAL NOT NULL, PRIMARY KEY(`id`))",
            "CREATE INDEX IF NOT EXISTS `index_lignes_facture_factureId` ON " +
                "`lignes_facture` (`factureId`)",
            "CREATE TABLE IF NOT EXISTS `fournisseurs` (`id` TEXT NOT NULL, `nom` TEXT NOT " +
                "NULL, `categorie` TEXT NOT NULL, `telephone` TEXT NOT NULL, `email` TEXT NOT " +
                "NULL, `adresse` TEXT NOT NULL, `ville` TEXT NOT NULL, `siteCatalogue` TEXT NOT " +
                "NULL, `prefere` INTEGER NOT NULL, `notes` TEXT NOT NULL, `modifieLe` INTEGER " +
                "NOT NULL, PRIMARY KEY(`id`))",
            "CREATE INDEX IF NOT EXISTS `index_fournisseurs_categorie` ON `fournisseurs` " +
                "(`categorie`)",
            "CREATE TABLE IF NOT EXISTS `articles` (`id` TEXT NOT NULL, `reference` TEXT " +
                "NOT NULL, `designation` TEXT NOT NULL, `fournisseurId` TEXT, `fournisseurNom` " +
                "TEXT NOT NULL, `prixAchat` REAL NOT NULL, `prixVente` REAL NOT NULL, `unite` " +
                "TEXT NOT NULL, `modifieLe` INTEGER NOT NULL, PRIMARY KEY(`id`))",
            "CREATE INDEX IF NOT EXISTS `index_articles_fournisseurId` ON `articles` " +
                "(`fournisseurId`)",
            "CREATE INDEX IF NOT EXISTS `index_articles_reference` ON `articles` " +
                "(`reference`)",
            "CREATE TABLE IF NOT EXISTS `stocks` (`id` TEXT NOT NULL, `articleId` TEXT NOT " +
                "NULL, `lieu` TEXT NOT NULL, `quantite` REAL NOT NULL, `minimum` REAL NOT NULL, " +
                "`modifieLe` INTEGER NOT NULL, PRIMARY KEY(`id`))",
            "CREATE UNIQUE INDEX IF NOT EXISTS `index_stocks_articleId_lieu` ON `stocks` " +
                "(`articleId`, `lieu`)",
            "CREATE INDEX IF NOT EXISTS `index_stocks_articleId` ON `stocks` (`articleId`)",
            "CREATE TABLE IF NOT EXISTS `paliers_prestation` (`id` TEXT NOT NULL, " +
                "`prestationId` TEXT NOT NULL, `aPartirDe` INTEGER NOT NULL, `prixUnitaire` " +
                "REAL NOT NULL, `modifieLe` INTEGER NOT NULL, PRIMARY KEY(`id`))",
            "CREATE INDEX IF NOT EXISTS `index_paliers_prestation_prestationId` ON " +
                "`paliers_prestation` (`prestationId`)",
            "CREATE TABLE IF NOT EXISTS `gammes` (`id` TEXT NOT NULL, `libelle` TEXT NOT " +
                "NULL, `periodicite` TEXT NOT NULL, `rang` INTEGER NOT NULL, `modifieLe` " +
                "INTEGER NOT NULL, PRIMARY KEY(`id`))",
            "CREATE TABLE IF NOT EXISTS `points_gamme` (`id` TEXT NOT NULL, `gammeId` TEXT " +
                "NOT NULL, `libelle` TEXT NOT NULL, `rang` INTEGER NOT NULL, `modifieLe` " +
                "INTEGER NOT NULL, PRIMARY KEY(`id`))",
            "CREATE INDEX IF NOT EXISTS `index_points_gamme_gammeId` ON `points_gamme` " +
                "(`gammeId`)",
            "CREATE TABLE IF NOT EXISTS `affectations_gamme` (`id` TEXT NOT NULL, " +
                "`equipementId` TEXT NOT NULL, `gammeId` TEXT NOT NULL, `depuisLe` TEXT NOT " +
                "NULL, `modifieLe` INTEGER NOT NULL, PRIMARY KEY(`id`))",
            "CREATE UNIQUE INDEX IF NOT EXISTS " +
                "`index_affectations_gamme_equipementId_gammeId` ON `affectations_gamme` " +
                "(`equipementId`, `gammeId`)",
            "CREATE INDEX IF NOT EXISTS `index_affectations_gamme_gammeId` ON " +
                "`affectations_gamme` (`gammeId`)",
            "CREATE TABLE IF NOT EXISTS `releves_gamme` (`id` TEXT NOT NULL, `equipementId` " +
                "TEXT, `equipementNom` TEXT NOT NULL, `gammeId` TEXT, `gammeLibelle` TEXT NOT " +
                "NULL, `periodicite` TEXT NOT NULL, `faitLe` TEXT NOT NULL, `technicienId` " +
                "TEXT, `technicienNom` TEXT NOT NULL, `notes` TEXT NOT NULL, `interventionId` " +
                "TEXT, `modifieLe` INTEGER NOT NULL, PRIMARY KEY(`id`))",
            "CREATE INDEX IF NOT EXISTS `index_releves_gamme_equipementId` ON " +
                "`releves_gamme` (`equipementId`)",
            "CREATE INDEX IF NOT EXISTS `index_releves_gamme_gammeId` ON `releves_gamme` " +
                "(`gammeId`)",
            "CREATE INDEX IF NOT EXISTS `index_releves_gamme_faitLe` ON `releves_gamme` " +
                "(`faitLe`)",
        )

        /**
         * Le schéma de la version 17, tel que Room l'écrivait : vingt-deux tables et
         * leurs index, engendrés depuis `17.json` plutôt que recopiés à la main. Une
         * colonne oubliée ici ferait passer la migration pour juste.
         */
        val DDL_V17: List<String> = listOf(
            "CREATE TABLE IF NOT EXISTS `interventions` (`id` TEXT NOT NULL, `date` TEXT " +
                "NOT NULL, `heure` TEXT NOT NULL, `client` TEXT NOT NULL, `ville` TEXT NOT " +
                "NULL, `typeId` TEXT, `typeLibelle` TEXT NOT NULL, `clientId` TEXT, " +
                "`clientFactureId` TEXT, `clientFactureNom` TEXT NOT NULL, `equipementId` " +
                "TEXT, `equipementNom` TEXT NOT NULL, `statut` TEXT NOT NULL, `notes` TEXT " +
                "NOT NULL, `urgente` INTEGER NOT NULL, `dureeMin` INTEGER NOT NULL, " +
                "`technicienId` TEXT, `technicienNom` TEXT NOT NULL, `numero` TEXT NOT NULL, " +
                "`signatureFichier` TEXT, `signeeLe` INTEGER, `modifieLe` INTEGER NOT NULL, " +
                "`arriveeLe` INTEGER, `demarreLe` INTEGER, `cumuleS` INTEGER NOT NULL, " +
                "PRIMARY KEY(`id`))",
            "CREATE INDEX IF NOT EXISTS `index_interventions_date` ON `interventions` " +
                "(`date`)",
            "CREATE INDEX IF NOT EXISTS `index_interventions_technicienId` ON " +
                "`interventions` (`technicienId`)",
            "CREATE TABLE IF NOT EXISTS `clients` (`id` TEXT NOT NULL, `nom` TEXT NOT " +
                "NULL, `ville` TEXT NOT NULL, `adresse` TEXT NOT NULL, `telephone` TEXT NOT " +
                "NULL, `parentId` TEXT, `modifieLe` INTEGER NOT NULL, PRIMARY KEY(`id`))",
            "CREATE INDEX IF NOT EXISTS `index_clients_parentId` ON `clients` " +
                "(`parentId`)",
            "CREATE TABLE IF NOT EXISTS `types_intervention` (`id` TEXT NOT NULL, " +
                "`libelle` TEXT NOT NULL, `modifieLe` INTEGER NOT NULL, PRIMARY KEY(`id`))",
            "CREATE TABLE IF NOT EXISTS `equipements` (`id` TEXT NOT NULL, `clientId` " +
                "TEXT NOT NULL, `nom` TEXT NOT NULL, `parentId` TEXT, `marque` TEXT NOT NULL, " +
                "`modele` TEXT NOT NULL, `numeroSerie` TEXT NOT NULL, `fluide` TEXT NOT NULL, " +
                "`chargeKg` REAL, `misEnServiceLe` TEXT, `dernierControleLe` TEXT, " +
                "`modifieLe` INTEGER NOT NULL, PRIMARY KEY(`id`))",
            "CREATE INDEX IF NOT EXISTS `index_equipements_clientId` ON `equipements` " +
                "(`clientId`)",
            "CREATE INDEX IF NOT EXISTS `index_equipements_parentId` ON `equipements` " +
                "(`parentId`)",
            "CREATE TABLE IF NOT EXISTS `photos` (`id` TEXT NOT NULL, `equipementId` " +
                "TEXT, `interventionId` TEXT, `categorie` TEXT NOT NULL, `fichier` TEXT NOT " +
                "NULL, `legende` TEXT NOT NULL, `priseLe` INTEGER NOT NULL, PRIMARY " +
                "KEY(`id`))",
            "CREATE INDEX IF NOT EXISTS `index_photos_equipementId` ON `photos` " +
                "(`equipementId`)",
            "CREATE INDEX IF NOT EXISTS `index_photos_interventionId` ON `photos` " +
                "(`interventionId`)",
            "CREATE TABLE IF NOT EXISTS `releves` (`id` TEXT NOT NULL, `interventionId` " +
                "TEXT NOT NULL, `equipementId` TEXT, `bpBar` REAL, `hpBar` REAL, " +
                "`surchauffeK` REAL, `sousRefroidissementK` REAL, `releveLe` INTEGER NOT " +
                "NULL, `modifieLe` INTEGER NOT NULL, PRIMARY KEY(`id`))",
            "CREATE INDEX IF NOT EXISTS `index_releves_interventionId` ON `releves` " +
                "(`interventionId`)",
            "CREATE INDEX IF NOT EXISTS `index_releves_equipementId` ON `releves` " +
                "(`equipementId`)",
            "CREATE TABLE IF NOT EXISTS `mouvements_fluide` (`id` TEXT NOT NULL, " +
                "`interventionId` TEXT NOT NULL, `equipementId` TEXT, `fluide` TEXT NOT NULL, " +
                "`sens` TEXT NOT NULL, `masseKg` REAL NOT NULL, `prixAchatKg` REAL NOT NULL, " +
                "`le` INTEGER NOT NULL, `modifieLe` INTEGER NOT NULL, PRIMARY KEY(`id`))",
            "CREATE INDEX IF NOT EXISTS `index_mouvements_fluide_interventionId` ON " +
                "`mouvements_fluide` (`interventionId`)",
            "CREATE INDEX IF NOT EXISTS `index_mouvements_fluide_equipementId` ON " +
                "`mouvements_fluide` (`equipementId`)",
            "CREATE TABLE IF NOT EXISTS `pieces_posees` (`id` TEXT NOT NULL, " +
                "`interventionId` TEXT NOT NULL, `designation` TEXT NOT NULL, `reference` " +
                "TEXT NOT NULL, `quantite` REAL NOT NULL, `prixUnitaire` REAL, `prixAchat` " +
                "REAL NOT NULL, `modifieLe` INTEGER NOT NULL, PRIMARY KEY(`id`))",
            "CREATE INDEX IF NOT EXISTS `index_pieces_posees_interventionId` ON " +
                "`pieces_posees` (`interventionId`)",
            "CREATE TABLE IF NOT EXISTS `devis` (`id` TEXT NOT NULL, `numero` TEXT NOT " +
                "NULL, `clientId` TEXT, `clientNom` TEXT NOT NULL, `equipementId` TEXT, " +
                "`equipementNom` TEXT NOT NULL, `objet` TEXT NOT NULL, `statut` TEXT NOT " +
                "NULL, `tauxTva` REAL NOT NULL, `tvaOfferte` INTEGER NOT NULL, `assujettiTva` " +
                "INTEGER NOT NULL, `creeLe` TEXT, `valableJusquau` TEXT, `modifieLe` INTEGER " +
                "NOT NULL, PRIMARY KEY(`id`))",
            "CREATE INDEX IF NOT EXISTS `index_devis_clientId` ON `devis` (`clientId`)",
            "CREATE INDEX IF NOT EXISTS `index_devis_equipementId` ON `devis` " +
                "(`equipementId`)",
            "CREATE TABLE IF NOT EXISTS `lignes_devis` (`id` TEXT NOT NULL, `devisId` " +
                "TEXT NOT NULL, `designation` TEXT NOT NULL, `quantite` REAL NOT NULL, " +
                "`unite` TEXT NOT NULL, `prixUnitaire` REAL NOT NULL, `offerte` INTEGER NOT " +
                "NULL, `deplacement` INTEGER NOT NULL, `rang` INTEGER NOT NULL, `prixAchat` " +
                "REAL NOT NULL, PRIMARY KEY(`id`))",
            "CREATE INDEX IF NOT EXISTS `index_lignes_devis_devisId` ON `lignes_devis` " +
                "(`devisId`)",
            "CREATE TABLE IF NOT EXISTS `parametres` (`id` INTEGER NOT NULL, `technicien` " +
                "TEXT NOT NULL, `attestation` TEXT NOT NULL, `themeSombre` INTEGER NOT NULL, " +
                "`modeGants` INTEGER NOT NULL, `chronoAuto` INTEGER NOT NULL, `tauxHoraire` " +
                "REAL NOT NULL, `coutHoraireInterne` REAL NOT NULL, `tauxTva` REAL NOT NULL, " +
                "`assujettiTva` INTEGER NOT NULL, `entreprise` TEXT NOT NULL, " +
                "`entrepriseAdresse` TEXT NOT NULL, `entrepriseTelephone` TEXT NOT NULL, " +
                "`entrepriseEmail` TEXT NOT NULL, `entrepriseSiret` TEXT NOT NULL, " +
                "`logoFichier` TEXT, `adresseDepart` TEXT NOT NULL, `modeDeplacement` TEXT " +
                "NOT NULL, `prixKm` REAL NOT NULL, `prixHeureTrajet` REAL NOT NULL, " +
                "`minimumDeplacement` REAL NOT NULL, `refacturerPeages` INTEGER NOT NULL, " +
                "`delaiPaiementJours` INTEGER NOT NULL, `tauxPenalitesRetard` REAL NOT NULL, " +
                "`derniereSauvegardeLe` INTEGER, `modifieLe` INTEGER NOT NULL, " +
                "`coefficientMateriel` REAL NOT NULL, PRIMARY KEY(`id`))",
            "CREATE TABLE IF NOT EXISTS `techniciens` (`id` TEXT NOT NULL, `nom` TEXT NOT " +
                "NULL, `modifieLe` INTEGER NOT NULL, PRIMARY KEY(`id`))",
            "CREATE TABLE IF NOT EXISTS `points_checklist` (`id` TEXT NOT NULL, " +
                "`interventionId` TEXT NOT NULL, `libelle` TEXT NOT NULL, `fait` INTEGER NOT " +
                "NULL, `rang` INTEGER NOT NULL, `modifieLe` INTEGER NOT NULL, PRIMARY " +
                "KEY(`id`))",
            "CREATE INDEX IF NOT EXISTS `index_points_checklist_interventionId` ON " +
                "`points_checklist` (`interventionId`)",
            "CREATE TABLE IF NOT EXISTS `prestations` (`id` TEXT NOT NULL, `designation` " +
                "TEXT NOT NULL, `categorie` TEXT NOT NULL, `prixUnitaire` REAL NOT NULL, " +
                "`unite` TEXT NOT NULL, `parUnite` INTEGER NOT NULL DEFAULT 0, `rang` INTEGER " +
                "NOT NULL, `modifieLe` INTEGER NOT NULL, PRIMARY KEY(`id`))",
            "CREATE INDEX IF NOT EXISTS `index_prestations_categorie` ON `prestations` " +
                "(`categorie`)",
            "CREATE TABLE IF NOT EXISTS `verifications_fluide` (`fluide` TEXT NOT NULL, " +
                "`verifieLe` INTEGER NOT NULL, `par` TEXT NOT NULL, PRIMARY KEY(`fluide`))",
            "CREATE TABLE IF NOT EXISTS `trajets` (`id` TEXT NOT NULL, `devisId` TEXT NOT " +
                "NULL, `depart` TEXT NOT NULL, `arrivee` TEXT NOT NULL, `distanceKm` REAL NOT " +
                "NULL, `dureeMinutes` INTEGER NOT NULL, `peages` REAL NOT NULL, " +
                "`peagesConnus` INTEGER NOT NULL, `allerRetour` INTEGER NOT NULL, `offert` " +
                "INTEGER NOT NULL, `origine` TEXT NOT NULL, `calculeLe` INTEGER, `modifieLe` " +
                "INTEGER NOT NULL, PRIMARY KEY(`id`))",
            "CREATE INDEX IF NOT EXISTS `index_trajets_devisId` ON `trajets` (`devisId`)",
            "CREATE TABLE IF NOT EXISTS `factures` (`id` TEXT NOT NULL, `numero` TEXT NOT " +
                "NULL, `clientId` TEXT, `clientNom` TEXT NOT NULL, `clientAdresse` TEXT NOT " +
                "NULL, `interventionId` TEXT, `devisId` TEXT, `equipementNom` TEXT NOT NULL, " +
                "`objet` TEXT NOT NULL, `statut` TEXT NOT NULL, `tauxTva` REAL NOT NULL, " +
                "`tvaOfferte` INTEGER NOT NULL, `assujettiTva` INTEGER NOT NULL, `emiseLe` " +
                "TEXT, `echeanceLe` TEXT, `tauxPenalites` REAL NOT NULL, `payeeLe` TEXT, " +
                "`relanceeLe` TEXT, `modifieLe` INTEGER NOT NULL, PRIMARY KEY(`id`))",
            "CREATE INDEX IF NOT EXISTS `index_factures_clientId` ON `factures` " +
                "(`clientId`)",
            "CREATE INDEX IF NOT EXISTS `index_factures_interventionId` ON `factures` " +
                "(`interventionId`)",
            "CREATE INDEX IF NOT EXISTS `index_factures_devisId` ON `factures` " +
                "(`devisId`)",
            "CREATE TABLE IF NOT EXISTS `lignes_facture` (`id` TEXT NOT NULL, `factureId` " +
                "TEXT NOT NULL, `designation` TEXT NOT NULL, `quantite` REAL NOT NULL, " +
                "`unite` TEXT NOT NULL, `prixUnitaire` REAL NOT NULL, `offerte` INTEGER NOT " +
                "NULL, `rang` INTEGER NOT NULL, `prixAchat` REAL NOT NULL, PRIMARY KEY(`id`))",
            "CREATE INDEX IF NOT EXISTS `index_lignes_facture_factureId` ON " +
                "`lignes_facture` (`factureId`)",
            "CREATE TABLE IF NOT EXISTS `fournisseurs` (`id` TEXT NOT NULL, `nom` TEXT " +
                "NOT NULL, `categorie` TEXT NOT NULL, `telephone` TEXT NOT NULL, `email` TEXT " +
                "NOT NULL, `adresse` TEXT NOT NULL, `ville` TEXT NOT NULL, `siteCatalogue` " +
                "TEXT NOT NULL, `prefere` INTEGER NOT NULL, `notes` TEXT NOT NULL, " +
                "`modifieLe` INTEGER NOT NULL, PRIMARY KEY(`id`))",
            "CREATE INDEX IF NOT EXISTS `index_fournisseurs_categorie` ON `fournisseurs` " +
                "(`categorie`)",
            "CREATE TABLE IF NOT EXISTS `articles` (`id` TEXT NOT NULL, `reference` TEXT " +
                "NOT NULL, `designation` TEXT NOT NULL, `fournisseurId` TEXT, " +
                "`fournisseurNom` TEXT NOT NULL, `prixAchat` REAL NOT NULL, `prixVente` REAL " +
                "NOT NULL, `unite` TEXT NOT NULL, `modifieLe` INTEGER NOT NULL, PRIMARY " +
                "KEY(`id`))",
            "CREATE INDEX IF NOT EXISTS `index_articles_fournisseurId` ON `articles` " +
                "(`fournisseurId`)",
            "CREATE INDEX IF NOT EXISTS `index_articles_reference` ON `articles` " +
                "(`reference`)",
            "CREATE TABLE IF NOT EXISTS `stocks` (`id` TEXT NOT NULL, `articleId` TEXT " +
                "NOT NULL, `lieu` TEXT NOT NULL, `quantite` REAL NOT NULL, `minimum` REAL NOT " +
                "NULL, `modifieLe` INTEGER NOT NULL, PRIMARY KEY(`id`))",
            "CREATE UNIQUE INDEX IF NOT EXISTS `index_stocks_articleId_lieu` ON `stocks` " +
                "(`articleId`, `lieu`)",
            "CREATE INDEX IF NOT EXISTS `index_stocks_articleId` ON `stocks` " +
                "(`articleId`)",
            "CREATE TABLE IF NOT EXISTS `paliers_prestation` (`id` TEXT NOT NULL, " +
                "`prestationId` TEXT NOT NULL, `aPartirDe` INTEGER NOT NULL, `prixUnitaire` " +
                "REAL NOT NULL, `modifieLe` INTEGER NOT NULL, PRIMARY KEY(`id`))",
            "CREATE INDEX IF NOT EXISTS `index_paliers_prestation_prestationId` ON " +
                "`paliers_prestation` (`prestationId`)",
        )

        val DDL_V14: List<String> = listOf(
            "CREATE TABLE IF NOT EXISTS `interventions` (`id` TEXT NOT NULL, `date` TEXT NOT " +
                "NULL, `heure` TEXT NOT NULL, `client` TEXT NOT NULL, `ville` TEXT NOT NULL, `typeId` " +
                "TEXT, `typeLibelle` TEXT NOT NULL, `clientId` TEXT, `clientFactureId` TEXT, " +
                "`clientFactureNom` TEXT NOT NULL, `equipementId` TEXT, `equipementNom` TEXT NOT " +
                "NULL, `statut` TEXT NOT NULL, `notes` TEXT NOT NULL, `urgente` INTEGER NOT NULL, " +
                "`dureeMin` INTEGER NOT NULL, `technicienId` TEXT, `technicienNom` TEXT NOT NULL, " +
                "`numero` TEXT NOT NULL, `signatureFichier` TEXT, `signeeLe` INTEGER, `modifieLe` " +
                "INTEGER NOT NULL, `arriveeLe` INTEGER, `demarreLe` INTEGER, `cumuleS` INTEGER NOT " +
                "NULL, PRIMARY KEY(`id`))",
            "CREATE INDEX IF NOT EXISTS `index_interventions_date` ON `interventions` (`date`)",
            "CREATE INDEX IF NOT EXISTS `index_interventions_technicienId` ON `interventions` " +
                "(`technicienId`)",
            "CREATE TABLE IF NOT EXISTS `clients` (`id` TEXT NOT NULL, `nom` TEXT NOT NULL, " +
                "`ville` TEXT NOT NULL, `adresse` TEXT NOT NULL, `telephone` TEXT NOT NULL, " +
                "`parentId` TEXT, `modifieLe` INTEGER NOT NULL, PRIMARY KEY(`id`))",
            "CREATE INDEX IF NOT EXISTS `index_clients_parentId` ON `clients` (`parentId`)",
            "CREATE TABLE IF NOT EXISTS `types_intervention` (`id` TEXT NOT NULL, `libelle` TEXT " +
                "NOT NULL, `modifieLe` INTEGER NOT NULL, PRIMARY KEY(`id`))",
            "CREATE TABLE IF NOT EXISTS `equipements` (`id` TEXT NOT NULL, `clientId` TEXT NOT " +
                "NULL, `nom` TEXT NOT NULL, `parentId` TEXT, `marque` TEXT NOT NULL, `modele` TEXT " +
                "NOT NULL, `numeroSerie` TEXT NOT NULL, `fluide` TEXT NOT NULL, `chargeKg` REAL, " +
                "`misEnServiceLe` TEXT, `dernierControleLe` TEXT, `modifieLe` INTEGER NOT NULL, " +
                "PRIMARY KEY(`id`))",
            "CREATE INDEX IF NOT EXISTS `index_equipements_clientId` ON `equipements` " +
                "(`clientId`)",
            "CREATE INDEX IF NOT EXISTS `index_equipements_parentId` ON `equipements` " +
                "(`parentId`)",
            "CREATE TABLE IF NOT EXISTS `photos` (`id` TEXT NOT NULL, `equipementId` TEXT, " +
                "`interventionId` TEXT, `categorie` TEXT NOT NULL, `fichier` TEXT NOT NULL, `legende` " +
                "TEXT NOT NULL, `priseLe` INTEGER NOT NULL, PRIMARY KEY(`id`))",
            "CREATE INDEX IF NOT EXISTS `index_photos_equipementId` ON `photos` (`equipementId`)",
            "CREATE INDEX IF NOT EXISTS `index_photos_interventionId` ON `photos` " +
                "(`interventionId`)",
            "CREATE TABLE IF NOT EXISTS `releves` (`id` TEXT NOT NULL, `interventionId` TEXT NOT " +
                "NULL, `equipementId` TEXT, `bpBar` REAL, `hpBar` REAL, `surchauffeK` REAL, " +
                "`sousRefroidissementK` REAL, `releveLe` INTEGER NOT NULL, `modifieLe` INTEGER NOT " +
                "NULL, PRIMARY KEY(`id`))",
            "CREATE INDEX IF NOT EXISTS `index_releves_interventionId` ON `releves` " +
                "(`interventionId`)",
            "CREATE INDEX IF NOT EXISTS `index_releves_equipementId` ON `releves` " +
                "(`equipementId`)",
            "CREATE TABLE IF NOT EXISTS `mouvements_fluide` (`id` TEXT NOT NULL, `interventionId` " +
                "TEXT NOT NULL, `equipementId` TEXT, `fluide` TEXT NOT NULL, `sens` TEXT NOT NULL, " +
                "`masseKg` REAL NOT NULL, `le` INTEGER NOT NULL, `modifieLe` INTEGER NOT NULL, " +
                "PRIMARY KEY(`id`))",
            "CREATE INDEX IF NOT EXISTS `index_mouvements_fluide_interventionId` ON " +
                "`mouvements_fluide` (`interventionId`)",
            "CREATE INDEX IF NOT EXISTS `index_mouvements_fluide_equipementId` ON " +
                "`mouvements_fluide` (`equipementId`)",
            "CREATE TABLE IF NOT EXISTS `pieces_posees` (`id` TEXT NOT NULL, `interventionId` " +
                "TEXT NOT NULL, `designation` TEXT NOT NULL, `reference` TEXT NOT NULL, `quantite` " +
                "REAL NOT NULL, `prixUnitaire` REAL, `modifieLe` INTEGER NOT NULL, PRIMARY KEY(`id`))",
            "CREATE INDEX IF NOT EXISTS `index_pieces_posees_interventionId` ON `pieces_posees` " +
                "(`interventionId`)",
            "CREATE TABLE IF NOT EXISTS `devis` (`id` TEXT NOT NULL, `numero` TEXT NOT NULL, " +
                "`clientId` TEXT, `clientNom` TEXT NOT NULL, `equipementId` TEXT, `equipementNom` " +
                "TEXT NOT NULL, `objet` TEXT NOT NULL, `statut` TEXT NOT NULL, `tauxTva` REAL NOT " +
                "NULL, `tvaOfferte` INTEGER NOT NULL, `assujettiTva` INTEGER NOT NULL, `creeLe` TEXT, " +
                "`valableJusquau` TEXT, `modifieLe` INTEGER NOT NULL, PRIMARY KEY(`id`))",
            "CREATE INDEX IF NOT EXISTS `index_devis_clientId` ON `devis` (`clientId`)",
            "CREATE INDEX IF NOT EXISTS `index_devis_equipementId` ON `devis` (`equipementId`)",
            "CREATE TABLE IF NOT EXISTS `lignes_devis` (`id` TEXT NOT NULL, `devisId` TEXT NOT " +
                "NULL, `designation` TEXT NOT NULL, `quantite` REAL NOT NULL, `unite` TEXT NOT NULL, " +
                "`prixUnitaire` REAL NOT NULL, `offerte` INTEGER NOT NULL, `deplacement` INTEGER NOT " +
                "NULL, `rang` INTEGER NOT NULL, PRIMARY KEY(`id`))",
            "CREATE INDEX IF NOT EXISTS `index_lignes_devis_devisId` ON `lignes_devis` " +
                "(`devisId`)",
            "CREATE TABLE IF NOT EXISTS `parametres` (`id` INTEGER NOT NULL, `technicien` TEXT " +
                "NOT NULL, `attestation` TEXT NOT NULL, `themeSombre` INTEGER NOT NULL, `modeGants` " +
                "INTEGER NOT NULL, `chronoAuto` INTEGER NOT NULL, `tauxHoraire` REAL NOT NULL, " +
                "`tauxTva` REAL NOT NULL, `assujettiTva` INTEGER NOT NULL, `entreprise` TEXT NOT " +
                "NULL, `entrepriseAdresse` TEXT NOT NULL, `entrepriseTelephone` TEXT NOT NULL, " +
                "`entrepriseEmail` TEXT NOT NULL, `entrepriseSiret` TEXT NOT NULL, `logoFichier` " +
                "TEXT, `adresseDepart` TEXT NOT NULL, `modeDeplacement` TEXT NOT NULL, `prixKm` REAL " +
                "NOT NULL, `prixHeureTrajet` REAL NOT NULL, `minimumDeplacement` REAL NOT NULL, " +
                "`refacturerPeages` INTEGER NOT NULL, `delaiPaiementJours` INTEGER NOT NULL, " +
                "`tauxPenalitesRetard` REAL NOT NULL, `derniereSauvegardeLe` INTEGER, `modifieLe` " +
                "INTEGER NOT NULL, PRIMARY KEY(`id`))",
            "CREATE TABLE IF NOT EXISTS `techniciens` (`id` TEXT NOT NULL, `nom` TEXT NOT NULL, " +
                "`modifieLe` INTEGER NOT NULL, PRIMARY KEY(`id`))",
            "CREATE TABLE IF NOT EXISTS `points_checklist` (`id` TEXT NOT NULL, `interventionId` " +
                "TEXT NOT NULL, `libelle` TEXT NOT NULL, `fait` INTEGER NOT NULL, `rang` INTEGER NOT " +
                "NULL, `modifieLe` INTEGER NOT NULL, PRIMARY KEY(`id`))",
            "CREATE INDEX IF NOT EXISTS `index_points_checklist_interventionId` ON " +
                "`points_checklist` (`interventionId`)",
            "CREATE TABLE IF NOT EXISTS `prestations` (`id` TEXT NOT NULL, `designation` TEXT NOT " +
                "NULL, `categorie` TEXT NOT NULL, `prixUnitaire` REAL NOT NULL, `unite` TEXT NOT " +
                "NULL, `parUnite` INTEGER NOT NULL DEFAULT 0, `rang` INTEGER NOT NULL, `modifieLe` " +
                "INTEGER NOT NULL, PRIMARY KEY(`id`))",
            "CREATE INDEX IF NOT EXISTS `index_prestations_categorie` ON `prestations` " +
                "(`categorie`)",
            "CREATE TABLE IF NOT EXISTS `verifications_fluide` (`fluide` TEXT NOT NULL, " +
                "`verifieLe` INTEGER NOT NULL, `par` TEXT NOT NULL, PRIMARY KEY(`fluide`))",
            "CREATE TABLE IF NOT EXISTS `trajets` (`id` TEXT NOT NULL, `devisId` TEXT NOT NULL, " +
                "`depart` TEXT NOT NULL, `arrivee` TEXT NOT NULL, `distanceKm` REAL NOT NULL, " +
                "`dureeMinutes` INTEGER NOT NULL, `peages` REAL NOT NULL, `peagesConnus` INTEGER NOT " +
                "NULL, `allerRetour` INTEGER NOT NULL, `offert` INTEGER NOT NULL, `origine` TEXT NOT " +
                "NULL, `calculeLe` INTEGER, `modifieLe` INTEGER NOT NULL, PRIMARY KEY(`id`))",
            "CREATE INDEX IF NOT EXISTS `index_trajets_devisId` ON `trajets` (`devisId`)",
            "CREATE TABLE IF NOT EXISTS `factures` (`id` TEXT NOT NULL, `numero` TEXT NOT NULL, " +
                "`clientId` TEXT, `clientNom` TEXT NOT NULL, `clientAdresse` TEXT NOT NULL, " +
                "`interventionId` TEXT, `devisId` TEXT, `equipementNom` TEXT NOT NULL, `objet` TEXT " +
                "NOT NULL, `statut` TEXT NOT NULL, `tauxTva` REAL NOT NULL, `tvaOfferte` INTEGER NOT " +
                "NULL, `assujettiTva` INTEGER NOT NULL, `emiseLe` TEXT, `echeanceLe` TEXT, " +
                "`tauxPenalites` REAL NOT NULL, `payeeLe` TEXT, `relanceeLe` TEXT, `modifieLe` " +
                "INTEGER NOT NULL, PRIMARY KEY(`id`))",
            "CREATE INDEX IF NOT EXISTS `index_factures_clientId` ON `factures` (`clientId`)",
            "CREATE INDEX IF NOT EXISTS `index_factures_interventionId` ON `factures` " +
                "(`interventionId`)",
            "CREATE INDEX IF NOT EXISTS `index_factures_devisId` ON `factures` (`devisId`)",
            "CREATE TABLE IF NOT EXISTS `lignes_facture` (`id` TEXT NOT NULL, `factureId` TEXT " +
                "NOT NULL, `designation` TEXT NOT NULL, `quantite` REAL NOT NULL, `unite` TEXT NOT " +
                "NULL, `prixUnitaire` REAL NOT NULL, `offerte` INTEGER NOT NULL, `rang` INTEGER NOT " +
                "NULL, PRIMARY KEY(`id`))",
            "CREATE INDEX IF NOT EXISTS `index_lignes_facture_factureId` ON `lignes_facture` " +
                "(`factureId`)",
            "CREATE TABLE IF NOT EXISTS `fournisseurs` (`id` TEXT NOT NULL, `nom` TEXT NOT NULL, " +
                "`categorie` TEXT NOT NULL, `telephone` TEXT NOT NULL, `email` TEXT NOT NULL, " +
                "`adresse` TEXT NOT NULL, `ville` TEXT NOT NULL, `siteCatalogue` TEXT NOT NULL, " +
                "`prefere` INTEGER NOT NULL, `notes` TEXT NOT NULL, `modifieLe` INTEGER NOT NULL, " +
                "PRIMARY KEY(`id`))",
            "CREATE INDEX IF NOT EXISTS `index_fournisseurs_categorie` ON `fournisseurs` " +
                "(`categorie`)",
            "CREATE TABLE IF NOT EXISTS `articles` (`id` TEXT NOT NULL, `reference` TEXT NOT " +
                "NULL, `designation` TEXT NOT NULL, `fournisseurId` TEXT, `fournisseurNom` TEXT NOT " +
                "NULL, `prixAchat` REAL NOT NULL, `prixVente` REAL NOT NULL, `unite` TEXT NOT NULL, " +
                "`modifieLe` INTEGER NOT NULL, PRIMARY KEY(`id`))",
            "CREATE INDEX IF NOT EXISTS `index_articles_fournisseurId` ON `articles` " +
                "(`fournisseurId`)",
            "CREATE INDEX IF NOT EXISTS `index_articles_reference` ON `articles` (`reference`)",
            "CREATE TABLE IF NOT EXISTS `stocks` (`id` TEXT NOT NULL, `articleId` TEXT NOT NULL, " +
                "`lieu` TEXT NOT NULL, `quantite` REAL NOT NULL, `minimum` REAL NOT NULL, `modifieLe` " +
                "INTEGER NOT NULL, PRIMARY KEY(`id`))",
            "CREATE UNIQUE INDEX IF NOT EXISTS `index_stocks_articleId_lieu` ON `stocks` " +
                "(`articleId`, `lieu`)",
            "CREATE INDEX IF NOT EXISTS `index_stocks_articleId` ON `stocks` (`articleId`)",
        )

        val DDL_V13: List<String> = listOf(
            "CREATE TABLE IF NOT EXISTS `interventions` (`id` TEXT NOT NULL, `date` TEXT NOT " +
                "NULL, `heure` TEXT NOT NULL, `client` TEXT NOT NULL, `ville` TEXT NOT NULL, `typeId` " +
                "TEXT, `typeLibelle` TEXT NOT NULL, `clientId` TEXT, `clientFactureId` TEXT, " +
                "`clientFactureNom` TEXT NOT NULL, `equipementId` TEXT, `equipementNom` TEXT NOT " +
                "NULL, `statut` TEXT NOT NULL, `notes` TEXT NOT NULL, `urgente` INTEGER NOT NULL, " +
                "`dureeMin` INTEGER NOT NULL, `technicienId` TEXT, `technicienNom` TEXT NOT NULL, " +
                "`numero` TEXT NOT NULL, `signatureFichier` TEXT, `signeeLe` INTEGER, `modifieLe` " +
                "INTEGER NOT NULL, `arriveeLe` INTEGER, `demarreLe` INTEGER, `cumuleS` INTEGER NOT " +
                "NULL, PRIMARY KEY(`id`))",
            "CREATE INDEX IF NOT EXISTS `index_interventions_date` ON `interventions` (`date`)",
            "CREATE INDEX IF NOT EXISTS `index_interventions_technicienId` ON `interventions` " +
                "(`technicienId`)",
            "CREATE TABLE IF NOT EXISTS `clients` (`id` TEXT NOT NULL, `nom` TEXT NOT NULL, " +
                "`ville` TEXT NOT NULL, `adresse` TEXT NOT NULL, `telephone` TEXT NOT NULL, " +
                "`parentId` TEXT, `modifieLe` INTEGER NOT NULL, PRIMARY KEY(`id`))",
            "CREATE INDEX IF NOT EXISTS `index_clients_parentId` ON `clients` (`parentId`)",
            "CREATE TABLE IF NOT EXISTS `types_intervention` (`id` TEXT NOT NULL, `libelle` TEXT " +
                "NOT NULL, `modifieLe` INTEGER NOT NULL, PRIMARY KEY(`id`))",
            "CREATE TABLE IF NOT EXISTS `equipements` (`id` TEXT NOT NULL, `clientId` TEXT NOT " +
                "NULL, `nom` TEXT NOT NULL, `parentId` TEXT, `marque` TEXT NOT NULL, `modele` TEXT " +
                "NOT NULL, `numeroSerie` TEXT NOT NULL, `fluide` TEXT NOT NULL, `chargeKg` REAL, " +
                "`misEnServiceLe` TEXT, `dernierControleLe` TEXT, `modifieLe` INTEGER NOT NULL, " +
                "PRIMARY KEY(`id`))",
            "CREATE INDEX IF NOT EXISTS `index_equipements_clientId` ON `equipements` " +
                "(`clientId`)",
            "CREATE INDEX IF NOT EXISTS `index_equipements_parentId` ON `equipements` " +
                "(`parentId`)",
            "CREATE TABLE IF NOT EXISTS `photos` (`id` TEXT NOT NULL, `equipementId` TEXT, " +
                "`interventionId` TEXT, `categorie` TEXT NOT NULL, `fichier` TEXT NOT NULL, `legende` " +
                "TEXT NOT NULL, `priseLe` INTEGER NOT NULL, PRIMARY KEY(`id`))",
            "CREATE INDEX IF NOT EXISTS `index_photos_equipementId` ON `photos` (`equipementId`)",
            "CREATE INDEX IF NOT EXISTS `index_photos_interventionId` ON `photos` " +
                "(`interventionId`)",
            "CREATE TABLE IF NOT EXISTS `releves` (`id` TEXT NOT NULL, `interventionId` TEXT NOT " +
                "NULL, `equipementId` TEXT, `bpBar` REAL, `hpBar` REAL, `surchauffeK` REAL, " +
                "`sousRefroidissementK` REAL, `releveLe` INTEGER NOT NULL, `modifieLe` INTEGER NOT " +
                "NULL, PRIMARY KEY(`id`))",
            "CREATE INDEX IF NOT EXISTS `index_releves_interventionId` ON `releves` " +
                "(`interventionId`)",
            "CREATE INDEX IF NOT EXISTS `index_releves_equipementId` ON `releves` " +
                "(`equipementId`)",
            "CREATE TABLE IF NOT EXISTS `mouvements_fluide` (`id` TEXT NOT NULL, `interventionId` " +
                "TEXT NOT NULL, `equipementId` TEXT, `fluide` TEXT NOT NULL, `sens` TEXT NOT NULL, " +
                "`masseKg` REAL NOT NULL, `le` INTEGER NOT NULL, `modifieLe` INTEGER NOT NULL, " +
                "PRIMARY KEY(`id`))",
            "CREATE INDEX IF NOT EXISTS `index_mouvements_fluide_interventionId` ON " +
                "`mouvements_fluide` (`interventionId`)",
            "CREATE INDEX IF NOT EXISTS `index_mouvements_fluide_equipementId` ON " +
                "`mouvements_fluide` (`equipementId`)",
            "CREATE TABLE IF NOT EXISTS `pieces_posees` (`id` TEXT NOT NULL, `interventionId` " +
                "TEXT NOT NULL, `designation` TEXT NOT NULL, `reference` TEXT NOT NULL, `quantite` " +
                "REAL NOT NULL, `prixUnitaire` REAL, `modifieLe` INTEGER NOT NULL, PRIMARY KEY(`id`))",
            "CREATE INDEX IF NOT EXISTS `index_pieces_posees_interventionId` ON `pieces_posees` " +
                "(`interventionId`)",
            "CREATE TABLE IF NOT EXISTS `devis` (`id` TEXT NOT NULL, `numero` TEXT NOT NULL, " +
                "`clientId` TEXT, `clientNom` TEXT NOT NULL, `equipementId` TEXT, `equipementNom` " +
                "TEXT NOT NULL, `objet` TEXT NOT NULL, `statut` TEXT NOT NULL, `tauxTva` REAL NOT " +
                "NULL, `tvaOfferte` INTEGER NOT NULL, `assujettiTva` INTEGER NOT NULL, `creeLe` TEXT, " +
                "`valableJusquau` TEXT, `modifieLe` INTEGER NOT NULL, PRIMARY KEY(`id`))",
            "CREATE INDEX IF NOT EXISTS `index_devis_clientId` ON `devis` (`clientId`)",
            "CREATE INDEX IF NOT EXISTS `index_devis_equipementId` ON `devis` (`equipementId`)",
            "CREATE TABLE IF NOT EXISTS `lignes_devis` (`id` TEXT NOT NULL, `devisId` TEXT NOT " +
                "NULL, `designation` TEXT NOT NULL, `quantite` REAL NOT NULL, `unite` TEXT NOT NULL, " +
                "`prixUnitaire` REAL NOT NULL, `offerte` INTEGER NOT NULL, `deplacement` INTEGER NOT " +
                "NULL, `rang` INTEGER NOT NULL, PRIMARY KEY(`id`))",
            "CREATE INDEX IF NOT EXISTS `index_lignes_devis_devisId` ON `lignes_devis` " +
                "(`devisId`)",
            "CREATE TABLE IF NOT EXISTS `parametres` (`id` INTEGER NOT NULL, `technicien` TEXT " +
                "NOT NULL, `attestation` TEXT NOT NULL, `themeSombre` INTEGER NOT NULL, `modeGants` " +
                "INTEGER NOT NULL, `chronoAuto` INTEGER NOT NULL, `tauxHoraire` REAL NOT NULL, " +
                "`tauxTva` REAL NOT NULL, `assujettiTva` INTEGER NOT NULL, `entreprise` TEXT NOT " +
                "NULL, `entrepriseAdresse` TEXT NOT NULL, `entrepriseTelephone` TEXT NOT NULL, " +
                "`entrepriseEmail` TEXT NOT NULL, `entrepriseSiret` TEXT NOT NULL, `logoFichier` " +
                "TEXT, `adresseDepart` TEXT NOT NULL, `modeDeplacement` TEXT NOT NULL, `prixKm` REAL " +
                "NOT NULL, `prixHeureTrajet` REAL NOT NULL, `minimumDeplacement` REAL NOT NULL, " +
                "`refacturerPeages` INTEGER NOT NULL, `delaiPaiementJours` INTEGER NOT NULL, " +
                "`tauxPenalitesRetard` REAL NOT NULL, `derniereSauvegardeLe` INTEGER, `modifieLe` " +
                "INTEGER NOT NULL, PRIMARY KEY(`id`))",
            "CREATE TABLE IF NOT EXISTS `techniciens` (`id` TEXT NOT NULL, `nom` TEXT NOT NULL, " +
                "`modifieLe` INTEGER NOT NULL, PRIMARY KEY(`id`))",
            "CREATE TABLE IF NOT EXISTS `points_checklist` (`id` TEXT NOT NULL, `interventionId` " +
                "TEXT NOT NULL, `libelle` TEXT NOT NULL, `fait` INTEGER NOT NULL, `rang` INTEGER NOT " +
                "NULL, `modifieLe` INTEGER NOT NULL, PRIMARY KEY(`id`))",
            "CREATE INDEX IF NOT EXISTS `index_points_checklist_interventionId` ON " +
                "`points_checklist` (`interventionId`)",
            "CREATE TABLE IF NOT EXISTS `prestations` (`id` TEXT NOT NULL, `designation` TEXT NOT " +
                "NULL, `categorie` TEXT NOT NULL, `prixUnitaire` REAL NOT NULL, `unite` TEXT NOT " +
                "NULL, `parUnite` INTEGER NOT NULL DEFAULT 0, `rang` INTEGER NOT NULL, `modifieLe` " +
                "INTEGER NOT NULL, PRIMARY KEY(`id`))",
            "CREATE INDEX IF NOT EXISTS `index_prestations_categorie` ON `prestations` " +
                "(`categorie`)",
            "CREATE TABLE IF NOT EXISTS `verifications_fluide` (`fluide` TEXT NOT NULL, " +
                "`verifieLe` INTEGER NOT NULL, `par` TEXT NOT NULL, PRIMARY KEY(`fluide`))",
            "CREATE TABLE IF NOT EXISTS `trajets` (`id` TEXT NOT NULL, `devisId` TEXT NOT NULL, " +
                "`depart` TEXT NOT NULL, `arrivee` TEXT NOT NULL, `distanceKm` REAL NOT NULL, " +
                "`dureeMinutes` INTEGER NOT NULL, `peages` REAL NOT NULL, `peagesConnus` INTEGER NOT " +
                "NULL, `allerRetour` INTEGER NOT NULL, `offert` INTEGER NOT NULL, `origine` TEXT NOT " +
                "NULL, `calculeLe` INTEGER, `modifieLe` INTEGER NOT NULL, PRIMARY KEY(`id`))",
            "CREATE INDEX IF NOT EXISTS `index_trajets_devisId` ON `trajets` (`devisId`)",
            "CREATE TABLE IF NOT EXISTS `factures` (`id` TEXT NOT NULL, `numero` TEXT NOT NULL, " +
                "`clientId` TEXT, `clientNom` TEXT NOT NULL, `clientAdresse` TEXT NOT NULL, " +
                "`interventionId` TEXT, `devisId` TEXT, `equipementNom` TEXT NOT NULL, `objet` TEXT " +
                "NOT NULL, `statut` TEXT NOT NULL, `tauxTva` REAL NOT NULL, `tvaOfferte` INTEGER NOT " +
                "NULL, `assujettiTva` INTEGER NOT NULL, `emiseLe` TEXT, `echeanceLe` TEXT, " +
                "`tauxPenalites` REAL NOT NULL, `payeeLe` TEXT, `relanceeLe` TEXT, `modifieLe` " +
                "INTEGER NOT NULL, PRIMARY KEY(`id`))",
            "CREATE INDEX IF NOT EXISTS `index_factures_clientId` ON `factures` (`clientId`)",
            "CREATE INDEX IF NOT EXISTS `index_factures_interventionId` ON `factures` " +
                "(`interventionId`)",
            "CREATE INDEX IF NOT EXISTS `index_factures_devisId` ON `factures` (`devisId`)",
            "CREATE TABLE IF NOT EXISTS `lignes_facture` (`id` TEXT NOT NULL, `factureId` TEXT " +
                "NOT NULL, `designation` TEXT NOT NULL, `quantite` REAL NOT NULL, `unite` TEXT NOT " +
                "NULL, `prixUnitaire` REAL NOT NULL, `offerte` INTEGER NOT NULL, `rang` INTEGER NOT " +
                "NULL, PRIMARY KEY(`id`))",
            "CREATE INDEX IF NOT EXISTS `index_lignes_facture_factureId` ON `lignes_facture` " +
                "(`factureId`)",
        )

        val DDL_V12: List<String> = listOf(
            "CREATE TABLE IF NOT EXISTS `interventions` (`id` TEXT NOT NULL, `date` TEXT NOT " +
                "NULL, `heure` TEXT NOT NULL, `client` TEXT NOT NULL, `ville` TEXT NOT NULL, `typeId` " +
                "TEXT, `typeLibelle` TEXT NOT NULL, `clientId` TEXT, `equipementId` TEXT, " +
                "`equipementNom` TEXT NOT NULL, `statut` TEXT NOT NULL, `notes` TEXT NOT NULL, " +
                "`urgente` INTEGER NOT NULL, `dureeMin` INTEGER NOT NULL, `technicienId` TEXT, " +
                "`technicienNom` TEXT NOT NULL, `numero` TEXT NOT NULL, `signatureFichier` TEXT, " +
                "`signeeLe` INTEGER, `modifieLe` INTEGER NOT NULL, `arriveeLe` INTEGER, `demarreLe` " +
                "INTEGER, `cumuleS` INTEGER NOT NULL, PRIMARY KEY(`id`))",
            "CREATE INDEX IF NOT EXISTS `index_interventions_date` ON `interventions` (`date`)",
            "CREATE INDEX IF NOT EXISTS `index_interventions_technicienId` ON `interventions` " +
                "(`technicienId`)",
            "CREATE TABLE IF NOT EXISTS `clients` (`id` TEXT NOT NULL, `nom` TEXT NOT NULL, " +
                "`ville` TEXT NOT NULL, `adresse` TEXT NOT NULL, `telephone` TEXT NOT NULL, " +
                "`modifieLe` INTEGER NOT NULL, PRIMARY KEY(`id`))",
            "CREATE TABLE IF NOT EXISTS `types_intervention` (`id` TEXT NOT NULL, `libelle` TEXT " +
                "NOT NULL, `modifieLe` INTEGER NOT NULL, PRIMARY KEY(`id`))",
            "CREATE TABLE IF NOT EXISTS `equipements` (`id` TEXT NOT NULL, `clientId` TEXT NOT " +
                "NULL, `nom` TEXT NOT NULL, `parentId` TEXT, `marque` TEXT NOT NULL, `modele` TEXT " +
                "NOT NULL, `numeroSerie` TEXT NOT NULL, `fluide` TEXT NOT NULL, `chargeKg` REAL, " +
                "`misEnServiceLe` TEXT, `dernierControleLe` TEXT, `modifieLe` INTEGER NOT NULL, " +
                "PRIMARY KEY(`id`))",
            "CREATE INDEX IF NOT EXISTS `index_equipements_clientId` ON `equipements` " +
                "(`clientId`)",
            "CREATE INDEX IF NOT EXISTS `index_equipements_parentId` ON `equipements` " +
                "(`parentId`)",
            "CREATE TABLE IF NOT EXISTS `photos` (`id` TEXT NOT NULL, `equipementId` TEXT, " +
                "`interventionId` TEXT, `categorie` TEXT NOT NULL, `fichier` TEXT NOT NULL, `legende` " +
                "TEXT NOT NULL, `priseLe` INTEGER NOT NULL, PRIMARY KEY(`id`))",
            "CREATE INDEX IF NOT EXISTS `index_photos_equipementId` ON `photos` (`equipementId`)",
            "CREATE INDEX IF NOT EXISTS `index_photos_interventionId` ON `photos` " +
                "(`interventionId`)",
            "CREATE TABLE IF NOT EXISTS `releves` (`id` TEXT NOT NULL, `interventionId` TEXT NOT " +
                "NULL, `equipementId` TEXT, `bpBar` REAL, `hpBar` REAL, `surchauffeK` REAL, " +
                "`sousRefroidissementK` REAL, `releveLe` INTEGER NOT NULL, `modifieLe` INTEGER NOT " +
                "NULL, PRIMARY KEY(`id`))",
            "CREATE INDEX IF NOT EXISTS `index_releves_interventionId` ON `releves` " +
                "(`interventionId`)",
            "CREATE INDEX IF NOT EXISTS `index_releves_equipementId` ON `releves` " +
                "(`equipementId`)",
            "CREATE TABLE IF NOT EXISTS `mouvements_fluide` (`id` TEXT NOT NULL, `interventionId` " +
                "TEXT NOT NULL, `equipementId` TEXT, `fluide` TEXT NOT NULL, `sens` TEXT NOT NULL, " +
                "`masseKg` REAL NOT NULL, `le` INTEGER NOT NULL, `modifieLe` INTEGER NOT NULL, " +
                "PRIMARY KEY(`id`))",
            "CREATE INDEX IF NOT EXISTS `index_mouvements_fluide_interventionId` ON " +
                "`mouvements_fluide` (`interventionId`)",
            "CREATE INDEX IF NOT EXISTS `index_mouvements_fluide_equipementId` ON " +
                "`mouvements_fluide` (`equipementId`)",
            "CREATE TABLE IF NOT EXISTS `pieces_posees` (`id` TEXT NOT NULL, `interventionId` " +
                "TEXT NOT NULL, `designation` TEXT NOT NULL, `reference` TEXT NOT NULL, `quantite` " +
                "REAL NOT NULL, `prixUnitaire` REAL, `modifieLe` INTEGER NOT NULL, PRIMARY KEY(`id`))",
            "CREATE INDEX IF NOT EXISTS `index_pieces_posees_interventionId` ON `pieces_posees` " +
                "(`interventionId`)",
            "CREATE TABLE IF NOT EXISTS `devis` (`id` TEXT NOT NULL, `numero` TEXT NOT NULL, " +
                "`clientId` TEXT, `clientNom` TEXT NOT NULL, `equipementId` TEXT, `equipementNom` " +
                "TEXT NOT NULL, `objet` TEXT NOT NULL, `statut` TEXT NOT NULL, `tauxTva` REAL NOT " +
                "NULL, `tvaOfferte` INTEGER NOT NULL, `assujettiTva` INTEGER NOT NULL, `creeLe` TEXT, " +
                "`valableJusquau` TEXT, `modifieLe` INTEGER NOT NULL, PRIMARY KEY(`id`))",
            "CREATE INDEX IF NOT EXISTS `index_devis_clientId` ON `devis` (`clientId`)",
            "CREATE INDEX IF NOT EXISTS `index_devis_equipementId` ON `devis` (`equipementId`)",
            "CREATE TABLE IF NOT EXISTS `lignes_devis` (`id` TEXT NOT NULL, `devisId` TEXT NOT " +
                "NULL, `designation` TEXT NOT NULL, `quantite` REAL NOT NULL, `unite` TEXT NOT NULL, " +
                "`prixUnitaire` REAL NOT NULL, `offerte` INTEGER NOT NULL, `deplacement` INTEGER NOT " +
                "NULL, `rang` INTEGER NOT NULL, PRIMARY KEY(`id`))",
            "CREATE INDEX IF NOT EXISTS `index_lignes_devis_devisId` ON `lignes_devis` " +
                "(`devisId`)",
            "CREATE TABLE IF NOT EXISTS `parametres` (`id` INTEGER NOT NULL, `technicien` TEXT " +
                "NOT NULL, `attestation` TEXT NOT NULL, `themeSombre` INTEGER NOT NULL, `modeGants` " +
                "INTEGER NOT NULL, `chronoAuto` INTEGER NOT NULL, `tauxHoraire` REAL NOT NULL, " +
                "`tauxTva` REAL NOT NULL, `assujettiTva` INTEGER NOT NULL, `entreprise` TEXT NOT " +
                "NULL, `entrepriseAdresse` TEXT NOT NULL, `entrepriseTelephone` TEXT NOT NULL, " +
                "`entrepriseEmail` TEXT NOT NULL, `entrepriseSiret` TEXT NOT NULL, `logoFichier` " +
                "TEXT, `adresseDepart` TEXT NOT NULL, `modeDeplacement` TEXT NOT NULL, `prixKm` REAL " +
                "NOT NULL, `prixHeureTrajet` REAL NOT NULL, `minimumDeplacement` REAL NOT NULL, " +
                "`refacturerPeages` INTEGER NOT NULL, `delaiPaiementJours` INTEGER NOT NULL, " +
                "`tauxPenalitesRetard` REAL NOT NULL, `derniereSauvegardeLe` INTEGER, `modifieLe` " +
                "INTEGER NOT NULL, PRIMARY KEY(`id`))",
            "CREATE TABLE IF NOT EXISTS `techniciens` (`id` TEXT NOT NULL, `nom` TEXT NOT NULL, " +
                "`modifieLe` INTEGER NOT NULL, PRIMARY KEY(`id`))",
            "CREATE TABLE IF NOT EXISTS `points_checklist` (`id` TEXT NOT NULL, `interventionId` " +
                "TEXT NOT NULL, `libelle` TEXT NOT NULL, `fait` INTEGER NOT NULL, `rang` INTEGER NOT " +
                "NULL, `modifieLe` INTEGER NOT NULL, PRIMARY KEY(`id`))",
            "CREATE INDEX IF NOT EXISTS `index_points_checklist_interventionId` ON " +
                "`points_checklist` (`interventionId`)",
            "CREATE TABLE IF NOT EXISTS `prestations` (`id` TEXT NOT NULL, `designation` TEXT NOT " +
                "NULL, `categorie` TEXT NOT NULL, `prixUnitaire` REAL NOT NULL, `unite` TEXT NOT " +
                "NULL, `parUnite` INTEGER NOT NULL DEFAULT 0, `rang` INTEGER NOT NULL, `modifieLe` " +
                "INTEGER NOT NULL, PRIMARY KEY(`id`))",
            "CREATE INDEX IF NOT EXISTS `index_prestations_categorie` ON `prestations` " +
                "(`categorie`)",
            "CREATE TABLE IF NOT EXISTS `verifications_fluide` (`fluide` TEXT NOT NULL, " +
                "`verifieLe` INTEGER NOT NULL, `par` TEXT NOT NULL, PRIMARY KEY(`fluide`))",
            "CREATE TABLE IF NOT EXISTS `trajets` (`id` TEXT NOT NULL, `devisId` TEXT NOT NULL, " +
                "`depart` TEXT NOT NULL, `arrivee` TEXT NOT NULL, `distanceKm` REAL NOT NULL, " +
                "`dureeMinutes` INTEGER NOT NULL, `peages` REAL NOT NULL, `peagesConnus` INTEGER NOT " +
                "NULL, `allerRetour` INTEGER NOT NULL, `offert` INTEGER NOT NULL, `origine` TEXT NOT " +
                "NULL, `calculeLe` INTEGER, `modifieLe` INTEGER NOT NULL, PRIMARY KEY(`id`))",
            "CREATE INDEX IF NOT EXISTS `index_trajets_devisId` ON `trajets` (`devisId`)",
            "CREATE TABLE IF NOT EXISTS `factures` (`id` TEXT NOT NULL, `numero` TEXT NOT NULL, " +
                "`clientId` TEXT, `clientNom` TEXT NOT NULL, `clientAdresse` TEXT NOT NULL, " +
                "`interventionId` TEXT, `devisId` TEXT, `equipementNom` TEXT NOT NULL, `objet` TEXT " +
                "NOT NULL, `statut` TEXT NOT NULL, `tauxTva` REAL NOT NULL, `tvaOfferte` INTEGER NOT " +
                "NULL, `assujettiTva` INTEGER NOT NULL, `emiseLe` TEXT, `echeanceLe` TEXT, " +
                "`tauxPenalites` REAL NOT NULL, `payeeLe` TEXT, `relanceeLe` TEXT, `modifieLe` " +
                "INTEGER NOT NULL, PRIMARY KEY(`id`))",
            "CREATE INDEX IF NOT EXISTS `index_factures_clientId` ON `factures` (`clientId`)",
            "CREATE INDEX IF NOT EXISTS `index_factures_interventionId` ON `factures` " +
                "(`interventionId`)",
            "CREATE INDEX IF NOT EXISTS `index_factures_devisId` ON `factures` (`devisId`)",
            "CREATE TABLE IF NOT EXISTS `lignes_facture` (`id` TEXT NOT NULL, `factureId` TEXT " +
                "NOT NULL, `designation` TEXT NOT NULL, `quantite` REAL NOT NULL, `unite` TEXT NOT " +
                "NULL, `prixUnitaire` REAL NOT NULL, `offerte` INTEGER NOT NULL, `rang` INTEGER NOT " +
                "NULL, PRIMARY KEY(`id`))",
            "CREATE INDEX IF NOT EXISTS `index_lignes_facture_factureId` ON `lignes_facture` " +
                "(`factureId`)",
        )

        val DDL_V11: List<String> = listOf(
            "CREATE TABLE IF NOT EXISTS `interventions` (`id` TEXT NOT NULL, `date` TEXT NOT " +
                "NULL, `heure` TEXT NOT NULL, `client` TEXT NOT NULL, `ville` TEXT NOT NULL, `typeId` " +
                "TEXT, `typeLibelle` TEXT NOT NULL, `clientId` TEXT, `equipementId` TEXT, " +
                "`equipementNom` TEXT NOT NULL, `statut` TEXT NOT NULL, `notes` TEXT NOT NULL, " +
                "`urgente` INTEGER NOT NULL, `dureeMin` INTEGER NOT NULL, `technicienId` TEXT, " +
                "`technicienNom` TEXT NOT NULL, `numero` TEXT NOT NULL, `signatureFichier` TEXT, " +
                "`signeeLe` INTEGER, `modifieLe` INTEGER NOT NULL, `arriveeLe` INTEGER, `demarreLe` " +
                "INTEGER, `cumuleS` INTEGER NOT NULL, PRIMARY KEY(`id`))",
            "CREATE INDEX IF NOT EXISTS `index_interventions_date` ON `interventions` (`date`)",
            "CREATE INDEX IF NOT EXISTS `index_interventions_technicienId` ON `interventions` " +
                "(`technicienId`)",
            "CREATE TABLE IF NOT EXISTS `clients` (`id` TEXT NOT NULL, `nom` TEXT NOT NULL, " +
                "`ville` TEXT NOT NULL, `adresse` TEXT NOT NULL, `telephone` TEXT NOT NULL, " +
                "`modifieLe` INTEGER NOT NULL, PRIMARY KEY(`id`))",
            "CREATE TABLE IF NOT EXISTS `types_intervention` (`id` TEXT NOT NULL, `libelle` TEXT " +
                "NOT NULL, `modifieLe` INTEGER NOT NULL, PRIMARY KEY(`id`))",
            "CREATE TABLE IF NOT EXISTS `equipements` (`id` TEXT NOT NULL, `clientId` TEXT NOT " +
                "NULL, `nom` TEXT NOT NULL, `parentId` TEXT, `marque` TEXT NOT NULL, `modele` TEXT " +
                "NOT NULL, `numeroSerie` TEXT NOT NULL, `fluide` TEXT NOT NULL, `chargeKg` REAL, " +
                "`misEnServiceLe` TEXT, `dernierControleLe` TEXT, `modifieLe` INTEGER NOT NULL, " +
                "PRIMARY KEY(`id`))",
            "CREATE INDEX IF NOT EXISTS `index_equipements_clientId` ON `equipements` " +
                "(`clientId`)",
            "CREATE INDEX IF NOT EXISTS `index_equipements_parentId` ON `equipements` " +
                "(`parentId`)",
            "CREATE TABLE IF NOT EXISTS `photos` (`id` TEXT NOT NULL, `equipementId` TEXT, " +
                "`interventionId` TEXT, `categorie` TEXT NOT NULL, `fichier` TEXT NOT NULL, `legende` " +
                "TEXT NOT NULL, `priseLe` INTEGER NOT NULL, PRIMARY KEY(`id`))",
            "CREATE INDEX IF NOT EXISTS `index_photos_equipementId` ON `photos` (`equipementId`)",
            "CREATE INDEX IF NOT EXISTS `index_photos_interventionId` ON `photos` " +
                "(`interventionId`)",
            "CREATE TABLE IF NOT EXISTS `releves` (`id` TEXT NOT NULL, `interventionId` TEXT NOT " +
                "NULL, `equipementId` TEXT, `bpBar` REAL, `hpBar` REAL, `surchauffeK` REAL, " +
                "`sousRefroidissementK` REAL, `releveLe` INTEGER NOT NULL, `modifieLe` INTEGER NOT " +
                "NULL, PRIMARY KEY(`id`))",
            "CREATE INDEX IF NOT EXISTS `index_releves_interventionId` ON `releves` " +
                "(`interventionId`)",
            "CREATE INDEX IF NOT EXISTS `index_releves_equipementId` ON `releves` " +
                "(`equipementId`)",
            "CREATE TABLE IF NOT EXISTS `mouvements_fluide` (`id` TEXT NOT NULL, `interventionId` " +
                "TEXT NOT NULL, `equipementId` TEXT, `fluide` TEXT NOT NULL, `sens` TEXT NOT NULL, " +
                "`masseKg` REAL NOT NULL, `le` INTEGER NOT NULL, `modifieLe` INTEGER NOT NULL, " +
                "PRIMARY KEY(`id`))",
            "CREATE INDEX IF NOT EXISTS `index_mouvements_fluide_interventionId` ON " +
                "`mouvements_fluide` (`interventionId`)",
            "CREATE INDEX IF NOT EXISTS `index_mouvements_fluide_equipementId` ON " +
                "`mouvements_fluide` (`equipementId`)",
            "CREATE TABLE IF NOT EXISTS `pieces_posees` (`id` TEXT NOT NULL, `interventionId` " +
                "TEXT NOT NULL, `designation` TEXT NOT NULL, `reference` TEXT NOT NULL, `quantite` " +
                "REAL NOT NULL, `prixUnitaire` REAL, `modifieLe` INTEGER NOT NULL, PRIMARY KEY(`id`))",
            "CREATE INDEX IF NOT EXISTS `index_pieces_posees_interventionId` ON `pieces_posees` " +
                "(`interventionId`)",
            "CREATE TABLE IF NOT EXISTS `devis` (`id` TEXT NOT NULL, `numero` TEXT NOT NULL, " +
                "`clientId` TEXT, `clientNom` TEXT NOT NULL, `equipementId` TEXT, `equipementNom` " +
                "TEXT NOT NULL, `objet` TEXT NOT NULL, `statut` TEXT NOT NULL, `tauxTva` REAL NOT " +
                "NULL, `tvaOfferte` INTEGER NOT NULL, `assujettiTva` INTEGER NOT NULL, `creeLe` TEXT, " +
                "`valableJusquau` TEXT, `modifieLe` INTEGER NOT NULL, PRIMARY KEY(`id`))",
            "CREATE INDEX IF NOT EXISTS `index_devis_clientId` ON `devis` (`clientId`)",
            "CREATE INDEX IF NOT EXISTS `index_devis_equipementId` ON `devis` (`equipementId`)",
            "CREATE TABLE IF NOT EXISTS `lignes_devis` (`id` TEXT NOT NULL, `devisId` TEXT NOT " +
                "NULL, `designation` TEXT NOT NULL, `quantite` REAL NOT NULL, `unite` TEXT NOT NULL, " +
                "`prixUnitaire` REAL NOT NULL, `offerte` INTEGER NOT NULL, `deplacement` INTEGER NOT " +
                "NULL, `rang` INTEGER NOT NULL, PRIMARY KEY(`id`))",
            "CREATE INDEX IF NOT EXISTS `index_lignes_devis_devisId` ON `lignes_devis` " +
                "(`devisId`)",
            "CREATE TABLE IF NOT EXISTS `parametres` (`id` INTEGER NOT NULL, `technicien` TEXT " +
                "NOT NULL, `attestation` TEXT NOT NULL, `themeSombre` INTEGER NOT NULL, `modeGants` " +
                "INTEGER NOT NULL, `chronoAuto` INTEGER NOT NULL, `tauxHoraire` REAL NOT NULL, " +
                "`tauxTva` REAL NOT NULL, `assujettiTva` INTEGER NOT NULL, `entreprise` TEXT NOT " +
                "NULL, `entrepriseAdresse` TEXT NOT NULL, `entrepriseTelephone` TEXT NOT NULL, " +
                "`entrepriseEmail` TEXT NOT NULL, `entrepriseSiret` TEXT NOT NULL, `logoFichier` " +
                "TEXT, `adresseDepart` TEXT NOT NULL, `modeDeplacement` TEXT NOT NULL, `prixKm` REAL " +
                "NOT NULL, `prixHeureTrajet` REAL NOT NULL, `minimumDeplacement` REAL NOT NULL, " +
                "`refacturerPeages` INTEGER NOT NULL, `derniereSauvegardeLe` INTEGER, `modifieLe` " +
                "INTEGER NOT NULL, PRIMARY KEY(`id`))",
            "CREATE TABLE IF NOT EXISTS `techniciens` (`id` TEXT NOT NULL, `nom` TEXT NOT NULL, " +
                "`modifieLe` INTEGER NOT NULL, PRIMARY KEY(`id`))",
            "CREATE TABLE IF NOT EXISTS `points_checklist` (`id` TEXT NOT NULL, `interventionId` " +
                "TEXT NOT NULL, `libelle` TEXT NOT NULL, `fait` INTEGER NOT NULL, `rang` INTEGER NOT " +
                "NULL, `modifieLe` INTEGER NOT NULL, PRIMARY KEY(`id`))",
            "CREATE INDEX IF NOT EXISTS `index_points_checklist_interventionId` ON " +
                "`points_checklist` (`interventionId`)",
            "CREATE TABLE IF NOT EXISTS `prestations` (`id` TEXT NOT NULL, `designation` TEXT NOT " +
                "NULL, `categorie` TEXT NOT NULL, `prixUnitaire` REAL NOT NULL, `unite` TEXT NOT " +
                "NULL, `parUnite` INTEGER NOT NULL DEFAULT 0, `rang` INTEGER NOT NULL, `modifieLe` " +
                "INTEGER NOT NULL, PRIMARY KEY(`id`))",
            "CREATE INDEX IF NOT EXISTS `index_prestations_categorie` ON `prestations` " +
                "(`categorie`)",
            "CREATE TABLE IF NOT EXISTS `verifications_fluide` (`fluide` TEXT NOT NULL, " +
                "`verifieLe` INTEGER NOT NULL, `par` TEXT NOT NULL, PRIMARY KEY(`fluide`))",
            "CREATE TABLE IF NOT EXISTS `trajets` (`id` TEXT NOT NULL, `devisId` TEXT NOT NULL, " +
                "`depart` TEXT NOT NULL, `arrivee` TEXT NOT NULL, `distanceKm` REAL NOT NULL, " +
                "`dureeMinutes` INTEGER NOT NULL, `peages` REAL NOT NULL, `peagesConnus` INTEGER NOT " +
                "NULL, `allerRetour` INTEGER NOT NULL, `offert` INTEGER NOT NULL, `origine` TEXT NOT " +
                "NULL, `calculeLe` INTEGER, `modifieLe` INTEGER NOT NULL, PRIMARY KEY(`id`))",
            "CREATE INDEX IF NOT EXISTS `index_trajets_devisId` ON `trajets` (`devisId`)",
        )

        /** Le schéma de la version 16, repris mot pour mot de `app/schemas/16.json`. */
        val DDL_V16: List<String> = listOf(
            "CREATE TABLE IF NOT EXISTS `interventions` (`id` TEXT NOT NULL, `date` TEXT " +
                "NOT NULL, `heure` TEXT NOT NULL, `client` TEXT NOT NULL, `ville` TEXT NOT " +
                "NULL, `typeId` TEXT, `typeLibelle` TEXT NOT NULL, `clientId` TEXT, " +
                "`clientFactureId` TEXT, `clientFactureNom` TEXT NOT NULL, `equipementId` " +
                "TEXT, `equipementNom` TEXT NOT NULL, `statut` TEXT NOT NULL, `notes` TEXT " +
                "NOT NULL, `urgente` INTEGER NOT NULL, `dureeMin` INTEGER NOT NULL, " +
                "`technicienId` TEXT, `technicienNom` TEXT NOT NULL, `numero` TEXT NOT NULL, " +
                "`signatureFichier` TEXT, `signeeLe` INTEGER, `modifieLe` INTEGER NOT NULL, " +
                "`arriveeLe` INTEGER, `demarreLe` INTEGER, `cumuleS` INTEGER NOT NULL, " +
                "PRIMARY KEY(`id`))",
            "CREATE INDEX IF NOT EXISTS `index_interventions_date` ON `interventions` " +
                "(`date`)",
            "CREATE INDEX IF NOT EXISTS `index_interventions_technicienId` ON " +
                "`interventions` (`technicienId`)",
            "CREATE TABLE IF NOT EXISTS `clients` (`id` TEXT NOT NULL, `nom` TEXT NOT " +
                "NULL, `ville` TEXT NOT NULL, `adresse` TEXT NOT NULL, `telephone` TEXT NOT " +
                "NULL, `parentId` TEXT, `modifieLe` INTEGER NOT NULL, PRIMARY KEY(`id`))",
            "CREATE INDEX IF NOT EXISTS `index_clients_parentId` ON `clients` " +
                "(`parentId`)",
            "CREATE TABLE IF NOT EXISTS `types_intervention` (`id` TEXT NOT NULL, " +
                "`libelle` TEXT NOT NULL, `modifieLe` INTEGER NOT NULL, PRIMARY KEY(`id`))",
            "CREATE TABLE IF NOT EXISTS `equipements` (`id` TEXT NOT NULL, `clientId` " +
                "TEXT NOT NULL, `nom` TEXT NOT NULL, `parentId` TEXT, `marque` TEXT NOT NULL," +
                " `modele` TEXT NOT NULL, `numeroSerie` TEXT NOT NULL, `fluide` TEXT NOT " +
                "NULL, `chargeKg` REAL, `misEnServiceLe` TEXT, `dernierControleLe` TEXT, " +
                "`modifieLe` INTEGER NOT NULL, PRIMARY KEY(`id`))",
            "CREATE INDEX IF NOT EXISTS `index_equipements_clientId` ON `equipements` " +
                "(`clientId`)",
            "CREATE INDEX IF NOT EXISTS `index_equipements_parentId` ON `equipements` " +
                "(`parentId`)",
            "CREATE TABLE IF NOT EXISTS `photos` (`id` TEXT NOT NULL, `equipementId` " +
                "TEXT, `interventionId` TEXT, `categorie` TEXT NOT NULL, `fichier` TEXT NOT " +
                "NULL, `legende` TEXT NOT NULL, `priseLe` INTEGER NOT NULL, PRIMARY " +
                "KEY(`id`))",
            "CREATE INDEX IF NOT EXISTS `index_photos_equipementId` ON `photos` " +
                "(`equipementId`)",
            "CREATE INDEX IF NOT EXISTS `index_photos_interventionId` ON `photos` " +
                "(`interventionId`)",
            "CREATE TABLE IF NOT EXISTS `releves` (`id` TEXT NOT NULL, `interventionId` " +
                "TEXT NOT NULL, `equipementId` TEXT, `bpBar` REAL, `hpBar` REAL, " +
                "`surchauffeK` REAL, `sousRefroidissementK` REAL, `releveLe` INTEGER NOT " +
                "NULL, `modifieLe` INTEGER NOT NULL, PRIMARY KEY(`id`))",
            "CREATE INDEX IF NOT EXISTS `index_releves_interventionId` ON `releves` " +
                "(`interventionId`)",
            "CREATE INDEX IF NOT EXISTS `index_releves_equipementId` ON `releves` " +
                "(`equipementId`)",
            "CREATE TABLE IF NOT EXISTS `mouvements_fluide` (`id` TEXT NOT NULL, " +
                "`interventionId` TEXT NOT NULL, `equipementId` TEXT, `fluide` TEXT NOT NULL," +
                " `sens` TEXT NOT NULL, `masseKg` REAL NOT NULL, `prixAchatKg` REAL NOT NULL," +
                " `le` INTEGER NOT NULL, `modifieLe` INTEGER NOT NULL, PRIMARY KEY(`id`))",
            "CREATE INDEX IF NOT EXISTS `index_mouvements_fluide_interventionId` ON " +
                "`mouvements_fluide` (`interventionId`)",
            "CREATE INDEX IF NOT EXISTS `index_mouvements_fluide_equipementId` ON " +
                "`mouvements_fluide` (`equipementId`)",
            "CREATE TABLE IF NOT EXISTS `pieces_posees` (`id` TEXT NOT NULL, " +
                "`interventionId` TEXT NOT NULL, `designation` TEXT NOT NULL, `reference` " +
                "TEXT NOT NULL, `quantite` REAL NOT NULL, `prixUnitaire` REAL, `prixAchat` " +
                "REAL NOT NULL, `modifieLe` INTEGER NOT NULL, PRIMARY KEY(`id`))",
            "CREATE INDEX IF NOT EXISTS `index_pieces_posees_interventionId` ON " +
                "`pieces_posees` (`interventionId`)",
            "CREATE TABLE IF NOT EXISTS `devis` (`id` TEXT NOT NULL, `numero` TEXT NOT " +
                "NULL, `clientId` TEXT, `clientNom` TEXT NOT NULL, `equipementId` TEXT, " +
                "`equipementNom` TEXT NOT NULL, `objet` TEXT NOT NULL, `statut` TEXT NOT " +
                "NULL, `tauxTva` REAL NOT NULL, `tvaOfferte` INTEGER NOT NULL, `assujettiTva`" +
                " INTEGER NOT NULL, `creeLe` TEXT, `valableJusquau` TEXT, `modifieLe` INTEGER" +
                " NOT NULL, PRIMARY KEY(`id`))",
            "CREATE INDEX IF NOT EXISTS `index_devis_clientId` ON `devis` (`clientId`)",
            "CREATE INDEX IF NOT EXISTS `index_devis_equipementId` ON `devis` " +
                "(`equipementId`)",
            "CREATE TABLE IF NOT EXISTS `lignes_devis` (`id` TEXT NOT NULL, `devisId` " +
                "TEXT NOT NULL, `designation` TEXT NOT NULL, `quantite` REAL NOT NULL, " +
                "`unite` TEXT NOT NULL, `prixUnitaire` REAL NOT NULL, `offerte` INTEGER NOT " +
                "NULL, `deplacement` INTEGER NOT NULL, `rang` INTEGER NOT NULL, PRIMARY " +
                "KEY(`id`))",
            "CREATE INDEX IF NOT EXISTS `index_lignes_devis_devisId` ON `lignes_devis` " +
                "(`devisId`)",
            "CREATE TABLE IF NOT EXISTS `parametres` (`id` INTEGER NOT NULL, `technicien`" +
                " TEXT NOT NULL, `attestation` TEXT NOT NULL, `themeSombre` INTEGER NOT NULL," +
                " `modeGants` INTEGER NOT NULL, `chronoAuto` INTEGER NOT NULL, `tauxHoraire` " +
                "REAL NOT NULL, `coutHoraireInterne` REAL NOT NULL, `tauxTva` REAL NOT NULL, " +
                "`assujettiTva` INTEGER NOT NULL, `entreprise` TEXT NOT NULL, " +
                "`entrepriseAdresse` TEXT NOT NULL, `entrepriseTelephone` TEXT NOT NULL, " +
                "`entrepriseEmail` TEXT NOT NULL, `entrepriseSiret` TEXT NOT NULL, " +
                "`logoFichier` TEXT, `adresseDepart` TEXT NOT NULL, `modeDeplacement` TEXT " +
                "NOT NULL, `prixKm` REAL NOT NULL, `prixHeureTrajet` REAL NOT NULL, " +
                "`minimumDeplacement` REAL NOT NULL, `refacturerPeages` INTEGER NOT NULL, " +
                "`delaiPaiementJours` INTEGER NOT NULL, `tauxPenalitesRetard` REAL NOT NULL, " +
                "`derniereSauvegardeLe` INTEGER, `modifieLe` INTEGER NOT NULL, PRIMARY " +
                "KEY(`id`))",
            "CREATE TABLE IF NOT EXISTS `techniciens` (`id` TEXT NOT NULL, `nom` TEXT NOT" +
                " NULL, `modifieLe` INTEGER NOT NULL, PRIMARY KEY(`id`))",
            "CREATE TABLE IF NOT EXISTS `points_checklist` (`id` TEXT NOT NULL, " +
                "`interventionId` TEXT NOT NULL, `libelle` TEXT NOT NULL, `fait` INTEGER NOT " +
                "NULL, `rang` INTEGER NOT NULL, `modifieLe` INTEGER NOT NULL, PRIMARY " +
                "KEY(`id`))",
            "CREATE INDEX IF NOT EXISTS `index_points_checklist_interventionId` ON " +
                "`points_checklist` (`interventionId`)",
            "CREATE TABLE IF NOT EXISTS `prestations` (`id` TEXT NOT NULL, `designation` " +
                "TEXT NOT NULL, `categorie` TEXT NOT NULL, `prixUnitaire` REAL NOT NULL, " +
                "`unite` TEXT NOT NULL, `parUnite` INTEGER NOT NULL DEFAULT 0, `rang` INTEGER" +
                " NOT NULL, `modifieLe` INTEGER NOT NULL, PRIMARY KEY(`id`))",
            "CREATE INDEX IF NOT EXISTS `index_prestations_categorie` ON `prestations` " +
                "(`categorie`)",
            "CREATE TABLE IF NOT EXISTS `verifications_fluide` (`fluide` TEXT NOT NULL, " +
                "`verifieLe` INTEGER NOT NULL, `par` TEXT NOT NULL, PRIMARY KEY(`fluide`))",
            "CREATE TABLE IF NOT EXISTS `trajets` (`id` TEXT NOT NULL, `devisId` TEXT NOT" +
                " NULL, `depart` TEXT NOT NULL, `arrivee` TEXT NOT NULL, `distanceKm` REAL " +
                "NOT NULL, `dureeMinutes` INTEGER NOT NULL, `peages` REAL NOT NULL, " +
                "`peagesConnus` INTEGER NOT NULL, `allerRetour` INTEGER NOT NULL, `offert` " +
                "INTEGER NOT NULL, `origine` TEXT NOT NULL, `calculeLe` INTEGER, `modifieLe` " +
                "INTEGER NOT NULL, PRIMARY KEY(`id`))",
            "CREATE INDEX IF NOT EXISTS `index_trajets_devisId` ON `trajets` (`devisId`)",
            "CREATE TABLE IF NOT EXISTS `factures` (`id` TEXT NOT NULL, `numero` TEXT NOT" +
                " NULL, `clientId` TEXT, `clientNom` TEXT NOT NULL, `clientAdresse` TEXT NOT " +
                "NULL, `interventionId` TEXT, `devisId` TEXT, `equipementNom` TEXT NOT NULL, " +
                "`objet` TEXT NOT NULL, `statut` TEXT NOT NULL, `tauxTva` REAL NOT NULL, " +
                "`tvaOfferte` INTEGER NOT NULL, `assujettiTva` INTEGER NOT NULL, `emiseLe` " +
                "TEXT, `echeanceLe` TEXT, `tauxPenalites` REAL NOT NULL, `payeeLe` TEXT, " +
                "`relanceeLe` TEXT, `modifieLe` INTEGER NOT NULL, PRIMARY KEY(`id`))",
            "CREATE INDEX IF NOT EXISTS `index_factures_clientId` ON `factures` " +
                "(`clientId`)",
            "CREATE INDEX IF NOT EXISTS `index_factures_interventionId` ON `factures` " +
                "(`interventionId`)",
            "CREATE INDEX IF NOT EXISTS `index_factures_devisId` ON `factures` " +
                "(`devisId`)",
            "CREATE TABLE IF NOT EXISTS `lignes_facture` (`id` TEXT NOT NULL, `factureId`" +
                " TEXT NOT NULL, `designation` TEXT NOT NULL, `quantite` REAL NOT NULL, " +
                "`unite` TEXT NOT NULL, `prixUnitaire` REAL NOT NULL, `offerte` INTEGER NOT " +
                "NULL, `rang` INTEGER NOT NULL, PRIMARY KEY(`id`))",
            "CREATE INDEX IF NOT EXISTS `index_lignes_facture_factureId` ON " +
                "`lignes_facture` (`factureId`)",
            "CREATE TABLE IF NOT EXISTS `fournisseurs` (`id` TEXT NOT NULL, `nom` TEXT " +
                "NOT NULL, `categorie` TEXT NOT NULL, `telephone` TEXT NOT NULL, `email` TEXT" +
                " NOT NULL, `adresse` TEXT NOT NULL, `ville` TEXT NOT NULL, `siteCatalogue` " +
                "TEXT NOT NULL, `prefere` INTEGER NOT NULL, `notes` TEXT NOT NULL, " +
                "`modifieLe` INTEGER NOT NULL, PRIMARY KEY(`id`))",
            "CREATE INDEX IF NOT EXISTS `index_fournisseurs_categorie` ON `fournisseurs` " +
                "(`categorie`)",
            "CREATE TABLE IF NOT EXISTS `articles` (`id` TEXT NOT NULL, `reference` TEXT " +
                "NOT NULL, `designation` TEXT NOT NULL, `fournisseurId` TEXT, " +
                "`fournisseurNom` TEXT NOT NULL, `prixAchat` REAL NOT NULL, `prixVente` REAL " +
                "NOT NULL, `unite` TEXT NOT NULL, `modifieLe` INTEGER NOT NULL, PRIMARY " +
                "KEY(`id`))",
            "CREATE INDEX IF NOT EXISTS `index_articles_fournisseurId` ON `articles` " +
                "(`fournisseurId`)",
            "CREATE INDEX IF NOT EXISTS `index_articles_reference` ON `articles` " +
                "(`reference`)",
            "CREATE TABLE IF NOT EXISTS `stocks` (`id` TEXT NOT NULL, `articleId` TEXT " +
                "NOT NULL, `lieu` TEXT NOT NULL, `quantite` REAL NOT NULL, `minimum` REAL NOT" +
                " NULL, `modifieLe` INTEGER NOT NULL, PRIMARY KEY(`id`))",
            "CREATE UNIQUE INDEX IF NOT EXISTS `index_stocks_articleId_lieu` ON `stocks` " +
                "(`articleId`, `lieu`)",
            "CREATE INDEX IF NOT EXISTS `index_stocks_articleId` ON `stocks` " +
                "(`articleId`)",
            "CREATE TABLE IF NOT EXISTS `paliers_prestation` (`id` TEXT NOT NULL, " +
                "`prestationId` TEXT NOT NULL, `aPartirDe` INTEGER NOT NULL, `prixUnitaire` " +
                "REAL NOT NULL, `modifieLe` INTEGER NOT NULL, PRIMARY KEY(`id`))",
            "CREATE INDEX IF NOT EXISTS `index_paliers_prestation_prestationId` ON " +
                "`paliers_prestation` (`prestationId`)",
        )

        /** Le schéma de la version 23, engendré depuis `23.json` comme les précédents. */
        val DDL_V23: List<String> = listOf(
            "CREATE TABLE IF NOT EXISTS `interventions` (`id` TEXT NOT NULL, `date` TEXT " +
                "NOT NULL, `heure` TEXT NOT NULL, `client` TEXT NOT NULL, `ville` TEXT NOT " +
                "NULL, `typeId` TEXT, `typeLibelle` TEXT NOT NULL, `clientId` TEXT, " +
                "`clientFactureId` TEXT, `clientFactureNom` TEXT NOT NULL, `equipementId` " +
                "TEXT, `equipementNom` TEXT NOT NULL, `statut` TEXT NOT NULL, `notes` TEXT " +
                "NOT NULL, `urgente` INTEGER NOT NULL, `dureeMin` INTEGER NOT NULL, " +
                "`technicienId` TEXT, `technicienNom` TEXT NOT NULL, `numero` TEXT NOT NULL, " +
                "`signatureFichier` TEXT, `signeeLe` INTEGER, `modifieLe` INTEGER NOT NULL, " +
                "`arriveeLe` INTEGER, `demarreLe` INTEGER, `cumuleS` INTEGER NOT NULL, " +
                "PRIMARY KEY(`id`))",
            "CREATE INDEX IF NOT EXISTS `index_interventions_date` ON `interventions` " +
                "(`date`)",
            "CREATE INDEX IF NOT EXISTS `index_interventions_technicienId` ON " +
                "`interventions` (`technicienId`)",
            "CREATE TABLE IF NOT EXISTS `clients` (`id` TEXT NOT NULL, `nom` TEXT NOT " +
                "NULL, `ville` TEXT NOT NULL, `adresse` TEXT NOT NULL, `telephone` TEXT NOT " +
                "NULL, `parentId` TEXT, `modifieLe` INTEGER NOT NULL, PRIMARY KEY(`id`))",
            "CREATE INDEX IF NOT EXISTS `index_clients_parentId` ON `clients` " +
                "(`parentId`)",
            "CREATE TABLE IF NOT EXISTS `types_intervention` (`id` TEXT NOT NULL, " +
                "`libelle` TEXT NOT NULL, `modifieLe` INTEGER NOT NULL, PRIMARY KEY(`id`))",
            "CREATE TABLE IF NOT EXISTS `equipements` (`id` TEXT NOT NULL, `clientId` " +
                "TEXT NOT NULL, `nom` TEXT NOT NULL, `parentId` TEXT, `marque` TEXT NOT NULL," +
                " `modele` TEXT NOT NULL, `numeroSerie` TEXT NOT NULL, `fluide` TEXT NOT " +
                "NULL, `chargeKg` REAL, `misEnServiceLe` TEXT, `dernierControleLe` TEXT, " +
                "`zone` TEXT NOT NULL, `detecteurFuite` INTEGER NOT NULL, `modifieLe` INTEGER" +
                " NOT NULL, PRIMARY KEY(`id`))",
            "CREATE INDEX IF NOT EXISTS `index_equipements_clientId` ON `equipements` " +
                "(`clientId`)",
            "CREATE INDEX IF NOT EXISTS `index_equipements_parentId` ON `equipements` " +
                "(`parentId`)",
            "CREATE TABLE IF NOT EXISTS `photos` (`id` TEXT NOT NULL, `equipementId` " +
                "TEXT, `interventionId` TEXT, `categorie` TEXT NOT NULL, `fichier` TEXT NOT " +
                "NULL, `legende` TEXT NOT NULL, `priseLe` INTEGER NOT NULL, PRIMARY " +
                "KEY(`id`))",
            "CREATE INDEX IF NOT EXISTS `index_photos_equipementId` ON `photos` " +
                "(`equipementId`)",
            "CREATE INDEX IF NOT EXISTS `index_photos_interventionId` ON `photos` " +
                "(`interventionId`)",
            "CREATE TABLE IF NOT EXISTS `releves` (`id` TEXT NOT NULL, `interventionId` " +
                "TEXT NOT NULL, `equipementId` TEXT, `bpBar` REAL, `hpBar` REAL, " +
                "`surchauffeK` REAL, `sousRefroidissementK` REAL, `releveLe` INTEGER NOT " +
                "NULL, `modifieLe` INTEGER NOT NULL, PRIMARY KEY(`id`))",
            "CREATE INDEX IF NOT EXISTS `index_releves_interventionId` ON `releves` " +
                "(`interventionId`)",
            "CREATE INDEX IF NOT EXISTS `index_releves_equipementId` ON `releves` " +
                "(`equipementId`)",
            "CREATE TABLE IF NOT EXISTS `mouvements_fluide` (`id` TEXT NOT NULL, " +
                "`interventionId` TEXT NOT NULL, `equipementId` TEXT, `fluide` TEXT NOT NULL," +
                " `sens` TEXT NOT NULL, `masseKg` REAL NOT NULL, `prixAchatKg` REAL NOT NULL," +
                " `le` INTEGER NOT NULL, `modifieLe` INTEGER NOT NULL, PRIMARY KEY(`id`))",
            "CREATE INDEX IF NOT EXISTS `index_mouvements_fluide_interventionId` ON " +
                "`mouvements_fluide` (`interventionId`)",
            "CREATE INDEX IF NOT EXISTS `index_mouvements_fluide_equipementId` ON " +
                "`mouvements_fluide` (`equipementId`)",
            "CREATE TABLE IF NOT EXISTS `pieces_posees` (`id` TEXT NOT NULL, " +
                "`interventionId` TEXT NOT NULL, `designation` TEXT NOT NULL, `reference` " +
                "TEXT NOT NULL, `quantite` REAL NOT NULL, `prixUnitaire` REAL, `prixAchat` " +
                "REAL NOT NULL, `modifieLe` INTEGER NOT NULL, PRIMARY KEY(`id`))",
            "CREATE INDEX IF NOT EXISTS `index_pieces_posees_interventionId` ON " +
                "`pieces_posees` (`interventionId`)",
            "CREATE TABLE IF NOT EXISTS `devis` (`id` TEXT NOT NULL, `numero` TEXT NOT " +
                "NULL, `clientId` TEXT, `clientNom` TEXT NOT NULL, `equipementId` TEXT, " +
                "`equipementNom` TEXT NOT NULL, `objet` TEXT NOT NULL, `statut` TEXT NOT " +
                "NULL, `tauxTva` REAL NOT NULL, `tvaOfferte` INTEGER NOT NULL, `assujettiTva`" +
                " INTEGER NOT NULL, `creeLe` TEXT, `valableJusquau` TEXT, `modifieLe` INTEGER" +
                " NOT NULL, PRIMARY KEY(`id`))",
            "CREATE INDEX IF NOT EXISTS `index_devis_clientId` ON `devis` (`clientId`)",
            "CREATE INDEX IF NOT EXISTS `index_devis_equipementId` ON `devis` " +
                "(`equipementId`)",
            "CREATE TABLE IF NOT EXISTS `lignes_devis` (`id` TEXT NOT NULL, `devisId` " +
                "TEXT NOT NULL, `designation` TEXT NOT NULL, `quantite` REAL NOT NULL, " +
                "`unite` TEXT NOT NULL, `prixUnitaire` REAL NOT NULL, `offerte` INTEGER NOT " +
                "NULL, `deplacement` INTEGER NOT NULL, `prixAchat` REAL NOT NULL, `rang` " +
                "INTEGER NOT NULL, PRIMARY KEY(`id`))",
            "CREATE INDEX IF NOT EXISTS `index_lignes_devis_devisId` ON `lignes_devis` " +
                "(`devisId`)",
            "CREATE TABLE IF NOT EXISTS `parametres` (`id` INTEGER NOT NULL, `technicien`" +
                " TEXT NOT NULL, `attestation` TEXT NOT NULL, `themeSombre` INTEGER NOT NULL," +
                " `modeGants` INTEGER NOT NULL, `chronoAuto` INTEGER NOT NULL, `tauxHoraire` " +
                "REAL NOT NULL, `coutHoraireInterne` REAL NOT NULL, `coefficientMateriel` " +
                "REAL NOT NULL, `tauxTva` REAL NOT NULL, `assujettiTva` INTEGER NOT NULL, " +
                "`entreprise` TEXT NOT NULL, `entrepriseAdresse` TEXT NOT NULL, " +
                "`entrepriseTelephone` TEXT NOT NULL, `entrepriseEmail` TEXT NOT NULL, " +
                "`entrepriseSiret` TEXT NOT NULL, `logoFichier` TEXT, `adresseDepart` TEXT " +
                "NOT NULL, `modeDeplacement` TEXT NOT NULL, `prixKm` REAL NOT NULL, " +
                "`prixHeureTrajet` REAL NOT NULL, `minimumDeplacement` REAL NOT NULL, " +
                "`refacturerPeages` INTEGER NOT NULL, `delaiPaiementJours` INTEGER NOT NULL, " +
                "`tauxPenalitesRetard` REAL NOT NULL, `coutAchat` TEXT NOT NULL, `saisieTtc` " +
                "INTEGER NOT NULL, `ttcParLigne` INTEGER NOT NULL, `sousTotaux` INTEGER NOT " +
                "NULL, `derniereSauvegardeLe` INTEGER, `modifieLe` INTEGER NOT NULL, PRIMARY " +
                "KEY(`id`))",
            "CREATE TABLE IF NOT EXISTS `techniciens` (`id` TEXT NOT NULL, `nom` TEXT NOT" +
                " NULL, `modifieLe` INTEGER NOT NULL, PRIMARY KEY(`id`))",
            "CREATE TABLE IF NOT EXISTS `points_checklist` (`id` TEXT NOT NULL, " +
                "`interventionId` TEXT NOT NULL, `libelle` TEXT NOT NULL, `fait` INTEGER NOT " +
                "NULL, `rang` INTEGER NOT NULL, `modifieLe` INTEGER NOT NULL, PRIMARY " +
                "KEY(`id`))",
            "CREATE INDEX IF NOT EXISTS `index_points_checklist_interventionId` ON " +
                "`points_checklist` (`interventionId`)",
            "CREATE TABLE IF NOT EXISTS `prestations` (`id` TEXT NOT NULL, `designation` " +
                "TEXT NOT NULL, `categorie` TEXT NOT NULL, `prixUnitaire` REAL NOT NULL, " +
                "`unite` TEXT NOT NULL, `parUnite` INTEGER NOT NULL DEFAULT 0, `rang` INTEGER" +
                " NOT NULL, `modifieLe` INTEGER NOT NULL, PRIMARY KEY(`id`))",
            "CREATE INDEX IF NOT EXISTS `index_prestations_categorie` ON `prestations` " +
                "(`categorie`)",
            "CREATE TABLE IF NOT EXISTS `verifications_fluide` (`fluide` TEXT NOT NULL, " +
                "`verifieLe` INTEGER NOT NULL, `par` TEXT NOT NULL, PRIMARY KEY(`fluide`))",
            "CREATE TABLE IF NOT EXISTS `trajets` (`id` TEXT NOT NULL, `devisId` TEXT NOT" +
                " NULL, `depart` TEXT NOT NULL, `arrivee` TEXT NOT NULL, `distanceKm` REAL " +
                "NOT NULL, `dureeMinutes` INTEGER NOT NULL, `peages` REAL NOT NULL, " +
                "`peagesConnus` INTEGER NOT NULL, `allerRetour` INTEGER NOT NULL, `offert` " +
                "INTEGER NOT NULL, `origine` TEXT NOT NULL, `calculeLe` INTEGER, `modifieLe` " +
                "INTEGER NOT NULL, PRIMARY KEY(`id`))",
            "CREATE INDEX IF NOT EXISTS `index_trajets_devisId` ON `trajets` (`devisId`)",
            "CREATE TABLE IF NOT EXISTS `factures` (`id` TEXT NOT NULL, `numero` TEXT NOT" +
                " NULL, `clientId` TEXT, `clientNom` TEXT NOT NULL, `clientAdresse` TEXT NOT " +
                "NULL, `interventionId` TEXT, `devisId` TEXT, `equipementNom` TEXT NOT NULL, " +
                "`objet` TEXT NOT NULL, `statut` TEXT NOT NULL, `tauxTva` REAL NOT NULL, " +
                "`tvaOfferte` INTEGER NOT NULL, `assujettiTva` INTEGER NOT NULL, `emiseLe` " +
                "TEXT, `echeanceLe` TEXT, `tauxPenalites` REAL NOT NULL, `payeeLe` TEXT, " +
                "`relanceeLe` TEXT, `nature` TEXT NOT NULL, `factureOrigineId` TEXT, " +
                "`factureOrigineNumero` TEXT NOT NULL, `factureOrigineEmiseLe` TEXT, " +
                "`modifieLe` INTEGER NOT NULL, PRIMARY KEY(`id`))",
            "CREATE INDEX IF NOT EXISTS `index_factures_clientId` ON `factures` " +
                "(`clientId`)",
            "CREATE INDEX IF NOT EXISTS `index_factures_interventionId` ON `factures` " +
                "(`interventionId`)",
            "CREATE INDEX IF NOT EXISTS `index_factures_devisId` ON `factures` " +
                "(`devisId`)",
            "CREATE INDEX IF NOT EXISTS `index_factures_factureOrigineId` ON `factures` " +
                "(`factureOrigineId`)",
            "CREATE TABLE IF NOT EXISTS `lignes_facture` (`id` TEXT NOT NULL, `factureId`" +
                " TEXT NOT NULL, `designation` TEXT NOT NULL, `quantite` REAL NOT NULL, " +
                "`unite` TEXT NOT NULL, `prixUnitaire` REAL NOT NULL, `offerte` INTEGER NOT " +
                "NULL, `prixAchat` REAL NOT NULL, `rang` INTEGER NOT NULL, PRIMARY KEY(`id`))",
            "CREATE INDEX IF NOT EXISTS `index_lignes_facture_factureId` ON " +
                "`lignes_facture` (`factureId`)",
            "CREATE TABLE IF NOT EXISTS `fournisseurs` (`id` TEXT NOT NULL, `nom` TEXT " +
                "NOT NULL, `categorie` TEXT NOT NULL, `telephone` TEXT NOT NULL, `email` TEXT" +
                " NOT NULL, `adresse` TEXT NOT NULL, `ville` TEXT NOT NULL, `siteCatalogue` " +
                "TEXT NOT NULL, `prefere` INTEGER NOT NULL, `notes` TEXT NOT NULL, " +
                "`modifieLe` INTEGER NOT NULL, PRIMARY KEY(`id`))",
            "CREATE INDEX IF NOT EXISTS `index_fournisseurs_categorie` ON `fournisseurs` " +
                "(`categorie`)",
            "CREATE TABLE IF NOT EXISTS `articles` (`id` TEXT NOT NULL, `reference` TEXT " +
                "NOT NULL, `designation` TEXT NOT NULL, `fournisseurId` TEXT, " +
                "`fournisseurNom` TEXT NOT NULL, `prixAchat` REAL NOT NULL, `prixVente` REAL " +
                "NOT NULL, `unite` TEXT NOT NULL, `modifieLe` INTEGER NOT NULL, PRIMARY " +
                "KEY(`id`))",
            "CREATE INDEX IF NOT EXISTS `index_articles_fournisseurId` ON `articles` " +
                "(`fournisseurId`)",
            "CREATE INDEX IF NOT EXISTS `index_articles_reference` ON `articles` " +
                "(`reference`)",
            "CREATE TABLE IF NOT EXISTS `stocks` (`id` TEXT NOT NULL, `articleId` TEXT " +
                "NOT NULL, `lieu` TEXT NOT NULL, `quantite` REAL NOT NULL, `minimum` REAL NOT" +
                " NULL, `modifieLe` INTEGER NOT NULL, PRIMARY KEY(`id`))",
            "CREATE UNIQUE INDEX IF NOT EXISTS `index_stocks_articleId_lieu` ON `stocks` " +
                "(`articleId`, `lieu`)",
            "CREATE INDEX IF NOT EXISTS `index_stocks_articleId` ON `stocks` " +
                "(`articleId`)",
            "CREATE TABLE IF NOT EXISTS `paliers_prestation` (`id` TEXT NOT NULL, " +
                "`prestationId` TEXT NOT NULL, `aPartirDe` INTEGER NOT NULL, `prixUnitaire` " +
                "REAL NOT NULL, `modifieLe` INTEGER NOT NULL, PRIMARY KEY(`id`))",
            "CREATE INDEX IF NOT EXISTS `index_paliers_prestation_prestationId` ON " +
                "`paliers_prestation` (`prestationId`)",
            "CREATE TABLE IF NOT EXISTS `gammes` (`id` TEXT NOT NULL, `libelle` TEXT NOT " +
                "NULL, `periodicite` TEXT NOT NULL, `rang` INTEGER NOT NULL, `modifieLe` " +
                "INTEGER NOT NULL, PRIMARY KEY(`id`))",
            "CREATE TABLE IF NOT EXISTS `points_gamme` (`id` TEXT NOT NULL, `gammeId` " +
                "TEXT NOT NULL, `libelle` TEXT NOT NULL, `rang` INTEGER NOT NULL, `modifieLe`" +
                " INTEGER NOT NULL, PRIMARY KEY(`id`))",
            "CREATE INDEX IF NOT EXISTS `index_points_gamme_gammeId` ON `points_gamme` " +
                "(`gammeId`)",
            "CREATE TABLE IF NOT EXISTS `affectations_gamme` (`id` TEXT NOT NULL, " +
                "`equipementId` TEXT NOT NULL, `gammeId` TEXT NOT NULL, `depuisLe` TEXT NOT " +
                "NULL, `modifieLe` INTEGER NOT NULL, PRIMARY KEY(`id`))",
            "CREATE UNIQUE INDEX IF NOT EXISTS " +
                "`index_affectations_gamme_equipementId_gammeId` ON `affectations_gamme` " +
                "(`equipementId`, `gammeId`)",
            "CREATE INDEX IF NOT EXISTS `index_affectations_gamme_gammeId` ON " +
                "`affectations_gamme` (`gammeId`)",
            "CREATE TABLE IF NOT EXISTS `releves_gamme` (`id` TEXT NOT NULL, " +
                "`equipementId` TEXT, `equipementNom` TEXT NOT NULL, `gammeId` TEXT, " +
                "`gammeLibelle` TEXT NOT NULL, `periodicite` TEXT NOT NULL, `faitLe` TEXT NOT" +
                " NULL, `technicienId` TEXT, `technicienNom` TEXT NOT NULL, `notes` TEXT NOT " +
                "NULL, `interventionId` TEXT, `modifieLe` INTEGER NOT NULL, PRIMARY " +
                "KEY(`id`))",
            "CREATE INDEX IF NOT EXISTS `index_releves_gamme_equipementId` ON " +
                "`releves_gamme` (`equipementId`)",
            "CREATE INDEX IF NOT EXISTS `index_releves_gamme_gammeId` ON `releves_gamme` " +
                "(`gammeId`)",
            "CREATE INDEX IF NOT EXISTS `index_releves_gamme_faitLe` ON `releves_gamme` " +
                "(`faitLe`)",
        )
    }
}

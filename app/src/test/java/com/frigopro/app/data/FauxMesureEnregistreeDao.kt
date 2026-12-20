package com.frigopro.app.data

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.map

/** Les mesures en mémoire, triées comme le vrai DAO : la plus récente d'abord à l'écran. */
class FauxMesureEnregistreeDao : MesureEnregistreeDao {

    private val lignes = MutableStateFlow<Map<String, MesureEnregistree>>(emptyMap())

    val contenu: List<MesureEnregistree> get() = lignes.value.values.sortedBy { it.prisLe }

    override fun observerToutes(): Flow<List<MesureEnregistree>> =
        lignes.map { it.values.sortedByDescending { m -> m.prisLe } }

    override suspend fun toutes(): List<MesureEnregistree> = contenu

    override suspend fun lire(id: String): MesureEnregistree? = lignes.value[id]

    override suspend fun enregistrer(mesure: MesureEnregistree) {
        lignes.value = lignes.value + (mesure.id to mesure)
    }

    override suspend fun enregistrerToutes(mesures: List<MesureEnregistree>) {
        lignes.value = lignes.value + mesures.associateBy { it.id }
    }

    override suspend fun effacer(id: String) {
        lignes.value = lignes.value - id
    }
}

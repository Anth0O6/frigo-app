package com.frigopro.app

import android.content.Context
import android.os.Build
import java.io.File
import java.io.PrintWriter
import java.io.StringWriter
import java.time.LocalDateTime

/**
 * Le dernier plantage, gardé pour être lu au lancement suivant.
 *
 * Une application installée hors du Play Store ne remonte aucun rapport : quand
 * elle se ferme d'un coup, le technicien n'a rien à transmettre et le
 * développeur rien à lire. On écrit donc la trace dans un fichier avant de
 * laisser Android fermer l'application, et `MainActivity` la montre au
 * lancement suivant, avec de quoi l'envoyer. Rien ne sort du téléphone sans un
 * geste de l'utilisateur.
 */
object RapportPlantage {

    private const val NOM = "dernier-plantage.txt"

    private fun fichier(contexte: Context) = File(contexte.filesDir, NOM)

    fun installer(contexte: Context) {
        val precedent = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { fil, erreur ->
            runCatching { fichier(contexte).writeText(texte(contexte, fil, erreur)) }
            precedent?.uncaughtException(fil, erreur)
        }
    }

    fun lire(contexte: Context): String? = runCatching { fichier(contexte).takeIf { it.exists() }?.readText() }.getOrNull()

    fun effacer(contexte: Context) {
        runCatching { fichier(contexte).delete() }
    }

    private fun texte(contexte: Context, fil: Thread, erreur: Throwable): String {
        val version = runCatching {
            contexte.packageManager.getPackageInfo(contexte.packageName, 0).versionName
        }.getOrNull()
        val trace = StringWriter().also { erreur.printStackTrace(PrintWriter(it)) }.toString()
        return buildString {
            appendLine("FrigoPro $version")
            appendLine("Android ${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT}) · ${Build.MANUFACTURER} ${Build.MODEL}")
            appendLine("Le ${LocalDateTime.now().withNano(0)} · fil « ${fil.name} »")
            appendLine()
            append(trace)
        }
    }
}

package com.frigopro.app.data

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.core.content.FileProvider
import java.io.File

/**
 * La seule classe qui remet une APK à l'installateur du système.
 *
 * Android n'installe rien en silence pour une application hors du Play Store,
 * et c'est la bonne règle : l'installateur s'ouvre, dit « mettre à jour cette
 * application ? », et c'est l'utilisateur qui confirme. Ce qu'on peut épargner,
 * c'est tout le reste — le navigateur, le dossier Téléchargements, le fichier à
 * retrouver.
 *
 * La première fois, Android demande en plus d'**autoriser FrigoPro à installer
 * des applications** (`REQUEST_INSTALL_PACKAGES`) : c'est un réglage du
 * système, qui ne se demande pas par une boîte comme une permission ordinaire.
 * [peutInstaller] le dit, et [reglageAutorisation] ouvre la bonne page.
 */
class InstallationApk(private val contexte: Context) {

    /** Les APK vivent dans le cache : elles ne valent rien une fois posées. */
    private val dossier: File
        get() = File(contexte.cacheDir, DOSSIER).apply { mkdirs() }

    fun fichier(numero: Int): File = File(dossier, "frigopro-build-$numero.apk")

    /**
     * Efface les APK d'une version déjà installée ou plus ancienne : 55 Mo par
     * version, et le cache n'est vidé par le système qu'en dernier recours.
     */
    fun nettoyer(installe: Int) {
        dossier.listFiles()?.forEach { fichier ->
            val numero = Regex("""frigopro-build-(\d+)\.apk(\.part)?""")
                .matchEntire(fichier.name)?.groupValues?.get(1)?.toIntOrNull()
            if (numero == null || numero <= installe || fichier.name.endsWith(".part")) fichier.delete()
        }
    }

    fun peutInstaller(): Boolean = contexte.packageManager.canRequestPackageInstalls()

    /** La page du système où l'on autorise FrigoPro à installer des applications. */
    fun reglageAutorisation(): Intent =
        Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:${contexte.packageName}"))
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)

    /** L'installateur du système, ouvert sur l'APK téléchargée. */
    fun installer(apk: File): Intent {
        val uri = FileProvider.getUriForFile(contexte, "${contexte.packageName}.photos", apk)
        return Intent(Intent.ACTION_VIEW)
            .setDataAndType(uri, TYPE_APK)
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
    }

    private companion object {

        const val DOSSIER = "miseajour"
        const val TYPE_APK = "application/vnd.android.package-archive"
    }
}

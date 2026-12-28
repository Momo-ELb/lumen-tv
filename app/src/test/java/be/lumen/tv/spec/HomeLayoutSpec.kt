package be.lumen.tv.spec

import be.lumen.tv.model.AppCustom
import be.lumen.tv.model.AppSettings
import be.lumen.tv.model.HomeContainer
import be.lumen.tv.model.HomeItem
import be.lumen.tv.model.HomeLayout
import be.lumen.tv.model.HomeRow
import be.lumen.tv.model.RowKind
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Spécification — Accueil modulable (v0.4).
 *
 * Étant donné un accueil avec un Dock et une rangée d'apps,
 * quand l'utilisateur range, déplace, regroupe ou masque des apps,
 * alors l'accueil et le mode enfants en tiennent compte.
 */
class HomeLayoutSpec {

    private val etantDonneUnAccueil = HomeLayout.default(listOf("netflix", "youtube"))
        .addRow(HomeRow("films", RowKind.APPS, title = "Films", items = listOf(HomeItem.App("prime"), HomeItem.App("auvio"))))

    @Test
    fun quand_on_ajoute_une_app_au_dock_alors_elle_apparait_en_dernier() {
        val accueil = etantDonneUnAccueil.add(HomeContainer.Dock, HomeItem.App("spotify"))
        assertEquals(listOf("netflix", "youtube", "spotify"), accueil.dock.items.map { (it as HomeItem.App).packageName })
    }

    @Test
    fun quand_on_met_une_app_du_dock_dans_un_nouveau_dossier_alors_le_dossier_prend_sa_place() {
        val accueil = etantDonneUnAccueil.createFolder("enfants", "Enfants", HomeContainer.Dock, "youtube")
        assertEquals(listOf(HomeItem.App("netflix"), HomeItem.Folder("enfants")), accueil.dock.items)
        assertEquals(listOf("youtube"), accueil.folder("enfants")?.apps)
    }

    @Test
    fun quand_on_remonte_une_rangee_alors_elle_passe_avant_la_precedente() {
        val accueil = etantDonneUnAccueil.moveRow("films", -1)
        assertEquals(listOf("sources", "continue", "films", "widgets"), accueil.rows.map { it.id })
    }

    @Test
    fun quand_une_rangee_est_masquee_pour_les_enfants_alors_ses_apps_ne_sont_plus_autorisees() {
        val settings = AppSettings(homeLayout = etantDonneUnAccueil.updateRow("films") { it.copy(hideInKids = true) })
        assertTrue("netflix" in settings.kidsAllowedApps)
        assertFalse("prime" in settings.kidsAllowedApps)
    }

    @Test
    fun quand_une_app_a_une_image_perso_alors_l_image_n_est_pas_nettoyee() {
        val settings = AppSettings(appCustom = mapOf("netflix" to AppCustom(imagePath = "/tiles/n.jpg")))
        assertEquals(setOf("/tiles/n.jpg"), settings.usedTileImages)
    }
}

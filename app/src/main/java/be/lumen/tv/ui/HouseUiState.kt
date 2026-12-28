package be.lumen.tv.ui

import be.lumen.tv.data.gallery.ServerError
import be.lumen.tv.model.AudioOutput
import be.lumen.tv.model.BtDevice
import be.lumen.tv.model.HaEntity
import be.lumen.tv.model.TvApp

/** Écran Maison : entités Home Assistant lues, chargement, erreur, entité en cours de commande. */
data class HouseUiState(
    val entities: List<HaEntity> = emptyList(),
    val loading: Boolean = false,
    val error: ServerError? = null,
    val busy: String? = null,
    val loadedAt: Long = 0L,
) {
    /** Pièces dans l'ordre de Home Assistant (les entités sont déjà triées par pièce). */
    val areas: List<String> get() = entities.map { it.area }.filter { it.isNotBlank() }.distinct()

    fun favorites(ids: List<String>): List<HaEntity> = ids.mapNotNull { id -> entities.firstOrNull { it.id == id } }
}

/** Filtre de l'écran Maison : favoris, une pièce, sans pièce, tout. */
sealed class HouseFilter {
    object Favorites : HouseFilter()
    data class Area(val name: String) : HouseFilter()
    object NoArea : HouseFilter()
    object All : HouseFilter()

    fun select(entities: List<HaEntity>, favorites: List<String>): List<HaEntity> = when (this) {
        Favorites -> favorites.mapNotNull { id -> entities.firstOrNull { it.id == id } }
        is Area -> entities.filter { it.area == name }
        NoArea -> entities.filter { it.area.isBlank() }
        All -> entities
    }
}

enum class BraviaStatus { UNKNOWN, TESTING, OK, AUTH, UNREACHABLE }

/** Écran TV et appareils : Bluetooth, sorties audio, apps de recopie, contrôle IP de la TV. */
data class DevicesUiState(
    val bluetooth: List<BtDevice> = emptyList(),
    val bluetoothAllowed: Boolean = true,
    val outputs: List<AudioOutput> = emptyList(),
    val currentOutput: AudioOutput? = null,
    val mirroring: List<TvApp> = emptyList(),
    val bravia: BraviaStatus = BraviaStatus.UNKNOWN,
    val braviaModel: String = "",
)

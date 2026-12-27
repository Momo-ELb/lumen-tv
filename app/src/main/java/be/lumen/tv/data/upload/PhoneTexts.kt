package be.lumen.tv.data.upload

/**
 * Textes que le serveur d'envoi renvoie au téléphone. Ils suivent la langue du navigateur du téléphone
 * (en-tête Accept-Language) et pas celle de la TV : français, néerlandais, sinon anglais.
 * La page d'envoi (assets/upload.html) a son propre dictionnaire pour les mêmes langues.
 */
internal object PhoneTexts {

    val languages = listOf("en", "fr", "nl")

    private val texts: Map<String, Map<String, String>> = mapOf(
        "expired" to mapOf(
            "en" to "Link expired: scan the QR code shown on the TV again.",
            "fr" to "Lien expiré : rescanne le QR code affiché sur la TV.",
            "nl" to "Link verlopen: scan de QR-code op de tv opnieuw.",
        ),
        "not_found" to mapOf("en" to "Not found", "fr" to "Introuvable", "nl" to "Niet gevonden"),
        "error" to mapOf("en" to "Error while sending", "fr" to "Erreur pendant l'envoi", "nl" to "Fout bij het verzenden"),
        "unknown_size" to mapOf("en" to "Unknown size", "fr" to "Taille inconnue", "nl" to "Onbekende grootte"),
        "too_large" to mapOf(
            "en" to "Photo too large (30 MB maximum)",
            "fr" to "Photo trop lourde (30 Mo maximum)",
            "nl" to "Foto te groot (maximaal 30 MB)",
        ),
        "interrupted" to mapOf("en" to "Sending interrupted", "fr" to "Envoi interrompu", "nl" to "Verzenden onderbroken"),
        "not_image" to mapOf(
            "en" to "This file is not a picture",
            "fr" to "Ce fichier n'est pas une image",
            "nl" to "Dit bestand is geen afbeelding",
        ),
    )

    val keys: Set<String> get() = texts.keys

    /** Première langue connue de l'en-tête Accept-Language (« nl-BE,nl;q=0.9,fr;q=0.8 » → nl), sinon l'anglais. */
    fun language(acceptLanguage: String?): String =
        acceptLanguage.orEmpty()
            .split(',')
            .map { it.substringBefore(';').trim().take(2).lowercase() }
            .firstOrNull { it in languages }
            ?: "en"

    fun get(key: String, language: String): String {
        val byLanguage = texts.getValue(key)
        return byLanguage[language] ?: byLanguage.getValue("en")
    }
}

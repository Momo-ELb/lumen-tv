package be.lumen.tv.data.upload

/**
 * Textes que le serveur d'envoi renvoie au téléphone. Ils suivent la langue du navigateur du téléphone
 * (en-tête Accept-Language) et pas celle de la TV : français, néerlandais, sinon anglais.
 * La page d'envoi (assets/upload.html) a son propre dictionnaire pour les mêmes langues.
 */
internal object PhoneTexts {

    val languages = listOf("en", "fr", "nl", "ru", "es", "it", "tr", "ar")

    private val texts: Map<String, Map<String, String>> = mapOf(
        "expired" to mapOf(
            "en" to "Link expired: scan the QR code shown on the TV again.",
            "fr" to "Lien expiré : rescanne le QR code affiché sur la TV.",
            "nl" to "Link verlopen: scan de QR-code op de tv opnieuw.",
            "ru" to "Ссылка устарела: снова отсканируйте QR-код на телевизоре.",
            "es" to "Enlace caducado: vuelve a escanear el código QR de la TV.",
            "it" to "Link scaduto: scansiona di nuovo il codice QR mostrato sulla TV.",
            "tr" to "Bağlantının süresi doldu: TV'deki QR kodunu yeniden tara.",
            "ar" to "انتهت صلاحية الرابط: امسح رمز QR المعروض على التلفاز من جديد.",
        ),
        "not_found" to mapOf("en" to "Not found", "fr" to "Introuvable", "nl" to "Niet gevonden", "ru" to "Не найдено", "es" to "No encontrado", "it" to "Non trovato", "tr" to "Bulunamadı", "ar" to "غير موجود"),
        "error" to mapOf("en" to "Error while sending", "fr" to "Erreur pendant l'envoi", "nl" to "Fout bij het verzenden", "ru" to "Ошибка при отправке", "es" to "Error durante el envío", "it" to "Errore durante l'invio", "tr" to "Gönderim sırasında hata", "ar" to "خطأ أثناء الإرسال"),
        "unknown_size" to mapOf("en" to "Unknown size", "fr" to "Taille inconnue", "nl" to "Onbekende grootte", "ru" to "Неизвестный размер", "es" to "Tamaño desconocido", "it" to "Dimensione sconosciuta", "tr" to "Bilinmeyen boyut", "ar" to "حجم غير معروف"),
        "too_large" to mapOf(
            "en" to "Photo too large (30 MB maximum)",
            "fr" to "Photo trop lourde (30 Mo maximum)",
            "nl" to "Foto te groot (maximaal 30 MB)",
            "ru" to "Фото слишком большое (не более 30 МБ)",
            "es" to "Foto demasiado grande (30 MB como máximo)",
            "it" to "Foto troppo grande (massimo 30 MB)",
            "tr" to "Fotoğraf çok büyük (en fazla 30 MB)",
            "ar" to "الصورة كبيرة جداً (30 ميغابايت كحد أقصى)",
        ),
        "interrupted" to mapOf("en" to "Sending interrupted", "fr" to "Envoi interrompu", "nl" to "Verzenden onderbroken", "ru" to "Отправка прервана", "es" to "Envío interrumpido", "it" to "Invio interrotto", "tr" to "Gönderim kesildi", "ar" to "انقطع الإرسال"),
        "not_image" to mapOf(
            "en" to "This file is not a picture",
            "fr" to "Ce fichier n'est pas une image",
            "nl" to "Dit bestand is geen afbeelding",
            "ru" to "Этот файл не является изображением",
            "es" to "Este archivo no es una imagen",
            "it" to "Questo file non è un'immagine",
            "tr" to "Bu dosya bir görsel değil",
            "ar" to "هذا الملف ليس صورة",
        ),
        "not_media" to mapOf(
            "en" to "This file is neither a picture nor a video (MP4, MOV, WebM)",
            "fr" to "Ce fichier n'est ni une image ni une vidéo (MP4, MOV, WebM)",
            "nl" to "Dit bestand is geen afbeelding of video (MP4, MOV, WebM)",
            "ru" to "Этот файл не изображение и не видео (MP4, MOV, WebM)",
            "es" to "Este archivo no es una imagen ni un vídeo (MP4, MOV, WebM)",
            "it" to "Questo file non è né un'immagine né un video (MP4, MOV, WebM)",
            "tr" to "Bu dosya ne görsel ne video (MP4, MOV, WebM)",
            "ar" to "هذا الملف ليس صورة ولا فيديو (MP4، MOV، WebM)",
        ),
        "video_too_large" to mapOf(
            "en" to "Video too large (300 MB maximum)",
            "fr" to "Vidéo trop lourde (300 Mo maximum)",
            "nl" to "Video te groot (maximaal 300 MB)",
            "ru" to "Видео слишком большое (не более 300 МБ)",
            "es" to "Vídeo demasiado grande (300 MB como máximo)",
            "it" to "Video troppo grande (massimo 300 MB)",
            "tr" to "Video çok büyük (en fazla 300 MB)",
            "ar" to "الفيديو كبير جداً (300 ميغابايت كحد أقصى)",
        ),
        "not_allowed" to mapOf(
            "en" to "Not available from this TV screen",
            "fr" to "Pas disponible depuis cet écran de la TV",
            "nl" to "Niet beschikbaar vanaf dit tv-scherm",
            "ru" to "Недоступно с этого экрана телевизора",
            "es" to "No disponible desde esta pantalla de la TV",
            "it" to "Non disponibile da questa schermata della TV",
            "tr" to "Bu TV ekranından kullanılamaz",
            "ar" to "غير متاح من شاشة التلفاز هذه",
        ),
        "bad_request" to mapOf("en" to "Invalid request", "fr" to "Demande invalide", "nl" to "Ongeldige aanvraag", "ru" to "Неверный запрос", "es" to "Solicitud no válida", "it" to "Richiesta non valida", "tr" to "Geçersiz istek", "ar" to "طلب غير صالح"),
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

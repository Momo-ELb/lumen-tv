package be.lumen.tv.support

import be.lumen.tv.data.WallpaperRepository
import be.lumen.tv.data.gallery.GalleryRepository
import be.lumen.tv.data.gallery.PexelsRepository
import be.lumen.tv.data.gallery.PhotoServerRepository
import be.lumen.tv.data.net.HttpClient
import be.lumen.tv.data.net.HttpException
import be.lumen.tv.data.net.HttpRequest
import be.lumen.tv.data.net.HttpResponse
import be.lumen.tv.data.widgets.WidgetsRepository
import android.content.Context
import be.lumen.tv.data.device.TvDevicesRepository
import be.lumen.tv.data.house.HouseRepository
import be.lumen.tv.family.KidsTimerAlarm
import be.lumen.tv.model.AmbientProvider
import be.lumen.tv.model.AmbientSettings
import be.lumen.tv.model.HomeAssistantConfig
import org.json.JSONObject
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.io.File
import java.io.IOException
import java.util.concurrent.CopyOnWriteArrayList

/** Réseau hors-ligne : chaque requête passe par [routes] ; les téléchargements écrivent [downloadBytes]. */
class FakeHttp(var routes: (HttpRequest) -> HttpResponse = { HttpResponse(404, "") }) : HttpClient {
    val requests = CopyOnWriteArrayList<HttpRequest>()
    var downloadBytes: ByteArray? = ByteArray(2048) { it.toByte() }

    override fun execute(request: HttpRequest): HttpResponse {
        requests += request
        return routes(request)
    }

    override fun download(url: String, target: File, headers: Map<String, String>, onProgress: (Long, Long) -> Unit) {
        requests += HttpRequest(url, "DOWNLOAD", headers)
        val bytes = downloadBytes ?: throw HttpException(404, "missing")
        target.parentFile?.mkdirs()
        target.writeBytes(bytes)
        onProgress(bytes.size / 2L, bytes.size.toLong())
        onProgress(bytes.size.toLong(), bytes.size.toLong())
    }
}

/** Réponses de Pexels, Immich et WebDAV utilisées par les tests (ni compte ni réseau). */
object FakeGallery {
    const val KEY = "test-pexels-key"
    const val IMMICH_URL = "https://photos.test"
    const val IMMICH_KEY = "immich-key"
    const val DAV_URL = "https://cloud.test/dav/files/momo"

    fun photo(id: Int, name: String) =
        """{"id":$id,"url":"https://www.pexels.com/photo/$id/","photographer":"$name","avg_color":"#3B5240","alt":"Forest $id",
            "src":{"original":"https://images.pexels.com/photos/$id/p.jpeg","medium":"https://images.pexels.com/photos/$id/p.jpeg?h=350"}}"""

    fun photosPage(page: Int, more: Boolean): String {
        val next = if (more) ",\"next_page\":\"https://api.pexels.com/v1/search/?page=${page + 1}\"" else ""
        val photos = photo(page * 10 + 1, "Anna K.") + "," + photo(page * 10 + 2, "Lou")
        return "{\"page\":$page,\"per_page\":24,\"photos\":[$photos]$next}"
    }

    val VIDEOS = """{"page":1,"videos":[{"id":77,"url":"https://www.pexels.com/video/77/","duration":12,"image":"https://images.pexels.com/videos/77/v.jpeg",
        "user":{"id":1,"name":"Sam Wave","url":"https://www.pexels.com/@sam"},
        "video_files":[
          {"id":1,"quality":"sd","file_type":"video/mp4","width":960,"height":540,"link":"https://videos.pexels.com/77-sd.mp4"},
          {"id":2,"quality":"hd","file_type":"video/mp4","width":1920,"height":1080,"link":"https://videos.pexels.com/77-hd.mp4"},
          {"id":3,"quality":"uhd","file_type":"video/mp4","width":3840,"height":2160,"link":"https://videos.pexels.com/77-uhd.mp4"},
          {"id":4,"quality":"hls","file_type":"video/hls","width":0,"height":0,"link":"https://videos.pexels.com/77.m3u8"}]}]}"""

    /** Pexels : recherche de photos (2 pages), vidéos ; clé refusée si différente de [KEY]. */
    fun pexelsRoutes(request: HttpRequest): HttpResponse {
        if (request.headers["Authorization"] != KEY) return HttpResponse(401, """{"error":"bad key"}""")
        val page = Regex("[?&]page=(\\d+)").find(request.url)?.groupValues?.get(1)?.toInt() ?: 1
        val headers = mapOf("x-ratelimit-remaining" to "180")
        return when {
            "/videos/" in request.url -> HttpResponse(200, VIDEOS, headers)
            else -> HttpResponse(200, photosPage(page, more = page < 2), headers)
        }
    }

    val IMMICH_ALBUMS = """[{"id":"a1","albumName":"Vacances","assetCount":2},{"id":"a2","albumName":"Famille","assetCount":0},{"albumName":"sans id"}]"""
    val IMMICH_ALBUM = """{"id":"a1","albumName":"Vacances","assets":[{"id":"x1","type":"IMAGE"},{"id":"x2","type":"IMAGE"},{"id":"v1","type":"VIDEO"}]}"""

    fun immichRoutes(request: HttpRequest): HttpResponse {
        if (request.headers["x-api-key"] != IMMICH_KEY) return HttpResponse(401, "")
        return when {
            request.url.endsWith("/api/albums") -> HttpResponse(200, IMMICH_ALBUMS)
            "/api/albums/a1" in request.url -> HttpResponse(200, IMMICH_ALBUM)
            "/api/albums/a2" in request.url -> HttpResponse(200, """{"id":"a2","albumName":"Famille","assets":[]}""")
            request.url.endsWith("/api/search/metadata") -> HttpResponse(200, """{"assets":{"items":[{"id":"s1","type":"IMAGE"}]}}""")
            else -> HttpResponse(404, "")
        }
    }

    fun davResponse(href: String, folder: Boolean, type: String = "") = """
        <d:response><d:href>$href</d:href><d:propstat><d:prop>
          <d:resourcetype>${if (folder) "<d:collection/>" else ""}</d:resourcetype>
          ${if (type.isNotEmpty()) "<d:getcontenttype>$type</d:getcontenttype>" else ""}
        </d:prop><d:status>HTTP/1.1 200 OK</d:status></d:propstat></d:response>"""

    fun davRoutes(request: HttpRequest): HttpResponse {
        if (request.method != "PROPFIND") return HttpResponse(405, "")
        val root = "/dav/files/momo"
        val xml = when {
            request.url.endsWith("/Photos/") -> davResponse("$root/Photos/", true) +
                davResponse("$root/Photos/plage.jpg", false, "image/jpeg") +
                davResponse("$root/Photos/Mer%20du%20Nord.png", false) +
                davResponse("$root/Photos/notes.txt", false, "text/plain")
            request.url.endsWith("/momo/") -> davResponse("$root/", true) +
                davResponse("$root/Photos/", true) +
                davResponse("$root/Documents/", true) +
                davResponse("$root/chat.webp", false)
            else -> return HttpResponse(404, "")
        }
        return HttpResponse(207, """<?xml version="1.0"?><d:multistatus xmlns:d="DAV:">$xml</d:multistatus>""")
    }

    // ---- Widgets v0.8 ---------------------------------------------------------------------------

    const val ICS_URL = "https://calendar.test/famille.ics"
    const val RSS_URL = "https://news.test/rss.xml"
    const val ATOM_URL = "https://news.test/atom.xml"

    private val ICS_DAY = DateTimeFormatter.ofPattern("yyyyMMdd")

    /** Agenda : un cours aujourd'hui à 17:30, une réunion répétée chaque jour, un anniversaire demain, un annulé. */
    fun ics(today: LocalDate = LocalDate.now()): String {
        val d0 = ICS_DAY.format(today)
        val d1 = ICS_DAY.format(today.plusDays(1))
        return listOf(
            "BEGIN:VCALENDAR", "VERSION:2.0", "X-WR-CALNAME:Famille",
            "BEGIN:VEVENT", "UID:cours", "DTSTART:${d0}T173000", "DTEND:${d0}T183000", "SUMMARY:Cours d'Elif B\\, groupe 1", "LOCATION:Mosqu", " ée", "END:VEVENT",
            "BEGIN:VEVENT", "UID:daily", "DTSTART;TZID=Europe/Brussels:${d0}T080000", "DURATION:PT30M", "RRULE:FREQ=DAILY;COUNT=3", "SUMMARY:Garderie", "END:VEVENT",
            "BEGIN:VEVENT", "UID:anniv", "DTSTART;VALUE=DATE:$d1", "SUMMARY:Anniversaire Yüsra", "END:VEVENT",
            "BEGIN:VEVENT", "UID:annule", "DTSTART:${d0}T200000Z", "STATUS:CANCELLED", "SUMMARY:Annulé", "END:VEVENT",
            "END:VCALENDAR",
        ).joinToString("\r\n")
    }

    val RSS = """<?xml version="1.0" encoding="UTF-8"?>
        <rss version="2.0"><channel><title>Info du test</title><link>https://news.test</link>
          <image><title>Logo</title></image>
          <item><title>Premier titre &amp; suite</title><link>https://news.test/1</link>
            <description><![CDATA[<p>Résumé <b>gras</b></p>]]></description><pubDate>Mon, 28 Dec 2026 10:00:00 GMT</pubDate></item>
          <item><title>Deuxième titre</title><link>https://news.test/2</link><pubDate>Mon, 28 Dec 2026 09:00:00 +0100</pubDate></item>
          <item><title></title><link>https://news.test/vide</link></item>
        </channel></rss>"""

    val ATOM = """<?xml version="1.0" encoding="utf-8"?>
        <feed xmlns="http://www.w3.org/2005/Atom"><title>Atom du test</title>
          <entry><title>Titre Atom</title><link rel="alternate" href="https://news.test/a1"/>
            <updated>2026-12-28T11:30:00Z</updated><summary>Court résumé</summary></entry>
        </feed>"""

    val ECB = """<?xml version="1.0" encoding="UTF-8"?>
        <gesmes:Envelope xmlns:gesmes="http://www.gesmes.org/xml/2002-08-01" xmlns="http://www.ecb.int/vocabulary/2002-08-01/eurofxref">
          <gesmes:subject>Reference rates</gesmes:subject>
          <Cube><Cube time="2026-12-24"><Cube currency="USD" rate="1.1750"/><Cube currency="JPY" rate="184.09"/>
            <Cube currency="GBP" rate="0.87260"/><Cube currency="CHF" rate="0.9314"/><Cube currency="TRY" rate="50.4838"/></Cube></Cube>
        </gesmes:Envelope>"""

    val COINGECKO = """{"bitcoin":{"eur":91240.5,"eur_24h_change":1.8},"ethereum":{"eur":3120.2,"eur_24h_change":-2.4}}"""

    fun widgetRoutes(request: HttpRequest): HttpResponse? = when {
        request.url == ICS_URL -> HttpResponse(200, ics())
        request.url == RSS_URL -> HttpResponse(200, RSS)
        request.url == ATOM_URL -> HttpResponse(200, ATOM)
        request.url == WidgetsRepository.ECB_URL -> HttpResponse(200, ECB)
        request.url.startsWith(WidgetsRepository.COINGECKO_URL) -> HttpResponse(200, COINGECKO)
        request.url.startsWith("https://news.test/") -> HttpResponse(500, "")
        else -> null
    }

    // ---- v0.9 : Home Assistant, webhooks, WLED, Hyperion, contrôle IP Bravia ---------------------

    const val HA_URL = "http://ha.test:8123"
    const val HA_TOKEN = "ha-token"
    val HA = HomeAssistantConfig(HA_URL, HA_TOKEN)
    const val HOOK_OK = "http://hooks.test/doorbell"
    const val HOOK_DOWN = "http://hooks.test/down"
    const val WLED_URL = "wled.test"
    const val HYPERION_URL = "hyperion.test"
    const val BRAVIA_PSK = "1234"
    val WLED = AmbientSettings(AmbientProvider.WLED, WLED_URL, brightness = 60)
    val HYPERION = AmbientSettings(AmbientProvider.HYPERION, HYPERION_URL, token = "hyp-token", brightness = 50)

    val HA_STATES = """[
        {"entity_id":"light.salon","state":"on","attributes":{"friendly_name":"Lampe du salon"}},
        {"entity_id":"light.cuisine","state":"off","attributes":{"friendly_name":"Plafonnier cuisine"}},
        {"entity_id":"switch.ps5","state":"on","attributes":{"friendly_name":"Prise PS5"}},
        {"entity_id":"scene.cinema","state":"scening","attributes":{"friendly_name":"Scène Cinéma"}},
        {"entity_id":"script.bonne_nuit","state":"off","attributes":{"friendly_name":"Script Bonne nuit"}},
        {"entity_id":"button.sonnette","state":"unknown","attributes":{}},
        {"entity_id":"cover.volets_salon","state":"open","attributes":{"friendly_name":"Volets du salon"}},
        {"entity_id":"cover.porte_garage","state":"closed","attributes":{"friendly_name":"Porte du garage"}},
        {"entity_id":"lock.entree","state":"locked","attributes":{"friendly_name":"Serrure entrée"}},
        {"entity_id":"sensor.humidite_chambre","state":"48","attributes":{"friendly_name":"Humidité chambre","unit_of_measurement":"%"}},
        {"entity_id":"climate.thermostat","state":"heat","attributes":{"friendly_name":"Thermostat"}},
        {"entity_id":"media_player.salon","state":"playing","attributes":{"friendly_name":"Enceinte"}},
        {"entity_id":"zone.home","state":"0","attributes":{"friendly_name":"Maison"}},
        {"entity_id":"update.core","state":"off","attributes":{}}
    ]"""

    const val HA_AREAS = "light.salon|Salon\nlight.cuisine|Cuisine\ncover.volets_salon|Salon\nscene.cinema|Salon\n" +
        "lock.entree|\nsensor.humidite_chambre|Chambre des enfants\nzone.home|\n"

    fun houseRoutes(request: HttpRequest): HttpResponse? {
        val url = request.url
        return when {
            url.startsWith(HA_URL) -> when {
                request.headers["Authorization"] != "Bearer $HA_TOKEN" -> HttpResponse(401, "401: Unauthorized")
                url == "$HA_URL/api/states" -> HttpResponse(200, HA_STATES)
                url == "$HA_URL/api/template" -> HttpResponse(200, HA_AREAS)
                url.startsWith("$HA_URL/api/services/") -> HttpResponse(200, "[]")
                else -> HttpResponse(404, "")
            }
            url == HOOK_OK -> HttpResponse(200, "ok")
            url == HOOK_DOWN -> HttpResponse(500, "")
            url == "http://$WLED_URL/json/state" -> HttpResponse(200, "{\"success\":true}")
            url == "http://$HYPERION_URL:8090/json-rpc" ->
                if (request.headers["Authorization"] == "token hyp-token") {
                    HttpResponse(200, "{\"success\":true}")
                } else {
                    HttpResponse(200, "{\"command\":\"color\",\"error\":\"No Authorization\",\"success\":false}")
                }
            url.endsWith("/sony/system") -> when {
                request.headers["X-Auth-PSK"] != BRAVIA_PSK -> HttpResponse(200, "{\"error\":[403,\"Forbidden\"],\"id\":3}")
                JSONObject(request.body.orEmpty()).optString("method") == "getSystemInformation" ->
                    HttpResponse(200, "{\"result\":[{\"product\":\"TV\",\"model\":\"KD-55AG9\"}],\"id\":3}")
                else -> HttpResponse(200, "{\"result\":[],\"id\":1}")
            }
            else -> null
        }
    }

    /** Un seul faux réseau pour tout : Pexels, Immich, WebDAV, widgets, maison et TV. */
    fun allRoutes(request: HttpRequest): HttpResponse = when {
        request.url.startsWith(PexelsRepository.BASE_URL) -> pexelsRoutes(request)
        request.url.startsWith(IMMICH_URL) -> immichRoutes(request)
        request.url.startsWith(DAV_URL) -> davRoutes(request)
        else -> houseRoutes(request) ?: widgetRoutes(request) ?: throw IOException("offline: ${request.url}")
    }

    fun house(http: HttpClient = http()) = HouseRepository(http)
    fun devices(context: Context, http: HttpClient = http()) = TvDevicesRepository(context, http)
    fun timerAlarm(context: Context) = KidsTimerAlarm(context)

    fun widgets(http: HttpClient = http()) = WidgetsRepository(http)

    fun http() = FakeHttp(::allRoutes)
    fun pexels(http: HttpClient = http()) = PexelsRepository(http)
    fun servers(http: HttpClient = http()) = PhotoServerRepository(http)
    fun gallery(wallpapers: WallpaperRepository, http: HttpClient = http()) = GalleryRepository(wallpapers, PhotoServerRepository(http))
}

package be.lumen.tv.model

import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Modèles v0.9 : réglages de la maison, de l'ambiance et du minuteur en JSON, actions des entités. */
class HouseModelsTest {

    @Test
    fun reglages_de_la_maison_relus_a_l_identique() {
        val h = HouseSettings(
            homeAssistant = HomeAssistantConfig("http://ha.local:8123/", "jeton"),
            favorites = listOf("light.salon", "lock.entree"),
            webhooks = listOf(
                WebhookButton("h1", "Sonnette", "http://n8n.local/webhook/a", WebhookMethod.POST, """{"a":1}""", protected = false),
                WebhookButton("h2", "Arrosage", "http://n8n.local/webhook/b", WebhookMethod.GET, protected = true),
            ),
        )
        assertEquals(h, HouseSettings.fromJson(h.toJson()))
        assertEquals(HouseSettings(), HouseSettings.fromJson(null))
        assertEquals("http://ha.local:8123", h.homeAssistant.baseUrl)
        assertEquals("http://ha.local:8123", HomeAssistantConfig("http://ha.local:8123/api/", "t").baseUrl)
        assertTrue(h.homeAssistant.configured)
        assertFalse(HomeAssistantConfig("http://ha.local", "").configured)
    }

    @Test
    fun un_webhook_sans_adresse_est_ignore_et_les_listes_sont_bornees() {
        assertNull(WebhookButton.fromJson(JSONObject().put("name", "vide")))
        val minimal = WebhookButton.fromJson(JSONObject().put("url", "http://x.test"))!!
        assertEquals("http://x.test", minimal.id)
        assertEquals("http://x.test", minimal.name)
        assertEquals(WebhookMethod.POST, minimal.method)

        val many = JSONObject()
            .put("favorites", JSONArray((1..20).map { "light.l$it" } + ""))
            .put("webhooks", JSONArray().apply { (1..12).forEach { put(JSONObject().put("url", "http://h.test/$it")) } })
        val h = HouseSettings.fromJson(many)
        assertEquals(HouseSettings.MAX_FAVORITES, h.favorites.size)
        assertEquals(HouseSettings.MAX_WEBHOOKS, h.webhooks.size)
    }

    @Test
    fun chaque_domaine_a_son_action() {
        fun e(id: String, state: String = "off") = HaEntity(id, id, state)
        assertEquals(HaAction.TOGGLE, e("light.a").action)
        assertEquals(HaAction.TOGGLE, e("switch.a").action)
        assertEquals(HaAction.TURN_ON, e("scene.a").action)
        assertEquals(HaAction.TURN_ON, e("script.a").action)
        assertEquals(HaAction.PRESS, e("button.a").action)
        assertEquals(HaAction.OPEN, e("cover.a", "closed").action)
        assertEquals(HaAction.CLOSE, e("cover.a", "open").action)
        assertEquals(HaAction.UNLOCK, e("lock.a", "locked").action)
        assertEquals(HaAction.LOCK, e("lock.a", "unlocked").action)
        assertEquals(HaAction.NONE, e("sensor.a", "21").action)
        assertEquals(HaAction.NONE, e("climate.a", "heat").action)

        assertTrue(e("lock.a").risky)
        assertTrue(e("cover.porte_garage").risky)
        assertTrue(e("alarm_control_panel.maison").risky)
        assertFalse(e("cover.volets").risky)
        assertFalse(e("light.a").risky)

        assertTrue(e("light.a", "on").active)
        assertTrue(e("lock.a", "unlocked").active)
        assertFalse(e("lock.a", "locked").active)
        assertEquals("light", e("light.a").domain)
    }

    @Test
    fun ambiance_relue_et_bornee() {
        val a = AmbientSettings(AmbientProvider.HYPERION, "192.168.1.20", "t", 80, offWhenLeaving = false)
        assertEquals(a, AmbientSettings.fromJson(a.toJson()))
        assertEquals(AmbientSettings(), AmbientSettings.fromJson(null))
        assertTrue(a.active)
        assertFalse(AmbientSettings(AmbientProvider.WLED, "").active)
        assertFalse(AmbientSettings(AmbientProvider.NONE, "x").active)
        assertEquals(100, AmbientSettings.fromJson(JSONObject().put("brightness", 400)).brightness)
        assertEquals(10, AmbientSettings.fromJson(JSONObject().put("brightness", 0)).brightness)
        assertEquals(AmbientProvider.NONE, AmbientSettings.fromJson(JSONObject().put("provider", "PHILIPS")).provider)
    }

    @Test
    fun minuteur_temps_restant_et_json() {
        val t = KidsTimer(endsAt = 10_000L, minutes = 45)
        assertTrue(t.running)
        assertEquals(4_000L, t.remainingMs(6_000L))
        assertEquals(0L, t.remainingMs(12_000L))
        val done = t.copy(finished = true)
        assertFalse(done.running)
        assertEquals(0L, done.remainingMs(6_000L))
        assertFalse(KidsTimer().running)
        assertEquals(done, KidsTimer.fromJson(done.toJson()))
        assertEquals(KidsTimer(), KidsTimer.fromJson(null))
        assertEquals(30, KidsTimer.fromJson(JSONObject().put("minutes", 0)).minutes)
    }

    @Test
    fun les_widgets_v09_n_ont_pas_de_source_de_widgets() {
        assertTrue(WidgetKind.HOUSE.sources().isEmpty())
        assertTrue(WidgetKind.TIMER.sources().isEmpty())
        assertFalse(WidgetKind.HOUSE in WidgetKind.DEFAULT_ROW)
    }
}

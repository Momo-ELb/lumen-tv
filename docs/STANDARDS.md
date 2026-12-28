# Standards de développement Android — et leur état dans Lumen TV

Standards fixés par Mohamed pour toutes ses apps Android. À relire avant chaque version : vérifier d'abord les
nouveautés Android (versions d'AGP, Compose, Kotlin, Hilt, règles Google Play) et mettre à jour ce fichier.

Dernière vérification des versions : 28/12/2026.

| # | Standard | Dans Lumen TV | État |
|---|----------|---------------|------|
| 1 | Kotlin | 100 % Kotlin, Kotlin 2.4.21 | Fait |
| 2 | AGP 9.5.x, compatible R8 | AGP 9.5.3, Gradle 9.9.4, R8 (minify + shrink) sur la release | Fait |
| 3 | Jetpack Compose, dernière version | Compose BOM 2026.12.00, Compose for TV `tv-material` 1.1.0 | Fait |
| 4 | Design moderne, bonnes pratiques UX | Maquettes par version, focus TV cohérent (`FocusSurface`), lisible à 3 m | Fait, à chaque version |
| 5 | MVVM + Hilt | `@HiltAndroidApp`, `@HiltViewModel`, dépôts `@Singleton`, services `@AndroidEntryPoint` | Fait |
| 6 | Milestones + maquettes Claude Design | v0.1 → v1.0 dans `CLAUDE.md`, canvas « Launcher Google TV – propositions d'écrans » | Fait, à chaque version |
| 7 | Tests unitaires, intégration, spécification, end-to-end | `test/` (unitaires), `test/integration` (Robolectric), `test/spec` (Étant donné / Quand / Alors), `test/ui` (chaque bouton de chaque écran, vraie app sous Robolectric + Hilt), `androidTest/e2e` (émulateur TV) | Fait : 98 tests JVM + 3 e2e ; à compléter à chaque feature |
| 8 | SonarQube à chaque fois, suivi des vulnérabilités | Plugin `org.sonarqube` + SonarQube Community jetable sur le runner (sans jeton, comme les autres projets), bloquant sur bugs / vulnérabilités / points de sécurité et sous 80 % de couverture ; vérification OSV + gitleaks ; Dependabot chaque semaine | Fait : 0 bug, 0 vulnérabilité, couverture 85 % |
| 9 | CI GitHub Actions : tests + SonarQube à chaque push | `.github/workflows/build.yml` : lint, tests, couverture, Sonar, APK ; e2e + release sur `main` | Fait (gratuit une fois le dépôt public) |
| 10 | Langues FR / NL / EN, puis RU / ES / IT / TR / AR | `values` (EN), `values-fr`, `values-nl`, `values-ru`, `values-es`, `values-it`, `values-tr`, `values-ar` ; `generateLocaleConfig` ; test de complétude et des paramètres `%s` / `%d` | Fait : 8 langues (v1.0), pluriels de chaque langue, page du téléphone et titres des fonds dans les 8 langues ; `NoHardCodedTextSpecTest` bloque tout texte en dur |
| 11 | Mise en page RTL pour l'arabe | `supportsRtl`, `start` / `end`, icônes `AutoMirrored`, page du téléphone en `dir="rtl"` (`inset-inline-*`) | Fait (v1.0) : écrans testés en arabe (`AccessibilityAndLanguagesTest`, captures de la fiche) ; à regarder sur la AG9 |
| 12 | Firebase Crashlytics | Plugin et SDK branchés, `google-services.json` fourni par le secret `GOOGLE_SERVICES_JSON` | Fait |
| 13 | Accessibilité, TalkBack | `contentDescription` sur les tuiles, dossiers, Dock, capsule, clavier du code PIN ; `selected` sur les choix | Fait : test qui exige un nom lisible sur chaque élément activable de chaque écran et fenêtre (v1.0) ; à écouter avec TalkBack sur la TV |
| 14 | Publication sur le compte Google Play du développeur | AAB signé et minifié + fiche fastlane (8 langues, captures) produits par la CI, `PRIVACY.md`, fenêtres d'accord, guide `docs/PLAY.md` | Prêt (v1.0) : création de l'app et déclarations dans la Play Console par Mohamed |
| 15 | Vérifier les nouveautés Android avant chaque version | Ce fichier + `gradle/libs.versions.toml` | À chaque version |

## Veille Android avant la v0.5 (28/12/2026)

- AGP 9.5.3 reste la dernière version stable (9.6 en préversion) ; Compose BOM 2026.12.00 déjà utilisé.
- `androidx.tvprovider` 1.1.0 existe, mais Lumen lit le TvProvider avec les colonnes de `TvContract` sans
  bibliothèque. `READ_EPG_DATA` n'est plus vérifiée ; lire les programmes des autres apps demande
  `READ_TV_LISTINGS` (dangereuse, accordable par ADB) ; `ACCESS_ALL_EPG_DATA` / `ACCESS_WATCHED_PROGRAMS` restent
  réservées au système.
- `MediaSessionManager.getActiveSessions` exige toujours un écouteur de notifications autorisé (ou
  `MEDIA_CONTENT_CONTROL`, réservée au système) ; la bibliothèque Media3 n'apporte rien de plus pour lire les
  sessions des autres apps.

## Veille Android avant la v0.6 (28/12/2026)

- `androidx.palette:palette` 1.1.0 (stable, oct. 2026) : `palette-ktx` est maintenant vide, tout est dans `palette`.
- `Modifier.blur` utilise `RenderEffect` à partir d'Android 12 et ne fait rien en dessous (AG9 : Android 9/10).
- Polices : Google Fonts (SIL OFL). Instances statiques 400 et 700 tirées des fichiers variables avec fontTools
  (`fonttools varLib.instancer Lexend[wght].ttf wght=700`) : pas d'API de variation à l'exécution ; licences dans
  `app/src/main/assets/licenses/`.

## Veille Android avant la v0.7 (28/12/2026)

- Media3 1.11.1 (stable, sept. 2026) : `media3-exoplayer` seul suffit pour le fond vidéo (`TextureView` recadrée
  par Compose, piste audio désactivée, `REPEAT_MODE_ALL`) ; pas besoin de `media3-ui`.
- OkHttp reste en 4.12.0, la version qu'utilise Coil 2.7.0 (une seule copie dans l'APK) ; Dependabot ignore les
  versions majeures d'OkHttp tant que Coil 2 est utilisé. `HttpURLConnection` refuse la méthode PROPFIND (WebDAV).
- API Pexels : clé gratuite dans l'en-tête `Authorization`, 200 requêtes / heure et 20 000 / mois (429 au-delà,
  restant dans `X-Ratelimit-Remaining`). Conditions : lien visible vers Pexels, crédit du photographe, et ne pas
  « reproduire la fonction principale de Pexels, comme une app de fonds d'écran » : Lumen est un launcher et
  l'usage reste personnel ; **à valider avec Pexels avant une publication sur Google Play**.
- Immich : `GET /api/albums`, `GET /api/albums/{id}` (ou `POST /api/search/metadata` quand l'album ne liste pas ses
  photos), vignettes `/api/assets/{id}/thumbnail?size=preview`, en-tête `x-api-key`.
- `DreamService` n'est pas un `LifecycleOwner` : `LumenDreamService` fournit lui-même `Lifecycle` et
  `SavedStateRegistry` à sa `ComposeView`.

## Veille Android avant la v0.8 (28/12/2026)

- Rien de neuf côté AGP, Compose et Media3 depuis la veille v0.7 du même jour.
- BCE : `eurofxref-daily.xml`, mis à jour chaque jour ouvrable vers 16 h (CET), 30 devises ; le lev bulgare a quitté
  la liste au passage de la Bulgarie à l'euro (01/01/2026), le rouble est suspendu depuis 2022.
- CoinGecko : API publique sans clé (« Keyless Public API ») pour `/simple/price`, limitée en débit : Lumen la lit
  au plus toutes les 30 minutes. L'offre « Demo » demande une clé : pas nécessaire ici.
- Agendas : Google Agenda donne une « adresse secrète au format iCal » (ICS) ; les adresses `webcal://` sont du HTTPS.

## Veille Android avant la v0.9 (28/12/2026)

- Rien de neuf côté AGP, Compose, Hilt et Media3 depuis la veille v0.8 du même jour.
- HDMI-CEC : `HdmiControlManager` reste une API système (`@SystemApi`, permission `HDMI_CEC` réservée) : une app ne
  peut ni allumer ni mettre en veille un appareil. Lumen passe par la TV : basculer sur une entrée réveille l'appareil
  (« Set Stream Path »), la veille de la TV met les appareils en veille (Bravia Sync).
- Contrôle IP Sony Bravia (REST JSON-RPC) : `POST http://<tv>/sony/system`, en-tête `X-Auth-PSK`, méthodes
  `setPowerStatus {status:false}`, `setPowerSavingMode {mode:"pictureOff"}`, `getSystemInformation`. À activer sur la
  TV (Réseau → Configuration du réseau domestique → Contrôle IP → « Normal et clé pré-partagée »).
- Home Assistant : API REST avec jeton longue durée (`Authorization: Bearer`), `GET /api/states`,
  `POST /api/services/<domaine>/<service>` ; les pièces viennent d'un modèle (`POST /api/template`, `area_name()`).
- WLED : `POST /json/state` `{on, bri, seg:[{col:[[r,g,b]]}]}`. Hyperion NG : JSON-RPC sur HTTP
  (`POST :8090/json-rpc`, commandes `color` et `clear`, jeton facultatif `Authorization: token …`).
- Ouverture d'une activité depuis l'arrière-plan (Android 10+) : permise à une app qui a un service lié par le
  système (service d'accessibilité) ; sur Android 14+, la PendingIntent doit l'autoriser
  (`setPendingIntentCreatorBackgroundActivityStartMode`). Android 9 (AG9) : pas de limite.
- Alarmes exactes : `SCHEDULE_EXACT_ALARM` accordée d'office jusqu'à Android 12, à demander ensuite ; sinon
  `setAndAllowWhileIdle` (quelques minutes près). Le minuteur est exact tant que Lumen est à l'écran.
- HTTP en clair : les appareils de la maison n'ont pas de HTTPS ; `network_security_config.xml` l'autorise, les
  services Internet de Lumen restent en HTTPS.

## Veille Android avant la v1.0 (28/12/2026)

- Versions inchangées depuis la veille v0.9 (AGP 9.5.3, Compose BOM 2026.12.00, Hilt 2.61, Media3 1.11.1).
- Google Play, apps TV : envoi en **AAB** obligatoire ; bannière 320×180 avec le nom de l'app ; au moins une capture
  TV avant d'activer le facteur de forme Android TV (Paramètres avancés → Facteurs de forme).
- Service d'accessibilité : un launcher n'est pas un outil d'accessibilité. Il faut une **fenêtre d'explication
  visible dans l'app** avec un accord explicite avant le réglage Android, et une déclaration dans la Play Console
  avec une vidéo. Fait : `ui/overlays/DisclosureDialog`, texte et scénario de la vidéo dans `docs/PLAY.md`.
- Autorisations photo et vidéo : `READ_MEDIA_IMAGES` demande une déclaration (accès répété aux images de la TV).
- Pexels : une app dont la fonction principale n'est pas les fonds d'écran peut proposer des photos Pexels comme
  fond (crédit et lien faits) ; la création de nouvelles clés API est suspendue pour l'instant.
- Android 17 (API 37) : déclaration de l'accès au réseau local quand `targetSdk` passera à 37 (cible actuelle 36).
- Comptes développeur personnels créés après novembre 2023 : 12 testeurs pendant 14 jours avant la production ;
  le compte de Mohamed est plus ancien.

## Pourquoi Kotlin 2.4 et pas 2.5

Kotlin 2.5.0 est sorti le 02/12/2026, mais Dagger / Hilt 2.61 (dernière version) lit les métadonnées Kotlin
jusqu'à la 2.4. Passer en 2.5 dès qu'un Dagger compatible sort.

## Ce que Mohamed doit faire une fois

1. ~~Rendre le dépôt public~~ (fait).
2. ~~Secrets `LUMEN_KEYSTORE_BASE64`, `LUMEN_KEYSTORE_PASSWORD`, `GOOGLE_SERVICES_JSON`~~ (faits). SonarQube n'a
   besoin d'aucun secret.
3. Dans Settings → Code security : activer les alertes Dependabot et le secret scanning.

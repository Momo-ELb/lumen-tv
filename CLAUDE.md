# Lumen TV — launcher Android TV épuré (Sony Bravia AG9)

Launcher Android TV personnel : tuiles par entrée HDMI aux couleurs de la marque (PS5, XSX, SW2…),
accueil modulable (rangées d'apps, widgets, Dock, dossiers), fond d'écran (10 photos libres de droits, photos
envoyées depuis le téléphone, images de la TV), protection OLED, remappeur de touches.
Design de référence : canvas Claude Design « Launcher Google TV – propositions d'écrans » (accueil A retenu).

## Standards (obligatoires, détail et état dans `docs/STANDARDS.md`)

Kotlin · AGP 9.5.x · Compose dernière version · MVVM + Hilt · milestones avec maquettes Claude Design · tests
unitaires, d'intégration, de spécification et end-to-end · SonarQube à chaque push · CI GitHub Actions · langues
FR / NL / EN / RU / ES / IT / TR / AR (arabe en RTL) · Crashlytics · TalkBack · Google Play · vérifier les
nouveautés Android avant chaque version.

## Stack

- AGP 9.5.3 (built-in Kotlin), Gradle 9.9.4, Kotlin 2.4.21, KSP 2.3.16, versions dans `gradle/libs.versions.toml`
- Jetpack Compose (BOM 2026.12.00) + **Compose for TV** (`androidx.tv:tv-material:1.1.0`), minSdk 26,
  targetSdk 36, compileSdk 37
- **MVVM + Hilt 2.61** : `@HiltAndroidApp LumenTvApplication`, dépôts `@Singleton` dans `data/`,
  `@HiltViewModel MainViewModel`, `@AndroidEntryPoint` sur l'activity, le remappeur et l'écran de veille
- Package `be.lumen.tv`, une seule activity, navigation par `Screen` (sealed class) dans `MainViewModel`
- DataStore Preferences pour les réglages, Coil pour les images, org.json (pas de kotlinx-serialization)
- Textes dans `res/values*/strings.xml` : anglais par défaut, `values-fr`, `values-nl`, `values-ru`, `values-es`,
  `values-it`, `values-tr`, `values-ar` ; jamais de texte en dur dans le code. **Tout nouveau texte va dans les
  8 fichiers** (`TranslationsSpecTest` vérifie les clés, les pluriels et les paramètres `%s` / `%d` de chaque langue)
- Firebase Crashlytics : actif seulement si `app/google-services.json` existe (jamais commité) ; l'utilisateur peut
  le couper (`AppSettings.crashReports`, `util/CrashReporting`)

## Arborescence

```
app/src/main/java/be/lumen/tv/
  MainActivity.kt          touches 1–4 → HDMI 1–4, relance du délai OLED
  MainViewModel.kt         état global, navigation, serveur d'envoi de photos (UploadState)
  model/Models.kt          DeviceType (initiales + couleur), HdmiInput, InputAssignment, WallpaperChoice, AppSettings
  model/HomeLayout.kt      mise en page de l'accueil (rangées, Dock, dossiers, capsule, taille), opérations pures
  model/AppCustomization   AppCustom (nom, image, forme, couleur), UserCategory, AppCategories (catégories auto)
  data/InputsRepository    TvInputManager : ports HDMI, nom CEC, état, bascule (ACTION_VIEW passthrough)
  data/AppsRepository      apps LEANBACK_LAUNCHER (+ LAUNCHER en option), lancement
  data/SettingsRepository  DataStore
  data/WallpaperRepository catalogue assets/wallpapers.json, MediaStore, phone_photos/, tile_images/
  data/upload/             PhoneServer (NanoHTTPD local : photos, vidéos, note, accueil, texte) + MediaSniffer
                           + assets/upload.html (page du téléphone, onglets selon l'écran ouvert sur la TV)
  data/content/            TvContentRepository : Reprendre (Watch Next) et chaînes des apps lus dans le TvProvider
  data/media/              NowPlayingRepository : session média active (mini-lecteur) ; media/LumenNotificationListener
  share/                   ShareReceiverActivity « Utiliser dans Lumen TV » (ACTION_SEND image / vidéo)
  data/WeatherRepository   Open-Meteo (géocodage + météo courante)
  data/DeviceStatusRepository réseau (Wi-Fi / Ethernet), stockage et mémoire libres (capsule, widget Système)
  data/IconPackRepository  packs d'icônes installés (appfilter.xml) ; data/WallpaperColorsRepository : Palette
  model/Appearance.kt      Appearance (thème, couleurs du fond, focus, police, surfaces, icônes), SavedLook,
                           HomeScenario + HomeLayout.withScenario (Par défaut, Zen, Cinéma, Mosaïque, Bureau)
  ui/theme/Theme.kt        ThemePalette (5 thèmes + teinte du fond), LumenColors (états Compose lus partout),
                           LumenFonts (polices embarquées res/font, licences OFL dans assets/licenses)
  ui/appearance/           AppearanceScreen (scénario, thème, focus, police, surfaces, icônes, looks)
  ui/components/AppIcon    icône d'app dans le style choisi (original, plaque, contour, néon)
  dream/LumenDreamService  écran de veille Android (ComposeView → ui/screensaver/ScreensaverContent)
  data/gallery/            PexelsRepository (API Pexels), PhotoServerRepository (Immich, WebDAV), GalleryRepository
                           (BackdropSource du fond et de la veille, photos de l'album) ; data/net/HttpClient (OkHttp)
  model/Gallery.kt         AlbumSettings, PhotoServers, ArtFrame, ScreensaverSettings, GalleryImage, BackdropSource,
                           AlbumPlaylist (ordre du diaporama), WeatherKind (météo animée)
  ui/components/Wallpaper  WallpaperBackdrop (image, vidéo ExoPlayer, diaporama), ArtFramed (mode Art)
  ui/screensaver/          ScreensaverContent, WeatherAnimation, InAppScreensaver (veille de Lumen)
  ui/overlays/FieldDialog  saisie d'un champ (télécommande ou téléphone)
  model/Widgets.kt         WidgetSettings (villes, agendas, flux, devises, cryptos, GuestWifi), WidgetsState,
                           CalendarEvent, NewsItem, FxRate, CryptoPrice
  data/widgets/            WidgetsRepository (agendas, flux, BCE, CoinGecko), IcsParser, FeedParser
  ui/home/WidgetCards      widgets v0.8 de la rangée ; ui/overlays/WidgetDetail (widget en grand)
  ui/widgets/WidgetsScreen réglages des widgets
  model/House.kt           HouseSettings (Home Assistant, favoris, webhooks), HaEntity (action, à risque),
                           AmbientSettings (WLED / Hyperion), KidsTimer, BtDevice, AudioOutput
  data/house/              HouseRepository : Home Assistant (REST), webhooks, éclairage WLED / Hyperion
  data/device/             TvDevicesRepository : contrôle IP Bravia (veille, écran éteint), Bluetooth, sorties
                           audio, apps de recopie d'écran
  family/KidsTimerAlarm    alarme qui rouvre Lumen sur « C'est fini ! » quand une app ou une entrée est à l'écran
  ui/house/                HouseScreen « Maison » (pièces, entités, webhooks) + libellés des états
  ui/devices/              DevicesScreen « TV et appareils » (Bravia, HDMI-CEC, Bluetooth, son, recopie, ambiance)
  ui/timer/                TimerScreen « Minuteur enfant » et TimerDoneOverlay « C'est fini ! »
  ui/home/                 HomeScreen (capsule + rangées), HomeRows (Sources, apps, widgets), Dock, Tiles,
                           ContentRows (Reprendre, rangée d'app, mini-lecteur, note, demande de permission)
  ui/search/               SearchScreen (apps, entrées, réglages de Lumen, contenus ; saisie depuis le téléphone)
  ui/phone/                PhoneScreen « Depuis mon téléphone » (QR, reçus) et VideoPlayerScreen (VideoView)
  ui/edit/                 EditHomeScreen « Modifier l'accueil » (rangées, dispositions, Dock, taille, capsule)
  ui/overlays/             AppMenuOverlay, FolderOverlay, AppPickerOverlay, RenameDialog, AppearanceOverlay,
                           PhoneDialogs (proposition du téléphone à valider, fenêtre de partage)
  ui/HomeUiState.kt        états des fenêtres (menu d'app, sélecteur, saisie de nom) · ui/TestTags.kt (e2e)
  ui/assign/               AssignInputScreen + TileImagePicker (image de tuile : téléphone ou TV/USB)
  ui/decoration/           DecorationScreen + DecorationTabs (Sélection, Pexels, Depuis mon téléphone, Sur la TV,
                           Album, Encadrement, Veille, Aucun)
  ui/settings/             QuickSettingsScreen
  ui/apps/                 AllAppsScreen (catégories auto et perso, apps masquées)
  ui/components/           FocusSurface (style de focus commun), PillButton, ToggleRow, HintBar, Backdrop, QrImage
  ui/components/Overlays   PinDialog (code parental) et AppMenuOverlay (menu d'app), focus enfermé
  remap/KeyRemapService    service d'accessibilité (flagRequestFilterKeyEvents) : appui court / long, apprentissage
  remap/KeyActionRunner    exécution des actions (ouvrir Lumen, app, HDMI n, entrée suivante, muet…)
  remap/KeyRemapBridge     lien service ↔ UI (connecté, apprentissage) + KeyNames (libellés, touches réservées)
  ui/remap/RemapScreen     écran « Touches de la télécommande »
  ui/Disclosure.kt         textes des fenêtres d'accord (service d'accessibilité, accès aux notifications)
  ui/overlays/DisclosureDialog  fenêtre d'accord affichée avant d'ouvrir le réglage Android (règle Google Play)
  ui/about/AboutScreen     « À propos et confidentialité » : QR de la politique, rapports de plantage, licences
  util/CrashReporting      active / coupe Crashlytics selon le réglage
PRIVACY.md                 politique de confidentialité (FR + EN), adresse donnée à Google Play
docs/PLAY.md               guide de publication Google Play (fiche, Sécurité des données, déclarations)
docs/play/                 scripts : textes de la fiche (gen_listing.py), icône / bannières (store_graphics.py)
fastlane/metadata/android/ fiche Play dans les 8 langues (textes, icône 512, image 1024×500, bannière TV)
```

Unités : la TV 1080p est en densité 2× → 1920 px = 960 dp. Les cotes du canvas (px) sont divisées par 2.

## Build, tests & installation

**Plan de test : `docs/PLAN_DE_TEST.md`** — à suivre dans l'ordre (compilation → émulateur TV → Sony AG9) avant
chaque version ; résultats dans `docs/RESULTATS_TESTS.md`.

```bash
./gradlew assembleDebug                 # app/build/outputs/apk/debug/app-debug.apk
./gradlew testDebugUnitTest             # unitaires + spécification (spec/) + intégration Robolectric (integration/)
./gradlew createDebugUnitTestCoverageReport   # couverture (lue par SonarQube)
./gradlew connectedDebugAndroidTest     # end-to-end (androidTest/e2e) sur un émulateur Android TV
export SONAR_HOST_URL=http://127.0.0.1:9000 SONAR_TOKEN=$(.github/scripts/sonar_server.sh)   # SonarQube local (Docker)
./gradlew lintDebug createDebugUnitTestCoverageReport sonar && python3 .github/scripts/sonar_report.py sonarqube.md
```

Tests : `src/test/.../model`, `remap`, `data` = unitaires · `spec/` = spécifications (Étant donné / Quand / Alors) ·
`integration/` = Robolectric (DataStore, ressources) · `i18n/` = traductions complètes ·
`ui/` = la vraie app (MainActivity + Hilt) rendue par Robolectric : chaque écran et chaque fenêtre, et **chacun de
leurs boutons** essayé depuis le même état de départ (`LumenScreenDriver.pressEverything`) ·
`src/androidTest/.../e2e` = end-to-end Compose + Hilt sur émulateur Android TV. Écrans et fenêtres portent un
`testTag` (`ui/TestTags.kt`) qui sert de périmètre aux tests.

Outils de test (`src/test/.../support`) : `Fixtures` (10 apps fictives dans le PackageManager, accueil complet, PNG,
météo et images hors-ligne via `coil-test`), `LumenAppTest` (base Robolectric + Hilt, `@BindValue` de la météo),
`FakeGallery` / `FakeHttp` / `FakeNetModule` (réseau factice : Pexels, Immich, WebDAV, ICS, RSS, Atom, BCE, CoinGecko,
Home Assistant, webhooks, WLED, Hyperion, contrôle IP Bravia),
`LumenScreenDriver`, `ownedViewModel` (ViewModel créé à la main mais nettoyé en fin de test), `RealTime`, `HangDump`
(pile des threads d'un test bloqué, affichée par la CI). Pièges déjà rencontrés :
- sous Robolectric, `Thread.sleep` et `System.currentTimeMillis` suivent l'horloge simulée : attendre avec `RealTime` ;
- ne jamais bloquer le thread principal (`runBlocking`) pendant qu'une écriture DataStore est en vol :
  `SettingsRepository.update` passe sur IO pour cette raison ;
- appeler `onNewIntent` par réflexion casse le cycle de vie : passer par `ActivityController.newIntent`.

Sur la TV : Paramètres → Préférences de l'appareil → À propos → appuyer 7× sur « Build » → Options pour les
développeurs → Débogage réseau / USB. Puis :

```bash
adb connect <ip-de-la-tv>:5555
adb install -r app-debug.apk
```

### Bouton Home

Sony ne laisse pas choisir le launcher. Trois options :

0. **Remappeur intégré (recommandé)** : activer le service d'accessibilité « Lumen TV – touches »
   (Paramètres → Préférences de l'appareil → Accessibilité), puis Réglages rapides → Touches de la télécommande →
   « Bouton Home → Lumen TV ». Par ADB :
   `adb shell settings put secure enabled_accessibility_services be.lumen.tv/.remap.KeyRemapService && adb shell settings put secure accessibility_enabled 1`
   (attention : cette commande remplace la liste des services d'accessibilité déjà activés).
1. Désactiver le launcher Google (réversible) :
   `adb shell pm disable-user --user 0 com.google.android.tvlauncher`
   (et éventuellement `com.google.android.tvrecommendations`). Au prochain appui sur Home, Android propose Lumen TV.
   Retour arrière : `adb shell pm enable com.google.android.tvlauncher`.
2. Garder le launcher Google et remapper la touche Home avec une app de type « Button Mapper » (service d'accessibilité).

### GitHub Actions

Dépôt `Momo-ELb/lumen-tv` (public), branche `main`. `.github/workflows/build.yml`, à chaque push et pull request :
lint, tests JVM, couverture, SonarQube, APK debug + release + AAB. Sur `main` : tests
end-to-end sur un émulateur Android TV, puis release `vX.Y.Z-buildN` avec `lumen-tv-vX.Y.Z.apk`,
`lumen-tv-vX.Y.Z.aab` (Google Play) et `fiche-play-vX.Y.Z.zip` (fiche fastlane + captures 1920×1080 de
`StoreScreenshotsTest` dans les 8 langues).
Pour sortir une version : augmenter `versionCode` / `versionName`, commit, push. Dependabot propose chaque semaine
les mises à jour des dépendances et des actions.

Secrets du dépôt (Settings → Secrets and variables → Actions), tous facultatifs :
`LUMEN_KEYSTORE_BASE64` + `LUMEN_KEYSTORE_PASSWORD` (clé de signature), `GOOGLE_SERVICES_JSON` (contenu de
`google-services.json`). Les deux sont en place.

SonarQube : comme les autres projets, un SonarQube Community jetable démarre sur le runner
(`.github/scripts/sonar_server.sh`, image épinglée) : ni compte, ni jeton, rien n'est envoyé ailleurs.
`.github/scripts/sonar_report.py` juge tout le code et fait échouer la CI pour tout bug, vulnérabilité ou point de
sécurité absent de `.github/sonar-accept.txt` (« règle fichier # raison »), ou une couverture JVM sous
`SONAR_COVERAGE_MIN` (**80 %**, comme les autres projets ; 85 % mesurés fin déc. 2026). Rapport dans le résumé du
run et l'artefact `rapports`, avec la couverture fichier par fichier.

### Signature

La clé PKCS12 (alias `lumentv`, SHA-1 `C5:59:59:01:2E:6C:92:72:54:F7:0F:43:B0:B4:8C:BB:BE:DA:CC:A9`) n'est **pas**
dans le dépôt. En CI elle vient des secrets ; en local, dans `local.properties` (non commité) :
`lumen.keystore=/chemin/lumen-tv.p12` et `lumen.keystore.password=…`. Sans clé, Android Studio signe avec sa
clé debug : l'APK ne s'installe alors pas par-dessus une version signée avec la vraie clé (désinstaller d'abord).

### Contrôle IP de la TV (v0.9)

Sur la AG9 : Paramètres → Réseau et Internet → Configuration du réseau domestique → Contrôle IP →
Authentification « Normal et clé pré-partagée », puis choisir une clé pré-partagée et la taper dans Lumen →
TV et appareils. Lumen l'appelle à l'adresse locale de la TV (ou 127.0.0.1). Sans clé : pas de veille ni d'écran
éteint depuis Lumen (une app ne peut pas mettre la TV en veille autrement).

### Permissions à accorder sur la TV (v0.5)

- **Reprendre et rangées des apps** : `READ_TV_LISTINGS` (permission « dangereuse » du TvProvider). Sans elle, le
  TvProvider ne montre à Lumen que ses propres lignes. Demandée par le bouton « Autoriser » de la rangée Reprendre ou
  dans Réglages rapides ; si la TV ne propose pas la fenêtre :
  `adb shell pm grant be.lumen.tv android.permission.READ_TV_LISTINGS`.
  Le TvProvider refuse toute sélection SQL sans l'accès complet : `TvContentRepository` lit tout et filtre lui-même.
  Les liens des programmes (`intent_uri`) n'ouvrent que l'app qui les a publiés, sans droits d'URI.
- **Lecture en cours** : accès aux notifications pour `LumenNotificationListener` (aucune notification n'est lue :
  c'est la condition d'Android pour `MediaSessionManager.getActiveSessions`). Réglage Android ouvert depuis Réglages
  rapides ; s'il manque (certaines TV Sony) :
  `adb shell cmd notification allow_listener be.lumen.tv/be.lumen.tv.media.LumenNotificationListener`.

## Téléphone (photos, vidéos, note, accueil, recherche)

Pas d'API Google ni de compte : `data/upload/PhoneServer` (NanoHTTPD) ouvre un petit serveur HTTP local
pendant qu'un écran qui l'utilise est affiché (`LifecycleResumeEffect` → arrêt en quittant l'écran ou quand l'app
passe en arrière-plan). L'écran décide de ce que la page peut faire (`UploadTarget` → `PhoneFeature`) :
Décoration et image de tuile = photos ; Recherche et saisie d'un champ (clé Pexels, serveur photo) = texte ;
« Depuis mon téléphone » = photos, vidéos, note et proposition d'accueil.

- QR code → `http://<ip-locale>:8765/?t=<jeton>` (jeton aléatoire de 16 caractères, port 8765 à 8769).
- `GET /` sert `assets/upload.html` : sélecteur de photos du téléphone (Google Photos compris sur Android), réduction
  dans le navigateur à la taille qui couvre 1920×1080 (JPEG 90 %), envoi une par une avec progression (XHR).
- `GET /state` : fonctions ouvertes, Dock (clé, nom) et apps visibles (paquet, nom) pour l'onglet Accueil.
- `POST /upload` : corps brut, type reconnu par les premiers octets (`MediaSniffer` : JPEG, PNG, WebP, HEIC, GIF ;
  vidéos MP4, MOV, 3GP, WebM). Photos ≤ 30 Mo dans `filesDir/phone_photos/`, vidéos ≤ 300 Mo dans
  `filesDir/phone_videos/`. Dans Décoration, la première photo reçue devient le fond d'écran.
- `POST /text` : texte de la recherche (200 caractères). `POST /note` : `{text, author, hours}` (1 h à 3 jours,
  une seule note, `AppSettings.homeNote`). `POST /proposal` : `{dock, rowTitle, rowApps}` → `{id}`, puis
  `GET /proposal?id=` → `pending` / `accepted` / `refused`. Rien n'est appliqué sans « Accepter » sur la TV
  (code parental en mode enfants).
- Appui long sur une photo reçue = suppression (retour au fond par défaut si c'était le fond actif).
- Limite : téléphone et TV sur le même réseau ; ce n'est pas un album synchronisé.

L'ancienne intégration Google Photos Picker API a été retirée (elle demandait un projet Google Cloud et un
client OAuth Android lié au SHA-1).

## Catalogue de fonds

`app/src/main/assets/wallpapers.json` : 10 photos Pexels (licence Pexels, attribution facultative), chargées
par URL (`?w=1920&h=1080&fit=crop`) et mises en cache par Coil. Pour en changer : éditer le JSON (id, titre, url, auteur).
Pour embarquer les images dans l'APK (hors-ligne) : les placer dans `res/drawable-nodpi/` et remplacer `url` par
une ressource dans `WallpaperRepository.modelFor()`.

## Feuille de route

### v0.1 (livrée)
- Accueil A : horloge, tuiles HDMI (CEC, état), apps (bannières ou texte), aide, touches 1–4
- Assigner une entrée : 11 types, nom, options (CEC wake, mode Jeu, masquer en mode enfants)
- Décoration : catalogue 10 photos, Google Photos (Picker API, remplacé en v0.3.1), images TV/USB, aucun fond,
  assombrir, flou, rotation
- Réglages rapides : raccourcis système, mode enfants (sans PIN), protection OLED, apps non TV, bannières
- Toutes les apps + favoris (appui long)

### v0.2 (livrée)
- Mode enfants avec code parental à 4 chiffres (`PinDialog`, chiffres de la télécommande acceptés) : requis pour quitter
  le mode et pour ouvrir Réglages / Assigner / Décoration / Toutes les apps tant qu'il est actif. Code stocké en clair
  dans le DataStore privé de l'app (verrou parental, pas un secret).
- Menu d'app en appui long (`AppMenuOverlay`) : ouvrir, favoris, déplacer à gauche/droite, infos de l'app
- Écran de veille `dream/LumenDreamService` (vues classiques) : fond choisi à 30 %, horloge, pixel shift ; à activer
  dans Paramètres → Écran de veille
- Météo Open-Meteo (géocodage + température + libellé) à côté de la date ; ville dans Réglages rapides
- Pixel shift sur l'accueil quand l'écran est atténué ; le focus reste enfermé dans les fenêtres superposées
- Mode Jeu : interrupteur conservé mais sans effet (pas d'intent Sony documenté) — voir v0.3

### v0.3 (livrée) — remappeur de touches
- Service d'accessibilité `KeyRemapService` : filtre les touches avant les apps, Home compris. Mappings stockés
  dans DataStore (`key_mappings`, JSON), identifiés par keyCode ou par scanCode pour les touches Sony sans keyCode.
- Appui court (au relâchement) et appui long (≥ 600 ms). Si une touche a une action longue mais pas d'action courte,
  le comportement normal n'est reproduit que pour Home (`GLOBAL_ACTION_HOME`, avec garde anti-boucle de 800 ms),
  le volume (AudioManager) et les touches média (`dispatchMediaKeyEvent`) ; l'UI prévient pour les autres touches.
- Flèches, OK, Retour jamais remappés (`KeyNames.isReserved`). « Ne rien faire » interdit sur Home.
- Apprentissage : `KeyRemapBridge.learner` capture la prochaine touche relâchée (15 s, Retour annule).
- Actions : comportement normal, accueil / réglages / décoration / toutes les apps de Lumen, HDMI n, entrée suivante,
  couper le son, Paramètres Android TV, ouvrir une app, ne rien faire. En mode enfants : apps hors favoris, entrées
  masquées et Paramètres Android TV bloqués.
- Lumen TV gère `onNewIntent` : Home (catégorie HOME ou extra `be.lumen.tv.OPEN`) ramène à l'accueil.
- Limite : certaines touches traitées par Sony avant le filtre d'accessibilité (selon firmware : Netflix, Assistant)
  ne remontent pas ; l'apprentissage ne réagit alors pas.

### v0.3.1 (livrée)
- Google Photos Picker API remplacée par l'envoi depuis le téléphone (serveur local + QR code, sans compte)
- Clé de signature fixe pour toutes les builds (hors dépôt depuis le passage en public)

### v0.3.2 (livrée)
- Image personnalisée par tuile (`InputAssignment.imagePath`, fichiers dans `filesDir/tile_images/`) : envoyée
  depuis le téléphone (serveur local en mode `UploadTarget.TILE`) ou copiée depuis les images de la TV / USB.
  Rendu plein cadre (Crop) avec badge « HDMI n · état ». Images inutilisées supprimées à l'enregistrement
  (sauf celles de moins de 10 min). L'app n'embarque aucun logo de marque : l'image vient toujours de l'utilisateur.

### Features inspirées des launchers TV du marché

Liste de fonctions établie en déc. 2026 en étudiant les launchers TV existants. **Aucun code, image, icône, fond ou
son d'une autre app n'est repris** : chaque fonction est écrite pour Lumen, avec ses propres visuels. Les versions
ci-dessous regroupent les features retenues.

### v0.4 (livrée) — accueil modulable
- Accueil = liste de rangées (`HomeLayout`, JSON dans DataStore) : Sources HDMI, rangées d'apps perso, rangée de
  widgets, Dock en bas. Créer, renommer, réordonner, supprimer une rangée.
- Dispositions de rangée : En ligne, Grille (2 lignes), Projecteur (1re tuile ×2), Vedette (3 grandes puis normales)
- Grandes tuiles d'app (×2) et widgets dans les rangées : Horloge, Météo, Système (stockage, mémoire), Dernière app
- Dock : apps choisies, surface (sombre, translucide, aucune), taille, s'estompe au repos
- Dossiers d'apps (dans le Dock et les rangées) : créer, renommer, dissoudre, vue grille
- Capsule d'état en haut : heure, date, météo, entrée TV active, réseau (Wi-Fi / Ethernet)
- Taille du contenu : Petit, Normal, Grand, Très grand
- Toutes les apps : catégories automatiques (Vidéo, Musique, Jeux, Outils…) et catégories perso, apps masquées
- Menu d'app complet : ouvrir, Dock, ajouter à une rangée ou un dossier, déplacer, renommer, image, forme, couleur
  du nom, masquer, verrouiller par PIN, infos, désinstaller
- Verrou PIN par app ou par entrée HDMI (même code que le mode enfants)
- Image d'icône perso par app (téléphone ou TV/USB, comme les tuiles), formes : arrondi, capsule, carré, squircle
- Détails : les favoris v0.3 deviennent le Dock au premier lancement ; « Dernière app » et la capsule (dernière
  entrée ouverte) sont mémorisées dans les réglages ; une app masquée disparaît partout sauf dans « Apps masquées » ;
  le mode enfants n'autorise que les apps placées sur l'accueil hors rangées masquées pour les enfants ;
  textes de ces écrans en EN / FR / NL.

### v0.4.1 (livrée) — toute l'app en EN / FR / NL
- Réglages rapides, Décoration, Assigner une entrée, image de tuile, Touches de la télécommande, écran de veille,
  messages du remappeur : tous les textes dans `strings.xml`. Noms des touches (`KeyNames.label(res, …)`), des actions
  (`KeyAction.label(res)`), des appareils (`DeviceType.labelRes`), de la rotation et de la météo (`Weather.labelRes`)
  traduits ; date dans l'ordre de chaque langue (`longDateFormat`) ; titres des 10 fonds dans `wallpapers.json`.
- Page d'envoi du téléphone (`upload.html`) et réponses du serveur (`PhoneTexts`) dans la langue du **téléphone**.
- `NoHardCodedTextSpecTest` fait échouer la CI si un texte en dur revient dans l'interface ; `LabelsTest` vérifie
  les libellés construits dans le code en anglais, français et néerlandais.
- Réglages écrits sur IO (plus de JSON sur le thread principal) ; tests de chaque écran (couverture 85 %).

### v0.5 (livrée) — contenus et téléphone
- Maquettes : canvas Claude Design, ligne « v0.5 — contenus et téléphone » (accueil, recherche, téléphone, validation).
- Rangée « Reprendre » (`RowKind.CONTINUE`, Watch Next de toutes les apps, avancement) et rangées de contenu
  (`RowKind.CHANNEL`, `HomeRow.channel` = « paquet/id » d'une chaîne preview visible). Lecture directe du TvProvider
  (colonnes de `TvContract`, sans bibliothèque), rafraîchie par un `ContentObserver`. Accueil existant : Reprendre
  ajoutée une seule fois sous les Sources (`HomeLayout.VERSION` = 2). Ajout / suppression dans Modifier l'accueil.
  Mode enfants : seulement les contenus des apps autorisées ; app verrouillée = code ; app masquée = rien.
- Recherche globale (`Screen.Search`, bouton loupe, touche Recherche, action du remappeur) : apps, entrées HDMI,
  réglages de Lumen (mots-clés traduits), contenus ; sans accents ni casse ; saisie depuis le téléphone (QR).
- Lecture en cours : mini-lecteur sous la capsule (pochette, titre, avancement, précédent / lecture / suivant,
  ouverture de l'app), option « Lecture en cours » de la capsule.
- Téléphone : écran « Depuis mon téléphone » (QR, reçus : OK = fond ou lecture, appui long = supprimer) ; page avec
  onglets Photos (photos et vidéos), Note (1 h à 3 jours, appui long sur la note de l'accueil = effacer), Accueil
  (ordre du Dock, nouvelle rangée → validation sur la TV), Taper (recherche).
- Partage Android : « Utiliser dans Lumen TV » (`ShareReceiverActivity`) → fond d'écran, image d'une tuile assignée,
  garder ; vidéo → lire (VideoView plein écran, OK / ← → / Retour) ou garder.
- Limites : seules les apps qui publient dans le TvProvider apparaissent (Google TV peut en garder certaines pour
  lui) ; les vidéos ne sont pas encore des fonds d'écran (v0.7).

### v0.6 (livrée) — apparence
- Maquettes : canvas Claude Design, ligne « v0.6 — apparence » (écran Apparence, scénarios d'accueil).
- Écran Apparence (Réglages rapides, Modifier l'accueil, recherche) ; tout s'applique tout de suite. L'apparence est
  enregistrée en JSON (`AppSettings.appearance`, clé `appearance`).
- Scénarios d'accueil (`HomeLayout.withScenario`, `HomeLayout.scenario`) : Par défaut (accueil A), Zen (grande
  horloge + Dock, rangées masquées mais gardées), Cinéma (Reprendre et rangées des apps d'abord, Projecteur, voile
  ≥ 70 %), Mosaïque (grilles), Bureau (widgets en haut). Les apps, dossiers et rangées sont toujours gardés.
- Thèmes Nuit (d'origine), Ardoise, Océan, Forêt, Sable ; option « Couleurs du fond » : accent (halo, choix) et
  surfaces teintés par androidx.palette à partir du fond d'écran. `LumenColors` lit des états Compose : aucun écran
  ne reçoit les couleurs en paramètre.
- Effets de focus : Halo (d'origine), Bord, Zoom, Sobre — toujours via `FocusSurface`.
- Polices embarquées sous licence SIL OFL (Lexend, Nunito, Atkinson Hyperlegible, Space Grotesk) ou celle du système.
- Surfaces Opaques / Translucides / Verre ; en verre, fond flouté par `Modifier.blur` (RenderEffect, Android 12+),
  sans flou sur la AG9.
- Packs d'icônes installés (actions `org.adw.launcher.THEMES`, `com.gau.go.launcherex.theme`,
  `com.novalauncher.THEME`, fichier `appfilter.xml` en res/xml ou en assets) ; styles d'icônes générés à partir de
  l'icône de l'app : Original, Plaque (couleur dominante), Contour (gris), Néon (accent).
- Looks enregistrés (12 au plus) : enregistrer, appliquer, renommer, supprimer.

### v0.7 (livrée) — fonds et écran de veille
- Maquettes : canvas Claude Design, ligne « v0.7 — fonds et écran de veille » (Décoration Pexels / album, mode Art
  et veille).
- Décoration a 8 onglets : Sélection, Pexels, Depuis mon téléphone, Sur la TV, Album, Encadrement, Veille, Aucun.
  Le fond affiché passe par `BackdropSource` (image, vidéo, diaporama) construit par `data/gallery/GalleryRepository`
  et dessiné par `ui/components/Wallpaper.kt` (`WallpaperBackdrop`).
- Navigateur Pexels (`data/gallery/PexelsRepository`) : clé gratuite de l'utilisateur (`AppSettings.pexelsKey`,
  saisie à la télécommande ou depuis le téléphone), sélection du moment, recherche, 9 thèmes (recherche envoyée en
  anglais), 9 couleurs (photos seulement), photos ou vidéos, « Afficher plus », quota restant. Photo choisie =
  `WallpaperChoice.Web` (1920×1080) avec crédit « Photographe · Pexels » ; vidéo choisie = téléchargée dans
  `filesDir/wallpaper_videos/` (3 gardées au plus), puis `WallpaperChoice.Video`.
- Fond vidéo : Media3 ExoPlayer 1.11.1, muet (piste audio désactivée), en boucle, recadré pour couvrir l'écran, en
  pause quand Lumen passe en arrière-plan. Vidéos reçues du téléphone : Décoration → Depuis mon téléphone → OK.
- Album tournant (`WallpaperChoice.Album`, `AppSettings.album`) : photos du téléphone, dossier de la TV (bucket
  MediaStore), Immich (`/api/albums`, vignettes « preview », en-tête `x-api-key`) ou WebDAV (PROPFIND Depth 1,
  Basic) via `data/gallery/PhotoServerRepository` ; 1 à 60 min, dans l'ordre ou aléatoire (`AlbumPlaylist` : pas
  deux fois la même image d'affilée), fondu de 1,2 s. Accès aux serveurs dans `AppSettings.servers` (DataStore
  privé de l'app, comme le code parental).
- Saisie d'un champ (`FieldDialog`, `UploadTarget.FIELD`) : clé, adresse, identifiant, mot de passe au clavier de la
  TV ou depuis l'onglet Taper de la page du téléphone (le texte reçu remplace le champ, à valider sur la TV).
- Mode Art (`ArtFrame`) : cadre Noir / Blanc / Chêne / Doré, passe-partout 0 à 20 % (4 couleurs), plaque
  « titre · auteur » ; sur le fond et / ou pendant la veille. Tout est dessiné en couleurs unies.
- Écran de veille (`ScreensaverSettings`, `ui/screensaver/`) : source Fond / Album / Photos du téléphone / Vidéo,
  horloge, météo animée dessinée (pluie, neige, orage, brouillard, nuages, soleil selon le code WMO), pixel shift.
  Même contenu dans le DreamService (Compose, `LumenDreamService` fournit Lifecycle et SavedStateRegistry) et dans
  la veille de Lumen : Aperçu, ou démarrage après 5 à 30 min sans toucher la télécommande sur l'accueil ; la
  première touche la ferme au relâchement sans agir (`onPreviewKeyEvent` à la racine de `LumenTvApp`, et
  `MainActivity.onKeyDown/onKeyUp` si rien n'a le focus ; `ComponentActivity.dispatchKeyEvent` est une API
  restreinte). Horloge au repos : grande heure sur l'accueil atténué par la protection OLED.
- Conditions Pexels : lien visible vers Pexels et crédit du photographe (faits) ; « ne pas reproduire la fonction
  principale de Pexels, comme une app de fonds d'écran » : usage personnel dans un launcher, **à valider avec Pexels
  avant une publication sur Google Play**.

### v0.8 (livrée) — widgets
- Maquettes : canvas Claude Design, ligne « v0.8 — widgets » (rangée de widgets, réglages des widgets).
- 11 widgets (`WidgetKind`) : Horloge, Météo, Système, Dernière app (v0.4) + Météo 3 villes, Agenda, Actualités,
  Marchés, Réseau (Wi-Fi / Ethernet, IP, Internet joignable), Note (celle du téléphone ; OK = « Depuis mon
  téléphone »), Wi-Fi invités (QR « WIFI: »). Une nouvelle rangée de widgets n'a que les 4 de base
  (`WidgetKind.DEFAULT_ROW`) ; les autres s'ajoutent dans Modifier l'accueil.
- OK sur Météo 3 villes, Agenda, Actualités, Marchés ou Wi-Fi invités : fenêtre de détail (`WidgetDetail`) avec
  tous les titres (OK ouvre l'article si la TV a un navigateur), l'agenda des 7 jours, tous les taux, le QR en grand.
- Écran Widgets (`Screen.Widgets` : Réglages rapides, Modifier l'accueil, recherche) : 3 villes, 3 agendas ICS
  (https:// ou webcal://), 6 flux (6 suggestions : RTBF Info, VRT NWS, L'Echo, BBC World, The Guardian,
  Al Jazeera, ou n'importe quel flux RSS / Atom), devises (15 de la BCE), cryptos (5), Wi-Fi invités (nom, mot de
  passe, WPA / WEP / ouvert, masqué). Saisie à la télécommande ou depuis le téléphone (`FieldDialog`).
  Réglages dans `AppSettings.widgets` (clé `widgets`).
- Données (`data/widgets/WidgetsRepository`, `WidgetsState`) : `IcsParser` (dates UTC / TZID / jour entier, lignes
  repliées, RRULE DAILY / WEEKLY + BYDAY / MONTHLY / YEARLY, INTERVAL, COUNT, UNTIL, EXDATE, RECURRENCE-ID,
  annulés ignorés), `FeedParser` (RSS 2.0, RSS 1.0, Atom ; résumé sans HTML), taux du jour de la BCE
  (`eurofxref-daily.xml`), prix en euros de CoinGecko (API publique sans clé). Lues au démarrage, quand les réglages
  ou les widgets de l'accueil changent, puis toutes les 30 min, seulement pour les widgets présents. Une source en
  panne garde ses dernières données et le widget l'indique.
- Réseau des dépôts par `data/net/NetModule` (Hilt) : dans les tests Hilt, `support/FakeNetModule` le remplace par le
  faux réseau de `FakeGallery` (aucun test ne sort sur Internet).

### v0.9 (livrée) — maison, appareils, famille
- Maquettes : canvas Claude Design, ligne « v0.9 — maison, appareils, famille » (Maison, TV et appareils,
  « C'est fini ! »).
- **Maison** (`Screen.House`, Réglages rapides, recherche) : Home Assistant par l'API REST (adresse + jeton longue
  durée, saisis à la télécommande ou depuis le téléphone). Entités utiles (`HaEntity.DOMAINS` : lampes, prises,
  scènes, scripts, boutons, volets, serrures, climat, capteurs, lecteurs…) groupées par pièce (modèle
  `area_name()` sur `/api/template`) : Favoris, chaque pièce, Sans pièce, Tout. OK = l'action du domaine
  (`HaAction` : basculer, lancer, appuyer, ouvrir / fermer, verrouiller / déverrouiller), capteurs en lecture
  seule ; appui long = favori (12 au plus, widget Maison). Serrures, portes de garage et alarmes (`risky`)
  demandent le code parental (créé s'il n'existe pas), comme toute commande en mode enfants.
- **Webhooks** (8 au plus) : nom, adresse, GET ou POST (contenu JSON ou texte, par défaut `{"source":"Lumen TV"}`),
  protégé par le code parental ; retirer la protection demande le code.
- **TV et appareils** (`Screen.Devices`) : contrôle IP Bravia (clé pré-partagée, `AppSettings.braviaPsk`) pour la
  veille de la TV et des consoles (Bravia Sync) et l'écran éteint avec le son ; HDMI-CEC : « Allumer » = basculer
  sur l'entrée (`HdmiControlManager` est réservé au système) ; Bluetooth : appareils appairés, type, connecté,
  batterie si Android la donne (méthodes cachées lues par réflexion ; permission « Appareils à proximité » sur 12+) ;
  sorties audio (et la sortie active sur Android 13+) ; apps de recopie d'écran installées (AirPlay, Miracast…).
- **Éclairage d'ambiance** (`AmbientSettings`) : WLED (`/json/state`) ou Hyperion (`:8090/json-rpc`, jeton
  facultatif), couleur vive du fond de Lumen (palette ; lumière chaude pour un fond vidéo, album ou aucun),
  luminosité 20 à 100 %. Envoyée quand Lumen est à l'écran (`MainActivity.onResume`), éteinte (WLED) ou rendue
  (Hyperion `clear`) quand Lumen passe derrière. L'image HDMI n'est pas lisible par une app.
- **Minuteur enfant** (`Screen.Timer`, widget Minuteur) : 15 à 120 min, démarré avec le code parental. À zéro :
  « C'est fini ! » par-dessus tout (`KidsTimer.finished`, gardé dans les réglages), Retour ne le ferme pas, apps,
  entrées et contenus bloqués, et avec le remappeur actif les touches Home, Entrée, Netflix… ramènent sur Lumen
  (`KeyNames.blockedWhenTimerDone`). « Temps en plus » (+5 / +15 / +30) et « Terminer » demandent le code ;
  « Éteindre la TV » si le contrôle IP est réglé. Quand une app ou une entrée est à l'écran, `KidsTimerAlarm`
  rouvre Lumen (alarme exacte si permise, `SCHEDULE_EXACT_ALARM`) : Android 9 sans condition, Android 10+ grâce au
  service d'accessibilité.
- HTTP en clair autorisé (`res/xml/network_security_config.xml`) pour les appareils de la maison (Home Assistant,
  WLED, Hyperion, TV, Immich / WebDAV locaux) ; les services Internet de Lumen restent en HTTPS.

### v1.0 (livrée) — Google Play
- Maquettes : canvas Claude Design, ligne « v1.0 » (accueil en arabe, fenêtres d'accord et À propos, fiche Play).
- Langues : russe, espagnol, italien, turc et arabe (927 textes + 7 pluriels avec les formes de chaque langue), page
  du téléphone (`upload.html`, `PhoneTexts`) et titres des fonds dans les 8 langues ; arabe en miroir partout
  (`ldrtl`, `dir="rtl"` sur la page du téléphone).
- Conformité Google Play : fenêtre d'accord (`DisclosureDialog`) avant le réglage du service d'accessibilité et
  de l'accès aux notifications (Retour = Refuser) ; écran « À propos et confidentialité » (Réglages rapides,
  recherche) avec QR de `PRIVACY.md`, interrupteur des rapports de plantage (Crashlytics coupé tout de suite),
  licences et QR du code source ; icône et bannière sans couleurs de marque, bannière avec le nom de l'app.
- CI : AAB signé (`bundleRelease`) et fiche fastlane avec les captures (`StoreScreenshotsTest`, Robolectric en
  rendu natif, 6 écrans × 8 langues) publiés dans chaque release. Guide complet dans `docs/PLAY.md`.
- Tests : `AccessibilityAndLanguagesTest` (nom TalkBack sur chaque élément activable, accords, arabe RTL, russe),
  `TranslationsSpecTest` (8 langues, paramètres identiques à l'anglais), `LabelsTest` (dates et langue du téléphone).
- À faire par Mohamed : créer l'app dans la Play Console, déclarations (accessibilité avec vidéo, photos),
  Sécurité des données, test interne puis production (étapes dans `docs/PLAY.md`).

### Hors sélection (à rediscuter)
- Mode Jeu (interrupteur sans effet aujourd'hui), profils, double appui du remappeur, statistiques d'usage,
  export / import de la configuration

## Conventions

- Tout élément focusable passe par `FocusSurface` (effet de focus choisi dans Apparence) pour rester cohérent.
- Couleurs : `LumenColors` (thème actif) ; cartes de l'accueil avec `LumenColors.surface(alpha)` et
  `LumenColors.surfaceBorder` pour suivre le style de surfaces. Pas de couleur de thème en dur dans un écran.
- Commentaires et docs en français, termes techniques en anglais (focus, passthrough, keystore…). Textes de l'UI
  uniquement dans `strings.xml` (8 langues), avec `start` / `end` plutôt que `left` / `right` (arabe en RTL).
- Accessibilité : chaque tuile ou bouton sans texte visible a une `contentDescription` lisible par TalkBack
  (`AccessibilityAndLanguagesTest` le vérifie sur chaque écran et fenêtre).
- Tout réglage Android sensible (accessibilité, notifications) passe d'abord par `vm.askAccessibility()` /
  `vm.askNotificationAccess()` : jamais d'`Intent` direct vers ces réglages (règle Google Play).
- Aucun logo de marque embarqué dans l'app ni dessiné dans le code : par défaut initiales + couleur ; l'utilisateur
  peut mettre sa propre image sur une tuile.
- Garder les écrans lisibles à 3 m : corps ≥ 9 sp (18 px), titres ≥ 24 sp.

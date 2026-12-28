# Publier Lumen TV sur Google Play

Guide pas à pas pour la v1.0 (versionCode 13). Tout ce qui peut être préparé l'est dans le dépôt ; ce qui reste à
faire dans la Play Console est marqué **À faire**. Vérifié en décembre 2026 : relire les pages d'aide Google citées
si une étape ne correspond plus.

## 0. Ce que la CI fournit à chaque version

Release GitHub `vX.Y.Z-buildN` :

- `lumen-tv-vX.Y.Z.aab` : le bundle à envoyer sur Play (les apps TV doivent être envoyées en AAB) ;
- `lumen-tv-vX.Y.Z.apk` : le même code, à installer avec `adb` pour tester ;
- `fiche-play-vX.Y.Z.zip` : la fiche au format fastlane, `metadata/android/<langue>/` avec `title.txt` (≤ 30),
  `short_description.txt` (≤ 80), `full_description.txt` (≤ 4000), `changelogs/13.txt`, et
  `images/tvScreenshots/` (6 captures 1920×1080 par langue, faites par `StoreScreenshotsTest`). Les images communes
  sont dans `metadata/android/en-US/images/` : `icon.png` (512×512), `featureGraphic.png` (1024×500),
  `tvBanner.png` (1280×720).

Textes et images se régénèrent avec les scripts de `docs/play/` (voir § 9).

## 1. Créer l'app — **À faire**

Play Console → Créer une application : nom « Lumen TV », langue par défaut English (United States), Application,
Gratuite. Cocher les déclarations (règlement, lois d'exportation des États-Unis).

## 2. Signature et premier envoi — **À faire**

- Tests → Tests internes → Créer une release → accepter **Play App Signing** (Google garde la clé de l'app).
- La clé `lumentv` (SHA-1 `C5:59:59:01:2E:6C:92:72:54:F7:0F:43:B0:B4:8C:BB:BE:DA:CC:A9`) devient la **clé
  d'importation** : c'est elle qui signe l'AAB de la CI. Ne jamais la perdre ni la mettre dans le dépôt.
- Envoyer `lumen-tv-v1.0.0.aab`, notes de version : contenu de `changelogs/13.txt`.
- Ajouter son propre compte Google comme testeur, installer depuis le lien de test sur la AG9.
- Compte créé avant novembre 2023 : la règle « 12 testeurs pendant 14 jours » ne devrait pas s'appliquer. Si la
  Play Console la demande quand même (compte réinstauré), il faudra passer par un test fermé avant la production.

## 3. Fiche Play principale — **À faire**

Présence sur le Store → Fiche principale : copier les textes du zip (une traduction par langue : Ajouter des
traductions → les 7 autres langues), puis :

| Élément | Fichier |
|---|---|
| Icône 512×512 | `en-US/images/icon.png` |
| Image de présentation 1024×500 | `en-US/images/featureGraphic.png` |
| Captures Android TV (1920×1080) | `<langue>/images/tvScreenshots/*.png` |
| Bannière Android TV 1280×720 | `en-US/images/tvBanner.png` |

Si la Play Console exige aussi des captures de téléphone pour enregistrer la fiche, y mettre deux captures TV
(16:9 est accepté). Catégorie : Outils (ou Personnalisation). Coordonnées : l'adresse e-mail du compte développeur
(elle est publique sur la fiche).

## 4. Contenu de l'application — **À faire**

- **Règles de confidentialité** : `https://github.com/Momo-ELb/lumen-tv/blob/main/PRIVACY.md` (FR + EN). La même
  adresse est dans l'app (Réglages rapides → À propos et confidentialité, QR code).
- **Annonces** : non.
- **Accès à l'application** : toutes les fonctions sont accessibles sans identifiants. Ajouter en remarque : Home
  Assistant, Immich, WebDAV, Pexels et le contrôle IP Sony utilisent les accès de l'utilisateur ; sans eux, ces
  écrans expliquent quoi saisir.
- **Classification du contenu** (IARC) : catégorie « Utilitaire, productivité, communication ou autre », aucune
  violence, aucun contenu sexuel, pas d'achats, pas de partage de position. Les flux RSS sont choisis par
  l'utilisateur. Résultat attendu : Tout public / PEGI 3.
- **Public cible** : 18 ans et plus (le mode enfants est un outil parental, l'app ne s'adresse pas aux enfants).
  Cela évite le programme Familles.
- **App d'actualités** : non (le widget Actualités lit des flux choisis par l'utilisateur).
- **Sécurité des données** : voir § 5.
- **Déclarations d'autorisations** : voir § 6.

## 5. Sécurité des données (réponses proposées)

Pour Google, « collecter » veut dire envoyer hors de l'appareil. Seul Crashlytics envoie des données au
développeur.

- L'app collecte ou partage des données : **Oui**.
- Chiffrées en transit : **Oui** (HTTPS).
- Les utilisateurs peuvent demander la suppression : sans objet (pas de compte) ; répondre selon le formulaire,
  en indiquant que les données de plantage sont gardées 90 jours puis effacées.
- Types déclarés, tous **collectés, non partagés, facultatifs** (interrupteur dans À propos), finalité
  **Analyse / Performances** :
  - Infos et performances de l'app → **Journaux de plantage**, **Diagnostics** ;
  - Appareil ou autres identifiants → **Identifiant d'installation Crashlytics**.
- Non déclarés, parce qu'envoyés par l'utilisateur à un service qu'il choisit, et jamais au développeur : ville de
  la météo (Open-Meteo), recherche Pexels, adresses ICS / RSS, Home Assistant, Immich, WebDAV, WLED, Hyperion,
  webhooks, contrôle IP de la TV. Les photos du téléphone restent sur la TV. Si un relecteur Google demande de les
  déclarer, ajouter « Activité dans l'app → Historique des recherches » (recherche Pexels) et « Position
  approximative » (ville de la météo), non partagés, facultatifs, finalité Fonctionnement de l'app.

## 6. Autorisations sensibles — **À faire**

### Service d'accessibilité (déclaration obligatoire, avec vidéo)

Lumen TV n'est **pas** un outil d'accessibilité (`isAccessibilityTool` reste à `false`) : la Play Console demande une
déclaration et une vidéo. Dans l'app, la fenêtre « Touches de la télécommande : service d'accessibilité » (ui/
overlays/DisclosureDialog) s'affiche avant le réglage Android : pourquoi, ce que le service voit, ce qui est gardé,
comment l'arrêter, boutons « Accepter et ouvrir les réglages » / « Refuser ».

Texte proposé pour le formulaire (EN) :

> Lumen TV is a home screen (launcher) for Android TV. Its optional "Lumen TV – keys" accessibility service uses
> `flagRequestFilterKeyEvents` only to receive remote control button presses before other apps, so that the user's
> own button settings apply everywhere: Home button → Lumen TV (Sony TVs don't let users choose a launcher),
> shortcuts to an HDMI input or an app, and the lock of the parental kids timer, which brings the user back to
> Lumen TV when time is up. The service reads only key codes and press duration. It does not read window content,
> text or other apps' data (`canRetrieveWindowContent` is false, accessibility events are ignored), stores only the
> user's button settings on the TV, and sends nothing off the device. Before opening the Android accessibility settings, the app shows a prominent
> disclosure explaining this and asks for consent; the user can refuse and every other feature keeps working.

Vidéo (30 à 60 s, YouTube non répertoriée, filmée sur la AG9) :

1. Accueil de Lumen TV → Réglages rapides → Touches de la télécommande.
2. « Activer le service » → la fenêtre d'explication s'affiche : la laisser lisible 5 s.
3. « Accepter et ouvrir les réglages » → Paramètres Android → Accessibilité → Lumen TV – touches → activer.
4. Retour dans Lumen → « Bouton Home → Lumen TV » → ouvrir une autre app → appuyer sur Home : Lumen revient.
5. (Optionnel) Minuteur enfant terminé → Home ramène sur « C'est fini ! ».

### Accès aux notifications

Pas de déclaration Play pour `NotificationListenerService`, mais la même fenêtre d'explication s'affiche avant le
réglage Android (lecture en cours).

### Photos (`READ_MEDIA_IMAGES`)

La règle « autorisations photo et vidéo » demande une déclaration : l'onglet « Sur la TV » de Décoration, l'image de
tuile depuis une clé USB et l'album tournant lisent les images de la TV de façon répétée, et beaucoup de TV n'ont pas
le sélecteur de photos d'Android. Si Google refuse, retirer `READ_MEDIA_IMAGES` (Android 13+ seulement : la AG9 en
Android 9 / 10 utilise `READ_EXTERNAL_STORAGE`) et garder l'envoi depuis le téléphone.

### Alarmes exactes (`SCHEDULE_EXACT_ALARM`)

Accordée par l'utilisateur (Android 12+), utilisée seulement pour la fin du minuteur enfant ; sans elle, Lumen prend
une alarme non exacte. Si la Play Console pose la question : fonction de minuteur choisie par l'utilisateur.

## 7. Android TV et publication — **À faire**

- Configuration → Paramètres avancés → Facteurs de forme → **Android TV** → activer (il faut au moins une capture
  TV et la bannière). Google vérifie la navigation à la télécommande, la bannière 320×180 (elle contient le nom de
  l'app : `res/drawable-xhdpi/banner.png`) et `android.software.leanback` non obligatoire / `touchscreen` non requis.
- Production → Pays : choisir (au moins Belgique, France, Pays-Bas). Créer la release à partir de la version testée
  en interne, puis **Envoyer pour examen**. Compter quelques jours (plus long à cause de l'accessibilité).

## 8. Points ouverts

- **Pexels** : l'API autorise une app dont la fonction principale n'est pas les fonds d'écran (c'est le cas d'un
  launcher), avec crédit du photographe et lien vers Pexels (faits). La création de nouvelles clés API Pexels est
  suspendue fin 2026 : l'onglet Pexels ne marche qu'avec une clé déjà obtenue ; le catalogue de 10 photos marche
  sans clé.
- **Android 17 / API 37** : quand `targetSdk` passera à 37, déclarer l'accès au réseau local (serveur du téléphone,
  Home Assistant, WLED, Hyperion, contrôle IP).

## 9. Régénérer textes et images

- Textes : `python3 docs/play/gen_listing.py .` (lit les noms d'écrans dans `strings.xml`, vérifie les longueurs).
- Icône, image de présentation, bannières : `python3 docs/play/store_graphics.py app/src/main/res/font
  fastlane/metadata/android/en-US/images app/src/main/res/drawable-xhdpi/banner.png` (cairocffi + Pillow).
- Captures : `./gradlew testDebugUnitTest --tests '*StoreScreenshotsTest'` → `app/build/store/<langue>/`.

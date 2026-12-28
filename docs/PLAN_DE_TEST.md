# Plan de test — Lumen TV v0.3.2

Plan destiné à **Claude Code dans Android Studio** (terminal du projet), avec Mohamed pour les gestes qui demandent
la vraie télécommande. Objectif : passer de « jamais compilé » à « APK validé sur la Sony AG9 ».

## 0. Règles pour Claude Code

1. Suivre les phases **dans l'ordre** (A → B → C). Ne pas passer à la phase suivante tant que la précédente a des
   échecs bloquants.
2. Consigner chaque résultat dans `docs/RESULTATS_TESTS.md` (créer le fichier à partir de la grille du §6) :
   ✅ réussi · ❌ échec (+ symptôme, logcat utile) · ⏭️ non testable ici (+ raison).
3. Pour chaque échec : reproduire, corriger, recompiler, retester. Si la cause est une logique pure (sérialisation,
   règles), ajouter un test unitaire dans `app/src/test/…` qui l'aurait détectée.
4. Rester dans le périmètre : corriger, ne pas ajouter de fonctions. Les idées vont dans la feuille de route
   de `CLAUDE.md`.
5. Un commit par correction ou petit lot (message en français), sur la branche `lumen-tv`.
6. À la fin : augmenter `versionCode`/`versionName` (0.3.3), mettre à jour la feuille de route, push.
   Le workflow publie l'APK en release `tv-v0.3.3-buildN` (si la facturation GitHub Actions est réglée).
7. Ce qu'il faut demander à Mohamed : tout ce qui touche la vraie TV (HDMI, consoles, télécommande physique,
   téléphone réel), et l'autorisation avant toute commande `adb` qui modifie la TV (désactiver une app, changer un
   réglage système).

Filtre logcat utile pendant tous les tests :

```bash
adb logcat -s AndroidRuntime:E InputsRepository:* PhotoUploadServer:* LumenUpload:* AccessibilityManager:*
adb logcat -b crash          # doit rester vide
```

---

## 1. Préparation

| Élément | Attendu |
|---|---|
| Android Studio | Version qui prend en charge AGP 9.5, JDK 17 ou plus |
| SDK | Android 37 (compile), Build-Tools 36, Platform-Tools (adb) |
| Émulateur TV « proche AG9 » | AVD *Television 1080p*, image **Android TV API 28** (x86, PC Intel/AMD). Sur Mac Apple Silicon : image **Android TV API 30 ou 31 arm64** |
| Émulateur TV récent | AVD *Television 1080p*, **Google TV API 34** (vérifie targetSdk 34, permissions récentes) |
| Vraie TV | Sony AG9 : Paramètres → Préférences de l'appareil → À propos → 7× sur « Build » → Options pour les développeurs → Débogage USB / réseau |

```bash
adb devices                                   # émulateur visible
adb connect <ip-de-la-tv>:5555                # vraie TV (accepter la clé sur l'écran de la TV)
```

---

## 2. Phase A — Compilation et tests automatiques

| ID | Commande | Attendu |
|---|---|---|
| A1 | `./gradlew :app:assembleDebug` | BUILD SUCCESSFUL. Le projet n'a **jamais** été compilé : corriger toutes les erreurs (voir §5, risques connus) |
| A2 | `./gradlew :app:testDebugUnitTest` | Tous les tests passent : unitaires (`ModelsTest`, `HomeLayoutTest`, `KeyNamesTest`, `PhotoUploadServerTest`), spécifications (`KidsModePinSpec`, `HomeLayoutSpec`), intégration (`SettingsRepositoryIntegrationTest`), langues (`TranslationsSpecTest`) |
| A2b | `./gradlew connectedDebugAndroidTest` (émulateur TV allumé) | `HomeEndToEndTest` passe |
| A3 | `./gradlew :app:lintDebug` | Aucune erreur (les warnings sont notés, pas forcément corrigés) |
| A4 | `apksigner verify --print-certs app/build/outputs/apk/debug/app-debug.apk` (clé fournie dans `local.properties`) | Signataire « CN=Lumen TV », SHA-1 `C5:59:59:01:2E:6C:92:72:54:F7:0F:43:B0:B4:8C:BB:BE:DA:CC:A9` |
| A5 | `aapt2 dump badging app/build/outputs/apk/debug/app-debug.apk \| grep -E "package\|leanback\|sdkVersion\|locales"` | `be.lumen.tv`, versionName 0.4.0, `android.software.leanback` requis, minSdk 26, langues en / fr / nl |
| A6 | Vérifier les 10 URL de `app/src/main/assets/wallpapers.json` (`curl -sI <url> \| head -1`) | `HTTP/2 200` partout. Sinon remplacer l'ID Pexels par une photo équivalente (nature/animal, paysage 16:9) |

---

## 3. Phase B — Émulateur Android TV

L'émulateur n'a pas d'entrées HDMI : Lumen TV affiche **4 ports fictifs (mode démo)**. C'est voulu.

```bash
adb install -r app/build/outputs/apk/debug/app-debug.apk
adb shell am start -n be.lumen.tv/.MainActivity
adb exec-out screencap -p > /tmp/ecran.png    # capture pour vérifier l'affichage
```

Touches : `adb shell input keyevent KEYCODE_DPAD_RIGHT` (UP/DOWN/LEFT/RIGHT/CENTER/BACK),
appui long : `adb shell input keyevent --longpress KEYCODE_DPAD_CENTER`.
Pour le remappeur (B13), utiliser les **événements matériels** de l'émulateur, qui passent par le même chemin
qu'une vraie télécommande : `adb emu event send EV_KEY:KEY_HOMEPAGE:1 EV_KEY:KEY_HOMEPAGE:0`
(liste des noms : `adb emu event codes EV_KEY`).

### B1 — Accueil
| ID | Étapes | Attendu |
|---|---|---|
| B1.1 | Lancer l'app | Horloge HH:mm, date en français, 4 tuiles HDMI 1–4 (« Non assignée », gris), tuile « Assigner une entrée », rangée Apps, barre d'aide. Focus sur HDMI 1 (bord blanc + zoom) |
| B1.2 | Naviguer avec les flèches dans les deux rangées | Le focus se déplace sans sauter, zoom et halo visibles, jamais perdu (pas d'écran sans focus) |
| B1.3 | OK sur une tuile HDMI, puis touches `KEYCODE_1` à `KEYCODE_4` | Toast « Mode démo : aucune entrée HDMI réelle détectée », pas de crash |
| B1.4 | Attendre ~10 s (réseau actif) | La date est suivie de « · X °C à Bruxelles · … » (Open-Meteo) |
| B1.5 | Retour sur l'accueil | Ne fait rien (c'est un launcher) |

### B2 — Assigner une entrée
| ID | Étapes | Attendu |
|---|---|---|
| B2.1 | Appui long sur HDMI 3 | Écran « Assigner une entrée », HDMI 3 sélectionné |
| B2.2 | Choisir SW2, nom « Switch 2 du salon », Enregistrer | Retour accueil : tuile HDMI 3 rouge (#E60012), « SW2 », nom affiché |
| B2.3 | `adb shell am force-stop be.lumen.tv` puis relancer | L'assignation est conservée (DataStore) |
| B2.4 | Assigner PS5 à HDMI 1, XSX à HDMI 2 ; puis « Retirer » sur HDMI 2 | Couleurs correctes ; HDMI 2 redevient « Non assignée » |
| B2.5 | Champ « Nom affiché » | Le clavier de la TV s'ouvre, la saisie fonctionne, Retour ferme le clavier puis l'écran |
| B2.6 | HDMI 3 → « Mon image… » → onglet « Depuis mon téléphone » ; `adb logcat -s LumenUpload` pour le jeton, `adb forward tcp:8765 tcp:8765`, puis `curl -X POST --data-binary @console-16-9.jpg "http://localhost:8765/upload?t=JETON"` | Le sélecteur se ferme, l'aperçu montre l'image plein cadre avec le badge « HDMI 3 · état » ; Enregistrer → même rendu sur l'accueil, miniature dans la liste des entrées |
| B2.7 | « Mon image… » → « Sur la TV / USB » (image poussée comme en B5) | L'image est copiée et appliquée ; elle reste affichée même si l'original est supprimé de la TV |
| B2.8 | « Initiales » puis Enregistrer ; attendre 10 min puis assigner une autre entrée | Retour aux initiales + couleur ; l'ancienne image est supprimée de `files/tile_images` (`adb shell run-as be.lumen.tv ls files/tile_images`) |
| B2.9 | Image non 16:9 (carrée, portrait) | Recadrée au centre, sans déformation ; badge lisible |

### B3 — Apps, Dock, rangées et dossiers (v0.4)
| ID | Étapes | Attendu |
|---|---|---|
| B3.1 | Premier lancement après une v0.3 avec favoris | Les anciens favoris sont dans le Dock ; rangées Sources et Widgets présentes |
| B3.2 | OK sur une app du Dock | L'app s'ouvre ; au retour, le widget « Dernière app » l'affiche |
| B3.3 | Appui long sur une app → menu | Ouvrir, Dock, rangée, dossier, déplacer, renommer, apparence, masquer, verrouiller, infos, désinstaller, fermer ; focus enfermé ; Retour depuis une sous-page revient au menu |
| B3.4 | « + » du Dock → cocher 3 apps → Terminé | Elles apparaissent dans le Dock, dans l'ordre de sélection ; « Déplacer » les réordonne |
| B3.4b | Modifier l'accueil → Rangée d'apps → choisir des apps → disposition Projecteur, Grille, Vedette | La rangée change de forme ; « Grande tuile » double une tuile en mode En ligne |
| B3.4c | Appui long sur une rangée dans Modifier l'accueil → Haut / Bas → OK | La rangée change de place sur l'accueil |
| B3.4d | Menu d'app → Mettre dans un dossier → Nouveau dossier → nommer | Le dossier prend la place de l'app ; OK l'ouvre ; Dissoudre remet les apps |
| B3.4e | Menu d'app → Image, forme et couleur → image du téléphone, Squircle, nom jaune → Enregistrer | La tuile change partout (Dock, rangées, Toutes les apps) |
| B3.4f | Menu d'app → Verrouiller par code (code créé si besoin) → OK sur l'app | Le code est demandé ; même chose pour une entrée HDMI verrouillée dans Assigner |
| B3.4g | Menu d'app → Masquer | L'app disparaît de l'accueil et de « Toutes » ; elle est dans « Apps masquées » ; Afficher à nouveau la remet |
| B3.4h | Toutes les apps → catégories auto, Nouvelle catégorie → choisir les apps | Comptes justes ; la catégorie perso garde ses apps après redémarrage |
| B3.4i | Modifier l'accueil → Taille du contenu Très grand | Toute l'interface grossit ; rien ne déborde à l'écran |
| B3.4j | TV en néerlandais puis en anglais | Accueil, Dock, menus et Modifier l'accueil changent de langue |
| B3.5 | Réglages rapides → « Afficher aussi les apps non TV » ON/OFF | Les apps sans bannière TV apparaissent / disparaissent |
| B3.6 | Réglages rapides → « Bannières des apps » OFF | Tuiles sobres icône + nom |

### B4 — Décoration : catalogue et options
| ID | Étapes | Attendu |
|---|---|---|
| B4.1 | Décoration → Sélection | 10 vignettes chargées, la sélection porte un bord blanc et « · choisie » |
| B4.2 | Choisir 3 fonds différents, revenir à l'accueil | Le fond change, assombri ; tuiles lisibles |
| B4.3 | Assombrir − / + | Valeur 0–90 % par pas de 5, aperçu et accueil suivent |
| B4.4 | Flou léger ON (API 31+ : flou visible ; API 28 : sans effet, mention « à partir d'Android 12 ») | Pas de crash |
| B4.5 | Rotation « À chaque allumage », force-stop, relancer (×2) | Le fond passe au suivant du catalogue à chaque lancement |
| B4.6 | Onglet « Aucun fond » | Fond noir pur |
| B4.7 | Hors réseau (`adb shell svc wifi disable; adb shell svc data disable`) puis relancer | Vignettes vides ou en cache, météo absente, **aucun crash**. Réactiver ensuite |

### B5 — Décoration : images de la TV
```bash
adb push test-paysage.jpg /sdcard/Pictures/
# API 28 :
adb shell am broadcast -a android.intent.action.MEDIA_SCANNER_SCAN_FILE -d file:///sdcard/Pictures/test-paysage.jpg
# API 30+ :
adb shell content call --method scan_volume --uri content://media --arg external_primary
```
| ID | Étapes | Attendu |
|---|---|---|
| B5.1 | Onglet « Sur la TV / USB » | Demande d'autorisation ; refuser → message + bouton ; accepter → grille d'images |
| B5.2 | Choisir l'image | Devient le fond, conservée après force-stop |

### B6 — Décoration : depuis le téléphone
```bash
adb logcat -s LumenUpload          # affiche « Serveur d'envoi prêt : http://10.0.2.15:8765/?t=JETON »
adb forward tcp:8765 tcp:8765      # l'ordinateur joue le rôle du téléphone
```
| ID | Étapes | Attendu |
|---|---|---|
| B6.1 | Ouvrir l'onglet « Depuis mon téléphone » | QR code + 3 étapes + URL ; log `LumenUpload` avec le jeton |
| B6.2 | Navigateur de l'ordinateur : `http://localhost:8765/?t=JETON` | Page sombre « Envoyer des photos à la TV » |
| B6.3 | Choisir 3 photos (dont une grande > 4000 px) | Progression par photo, « Envoyée » ; sur la TV « 3 photos reçues », grille mise à jour, la 1re devient le fond |
| B6.4 | `curl -s -o /dev/null -w "%{http_code}" -X POST --data-binary @photo.jpg "http://localhost:8765/upload?t=JETON"` | `200` |
| B6.5 | Même commande avec `t=mauvais` | `403` |
| B6.6 | Envoyer un fichier texte | `400`, rien n'apparaît sur la TV |
| B6.7 | Appui long sur une photo reçue | Supprimée ; si c'était le fond actif → retour au fond par défaut |
| B6.8 | Quitter l'onglet (ou Home système), relancer le `curl` | Connexion refusée : le serveur est arrêté |
| B6.9 | Revenir sur l'onglet | Nouveau jeton (l'ancien renvoie 403) |

### B7 — Code parental (mode enfants)
Chiffres : `adb shell input keyevent KEYCODE_1 KEYCODE_2 KEYCODE_3 KEYCODE_4`
| ID | Étapes | Attendu |
|---|---|---|
| B7.1 | Réglages rapides → Mode enfants ON | « Choisis un code à 4 chiffres » ; taper 1234 puis 1235 → « Les deux codes ne correspondent pas » ; 1234 + 1234 → mode actif |
| B7.2 | Accueil | Seuls les favoris ; entrées « masquées en mode enfants » invisibles ; pas de tuile « Assigner », pas de « Toutes les apps » ; aide « Mode enfants » |
| B7.3 | Ouvrir Réglages / Décoration | Code demandé ; 0000 → « Code incorrect » ; 1234 → accès |
| B7.4 | Pavé à l'écran (flèches + OK), touche ← et ✕ | Fonctionnent ; le focus ne sort pas de la fenêtre ; Retour ferme |
| B7.5 | Mode enfants OFF | Code demandé, puis tout réapparaît |
| B7.6 | Modifier puis supprimer le code | Ancien code demandé ; après suppression, plus de code demandé |

### B8 — Réglages rapides et météo
| ID | Étapes | Attendu |
|---|---|---|
| B8.1 | Chaque raccourci (Wi-Fi, Bluetooth, Son, Affichage, Écran de veille, Tous les paramètres) | Ouvre l'écran système (ou ne fait rien sans crash s'il n'existe pas sur l'image) |
| B8.2 | Ville météo « Liège » → Appliquer | « X °C à Liège » sous peu, puis sur l'accueil |
| B8.3 | Ville « Zzzzqqq » | « Météo indisponible… », accueil sans météo, pas de crash |

### B9 — Protection OLED et écran de veille
| ID | Étapes | Attendu |
|---|---|---|
| B9.1 | Ne rien toucher 2 min 10 s sur l'accueil | Voile sombre ; contenu décalé de quelques px chaque minute |
| B9.2 | Une touche | Voile retiré immédiatement |
| B9.3 | Protection OLED OFF | Plus de voile après 2 min |
| B9.4 | `adb shell settings put secure screensaver_components be.lumen.tv/.dream.LumenDreamService` puis `adb shell am start -n com.android.systemui/.Somnambulator` (ou attendre le délai système) | Fond choisi très sombre + horloge en bas à gauche ; bouge légèrement chaque minute ; une touche sort |

### B10 — Navigation générale
| ID | Étapes | Attendu |
|---|---|---|
| B10.1 | Retour depuis chaque écran | Retour à l'accueil ; un menu/pavé ouvert se ferme d'abord |
| B10.2 | Lumen TV comme launcher : `adb shell cmd package set-home-activity be.lumen.tv/.MainActivity` (émulateur uniquement), puis Home | Lumen TV s'ouvre à l'accueil, même depuis un sous-écran (onNewIntent) |
| B10.3 | Rotation / changement de configuration (`adb shell wm size 1280x720`, puis `wm size reset`) | Pas de crash, l'état est gardé |

### B11 — Remappeur de touches
⚠️ Un `am force-stop be.lumen.tv` **désactive** le service d'accessibilité (comportement d'Android, pas un bug) :
après tout force-stop, réactiver le service avec les deux commandes ci-dessous.

Activer le service :
```bash
adb shell settings put secure enabled_accessibility_services be.lumen.tv/.remap.KeyRemapService
adb shell settings put secure accessibility_enabled 1
```
| ID | Étapes | Attendu |
|---|---|---|
| B11.1 | Réglages rapides → Touches de la télécommande | « Remappage actif » (pas la carte « service désactivé ») |
| B11.2 | Service désactivé (`settings delete secure enabled_accessibility_services`) puis rouvrir l'écran | Carte « Service d'accessibilité désactivé » + bouton ; « Ajouter une touche » → toast explicatif. Réactiver ensuite |
| B11.3 | « Bouton Home → Lumen TV » → Appliquer ; ouvrir une autre app ; `adb emu event send EV_KEY:KEY_HOMEPAGE:1 EV_KEY:KEY_HOMEPAGE:0` | Lumen TV s'ouvre sur l'accueil (et non le launcher système) |
| B11.4 | « Ajouter une touche » → fenêtre d'apprentissage → `adb emu event send EV_KEY:KEY_RED:1 EV_KEY:KEY_RED:0` | « Bouton rouge » ajouté et sélectionné, toast « choisis maintenant son action » |
| B11.5 | Pendant l'apprentissage, flèche / OK | Message « Les flèches et OK servent à naviguer… », l'apprentissage continue ; Retour annule ; 15 s sans touche → fermeture |
| B11.6 | Bouton rouge : court = HDMI 1, long = Réglages rapides. Appui court (envoi down/up), puis appui long (`…KEY_RED:1`, attendre 1 s, `…KEY_RED:0`) | Court : bascule HDMI 1 (toast démo) ; long : Réglages rapides, sans exécuter l'action courte |
| B11.7 | Court = « Ouvrir une app… » → choisir une app | L'app s'ouvre avec la touche ; libellé « Court : Ouvrir … » dans la liste |
| B11.8 | Home : court = comportement normal, long = Décoration. Appui court sur Home | Launcher système (pas de boucle : un seul passage dans logcat, pas de gel) |
| B11.9 | Choix « Ne rien faire » | Absent pour Home, présent pour les autres touches ; la touche n'a plus d'effet |
| B11.10 | « Remappage actif » OFF | Toutes les touches retrouvent leur comportement normal ; ON → remappage revenu |
| B11.11 | Mode enfants ON + touche « Ouvrir une app » hors favoris / « Paramètres Android TV » | Toast « Bloqué en mode enfants » |
| B11.12 | « Supprimer la touche » | La touche retrouve son comportement d'origine |
| B11.13 | Fermer Lumen TV normalement (Home système, autre app), attendre 1 min, presser une touche remappée | Le service tourne toujours et exécute l'action ; pas de crash (logcat) |
| B11.14 | Mettre à jour l'APK (`adb install -r` d'une nouvelle build) | Le service reste activé après la mise à jour, les touches remappées fonctionnent |

### B12 — Contenus des apps, recherche, téléphone, partage (v0.5)
Préparer : installer une app qui publie dans le TvProvider (ex. l'exemple Google « Leanback showcase » ou YouTube
connecté) et y lancer une vidéo quelques secondes.

| ID | Étapes | Attendu |
|---|---|---|
| B12.1 | Accueil, rangée Reprendre, sans permission | Carte « Afficher ce que tes apps proposent » + bouton Autoriser + commande ADB |
| B12.2 | Autoriser (fenêtre Android) ou `adb shell pm grant be.lumen.tv android.permission.READ_TV_LISTINGS`, revenir sur Lumen | Cartes de Reprendre (image, titre, S·É, barre d'avancement) ; OK ouvre le programme dans son app |
| B12.3 | Modifier l'accueil → « Rangée d'une app » | Liste des chaînes publiées ; en choisir une → rangée « App · Chaîne » sur l'accueil |
| B12.4 | Mode enfants ON | Pas de carte d'une app hors accueil enfants ; app verrouillée → code demandé |
| B12.5 | Lecture en cours : `adb shell cmd notification allow_listener be.lumen.tv/be.lumen.tv.media.LumenNotificationListener`, lancer de la musique (YouTube Music, Spotify) puis Home | Mini-lecteur sous la capsule : titre, artiste, pochette ; pause / suivant / précédent agissent ; OK sur la pochette ouvre l'app |
| B12.6 | Réglages rapides → Lecture en cours | Ouvre le réglage Android, ou toast avec la commande ADB si la TV ne l'a pas |
| B12.7 | Loupe de l'accueil (ou touche Recherche), taper « net » au clavier de la TV | Apps, entrées, réglages de Lumen et contenus trouvés ; OK ouvre chaque résultat |
| B12.8 | Recherche : scanner le QR, taper sur le téléphone | Le texte s'écrit sur la TV lettre par lettre |
| B12.9 | Depuis mon téléphone : onglet Note, 3 h, « Afficher sur la TV » | Toast sur la TV, note jaune sur l'accueil ; appui long dessus = effacée ; après l'expiration elle disparaît seule |
| B12.10 | Onglet Accueil : monter une app du Dock, nouvelle rangée avec 2 apps, « Proposer à la TV » | Fenêtre de validation sur la TV ; Accepter → Dock et rangée changés, le téléphone affiche « Accepté » ; Refuser → rien ne change, « Refusé » |
| B12.11 | Onglet Photos : envoyer une vidéo MP4 (< 300 Mo) | Reçue dans « Reçus » avec le symbole lecture ; OK = lecture plein écran (OK pause, ← → 10 s, Retour) ; appui long = supprimée |
| B12.12 | Depuis une app de la TV (explorateur de fichiers), partager une image puis une vidéo → « Utiliser dans Lumen TV » | Fenêtre de choix : fond d'écran / image d'une tuile / garder ; vidéo : lire / garder |

### B13 — Apparence (v0.6)
| ID | Étapes | Attendu |
|---|---|---|
| B13.1 | Réglages rapides → Apparence → chaque thème | Surfaces et halo changent tout de suite, sans redémarrer |
| B13.2 | « Couleurs du fond », puis changer de fond dans Décoration | L'accent suit le nouveau fond |
| B13.3 | Effets de focus Halo / Bord / Zoom / Sobre, naviguer sur l'accueil | Effet visible et identique sur tuiles, boutons et Dock |
| B13.4 | Chaque police | Tout le texte de l'interface change ; lisible à 3 m |
| B13.5 | Surfaces Verre sur un émulateur Android 12+ puis sur Android 9 | Flou du fond sur 12+, translucide sans flou sur 9 |
| B13.6 | Styles d'icônes (Bannières d'apps désactivées) | Plaque, Contour, Néon sur les tuiles et le Dock |
| B13.7 | Installer un pack d'icônes (APK de launcher classique) et le choisir | Les icônes des apps couvertes par le pack changent |
| B13.8 | Scénarios Zen, Cinéma, Mosaïque, Bureau puis Par défaut | Présentation changée ; aucune rangée ni app perdue au retour |
| B13.9 | Enregistrer un look, changer de thème, réappliquer le look ; appui long → renommer, supprimer | Le look revient à l'identique |

### B14 — Fonds et écran de veille (v0.7)

| ID | Étapes | Attendu |
|---|---|---|
| B14.1 | Décoration → Pexels sans clé | Carte « Clé API Pexels » ; « Saisir la clé » ouvre la saisie avec QR |
| B14.2 | Saisir la clé (clavier de la TV, puis depuis le téléphone : QR → onglet Taper → coller) | La clé reçue s'écrit dans le champ ; Enregistrer → la sélection du moment s'affiche, quota restant en bas |
| B14.3 | Thèmes, pastilles de couleur, Modifier la recherche, Afficher plus | Résultats changés ; nom du photographe sur chaque vignette ; « Photos et vidéos fournies par Pexels » visible |
| B14.4 | OK sur une photo, puis Vidéos → OK sur une vidéo | La photo devient le fond ; la vidéo est téléchargée (avancement en %), puis tourne muette en boucle sur l'accueil |
| B14.5 | Clé fausse | Message « Pexels refuse la clé » + Réessayer |
| B14.6 | Depuis mon téléphone : envoyer une vidéo, puis dans Décoration → Depuis mon téléphone → Vidéos reçues → OK | Fond animé muet ; appui long = supprimée (le fond revient au défaut) |
| B14.7 | Album : Mon téléphone (≥ 2 photos), 1 min, Aléatoire, « Utiliser l'album comme fond » | Les photos défilent en fondu toutes les minutes, jamais deux fois la même d'affilée |
| B14.8 | Album : Dossier de la TV (clé USB avec photos) | Liste des dossiers avec leur nombre de photos ; choisir un dossier → album |
| B14.9 | Album : Immich (adresse + clé d'API) → Afficher mes albums → choisir | Photos de l'album (vidéos ignorées) ; clé fausse → « Le serveur refuse les identifiants » |
| B14.10 | Album : WebDAV (Nextcloud ou NAS) → Parcourir → sous-dossier → Utiliser ce dossier | Photos du dossier ; Dossier parent remonte ; mauvais mot de passe → message d'erreur |
| B14.11 | Encadrement : Chêne, passe-partout 8 %, Crème, Plaque, Sur le fond | Cadre et passe-partout autour de la photo, plaque « titre · auteur » dessous (catalogue, Pexels) |
| B14.12 | Veille : Aperçu, puis n'importe quelle touche | Veille plein écran (horloge, météo animée selon le temps réel) ; la touche la ferme sans ouvrir de tuile |
| B14.13 | Veille auto 5 min, ne plus toucher la télécommande sur l'accueil | La veille de Lumen démarre après 5 min |
| B14.14 | Horloge au repos + Protection OLED, attendre 2 min | Grande horloge sur l'accueil atténué, avec pixel shift |
| B14.15 | Paramètres Android → Écran de veille → Lumen TV, puis « Démarrer maintenant » | Même veille que dans Lumen (source, cadre, horloge, météo) |

### B15 — Widgets (v0.8)

| ID | Étapes | Attendu |
|---|---|---|
| B15.1 | Modifier l'accueil → rangée Widgets → cocher les 7 nouveaux widgets | Cartes Météo 3 villes, Agenda, Actualités, Marchés, Réseau, Note, Wi-Fi invités sur l'accueil |
| B15.2 | Réglages des widgets → Ville 1 à 3 (Bruxelles, Istanbul, Tétouan) | Température et temps de chaque ville ; OK sur la carte = détail |
| B15.3 | Ajouter un agenda : adresse secrète iCal de Google Agenda, tapée depuis le téléphone | Prochains événements (aujourd'hui, demain, jour de la semaine) ; détail sur 7 jours ; événement répété et événement d'une journée corrects |
| B15.4 | Flux : RTBF Info, VRT NWS, BBC World + un flux perso (Hürriyet, TRT…) | Titres les plus récents d'abord, un nouveau titre toutes les 8 s ; détail avec résumés ; OK ouvre l'article s'il y a un navigateur, sinon message |
| B15.5 | Devises USD, GBP, TRY + Bitcoin, Ethereum | Taux de la BCE du dernier jour ouvrable, prix en € et variation 24 h colorée |
| B15.6 | Wi-Fi invités (nom, mot de passe, WPA) puis scanner le QR avec un téléphone | Le téléphone propose de rejoindre le réseau |
| B15.7 | Débrancher Internet (garder le réseau local), Actualiser | Widgets « Injoignable » ou anciennes données gardées ; widget Réseau « Pas d'Internet » |
| B15.8 | Note envoyée depuis le téléphone | Widget Note avec le texte et l'auteur ; OK ouvre « Depuis mon téléphone » |

### B16 — Maison, appareils, minuteur enfant (v0.9)

Prérequis : un Home Assistant de test (conteneur `homeassistant/home-assistant` sur le PC, accessible depuis
l'émulateur à `http://10.0.2.2:8123`) avec quelques entités de démo (intégration « Demo »).

| ID | Étapes | Attendu |
|---|---|---|
| B16.1 | Réglages rapides → Maison → Adresse `http://10.0.2.2:8123`, jeton longue durée tapé depuis le téléphone | Entités par pièce (Favoris, pièces, Sans pièce, Tout) ; sous-titre « Home Assistant · hôte · N entités » |
| B16.2 | OK sur une lampe, une scène, un volet ; OK sur un capteur | La lampe change dans Home Assistant ; la scène se lance ; le volet s'ouvre / se ferme ; capteur = « lecture seule » |
| B16.3 | OK sur une serrure (et une porte de garage) | Code parental demandé (créé s'il n'existe pas) avant l'envoi |
| B16.4 | Appui long sur 3 entités, puis widget Maison sur l'accueil | Favoris marqués ★ ; widget avec leur état ; OK = fenêtre des favoris, OK sur une entité la commande sans quitter l'accueil |
| B16.5 | Jeton faux, puis adresse fausse | « Jeton refusé » ; « Home Assistant injoignable » / « Rien à cette adresse » |
| B16.6 | Webhook vers `https://webhook.site/…` (POST avec contenu JSON, puis GET), puis protégé | Requête reçue avec le contenu ; protégé = code demandé ; retirer la protection redemande le code |
| B16.7 | TV et appareils → Bluetooth (« Autoriser » sur Android 12+) | Appareils appairés de l'émulateur (ou « Aucun appareil appairé »), sans plantage |
| B16.8 | Ambiance WLED avec un WLED de test (ou l'émulateur WLED) : adresse, luminosité, « Envoyer la couleur » | La bande prend la couleur du fond ; quitter Lumen l'éteint (option active) |
| B16.9 | Minuteur enfant : 15 min, code créé ; ouvrir une app ; attendre la fin (ou mettre l'horloge de l'émulateur 15 min plus tard) | « C'est fini ! » au-dessus de l'app (Android 10+ : avec le service « Lumen TV – touches » actif) ; Retour ne ferme pas ; apps et entrées bloquées |
| B16.10 | « Temps en plus » → +5 min → code ; puis « Terminer (code) » | Minuteur relancé 5 min ; puis arrêté, apps de nouveau ouvertes |
| B16.11 | Widget Minuteur sur l'accueil | Compte à rebours à la seconde ; « C'est fini ! » à la fin ; OK ouvre l'écran Minuteur |

### B17 — Langues, arabe de droite à gauche, accords, À propos (v1.0)

Changer la langue de l'émulateur : Paramètres → Système → Langues (ou `adb shell setprop persist.sys.locale ar`
puis redémarrer).

| ID | Étapes | Attendu |
|---|---|---|
| B17.1 | Émulateur en russe, espagnol, italien, turc : accueil, Réglages rapides, Décoration, Apparence, Widgets, Maison | Aucun texte anglais ou français restant ; pas de texte coupé ou qui déborde des tuiles ; pluriels corrects (« 5 приложений ») |
| B17.2 | Émulateur en arabe : mêmes écrans | Tout est en miroir (Dock, rangées, capsule, flèches) ; ← / → suivent l'ordre visuel ; chiffres et heures lisibles |
| B17.3 | Page du téléphone sur un téléphone en arabe puis en turc | Page dans la langue du téléphone, en miroir pour l'arabe ; envoi d'une photo OK |
| B17.4 | Touches de la télécommande → « Activer le service » | Fenêtre d'explication (pourquoi, ce qu'il voit, ce qui est gardé, comment l'arrêter) ; « Refuser » ferme sans ouvrir Android ; « Accepter » ouvre le réglage Accessibilité |
| B17.5 | Réglages rapides → Lecture en cours → Autoriser | Même fenêtre pour l'accès aux notifications ; Retour = Refuser |
| B17.6 | Réglages rapides → À propos et confidentialité | Version, QR de la politique de confidentialité (s'ouvre sur le téléphone), interrupteur des rapports de plantage, licences, QR du code source |
| B17.7 | Couper « Envoyer les rapports de plantage », relancer l'app | L'interrupteur reste coupé ; aucun envoi Crashlytics dans `adb logcat -s FirebaseCrashlytics` |
| B17.8 | TalkBack activé (Paramètres → Accessibilité) sur l'accueil, Réglages rapides, Maison, Minuteur | Chaque tuile, bouton et interrupteur est annoncé avec un nom clair |

---

## 4. Phase C — Sony AG9 (avec Mohamed)

```bash
adb connect <ip-tv>:5555
adb install -r app/build/outputs/apk/debug/app-debug.apk
adb shell dumpsys tv_input | grep -iE "TvInputInfo|hdmi|parent"   # référence des entrées vues par la TV
```

| ID | Étapes | Attendu |
|---|---|---|
| C1 | Accueil | Vrais ports HDMI (numéros corrects), consoles allumées reconnues par HDMI-CEC (nom), états allumée/veille/débranchée cohérents avec `dumpsys tv_input` |
| C2 | Assigner chaque console (avec ou sans image perso), OK sur sa tuile | La TV bascule sur la bonne entrée ; la console en veille se réveille (si CEC activé sur la console) |
| C3 | Touches 1–4 de la vraie télécommande | Bascule HDMI 1–4 |
| C4 | Service d'accessibilité via Paramètres → Préférences de l'appareil → Accessibilité | « Lumen TV – touches » présent et activable |
| C5 | Preset Home → Lumen TV, bouton Home physique depuis Netflix/YouTube | Lumen TV s'ouvre |
| C6 | Apprentissage de : rouge, vert, jaune, bleu, Input, Guide, Netflix, Google Play, Assistant/micro, Action Menu | Noter pour chaque touche : capturée ou non, keyCode/scanCode, libellé affiché. Les touches non capturées sont une limite Sony (à documenter dans `CLAUDE.md`) |
| C7 | Envoi depuis le vrai téléphone (Android, photo Google Photos uniquement dans le cloud ; iPhone, photo HEIC) sur le même Wi-Fi | Photos reçues et affichées ; noter le temps d'envoi |
| C8 | Mode Jeu (toggle d'assignation) | Sans effet (connu) — vérifier qu'il ne casse rien |
| C9 | Protection OLED + écran de veille Lumen TV sur la dalle OLED | Voile et pixel shift visibles, aucune zone fixe lumineuse prolongée |
| C10 | Fluidité | Focus fluide, pas de saccade au chargement des fonds ; `adb shell dumpsys meminfo be.lumen.tv` < 200 Mo |
| C11 | Mise à jour : réinstaller un APK plus récent (`adb install -r`) | S'installe par-dessus sans désinstaller, réglages conservés (même clé) |
| C12 | Redémarrage de la TV | Le service d'accessibilité reste actif, Home → Lumen TV fonctionne après le démarrage |
| C13 | Reprendre sur la AG9 (Netflix, YouTube, Prime Video, VRT MAX, Auvio) après `pm grant … READ_TV_LISTINGS` | Noter les apps qui publient dans Watch Next et celles qui n'apparaissent pas (limite de l'app, pas de Lumen) |
| C14 | Accès aux notifications sur la AG9 : réglage Android présent ? Sinon commande `cmd notification allow_listener` | Mini-lecteur visible avec la musique ; noter le chemin du réglage dans `CLAUDE.md` |
| C15 | Envoi d'une vidéo du vrai téléphone (MP4 et MOV d'iPhone) | Lecture plein écran fluide ; noter les formats qui ne passent pas |
| C16 | Apparence sur la dalle OLED : thèmes, Verre (sans flou attendu), polices, Zen | Lisible à 3 m ; pas de saccade en changeant de thème ; noter la police préférée |
| C17 | Fond vidéo Pexels 1080p et vidéo du téléphone sur la AG9 | Lecture fluide, pas de son, pause quand une app ou une entrée HDMI est ouverte ; `dumpsys meminfo` < 250 Mo |
| C18 | Album Immich / WebDAV du NAS de la maison sur la AG9 | Photos chargées en moins de 3 s ; noter l'adresse qui marche (réseau local ou HTTPS) |
| C19 | Écran de veille Android → Lumen TV sur la AG9 (Paramètres → Écran de veille) | Veille Lumen avec la météo animée ; noter si Sony propose bien les écrans de veille tiers |
| C20 | Widgets sur la AG9 : agenda Google, 6 flux, marchés, Wi-Fi invités | Accueil fluide avec tous les widgets ; QR scanné par un vrai téléphone ; noter le navigateur disponible (ou aucun) |
| C21 | Contrôle IP de la AG9 : Paramètres → Réseau et Internet → Configuration du réseau domestique → Contrôle IP → Authentification « Normal et clé pré-partagée », clé choisie ; Lumen → TV et appareils → Clé → Tester | « Connectée · KD-…AG9 » ; noter l'adresse qui répond (IP locale ou 127.0.0.1) |
| C22 | « Mettre en veille (TV + consoles) » et « Éteindre l'écran » | La TV passe en veille et, avec Bravia Sync, la PS5 / Xbox aussi ; écran éteint avec le son, une touche le rallume |
| C23 | HDMI-CEC : console en veille, « Allumer » dans TV et appareils (ou OK sur sa tuile) | La console se réveille et la TV affiche son entrée |
| C24 | Bluetooth : télécommande Sony, manette PS5, casque | Appareils listés ; batterie affichée ou non (noter lesquels la donnent) ; sorties audio (haut-parleurs, ARC / eARC) avec la sortie active |
| C25 | Recopie : installer AirScreen (ou équivalent) | App listée dans « Recopie d'écran » et ouverte par OK ; Google Cast toujours disponible |
| C26 | Home Assistant de la maison, WLED / Hyperion réels | Commandes en moins d'une seconde ; couleur d'ambiance qui suit le fond ; rendue / éteinte en ouvrant la PS5 |
| C27 | Minuteur enfant pendant une partie sur la PS5 (entrée HDMI), service d'accessibilité actif | « C'est fini ! » s'affiche par-dessus le jeu ; Home / Input ramènent sur l'écran ; noter si la AG9 (Android 9) l'ouvre aussi sans le service |
| C28 | Test interne Google Play : installer Lumen TV depuis le lien de test sur la AG9 (après désinstallation de l'APK de la CI si la clé diffère) | Installation depuis le Play Store de la TV ; bannière « Lumen TV » dans la liste des apps ; réglages repris si même clé |
| C29 | Vidéo de la déclaration d'accessibilité (`docs/PLAY.md` § 6), filmée sur la AG9 | Fenêtre d'explication lisible, activation du service, Home → Lumen TV démontré en moins de 60 s |
| C30 | AG9 en arabe et en turc : accueil, Réglages rapides, Maison | Lisible à 3 m, miroir correct, aucun texte coupé |

---

## 5. Risques connus à vérifier en priorité (phase A)

- **Compose for TV 1.0.0** : signatures de `Surface(onClick, onLongClick, …)`, `ClickableSurfaceDefaults.shape/colors/scale/border/glow`,
  `Border(border, inset, shape)`, `Glow(elevationColor, elevation)` dans `ui/components/Components.kt`.
- `LifecycleResumeEffect` (`androidx.lifecycle:lifecycle-runtime-compose:2.8.7`) dans `DecorationScreen`.
- `focusProperties { onExit = { cancelFocusChange() } }` (nouvelle API de focus, Compose 1.8+).
- AGP 9 built-in Kotlin : bloc `kotlin { compilerOptions { … } }`, plugin KSP + Hilt, `generateLocaleConfig`.
- `FlowRow` (`@file:OptIn(ExperimentalLayoutApi::class)`) dans `EditHomeScreen`.
- NanoHTTPD 2.3.1 : `Response.Status`, `newFixedLengthResponse`, `session.parameters`.
- `ComponentActivity.onNewIntent(intent: Intent)` (signature non nullable avec activity 1.9).
- `AccessibilityService.onKeyEvent` : appelé sur le thread principal ; vérifier qu'aucune action longue n'y bloque.
- Les URL Pexels de `wallpapers.json` n'ont jamais été vérifiées (A6).

---

## 6. Grille de résultats (à copier dans `docs/RESULTATS_TESTS.md`)

| ID | Émulateur API 28/30 | Émulateur API 34 | AG9 | Remarque / correctif (commit) |
|---|---|---|---|---|
| A1 | | | — | |
| A2 | | | — | |
| A3 | | | — | |
| A4 | | | — | |
| A5 | | | — | |
| A6 | | | — | |
| B1.1 … B1.5 | | | | |
| B2.1 … B2.9 | | | | |
| B3.1 … B3.6 | | | | |
| B4.1 … B4.7 | | | | |
| B5.1 … B5.2 | | | | |
| B6.1 … B6.9 | | | | |
| B7.1 … B7.6 | | | | |
| B8.1 … B8.3 | | | | |
| B9.1 … B9.4 | | | | |
| B10.1 … B10.3 | | | | |
| B11.1 … B11.14 | | | | |
| B12.1 … B12.12 | | | | |
| B13.1 … B13.9 | | | | |
| B14.1 … B14.15 | | | | |
| B15.1 … B15.8 | | | | |
| B16.1 … B16.11 | | | | |
| B17.1 … B17.8 | | | | |
| C1 … C30 | — | — | | |

Conclusion attendue en fin de fichier : liste des bugs corrigés, limites constatées (touches Sony non capturables…),
version publiée.

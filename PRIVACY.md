# Politique de confidentialité — Lumen TV

*Français · [English below](#privacy-policy--lumen-tv)*

Dernière mise à jour : 28 décembre 2026 · Développeur : DestroyTP · Application : Lumen TV (`be.lumen.tv`)

Lumen TV est un écran d'accueil pour Android TV. Il n'a **ni compte, ni publicité, ni outil de mesure d'audience**,
et ne vend aucune donnée. Le code complet est public : <https://github.com/Momo-ELb/lumen-tv>.

## 1. Ce qui reste sur la TV

Vos réglages sont enregistrés dans l'espace privé de l'app sur la TV (aucune autre app ne peut les lire) :
mise en page de l'accueil, apps et entrées, apparence, code parental, minuteur, touches de la télécommande, villes de
la météo, agendas et flux choisis, et les accès que vous saisissez (clé Pexels, jeton Home Assistant, adresse et
identifiants Immich ou WebDAV, clé de contrôle IP de la TV, Wi-Fi invités). Les photos et vidéos envoyées depuis
votre téléphone et les images de tuiles sont copiées dans ce même espace.

Rien de tout cela n'est envoyé au développeur. Tout est effacé quand vous désinstallez l'app ou videz ses données
(Paramètres → Applications → Lumen TV → Vider les données).

## 2. Ce qui sort de la TV, et vers qui

Lumen TV contacte un service seulement quand vous utilisez la fonction qui en a besoin :

| Fonction | Service | Ce qui est envoyé |
|---|---|---|
| Météo | Open-Meteo | le nom de la ville choisie, puis ses coordonnées |
| Photos du catalogue, navigateur Pexels | Pexels | votre clé API Pexels, la recherche ou le thème choisi |
| Marchés (cryptos) | CoinGecko | la liste des cryptos choisies |
| Marchés (devises) | Banque centrale européenne | une demande du fichier des taux du jour |
| Agendas, actualités | les adresses ICS, RSS ou Atom que vous saisissez | une demande de lecture |
| Album | votre serveur Immich ou WebDAV | vos identifiants pour ce serveur |
| Maison | votre Home Assistant, vos webhooks | votre jeton, les commandes choisies |
| Éclairage d'ambiance | votre WLED ou Hyperion (réseau local) | une couleur et une luminosité |
| TV et appareils | votre TV Sony (contrôle IP, réseau local) | la clé pré-partagée, la commande choisie |

Ces services ont leurs propres règles de confidentialité ; Lumen TV ne leur envoie aucun identifiant de la TV ni de
vous. Les services de Lumen sur Internet passent en HTTPS ; les appareils de la maison (Home Assistant, WLED,
Hyperion, TV, serveur photo local) peuvent être joints en HTTP sur votre réseau local.

## 3. Rapports de plantage (Firebase Crashlytics)

Si l'app plante, un rapport est envoyé à Firebase Crashlytics (Google) : la trace de l'erreur, le modèle de la TV,
la version d'Android et de Lumen TV, et un identifiant d'installation de Crashlytics. Aucune information sur vos
apps, vos photos, votre maison ou vos réglages n'y figure. Le développeur s'en sert seulement pour corriger les
erreurs. Google garde ces rapports 90 jours. Vous pouvez les couper à tout moment : Réglages rapides → À propos et
confidentialité → Envoyer les rapports de plantage.

## 4. Envoi depuis le téléphone

L'écran « Depuis mon téléphone » (et la saisie depuis le téléphone) ouvre un petit serveur sur la TV, joignable
uniquement depuis votre réseau local, avec un code aléatoire dans le QR code, et seulement tant que cet écran est
affiché. Les photos, vidéos, notes et textes reçus restent sur la TV.

## 5. Autorisations sensibles

- **Service d'accessibilité** (« Lumen TV – touches ») : sert uniquement à recevoir les appuis sur les touches de
  la télécommande avant les autres apps, pour appliquer vos réglages (bouton Home → Lumen TV, raccourcis, verrou
  du minuteur enfant). Il ne lit ni l'écran, ni le texte, ni le contenu des apps. Seuls vos réglages de touches sont
  enregistrés, sur la TV ; rien n'est envoyé. Lumen TV demande votre accord avant de vous diriger vers le réglage
  Android, et vous pouvez le couper à tout moment (Paramètres → Préférences de l'appareil → Accessibilité).
- **Accès aux notifications** : condition d'Android pour afficher la lecture en cours (titre, pochette, boutons).
  Aucune notification n'est lue ni enregistrée.
- **Programmes TV** (`READ_TV_LISTINGS`) : lecture, sur la TV, des rangées « Reprendre » et des chaînes publiées
  par vos apps, pour les afficher sur l'accueil. Rien n'est envoyé.
- **Appareils à proximité** (Bluetooth) : liste des appareils déjà appairés, affichée dans « TV et appareils ».
- **Alarmes exactes** : réouvrir Lumen TV à la fin du minuteur enfant.

## 6. Enfants

Lumen TV s'adresse aux adultes. Le mode enfants et le minuteur sont des outils de contrôle parental : ils ne
collectent aucune donnée sur les enfants.

## 7. Contact

Une question sur vos données : l'adresse e-mail indiquée sur la fiche Google Play de Lumen TV, ou une issue sur
<https://github.com/Momo-ELb/lumen-tv/issues>. Toute modification de cette politique est publiée ici, avec sa date.

---

# Privacy policy — Lumen TV

Last updated: 28 December 2026 · Developer: DestroyTP · App: Lumen TV (`be.lumen.tv`)

Lumen TV is a home screen for Android TV. It has **no account, no ads and no analytics**, and sells no data. The
full source code is public: <https://github.com/Momo-ELb/lumen-tv>.

## 1. What stays on the TV

Your settings are saved in the app's private storage on the TV (no other app can read them): home layout, apps
and inputs, appearance, parental PIN, timer, remote buttons, weather cities, chosen calendars and feeds, and the
access details you enter (Pexels key, Home Assistant token, Immich or WebDAV address and credentials, TV IP control
key, guest Wi-Fi). Photos and videos sent from your phone and tile images are copied to the same storage.

None of this is sent to the developer. Everything is erased when you uninstall the app or clear its data
(Settings → Apps → Lumen TV → Clear data).

## 2. What leaves the TV, and to whom

Lumen TV contacts a service only when you use the feature that needs it:

| Feature | Service | What is sent |
|---|---|---|
| Weather | Open-Meteo | the chosen city name, then its coordinates |
| Catalogue photos, Pexels browser | Pexels | your Pexels API key, the search or theme chosen |
| Markets (crypto) | CoinGecko | the list of chosen cryptocurrencies |
| Markets (currencies) | European Central Bank | a request for the daily rates file |
| Calendars, news | the ICS, RSS or Atom addresses you enter | a read request |
| Album | your Immich or WebDAV server | your credentials for that server |
| Home | your Home Assistant, your webhooks | your token, the commands you choose |
| Ambient lighting | your WLED or Hyperion (local network) | a colour and a brightness |
| TV and devices | your Sony TV (IP control, local network) | the pre-shared key, the chosen command |

These services have their own privacy policies; Lumen TV sends them no identifier of the TV or of you. Lumen's
Internet services use HTTPS; home devices (Home Assistant, WLED, Hyperion, TV, local photo server) may be reached
over HTTP on your local network.

## 3. Crash reports (Firebase Crashlytics)

If the app crashes, a report is sent to Firebase Crashlytics (Google): the error trace, the TV model, the Android
and Lumen TV versions, and a Crashlytics installation ID. It contains nothing about your apps, photos, home or
settings. The developer uses it only to fix errors. Google keeps these reports for 90 days. You can turn them off at
any time: Quick settings → About and privacy → Send crash reports.

## 4. Sending from your phone

The "From my phone" screen (and typing from the phone) opens a small server on the TV, reachable only from your
local network, with a random code in the QR code, and only while that screen is open. Photos, videos, notes and
text received stay on the TV.

## 5. Sensitive permissions

- **Accessibility service** ("Lumen TV – keys"): used only to receive remote button presses before other apps, to
  apply your settings (Home button → Lumen TV, shortcuts, kids timer lock). It does not read the screen, text or app
  content. Only your button settings are saved, on the TV; nothing is sent. Lumen TV asks for your consent before
  taking you to the Android setting, and you can turn it off at any time (Settings → Device Preferences →
  Accessibility).
- **Notification access**: Android's condition for showing what is playing (title, artwork, buttons). No
  notification is read or stored.
- **TV listings** (`READ_TV_LISTINGS`): reads, on the TV, the "Continue watching" rows and channels published by
  your apps, to show them on the home screen. Nothing is sent.
- **Nearby devices** (Bluetooth): list of already paired devices, shown in "TV and devices".
- **Exact alarms**: reopen Lumen TV when the kids timer ends.

## 6. Children

Lumen TV is meant for adults. Kids mode and the timer are parental control tools: they collect no data about
children.

## 7. Contact

Questions about your data: the email address shown on Lumen TV's Google Play listing, or an issue on
<https://github.com/Momo-ELb/lumen-tv/issues>. Any change to this policy is published here, with its date.

# Lumen TV

Launcher Android TV épuré pour Sony Bravia (pensé pour l'AG9) : une tuile par entrée HDMI aux couleurs de la console
(PS5, Xbox, Switch…), des rangées d'apps sans publicité, un Dock, des widgets, un fond d'écran au choix (photos libres
de droits, photos envoyées depuis le téléphone, images de la TV), une protection OLED et un remappeur de touches.

Kotlin · Jetpack Compose for TV · MVVM + Hilt · DataStore · anglais, français, néerlandais.

## Installer

- Télécharger `lumen-tv-vX.Y.Z.apk` dans les [releases](../../releases).
- Sur la TV : activer le débogage réseau (Préférences de l'appareil → À propos → 7× « Build »), puis
  `adb connect <ip-tv>:5555 && adb install -r lumen-tv-vX.Y.Z.apk`.

## Utiliser

- Touches 1–4 de la télécommande = HDMI 1–4. Appui long sur une tuile = l'assigner. Appui long sur une app = menu.
- Bouton Home vers Lumen : activer « Lumen TV – touches » dans Accessibilité, puis
  Réglages rapides → Touches de la télécommande.
- Photos perso : Décoration → « Depuis mon téléphone », scanner le QR code (même Wi-Fi que la TV).

## Développer

Android Studio récent (AGP 9.5), JDK 17+. `./gradlew assembleDebug testDebugUnitTest`.
Architecture, standards, tests, CI et feuille de route : [`CLAUDE.md`](CLAUDE.md) et [`docs/STANDARDS.md`](docs/STANDARDS.md).

Aucun logo de marque n'est fourni avec l'app : les images de tuiles viennent de l'utilisateur.

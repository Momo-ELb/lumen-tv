# Standards de développement Android — et leur état dans Lumen TV

Standards fixés par Mohamed pour toutes ses apps Android. À relire avant chaque version : vérifier d'abord les
nouveautés Android (versions d'AGP, Compose, Kotlin, Hilt, règles Google Play) et mettre à jour ce fichier.

Dernière vérification des versions : 27/12/2026.

| # | Standard | Dans Lumen TV | État |
|---|----------|---------------|------|
| 1 | Kotlin | 100 % Kotlin, Kotlin 2.4.21 | Fait |
| 2 | AGP 9.5.x, compatible R8 | AGP 9.5.3, Gradle 9.6.0, R8 (minify + shrink) sur la release | Fait |
| 3 | Jetpack Compose, dernière version | Compose BOM 2026.12.00, Compose for TV `tv-material` 1.1.0 | Fait |
| 4 | Design moderne, bonnes pratiques UX | Maquettes par version, focus TV cohérent (`FocusSurface`), lisible à 3 m | Fait, à chaque version |
| 5 | MVVM + Hilt | `@HiltAndroidApp`, `@HiltViewModel`, dépôts `@Singleton`, services `@AndroidEntryPoint` | Fait |
| 6 | Milestones + maquettes Claude Design | v0.1 → v0.9 dans `CLAUDE.md`, canvas « Launcher Google TV – propositions d'écrans » | Fait, à chaque version |
| 7 | Tests unitaires, intégration, spécification, end-to-end | `test/` (unitaires), `test/integration` (Robolectric), `test/spec` (Étant donné / Quand / Alors), `androidTest/e2e` (émulateur TV) | Socle en place ; à compléter à chaque feature |
| 8 | SonarQube à chaque fois, suivi des vulnérabilités | Plugin `org.sonarqube` + SonarQube Cloud dans la CI ; Dependabot chaque semaine | Prêt : il manque le secret `SONAR_TOKEN` |
| 9 | CI GitHub Actions : tests + SonarQube à chaque push | `.github/workflows/build.yml` : lint, tests, couverture, Sonar, APK ; e2e + release sur `main` | Fait (gratuit une fois le dépôt public) |
| 10 | Langues FR / NL / EN, puis RU / ES / IT / TR / AR | `values` (EN), `values-fr`, `values-nl` ; `generateLocaleConfig` ; test de complétude | Accueil, Dock, menus, dossiers, Toutes les apps, Modifier l'accueil, code PIN et messages traduits ; restent Assigner, Décoration, Réglages, Touches, écran de veille |
| 11 | Mise en page RTL pour l'arabe | `supportsRtl`, `start` / `end`, icônes `AutoMirrored` | À vérifier quand l'arabe arrive |
| 12 | Firebase Crashlytics | Plugin et SDK branchés, actifs si `google-services.json` | Prêt : il manque le projet Firebase |
| 13 | Accessibilité, TalkBack | `contentDescription` sur les tuiles, dossiers, Dock, capsule, clavier du code PIN ; `selected` sur les choix | Fait pour les écrans v0.4 ; à vérifier avec TalkBack sur la TV |
| 14 | Publication sur le compte Google Play du développeur | Release signée et minifiée produite par la CI | Plus tard (fiche Play à créer) |
| 15 | Vérifier les nouveautés Android avant chaque version | Ce fichier + `gradle/libs.versions.toml` | À chaque version |

## Pourquoi Kotlin 2.4 et pas 2.5

Kotlin 2.5.0 est sorti le 02/12/2026, mais Dagger / Hilt 2.60.1 (dernière version) lit les métadonnées Kotlin
jusqu'à la 2.4. Passer en 2.5 dès qu'un Dagger compatible sort.

## Ce que Mohamed doit faire une fois

1. Rendre le dépôt public : Settings → General → Danger Zone → Change visibility → Public.
2. SonarQube Cloud : se connecter sur sonarcloud.io avec GitHub, importer `Momo-ELb/lumen-tv` (organisation
   `momo-elb`), choisir l'analyse par CI, créer un jeton et l'ajouter en secret `SONAR_TOKEN`.
3. Firebase : créer un projet, ajouter l'app Android `be.lumen.tv`, télécharger `google-services.json` et
   coller son contenu dans le secret `GOOGLE_SERVICES_JSON`.
4. Dans Settings → Code security : activer les alertes Dependabot et le secret scanning.

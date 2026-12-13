# AURA TV — Android TV / Google TV

Application native Kotlin + Jetpack Compose for TV. **État : Étape 1b — prototype navigable.**

## Modules

| Module | Rôle |
|---|---|
| `:app` | Application : coque, écrans, lecteur Media3, navigation. Variantes `demo` et `prod`. |
| `:core:model` | Modèles de domaine (Kotlin pur), contrats `CatalogRepository` / `ProgressRepository` / `FavoritesRepository`, formats d'affichage. |
| `:core:sources` | Connecteurs de sources (Kotlin pur) : M3U/M3U8 + XMLTV, Xtream Codes, Jellyfin, Emby ; `SourceManager` (ajout, synchro, cache chiffré) ; `SourcesCatalog` (catalogue AURA, numérotation Freebox). |
| `:core:designsystem` | Thème AURA, polices (Inter, Instrument Serif — OFL), jetons générés, composants focusables. |

Les jetons `core/designsystem/.../AuraTokens.kt` sont **générés** depuis `packages/design-tokens/tokens.json` :
`python3 scripts/gen-tokens.py` (depuis la racine du dépôt).

## Variantes

| Variante | Contenu | Identifiant |
|---|---|---|
| `demo` | Catalogue de démonstration **marqué « DÉMO »** à l'écran : films ouverts Blender (CC-BY) avec plateformes **fictives**, vrais noms et numéros de chaînes (plan Freebox) avec grille de programmes **fictive**, un flux de démonstration (Big Buck Bunny). Dès qu'une vraie source est ajoutée dans Réglages, elle remplace la démonstration. | `com.aura.tv.demo` |
| `prod` | **Aucun contenu fictif** : uniquement les sources ajoutées dans Réglages ; états vides sinon. | `com.aura.tv` |

## Sources (Réglages > Sources > Ajouter une source)

| Type | Champs | Contenu |
|---|---|---|
| Playlist M3U | nom, adresse de la playlist, guide XMLTV (facultatif) | direct, films, séries (`S01E02`), guide `url-tvg` ou choisi |
| Xtream Codes | nom, serveur, identifiant, mot de passe (une adresse `get.php?username=…` collée suffit) | direct, films, séries, guide `xmltv.php` |
| Jellyfin / Emby | nom, serveur, utilisateur, mot de passe | films, séries (lecture du fichier d'origine) |

Secrets chiffrés par le Keystore Android ; voir `docs/SECURITY.md` §2 et ADR 015–017.

## Prérequis

- JDK 17 ou plus récent (testé avec JDK 21)
- Android SDK : plateforme `android-37.2`, build-tools 36
- Gradle : fourni par le wrapper (`./gradlew`, Gradle 9.9.4)

## Compiler

```bash
cd apps/tv
./gradlew :app:assembleDemoDebug      # APK de démonstration → app/build/outputs/apk/demo/debug/
./gradlew :app:assembleProdRelease    # APK prod minifié (R8), version 0.2.0
```

Signature de l'APK release : copier `keystore.properties.example` en `keystore.properties` (ignoré par Git)
ou définir `AURA_KEYSTORE_FILE`, `AURA_KEYSTORE_PASSWORD`, `AURA_KEY_ALIAS`, `AURA_KEY_PASSWORD`.
Sans clé, l'APK est signé avec la clé de débogage (installable pour tester, pas publiable) et Gradle l'indique.

## Publier une mise à jour (Réglages › Mise à jour)

Les mises à jour sont publiées dans les **Releases** du dépôt public `kevindle1/aura`
(adresse dans `gradle.properties` : `aura.updateBase`). La publication est automatique
(`.github/workflows/tv-release.yml`) :

1. GitHub › **Releases** › **Draft a new release**.
2. **Choose a tag** : taper un nouveau tag `tv-vX.Y.Z` (ex. `tv-v0.3.0`, toujours plus grand que le précédent),
   cible = la branche à publier.
3. Description = nouveautés (affichées sur la TV), puis **Publish release**.
4. Le workflow teste, compile, signe, vérifie la signature et attache `aura-tv.apk` + `update.json`
   (environ 10 min). La TV propose la mise à jour dans Réglages › Mise à jour.

Numéro de version : `tv-vX.Y.Z` → versionCode `X×10000 + Y×100 + Z` (0.2.0 = 200).

Clé de signature : secrets du dépôt `AURA_KEYSTORE_BASE64`, `AURA_KEYSTORE_PASSWORD`, `AURA_KEY_ALIAS`,
`AURA_KEY_PASSWORD`. La clé n'est **jamais** dans le dépôt ; une copie est gardée par le propriétaire.
Android refuse une mise à jour signée par une autre clé : la perdre oblige à désinstaller l'app.
La première fois, Android demande d'autoriser AURA à installer des applications.

Autre façon : `git tag -a tv-v0.3.0 -m "Nouveautés…" && git push origin tv-v0.3.0` (la release est créée par le workflow).

Publication manuelle (sans CI) : `tools/make_update_manifest.sh <apk> <url-https-de-l-apk> "notes" > update.json`.

## Contrôle parental et données de l'appareil

- **Réglages › Contrôle parental** : les contenus adultes (catégories « Adultes », « XXX », « +18 »…, drapeaux des
  serveurs) sont masqués par défaut. Créer un code à 4 chiffres (touches 0–9 de la télécommande ou pavé à l'écran),
  puis « Afficher les contenus adultes » jusqu'au prochain redémarrage. Code oublié : effacer les données d'AURA.
- Progression de lecture et « Ma liste » sont enregistrées sur le téléviseur et conservées après redémarrage.

## Installer sur le téléviseur (utilisateurs)

Méthode simple, sans ordinateur : application **Downloader** et l'adresse
`github.com/kevindle1/aura/releases/latest/download/aura-tv.apk` — voir le [README principal](../../README.md#installer-aura-tv-sur-un-téléviseur-android-tv--google-tv).
Validée sur la Philips le 13/12/2026.

## Installer sur le téléviseur Philips

1. Sur le téléviseur : **Paramètres › Système › À propos › Version** (ou *Build Android TV*) : appuyer 7 fois → options pour les développeurs.
2. **Options pour les développeurs** : activer **Débogage USB** et **Débogage réseau / ADB sans fil** (le libellé varie selon le modèle).
3. Depuis un ordinateur sur le même Wi-Fi :
   ```bash
   adb connect <ip-du-televiseur>:5555      # accepter la demande affichée sur la TV
   adb install -r app-demo-debug.apk
   ```
   L'application apparaît dans la rangée des applications sous le nom **AURA Démo**.

## Tests

```bash
./gradlew :core:model:test                    # logique pure (formats, progression, EPG)
./gradlew :core:sources:test                  # connecteurs, stockage chiffré, contrôle parental, charge 100k
./gradlew :app:testDemoDebugUnitTest          # Robolectric : navigation D-pad, logique, captures
./gradlew :app:recordRoborazziDemoDebug       # régénère les captures de référence dans app/screenshots/
```

Les captures (1920×1080 px) servent à la revue visuelle. **Elles ne remplacent pas la validation sur le
téléviseur réel** : lisibilité à 3 m, fluidité, comportement de la télécommande.

## Navigation à la télécommande

| Touche | Effet |
|---|---|
| Croix directionnelle | Déplacement du focus ; les rangées défilent « à pivot » (le focus reste au même endroit) |
| OK | Ouvrir / lancer |
| Retour | Depuis le contenu : remonte à la barre d'onglets ; depuis la barre : quitte |
| Lecteur : OK | Lecture / pause |
| Lecteur : ◀ ▶ | −10 s / +10 s (barre de progression) |
| Lecteur : ▼ | Boutons (pause, audio et sous-titres) |
| Touches média | Lecture, pause, avance, retour rapides |
| Direct (liste) : 0–9 | Numéro de chaîne (validation après 1,5 s ou OK) ; 63 → Netflix, 64 → Prime Video… ; 100, 200… → univers |
| Direct (lecteur) : ▲ ▼ ou CH+ CH− | Chaîne suivante / précédente, avec bandeau d'infos |
| Direct (lecteur) : 0–9 | Numéro de chaîne |
| Direct (lecteur) : OK | Bandeau, puis audio et sous-titres |
| Direct : Guide (ou 26, ou « Guide des programmes ») | Guide en grille |
| Guide : ◀ ▶ / ▲ ▼ | Programme précédent / suivant (la grille avance par demi-heures) / chaîne précédente / suivante |
| Guide : 0–9 | Aller à une chaîne ; OK sur un programme en cours : le regarder |

# AURA — Audit et proposition technique (Mission 1)

> Statut : **proposition à valider**. Aucun code applicatif n'a été écrit.
> Date : 12 décembre 2026 — cahier des charges v2.0.

Documents liés : [ARCHITECTURE.md](ARCHITECTURE.md) · [ROADMAP.md](ROADMAP.md) · [SECURITY.md](SECURITY.md) · [UX.md](UX.md) · [DECISIONS.md](DECISIONS.md)

---

## A. Analyse du projet

### A.1 Compréhension du produit

AURA est un **lecteur multimédia client** (et non un service de contenus) : il se connecte aux sources que
l'utilisateur possède déjà (Xtream Codes en premier), présente ces contenus dans une interface premium,
et relie les écrans de la maison (TV, iPhone, Pixel) par :

1. **une synchronisation cloud** des données *personnelles* (favoris, progression, historique, préférences, profils) ;
2. **un pilotage local** (AURA Link / Remote) du téléviseur depuis le téléphone ;
3. **la diffusion** vers des récepteurs tiers (Google Cast, AirPlay, DLNA).

Principe structurant : **le backend ne touche jamais au flux vidéo ni aux identifiants des sources.**
Il synchronise des *métadonnées d'usage*. Chaque appareil lit le flux directement depuis la source.

### A.2 Contraintes

| Contrainte | Conséquence |
|---|---|
| TV = plateforme prioritaire, native | Kotlin + Compose for TV ; pas de WebView, pas de Flutter sur TV |
| iPhone **et** Pixel dès la v1 mobile | Flutter avec code natif (Swift/Kotlin) pour lecteur et Cast |
| Identifiants jamais en clair côté serveur | Coffre chiffré côté client (E2EE), le serveur stocke un blob opaque |
| Coûts maîtrisés | Un seul VPS + PostgreSQL ; pas de SaaS payant au départ ; Redis seulement si nécessaire |
| Pas de redistribution | Le serveur ne proxifie aucun flux ; pas de transcodage serveur |
| Compilation iOS | **Nécessite macOS + Xcode** : impossible dans cet environnement Linux (voir A.3) |
| Évolution produit partageable | Multi-compte dès le schéma, OIDC, connecteurs de sources en plugins |

### A.3 Constat sur l'environnement de travail actuel (vérifié)

| Outil | État dans ce conteneur cloud |
|---|---|
| Python 3.13, PostgreSQL 16 (client), Docker, Node 22, Java, Gradle 8.14 | ✅ disponibles |
| Flutter / Dart | ❌ non installé (installable via le dépôt GitHub de Flutter) |
| Android SDK / Google Maven (`dl.google.com`) | ❌ **hôte bloqué** par la politique réseau → impossible de compiler l'app TV ici tant que l'hôte n'est pas autorisé |
| Xcode / macOS | ❌ impossible sous Linux → builds iOS sur votre Mac ou sur runner macOS GitHub Actions |
| Appareils réels (Philips TV, Pixel, iPhone) | ❌ non joignables depuis le cloud → tests réels faits par vous, ou via un ordinateur relié |

Conséquence : **le backend et la logique partagée peuvent être développés et testés ici** ; les apps TV/Android
exigent soit d'autoriser `dl.google.com` dans l'environnement, soit la CI GitHub Actions ; iOS exige macOS.

### A.4 Risques techniques

| # | Risque | Prob. | Impact | Mitigation |
|---|---|---|---|---|
| R1 | Formats IPTV hétérogènes (MPEG-TS, HLS, codecs audio AC3/EAC3/DTS) mal supportés par AVPlayer | Haute | Haut | Media3 sur Android (large support TS) ; sur iOS, AVPlayer pour HLS/MP4 + **évaluation de libmpv/VLCKit en repli** (décision ADR-005 à l'étape 4) |
| R2 | Google Cast : le récepteur par défaut ne lit pas MPEG-TS ni certains codecs ; l'URL envoyée contient souvent les identifiants Xtream | Haute | Haut | Cast proposé uniquement si le format est compatible ; **jamais d'URL avec identifiants envoyée à un récepteur tiers** → voir SECURITY §4 ; préférer AURA Link vers AURA TV |
| R3 | AirPlay : mêmes limites de format + exposition d'URL | Moyenne | Moyen | AirPlay seulement pour HLS/MP4 ; avertissement explicite |
| R4 | DLNA : implémentations récepteurs très variables, pas de lib Flutter maintenue de référence | Haute | Moyen | Module natif, liste blanche de capacités, livré en dernier (étape 7) |
| R5 | Philips Android TV : RAM/CPU modestes, ancien Android (souvent 9–11) | Moyenne | Haut | `minSdk 26`, listes paresseuses, images redimensionnées, profilage sur l'appareil réel tôt (étape 1) |
| R6 | Gros catalogues (50–200k VOD) | Haute | Haut | Import en streaming, base locale Room/Drift indexée (FTS), pagination ; jamais tout en mémoire |
| R7 | Conflits de synchronisation (progression) | Moyenne | Moyen | Horodatage + règles par type (voir ARCHITECTURE §6) |
| R8 | Identifiants de contenus fournisseurs instables | Haute | Moyen | ID interne stable = hash (source, type, clé normalisée) + table de correspondance |
| R9 | Réseau local : découverte mDNS bloquée (isolation Wi-Fi, VLAN) | Moyenne | Moyen | Repli QR code + relais WebSocket via AURA Cloud |
| R10 | Règles App Store sur les apps « IPTV » | Moyenne | Haut | Aucune source fournie par AURA, pas de contenu préconfiguré ; distribution TestFlight d'abord ; revue juridique avant toute publication publique |
| R11 | Conditions TMDb (attribution, usage commercial soumis à licence) | Moyenne | Moyen | Clé API côté backend uniquement, attribution affichée, licence commerciale à obtenir avant commercialisation |
| R12 | Contrôle du volume / alimentation TV | Haute | Faible | Proposé seulement si détecté (Cast volume, HDMI-CEC non accessible à une app tierce → pas d'extinction promise) |

### A.5 Fonctionnalités prioritaires (MVP « usage quotidien »)

1. AURA TV : accueil, films, séries, live + EPG basique, lecteur Media3, reprise.
2. Source Xtream Codes : ajout/test/import/actualisation, stockage sécurisé local.
3. AURA Mobile (iOS + Android) : catalogue, lecture, favoris, reprise.
4. AURA Cloud : comptes, profils, appareils, sync de la progression et des favoris.
5. AURA Remote via AURA Link (télécommande D-pad + lancement de contenu).

Hors MVP : DLNA, pavé tactile, recommandations, coffre de sources synchronisé, AirPlay avancé.

---

## C. Choix techniques

Versions relevées le 12/12/2026 sur les registres publics (PyPI, pub.dev, Maven Central). Les versions
AndroidX n'ont pas pu être vérifiées (Google Maven bloqué ici) : elles seront figées à l'étape 2 via la
**Compose BOM** et le catalogue `libs.versions.toml`. Toutes les versions sont épinglées dans des fichiers
de verrouillage ; aucune n'est « latest » flottante.

### C.1 AURA TV (Android TV / Google TV)

| Choix | Version cible | Justification |
|---|---|---|
| Kotlin 2.x + K2, Gradle 8.14 + AGP 8.x | stable courant | standard Android |
| Jetpack Compose + **androidx.tv:tv-material** | via BOM | API focus TV native, recommandée par Google, remplace Leanback |
| AndroidX **Media3** (ExoPlayer, HLS, session) | 1.x stable | TS/HLS/DASH, pistes audio/sous-titres, MediaSession pour télécommande physique |
| Room (+ FTS4) | 2.x stable | catalogue local indexé, recherche hors ligne |
| DataStore | 1.x | préférences |
| Retrofit 3 / OkHttp 5.5 | 5.5.1 (vérifié) | réseau, interceptor de redaction des secrets |
| kotlinx.serialization | stable | pas de réflexion, plus rapide que Moshi/Gson |
| Coil 3 | 3.x | cache images, redimensionnement |
| Hilt **ou** injection manuelle | — | proposition : **injection manuelle** (moins de dépendances, app de taille moyenne) |
| Android Keystore + Tink | — | chiffrement des identifiants sources |
| Ktor server (CIO) ou WebSocket OkHttp | — | serveur AURA Link local sur la TV (voir ARCHITECTURE §5) |
| `minSdk 26`, `targetSdk` = dernier requis par Play | — | couvre les TV Philips récentes |

### C.2 AURA Mobile (Flutter, iOS + Android)

| Choix | Version | Justification |
|---|---|---|
| Flutter stable | 3.50.x (vérifié) | une base UI pour iPhone et Pixel |
| Riverpod | 3.5.0 (vérifié) | état testable, sans `BuildContext` |
| go_router | 18.2.0 (vérifié) | navigation déclarative, deep links |
| Drift (SQLite) | 2.36.0 (vérifié) | requêtes typées, FTS5, migrations |
| flutter_secure_storage | 11.2.0 (vérifié) | Keychain iOS / Keystore Android |
| **Lecteur** : plugin interne `aura_player` (Platform Channels + Texture) | — | Media3 sur Android, AVPlayer sur iOS, API Dart unifiée ; évite la dépendance à `video_player` (pas de choix de pistes fin) |
| Cast : plugin interne `aura_cast` (Cast SDK natif iOS/Android) | — | `flutter_chrome_cast` 2.0.0 existe ; à évaluer, mais un pont natif fin limite le risque de dépendance abandonnée |
| AirPlay : `AVRoutePickerView` natif exposé en vue plateforme | — | API Apple officielle |
| mDNS : `nsd`/`bonsoir` (à évaluer) + scan QR `mobile_scanner` | — | découverte AURA TV |
| dio ou `http` + client API généré depuis OpenAPI | — | contrat unique avec le backend |

### C.3 AURA Cloud (backend)

| Choix | Version | Justification |
|---|---|---|
| Python 3.13 | vérifié | performances, typage |
| FastAPI | 0.168.0 (vérifié) | OpenAPI auto, WebSocket natif |
| Pydantic v2 | 2.14.4 | validation |
| SQLAlchemy 2.1 (async) + asyncpg | 2.1.10 | ORM typé |
| Alembic | 1.20.1 | migrations |
| Uvicorn | 0.56.0 | ASGI |
| PostgreSQL 16 | — | JSONB, contraintes, fiabilité |
| Auth | — | **Proposition** : AURA Cloud émet ses propres jetons (Argon2id + JWT courts + refresh rotatifs), **compatible OIDC** ; « Se connecter avec Apple/Google » via OIDC en étape 5. Un IdP externe (Keycloak/Zitadel) est surdimensionné et coûteux à opérer au départ. Voir ADR-003 |
| Redis | — | **Non retenu au départ** ; ajouté seulement pour le relais WebSocket multi-instance (pub/sub). PostgreSQL `LISTEN/NOTIFY` suffit en mono-instance |
| pytest + httpx + testcontainers | — | tests d'intégration sur vrai PostgreSQL |
| Logs JSON (structlog) + Sentry auto-hébergé **optionnel** (GlitchTip) | — | erreurs sans SaaS payant |

### C.4 Infrastructure et coûts estimés

| Poste | Choix | Coût indicatif |
|---|---|---|
| Hébergement | 1 VPS (2 vCPU / 4 Go) Docker Compose : API + PostgreSQL + Caddy (HTTPS Let's Encrypt automatique) | ~5–10 €/mois |
| Sauvegardes | `pg_dump` chiffré quotidien vers stockage objet S3-compatible | ~1 €/mois |
| Domaine | 1 nom de domaine | ~10–15 €/an |
| Apple Developer Program | obligatoire pour TestFlight / appareil durable | 99 $/an |
| Google Play Console | uniquement pour distribution Play (APK direct possible sans) | 25 $ une fois |
| TMDb | gratuit usage non commercial ; licence requise si commercialisation | 0 € au départ |
| CI | GitHub Actions (runners macOS consomment le quota plus vite) | 0 € dans le quota gratuit, à surveiller |

---

## E. Structure initiale du dépôt

Adaptation de la cible §17 du cahier des charges, avec justifications :

```
aura/
├── apps/
│   ├── mobile/                 # Projet Flutter (ios/ et android/ générés par Flutter — imposé par l'outil)
│   │   ├── lib/                # features/, core/, design/
│   │   └── packages/           # plugins internes : aura_player, aura_cast, aura_link
│   └── tv/                     # Projet Gradle Android TV (modules :app, :core:*, :feature:*)
├── backend/                    # Un seul package Python « aura_cloud » (pyproject.toml)
│   ├── aura_cloud/
│   │   ├── api/  auth/  devices/  sync/  remote/  profiles/  metadata/
│   │   └── db/                 # modèles SQLAlchemy  (« database/ » renommé : convention Python courte)
│   ├── migrations/             # Alembic
│   └── tests/
├── packages/
│   ├── design-tokens/          # Source unique JSON → générée en Kotlin (TV) et Dart (mobile)
│   ├── protocol/               # Schémas AURA Link + OpenAPI (contrat) — remplace « shared-models »
│   └── xtream-fixtures/        # Réponses Xtream anonymisées pour les tests
├── docs/
├── infrastructure/
│   ├── docker/                 # Dockerfile backend, compose dev
│   └── deployment/             # compose prod, Caddyfile, scripts de sauvegarde
├── scripts/                    # génération tokens/clients, bootstrap
├── .github/workflows/          # backend, tv, mobile-android, mobile-ios (macOS)
└── README.md
```

Écarts vs la cible §17 :
- **`backend/app, api, auth…` regroupés dans un package `aura_cloud/`** : un package Python importable unique
  évite les problèmes d'imports relatifs et simplifie les tests.
- **`shared-models` → `protocol/`** : Kotlin, Dart et Python ne peuvent pas partager de code ; on partage
  des **schémas** (OpenAPI + JSON Schema AURA Link) dont on génère les modèles.
- **`api-client` → généré** dans `apps/mobile/packages/aura_api` et dans `apps/tv/core/api` depuis l'OpenAPI.
- **`design-system` → `design-tokens`** : seuls les jetons (couleurs, typo, espacements, durées) sont partageables ;
  les composants sont réimplémentés en Compose et en Flutter.

### Environnements

| Env | Backend | Données | Sources |
|---|---|---|---|
| `dev` | docker compose local | seed de démo **marqué `DEMO`** | source factice locale (serveur mock Xtream + vidéos libres de droits type Blender Open Movies) |
| `test` | CI, PostgreSQL éphémère | fixtures | mock Xtream |
| `prod` | VPS, HTTPS | réelles | sources de l'utilisateur ; données de démo **impossibles** (flag de build) |

Configuration par variables d'environnement (`AURA_ENV`, `DATABASE_URL`, `JWT_SIGNING_KEY`, `TMDB_API_KEY`…),
fichier `.env.example` versionné, `.env` ignoré par Git, secrets de prod dans le gestionnaire de secrets de CI / fichier root-only sur le VPS.

---

## Proposition concrète de démarrage

Je propose de valider en une fois les points suivants, puis d'enchaîner **Étape 0 (fin) + Étape 1** :

1. **Valider l'architecture** (ARCHITECTURE.md) et les 7 décisions de DECISIONS.md.
2. **Débloquer l'environnement** :
   - autoriser `dl.google.com` (Google Maven / SDK Android) dans l'environnement cloud pour compiler l'app TV ici, **ou** accepter que les APK soient produits par GitHub Actions ;
   - iOS : confirmer que vous avez un Mac avec Xcode (ou accepter une CI macOS) et un compte Apple Developer.
3. **Me communiquer** : modèle exact du téléviseur Philips + version Android TV, modèle et version iOS de l'iPhone, modèle du Pixel.
4. **Étape 1 — prototype visuel** (aucune donnée réelle, contenu de démo marqué) :
   - 1a. Maquettes HTML haute fidélité (TV 1920×1080 + mobile) publiées pour validation rapide de la direction artistique ;
   - 1b. puis prototype **Compose for TV** navigable à la télécommande (accueil, fiche film, fiche série, lecteur visuel), APK installable sur la Philips pour juger focus et lisibilité à distance ;
   - 1c. prototype Flutter (accueil, fiches, télécommande visuelle).
   Critère de sortie : vous validez la DA et la navigation sur la vraie TV.

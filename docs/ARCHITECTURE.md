# AURA — Architecture (proposition v0.1)

> Statut : **à valider**. Rien n'est implémenté.

## 1. Schéma global

```
                               Internet
   ┌───────────────────────────────────────────────────────────────────┐
   │                                                                   │
   │   ┌─────────────────┐        ┌──────────────────────────────┐     │
   │   │ Source Xtream   │        │ AURA Cloud (VPS, HTTPS)      │     │
   │   │ (fournisseur de │        │  FastAPI ─ PostgreSQL        │     │
   │   │  l'utilisateur) │        │  • comptes / profils         │     │
   │   └──────▲──────────┘        │  • appareils / appairage     │     │
   │          │ flux vidéo +      │  • sync (journal d'événements)│    │
   │          │ catalogue         │  • relais WebSocket (secours) │    │
   │          │ (direct, jamais   │  • proxy métadonnées TMDb     │    │
   │          │  via le Cloud)    │  • coffre chiffré (blob opaque)│   │
   │          │                   └──────▲──────────────▲─────────┘    │
   └──────────┼──────────────────────────┼──────────────┼──────────────┘
              │                 REST+WSS │              │ REST+WSS
   Réseau     │                          │              │
   domestique │                          │              │
   ┌──────────┼──────────────────────────┼──────────────┼─────────────┐
   │   ┌──────┴─────────┐   AURA Link     ┌┴──────────────┴──┐         │
   │   │  AURA TV       │◄═══════════════►│  AURA Mobile     │         │
   │   │  (Kotlin,      │  WebSocket TLS  │  (Flutter,       │         │
   │   │   Compose TV,  │  local, mDNS    │   iPhone + Pixel)│         │
   │   │   Media3)      │                 └───┬───────┬──────┘         │
   │   └────────────────┘                     │Cast   │AirPlay / DLNA  │
   │                                    ┌─────▼──┐ ┌──▼─────────┐      │
   │                                    │Chromecast│ │Apple TV / │      │
   │                                    │ / GTV   │ │renderer    │      │
   │                                    └─────────┘ └────────────┘      │
   └───────────────────────────────────────────────────────────────────┘
```

Règles :
- **Le flux vidéo ne transite jamais par AURA Cloud.**
- **Les identifiants de source ne quittent jamais l'appareil en clair** (ni vers le Cloud, ni vers TMDb, ni dans AURA Link, ni dans une URL Cast/DLNA quand évitable — voir SECURITY.md §4).
- Le Cloud est facultatif pour lire : sans réseau Internet, la TV lit ses sources ; la sync reprend ensuite.

## 2. Architecture AURA TV (Kotlin)

Architecture en couches, flux de données unidirectionnel (UDF), modules Gradle :

```
:app                     point d'entrée, navigation, injection
:core:designsystem       thème Compose TV (jetons générés), composants focusables
:core:model              modèles de domaine (MediaItem, Channel, Progress…)
:core:database           Room (catalogue, EPG, progression locale, outbox de sync)
:core:network            OkHttp/Retrofit, intercepteur de redaction des secrets
:core:security           Keystore + Tink (identifiants sources)
:core:player             façade AuraPlayer sur Media3 (pistes, erreurs, reprise)
:core:sync               client sync Cloud (outbox, pull différentiel)
:core:link               serveur AURA Link local (WebSocket TLS) + mDNS
:connector:xtream        connecteur Xtream Codes (implémente SourceConnector)
:feature:home | movies | series | live | search | player | settings | pairing
```

- **UI** : écrans Compose → `ViewModel` (StateFlow d'état immuable) → `UseCase`/`Repository`.
- **Repository** = source de vérité locale (Room) ; le réseau alimente la base, l'UI observe la base (offline-first).
- **SourceConnector** (interface) : `testConnection()`, `accountInfo()`, `fetchCategories(kind)`, `streamCatalog(kind): Flow<RawItem>`, `epg()`, `resolvePlayback(itemRef): PlaybackRequest`. D'autres connecteurs (M3U, Jellyfin…) pourront s'ajouter sans toucher aux features.
- **Lecture** : `PlayerActivity` dédiée, `MediaSession` (touches média de la télécommande), sauvegarde de position toutes les 10 s + à la pause/sortie.

## 3. Architecture AURA Mobile (Flutter)

```
lib/
  core/        config, router (go_router), di (Riverpod), db (Drift), api (client généré), security
  design/      jetons générés + composants (AuraPoster, AuraRail, AuraButton…)
  features/    home/ movies/ series/ live/ search/ player/ remote/ cast/ profiles/ devices/ settings/
packages/
  aura_player/ Dart API + Android (Media3) + iOS (AVPlayer) via Platform Channels + Texture
  aura_cast/   Dart API + Cast SDK Android/iOS ; AirPlay (iOS) ; DLNA (étape 7)
  aura_link/   client AURA Link (WebSocket, découverte mDNS, appairage QR)
```

- Le connecteur Xtream est réimplémenté en Dart (même contrat que Kotlin, testé contre les mêmes fixtures `packages/xtream-fixtures`).
- Couche **CastManager** commune (voir §5.3) exposant des `RenderTarget` avec capacités.

## 4. Architecture AURA Cloud (FastAPI)

```
aura_cloud/
  main.py            création app, middlewares (request-id, logs JSON, CORS restreint)
  auth/              inscription, login (Argon2id), JWT accès 15 min, refresh rotatif, rate limiting
  profiles/          CRUD profils
  devices/           enregistrement, appairage, révocation
  sync/              journal d'événements, push/pull différentiel
  remote/            relais WebSocket authentifié (secours d'AURA Link)
  metadata/          proxy TMDb (clé serveur, cache, aucune donnée utilisateur envoyée hormis titre/année)
  vault/             blob chiffré côté client (opaque pour le serveur)
  db/                modèles SQLAlchemy, session
```

Services : API (Uvicorn, 1–2 workers), PostgreSQL, Caddy (TLS). Redis seulement si l'API passe à plusieurs instances.

## 5. Communication entre appareils (AURA Connect / AURA Link)

### 5.1 Découverte
1. AURA TV annonce `_aura-link._tcp` en mDNS (nom, id appareil, version protocole, empreinte du certificat).
2. Le mobile liste les TV trouvées ; si mDNS est bloqué → scan du **QR code** affiché sur la TV (contient IP:port, id, empreinte, code).

### 5.2 Appairage (une fois par couple d'appareils)
1. La TV génère une paire de clés et un certificat auto-signé à l'installation (Keystore).
2. La TV affiche un **code à 6 chiffres** + QR (validité 2 min, 5 essais max).
3. Le mobile ouvre une connexion TLS (**épinglage de l'empreinte** issue du mDNS/QR) et envoie le code (échange de type PAKE/SPAKE2 recommandé pour ne pas exposer le code ; alternative v1 : code + vérification d'empreinte).
4. Échange de clés appareil ; la TV enregistre le mobile ; si les deux sont connectés au même compte AURA, l'association est aussi déclarée au Cloud (`DevicePairing`) pour permettre la révocation et le relais distant.

### 5.3 Session
- WebSocket TLS local ; messages JSON versionnés (`packages/protocol/aura-link.schema.json`) :
  `hello`, `key` (up/down/left/right/ok/back/home/menu), `media` (play/pause/seek/ff/rw/stop), `channel` (+/-/numéro), `open` (`{ itemId interne stable, profileId }`), `search.text`, `state` (TV → mobile : écran, lecture, position, pistes), `ping`.
- **Aucun identifiant de source dans les messages** : la TV résout `itemId` dans sa propre base et sa propre source.
- Heartbeat 5 s, reconnexion exponentielle, file de commandes idempotentes (id de commande) pour tolérer un Wi-Fi instable.
- Repli : si le lien local tombe, relais via `wss://cloud/remote` (authentifié, autorisé par `DevicePairing`).

### 5.4 Diffusion — gestionnaire de capacités
```
RenderTarget { id, name, protocol: AURA_LINK | CAST | AIRPLAY | DLNA,
               formats: Set<Container/Codec>, canSeek, canVolume, canPause, connection }
```
Ordre de préférence : **AURA Link** (la TV lit elle-même, aucun secret exposé) → **Cast** (si format OK) → **AirPlay** (iOS, si format OK) → **DLNA** (si `GetProtocolInfo` confirme le format). Les cibles incompatibles sont masquées ou grisées avec la raison.

## 6. Synchronisation (AURA Sync)

Modèle : **journal d'événements par compte + état matérialisé**.

- Chaque appareil écrit localement puis place un événement dans une **outbox** : `{event_id (UUIDv7), device_id, profile_id, entity, entity_key, op, payload, client_ts, lamport}`.
- `POST /sync/push` (lot, idempotent par `event_id`) ; `GET /sync/pull?since=<curseur>` retourne les changements postérieurs (synchronisation différentielle, curseur = séquence serveur monotone).
- Notification temps réel « il y a du nouveau » via WebSocket ; sinon pull au démarrage/retour au premier plan.

Résolution des conflits par entité :

| Entité | Règle |
|---|---|
| WatchProgress | garder l'événement au `client_ts` le plus récent **mais** une position « terminé » n'est annulée que par une lecture postérieure ; une ancienne donnée n'écrase jamais une plus récente |
| Favorite | ensemble LWW (ajout/suppression horodatés, tombstones) |
| Preferences / organisation accueil | LWW par clé |
| Profile | LWW par champ ; suppression = tombstone prioritaire |
| History | append-only, dédoublonnage par (item, jour) |

Horloges : `client_ts` corrigé par le décalage mesuré avec l'heure serveur à chaque échange ; Lamport en départage.

Identité des contenus entre appareils : l'`itemId` interne = `hash(source_fingerprint, kind, provider_key normalisée)` où `source_fingerprint` = hash salé de l'URL serveur + nom d'utilisateur (jamais le mot de passe). Deux appareils ayant la même source obtiennent le même identifiant sans que le Cloud connaisse la source.

## 7. Modèle de données (Cloud — PostgreSQL)

Le catalogue (Movie/Series/Episode/Channel) vit **sur les appareils** (Room/Drift) ; le Cloud ne stocke que des références (`item_id` + instantané d'affichage : titre, affiche TMDb, durée) pour afficher « Reprendre » sur un appareil qui n'a pas encore importé la source.

```
users(id uuid pk, email citext unique, password_hash, created_at, deleted_at)
profiles(id uuid pk, user_id fk→users on delete cascade, name, avatar, is_primary bool,
         created_at, updated_at, deleted_at)          unique(user_id, name) ; partial unique(user_id) where is_primary
devices(id uuid pk, user_id fk, kind enum(tv,ios,android), name, model, os_version,
        public_key, last_seen_at, revoked_at)          index(user_id)
device_pairings(id pk, user_id fk, controller_device_id fk→devices, target_device_id fk→devices,
                created_at, revoked_at)                unique(controller, target) where revoked_at is null
sessions(id pk, device_id fk, refresh_hash, expires_at, rotated_from)
provider_sources(id uuid pk, user_id fk, kind enum(xtream,…), label, fingerprint,
                 vault_blob bytea /* chiffré côté client, opaque */, created_at, updated_at)
media_refs(item_id text pk, source_id fk, kind enum(movie,series,episode,channel),
           title, year, tmdb_id null, poster_path null, duration_s null, series_item_id null,
           season int null, episode int null)          -- instantané d'affichage, pas le catalogue
favorites(profile_id fk, item_id fk→media_refs, created_at, deleted_at)    pk(profile_id,item_id)
watch_progress(profile_id fk, item_id fk, position_ms, duration_ms, completed bool,
               client_ts, device_id fk, updated_seq bigint)               pk(profile_id,item_id)
history(id pk, profile_id fk, item_id fk, watched_at, device_id)          index(profile_id, watched_at desc)
playback_sessions(id pk, profile_id, device_id, item_id, started_at, ended_at, last_state jsonb)
user_preferences(profile_id fk, key text, value jsonb, client_ts)        pk(profile_id,key)
sync_events(seq bigserial pk, user_id fk, event_id uuid unique, device_id, profile_id null,
            entity, entity_key, op, payload jsonb, client_ts, received_at) index(user_id, seq)
```

Côté appareils (Room/Drift), en plus : `sources`, `categories`, `movies`, `series`, `seasons`, `episodes`,
`channels`, `epg_programs(channel_id, start, end, title…)` index `(channel_id, start)`, table FTS sur les titres,
`provider_id_map(item_id ↔ provider_key, last_seen_import)` pour détecter disparitions/renommages, `outbox`.

## 8. API (esquisse — détail dans API.md à l'étape 2)

REST `/v1` : `/auth/{register,login,refresh,logout}`, `/users/me` (GET, DELETE = suppression de compte),
`/profiles`, `/devices`, `/devices/pair`, `/devices/{id}/revoke`, `/sync/push`, `/sync/pull`,
`/favorites`, `/history`, `/progress`, `/preferences`, `/sources` (blob chiffré), `/metadata/search`.
WebSocket : `/v1/ws` (notifications sync, état des appareils) et `/v1/remote/{target_device_id}` (relais),
authentifiés par jeton d'accès au handshake + vérification de `device_pairings`.

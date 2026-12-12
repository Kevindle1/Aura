# AURA — Registre des décisions techniques (ADR)

Statuts : **Proposée** → Acceptée / Rejetée / Remplacée.

| ADR | Décision | Statut | Alternative écartée |
|---|---|---|---|
| 001 | App TV native Kotlin + Compose for TV (tv-material), pas Leanback ni Flutter | Proposée | Leanback (en fin de vie), Flutter TV (focus D-pad et Media3 moins maîtrisés) |
| 002 | Mobile Flutter unique iOS+Android, lecteur et Cast via plugins internes natifs | Proposée | `video_player` (pistes audio/sous-titres insuffisantes), deux apps natives (coût ×2) |
| 003 | Auth émise par AURA Cloud (Argon2id + JWT + refresh rotatif), connexion OIDC Apple/Google ajoutée ensuite | Proposée | IdP auto-hébergé Keycloak/Zitadel (coût d'exploitation), Auth0/Firebase (SaaS, dépendance) |
| 004 | Catalogue stocké sur les appareils ; le Cloud ne stocke que des références et des données d'usage | Proposée | Import du catalogue côté serveur (exigerait les identifiants côté serveur → interdit) |
| 005 | iOS : AVPlayer pour HLS/MP4 ; repli libmpv/VLCKit pour MPEG-TS/AC3 à décider à l'étape 4 après tests sur vos sources réelles | Proposée | Promettre une compatibilité universelle avec AVPlayer seul |
| 006 | Sync par journal d'événements + règles de conflit par entité ; pas de Redis au départ | Proposée | CRDT complet (surdimensionné), Firebase/Supabase (SaaS) |
| 007 | Jetons de design partagés (JSON → Kotlin/Dart générés) ; composants réimplémentés par plateforme | Proposée | Bibliothèque UI partagée (impossible entre Compose et Flutter) |

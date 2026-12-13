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
| 008 | Deux saveurs Gradle `demo` / `prod` : les contenus de démo (marqués DÉMO, médias Blender CC-BY) n'existent que dans `demo` ; `prod` ne contient aucun contenu fictif | Acceptée (prototype) | Indicateur à l'exécution (le code et les images de démo seraient livrés en production) |
| 009 | `compileSdk 37.2` (exigé par navigation 2.10 et Coil 3.7), `minSdk 26`, `targetSdk 36` | Acceptée (prototype) | Rétrograder navigation/Coil |
| 010 | Miroir Google officiel de Maven Central déclaré avant `mavenCentral()` (limitation 429 de Maven Central depuis le conteneur) | Acceptée | Proxy Maven auto-hébergé |
| 011 | Composants absents ou expérimentaux de tv-material (filtres, chips) réimplémentés dans `core/designsystem` | Acceptée | API expérimentales (`FilterChip`) susceptibles de changer |
| 012 | Injection de dépendances manuelle (`AppContainer`) tant que le graphe reste petit ; Hilt réévalué à l'étape 3 | Acceptée (prototype) | Hilt dès le prototype (kapt/ksp, temps de build) |
| 013 | Plateformes (Netflix, Prime Video, Disney+, Canal+, HBO Max, Apple TV, Paramount+) : cartes et pages **dans la mise en page AURA**, aux couleurs de la plateforme, nom en texte ; pas de copie de leur interface ni de logos officiels embarqués | Acceptée | Reproduire l'interface de chaque service (contrefaçon d'identité visuelle, risque juridique) |
| 014 | Numérotation des chaînes : plan Freebox **officiel** (PDF Free du 8/12/2026) converti en table embarquée par script ; bloc adulte exclu ; correspondance par nom normalisé pour les chaînes des sources | Acceptée | Numéros saisis à la main / listes de sites tiers (incohérentes entre elles) |

# AURA — Sécurité (proposition v0.1)

## 1. Principes
1. Le backend ne voit jamais un mot de passe de source ni un flux vidéo.
2. Moindre privilège : chaque requête est autorisée par **utilisateur → profil → appareil**.
3. Secrets jamais dans Git, jamais dans les logs, jamais dans une URL envoyée à un tiers quand c'est évitable.

## 2. Identifiants des sources
- **TV / Android** (implémenté, ADR 016) : chiffrés AES-256-GCM avec une clé Android Keystore non exportable (`KeystoreVault`). Sur disque : `sources.json` sans aucun secret ; `secrets/<id>.bin` et `cache/<id>.bin` chiffrés. `allowBackup=false`. Jellyfin/Emby : le mot de passe sert une seule fois à obtenir un jeton ; seul le jeton est conservé.
- Cache du catalogue : **chiffrement par enveloppe** (`SealedFiles`) — clé de données AES-256 aléatoire scellée par la clé Keystore, contenu chiffré AES-GCM par blocs de 256 Kio (index et dernier bloc authentifiés : toute altération ou troncature est détectée et le cache est ignoré puis resynchronisé). Permet de lire / écrire des catalogues de plusieurs dizaines de Mo sans les charger entièrement en mémoire.
- **Contrôle parental** : le code à 4 chiffres n'est jamais stocké ; seule une empreinte PBKDF2-HMAC-SHA256 salée (60 000 itérations) est écrite dans `parental.json`. Après 5 erreurs, 30 s d'attente. Les contenus adultes sont masqués à chaque démarrage. Limite assumée : un code à 4 chiffres protège des enfants, pas d'un attaquant ayant accès au stockage de l'appareil.
- Progression et « Ma liste » (`progress.json`, `favorites.json`) : identifiants AURA opaques et positions uniquement, aucun secret ni URL.
- Les messages d'erreur des connecteurs ne contiennent jamais d'URL (test automatisé `unreachableServerMessageHasNoCredentials`) ; `SourceSecrets.toString()` est masqué ; le formulaire masque le mot de passe et le paramètre `password=` des adresses.
- Aucun secret n'est envoyé ailleurs qu'au serveur de la source choisi par l'utilisateur (pas d'AURA Cloud, pas de TMDb). La lecture se fait directement entre le téléviseur et ce serveur : AURA ne relaie aucun flux.
- HTTP en clair autorisé (serveurs locaux, IPTV) : chaque source HTTP est signalée « Connexion non chiffrée » dans Réglages.
- **iOS** : Keychain (`kSecAttrAccessibleAfterFirstUnlockThisDeviceOnly`).
- **Synchronisation optionnelle des sources** (étape 5+) : coffre chiffré de bout en bout.
  Clé de coffre aléatoire, chiffrée par une clé dérivée d'une **phrase de récupération** (Argon2id) et par la clé publique de chaque appareil associé. Le serveur ne stocke que `vault_blob` opaque. Perdre la phrase = perdre le coffre (assumé, documenté à l'utilisateur).
- Les URLs Xtream contiennent `username/password` dans le chemin : un **intercepteur de redaction** remplace ces segments par `***` dans tous les logs, rapports de crash et messages d'erreur affichés.

- **Signature de l'APK** : la clé de publication n'est jamais versionnée (`*.jks`, `keystore.properties` ignorés par Git) ; elle est fournie par variables d'environnement (`AURA_KEYSTORE_FILE`, `AURA_KEYSTORE_PASSWORD`, `AURA_KEY_ALIAS`, `AURA_KEY_PASSWORD`) ou par un fichier local. Sans clé, l'APK release est signé avec la clé de débogage et le build l'annonce.

## 3. Comptes et sessions
- Mots de passe : Argon2id ; jeton d'accès JWT 15 min ; refresh token opaque rotatif (détection de réutilisation → révocation de la famille).
- Limitation des tentatives (par IP et par compte), verrouillage progressif.
- Révocation d'appareil : invalide ses refresh tokens, ses appairages et ferme ses WebSockets.
- Suppression de compte : effacement définitif des données en ≤ 30 jours (sauvegardes incluses par rotation).

## 4. Diffusion et exposition des URLs
Problème : Google Cast, AirPlay et DLNA exigent que le **récepteur** télécharge le flux lui-même ; avec Xtream, l'URL contient les identifiants.
- **AURA Link (vers AURA TV)** : aucun problème, la TV résout le contenu avec sa propre source.
- **Cast / AirPlay / DLNA** : l'URL avec identifiants serait remise à un appareil tiers. Options :
  a) refuser la diffusion pour ces sources (le plus sûr) ;
  b) **proxy local éphémère sur le téléphone** (`http://ip-locale:port/jeton-aléatoire`) qui relaie le flux sur le LAN : les identifiants ne quittent pas le téléphone, le jeton expire à la fin de la session ; coût : batterie, le téléphone doit rester allumé ;
  c) diffusion avec URL directe après **avertissement explicite et consentement** par source.
  Recommandation : (a) par défaut + (b) à évaluer à l'étape 7. Le backend n'est **jamais** utilisé comme proxy.

## 5. AURA Link
TLS avec épinglage du certificat de la TV, appairage par code à usage unique (2 min, 5 essais), clés par appareil, commandes refusées sans appairage valide, aucune commande d'administration (ajout de source, suppression) acceptée à distance sans confirmation sur la TV.

## 6. Backend
HTTPS obligatoire (Caddy), en-têtes de sécurité, CORS fermé, validation Pydantic stricte, requêtes paramétrées (ORM), logs JSON sans PII (emails hachés), sauvegardes chiffrées quotidiennes avec test de restauration mensuel, dépendances auditées (`pip-audit`, Dependabot).

## 7. TMDb
Clé API côté serveur uniquement. Seuls titre et année (et type) sont envoyés à TMDb, jamais l'URL de source ni l'identité de l'utilisateur.

## 8. Mise à jour de l'application
- Manifeste et APK téléchargés uniquement en **HTTPS** ; l'empreinte **SHA-256** du manifeste est vérifiée avant toute installation (fichier supprimé sinon).
- Installation par `PackageInstaller` avec confirmation de l'utilisateur (permission `REQUEST_INSTALL_PACKAGES`, accordée par l'utilisateur dans « Sources inconnues »).
- Android refuse toute mise à jour signée par une autre clé que celle de l'APK installé : la clé de signature release ne doit jamais être dans le dépôt.
- Aucun identifiant ni jeton n'est envoyé au serveur de mises à jour.

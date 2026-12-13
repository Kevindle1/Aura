# AURA

Écosystème multimédia multi-écrans : AURA TV (Android TV / Google TV), AURA Mobile (iPhone + Android),
AURA Cloud (synchronisation) et AURA Connect (télécommande, appairage, diffusion).

**État :** l'application **AURA TV** (Android TV / Google TV) est installable. Mobile et Cloud : prévus.
Détail fonctionnalité par fonctionnalité dans [docs/ROADMAP.md](docs/ROADMAP.md).

## Installer AURA TV sur un téléviseur (Android TV / Google TV)

AURA ne fournit aucun contenu : vous ajoutez vos propres sources (M3U, Xtream Codes, Jellyfin, Emby).

### 1. Installer l'application Downloader (une seule fois)

1. Sur le téléviseur, ouvrez le **Google Play Store**, cherchez **Downloader** (icône orange, éditeur AFTVnews), installez-la. Elle est gratuite.
2. Autorisez Downloader à installer des applications :
   - **Google TV** : *Paramètres › Système › À propos* → cliquez **7 fois** sur *Build du système Android TV*
     (message « Vous êtes développeur »), puis *Paramètres › Applications › Sécurité et restrictions ›
     Sources inconnues* → activez **Downloader**.
   - **Android TV** (ex. Philips, Sony) : *Paramètres › Préférences de l'appareil › Sécurité et restrictions ›
     Sources inconnues* → activez **Downloader**.

   Les libellés peuvent varier légèrement selon le modèle.

### 2. Télécharger et installer AURA

1. Ouvrez **Downloader**. Dans le champ *Enter a URL…*, tapez :

   ```
   github.com/kevindle1/aura/releases/latest/download/aura-tv.apk
   ```

2. Sélectionnez **Load** (ou **Go**). Le téléchargement (≈ 3 Mo) démarre.
3. À l'écran d'Android, choisissez **Installer**, puis **Ouvrir**. Downloader propose ensuite de supprimer
   le fichier téléchargé : vous pouvez accepter.
4. Si la page d'un site s'affiche au lieu du téléchargement, retapez l'adresse en ajoutant `https://` au début.

### 3. Premier lancement

- L'accueil affiche **Bienvenue dans AURA** : choisissez **Ajouter une source** (ou *Réglages › Sources*).
- Vos identifiants sont chiffrés sur le téléviseur ; ils ne sont jamais envoyés à AURA.

### 4. Mises à jour

*Réglages › Mise à jour* indique si une nouvelle version existe : **Télécharger et installer**.
La première fois, Android demande d'autoriser AURA à installer des applications (même réglage
*Sources inconnues* que ci-dessus, pour **AURA**). L'empreinte de chaque version est vérifiée avant
l'installation ; vos sources, favoris et reprises sont conservés.

> Toutes les versions publiées : onglet [Releases](https://github.com/kevindle1/aura/releases).
> Publier une version (développeurs) : [apps/tv/README.md](apps/tv/README.md#publier-une-mise-à-jour-réglages--mise-à-jour).

## Documentation

| Document | Contenu |
|---|---|
| [docs/AUDIT.md](docs/AUDIT.md) | Analyse, risques, choix techniques, structure du dépôt, proposition de démarrage |
| [docs/ARCHITECTURE.md](docs/ARCHITECTURE.md) | Schéma global, TV, mobile, backend, AURA Link, synchronisation, modèle de données |
| [docs/ROADMAP.md](docs/ROADMAP.md) | Étapes, dépendances, critères de validation |
| [docs/SECURITY.md](docs/SECURITY.md) | Protection des identifiants, sessions, diffusion |
| [docs/UX.md](docs/UX.md) | Direction artistique, wireframes TV/mobile, télécommande, fiches |
| [docs/DECISIONS.md](docs/DECISIONS.md) | Registre des décisions techniques (ADR) |

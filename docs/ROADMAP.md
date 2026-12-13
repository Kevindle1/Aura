# AURA — Plan de développement

Légende d'état (appliquée à chaque fonctionnalité) : **Prévue · En développement · Implémentée · Testée · Validée sur appareil réel**.

| Étape | Contenu | Dépend de | Critères de validation | Où ça se teste |
|---|---|---|---|---|
| **0 — Audit** | Audit, architecture, ADR, structure du dépôt | — | Vous validez AUDIT/ARCHITECTURE/DECISIONS | — |
| **1 — Prototype visuel** | 1a maquettes HTML TV+mobile ; 1b prototype Compose TV navigable (accueil, fiche film, fiche série, lecteur visuel) ; 1c prototype Flutter (accueil, fiches, télécommande visuelle). Données de démo marquées `DEMO` | 0 | DA validée ; navigation D-pad fluide et lisible **sur la Philips** ; aucune perte de focus | Navigateur ; TV réelle ; iPhone/Pixel |
| **2 — Socle** | Backend (FastAPI, PostgreSQL, Alembic, auth, profils, appareils), CI GitHub Actions (backend, APK TV, APK mobile, build iOS macOS), génération jetons + clients OpenAPI, Docker compose dev | 1 | Tests backend verts en CI ; OpenAPI publiée ; APK de debug générés par la CI | Conteneur + CI |
| **3 — Sources & catalogue** | Connecteur Xtream (Kotlin + Dart), import en streaming, dédoublonnage, ID stables, EPG XMLTV, TMDb via backend | 2 | Import d'un catalogue de 100k éléments sans gel d'UI ; aucun secret dans les logs (test automatisé) | Mock Xtream en CI ; votre source réelle sur la TV |
| **4 — Lecteur** | Media3 TV + mobile Android, AVPlayer iOS, pistes audio/sous-titres, ratio, reprise, gestion d'erreurs ; décision ADR-005 | 3 | Matrice formats × appareils remplie à partir de vos flux réels | Appareils réels obligatoires |
| **5 — Sync** | Outbox, push/pull, conflits, profils, favoris, historique, progression, préférences d'accueil | 2, 4 | Tests de conflits automatisés ; scénario TV → iPhone → Pixel validé à la main | CI + appareils |
| **6 — Télécommande** | AURA Link (mDNS, QR, appairage, TLS), AURA Remote (D-pad, média, chaînes, recherche, état), relais Cloud | 5 | Latence touche → TV < 150 ms en Wi-Fi ; reconnexion auto ; révocation effective | Appareils réels |
| **7 — Diffusion** | Gestionnaire de capacités ; Google Cast (Android puis iOS) ; AirPlay (iOS) ; DLNA ; décision proxy local (SECURITY §4) | 6 | Chaque protocole testé séparément sur matériel réel ; cibles incompatibles masquées | Appareils réels |
| **8 — Finalisation** | Performance, audit sécurité, accessibilité, documentation, APK signés, TestFlight | 7 | Checklist release ; sauvegarde/restauration testée | Tous |

## Ordre interne de l'étape 1 (proposé pour démarrer)
1. `packages/design-tokens/tokens.json` (palette du cahier des charges, échelle typo TV/mobile, espacements, durées d'animation).
2. Maquettes HTML haute fidélité TV 1920×1080 : accueil, fiche film, fiche série, lecteur ; mobile : accueil, fiche, télécommande.
3. Prototype Compose for TV avec ces écrans et contenus de démo libres de droits.
4. Prototype Flutter.

## État de l'étape 1b — prototype Compose TV (`apps/tv`, 13/12/2026)

L'étape 1a (maquettes HTML) a été sautée à votre demande : la DA est évaluée directement sur le prototype TV.

| Fonctionnalité | État | Preuve |
|---|---|---|
| Jetons de design générés (`tokens.json` → `AuraTokens.kt`) | Testée | Vérification en CI que le fichier généré est à jour |
| Accueil immersif (à la une, reprise, rangées, direct, fond en fondu) | Testée | Captures 01–03, tests de navigation D-pad (Robolectric) |
| Onglets Films / Séries (grille + genres) | Implémentée | Capture 04 |
| Recherche (insensible aux accents) | Implémentée | Test logique ; pas de capture |
| Direct (liste des chaînes + programme en cours / suivant) | Testée | Capture 05, test `ChannelTest` |
| Fiche film (Reprendre / Depuis le début / Ma liste, suggestions) | Testée | Capture 06, test de navigation |
| Fiche série (prochain épisode, saisons, épisodes) | Testée | Capture 07, test logique |
| Lecteur Media3 (contrôles, ±10 s, pistes audio/sous-titres, format) | Implémentée | Capture 08 (contrôles seulement) ; **lecture réelle non vérifiée** |
| Sauvegarde de la progression (toutes les 10 s + à la sortie) | Testée | Règle de fusion + fichier `progress.json` relu après redémarrage (`StorageTest`, `ParentalUiTest`) ; non vérifié sur appareil |
| Variante `prod` sans contenu fictif (états vides) | Testée | Capture 09, `assembleProdRelease` |
| Rangée « Plateformes » à l'accueil + carte AURA (catalogue complet) | Testée | Capture 10, test de navigation |
| Pages plateforme aux couleurs de la plateforme ; catalogue complet | Testée | Captures 11–13, tests du modèle |
| Filtre par plateforme dans Films / Séries | Implémentée | Capture 14 |
| Numérotation Freebox officielle (763 numéros, univers 100/200/…) | Testée | `ChannelPlanTest` |
| Direct : saisie du numéro, univers, 63 → Netflix | Testée | Capture 15, test de navigation |
| Lecteur direct : zapping ▲▼ / CH±, bandeau d'infos | Implémentée | Capture 16 (bandeau seul) ; zapping non testé sur appareil |
| Guide des programmes en grille (2 h visibles, ligne « maintenant », numéros, 26 → guide) | Testée | Captures 17–18, `GuideTest`, test de navigation |
| Réglages > Sources : choix du type, formulaire, « Tester et ajouter », synchroniser, supprimer | Testée | Captures 19–24, `SourcesUiTest` (serveur local de test) |
| Source **M3U / M3U8** (direct, films, séries par S01E02, guide `url-tvg` ou XMLTV choisi, .xml.gz) | Testée | `M3uTest`, `XmltvTest`, `ConnectorsTest` sur serveur simulé ; **aucune playlist réelle essayée** |
| Source **Xtream Codes** (direct, films, séries + épisodes à la demande, guide xmltv.php, compte expiré) | Testée | `ConnectorsTest` sur réponses simulées ; **aucun serveur réel essayé** |
| Source **Jellyfin / Emby** (films, séries, épisodes, lecture directe) | Testée | `ConnectorsTest` sur réponses simulées ; direct (Live TV) **Prévue** |
| Chiffrement des secrets (Keystore AES-GCM) | Implémentée | Contrat testé avec un coffre de test (Robolectric n'a pas de Keystore) ; **non vérifié sur appareil** |
| Démo remplacée par les vraies sources dès la première ajoutée | Testée | `SourcesUiTest` |
| Lecture réelle des flux des sources (TS, HLS, MKV…) | **Prévue** | À valider sur la Philips avec vos sources |
| Progression / « Ma liste » persistantes (fichiers de l'appareil, 2 000 reprises max.) ; reprise d'un épisode après redémarrage | Testée | `StorageTest`, `ScaleAndResumeTest`, `ParentalUiTest` ; non vérifié sur appareil |
| Gros catalogues : lecture JSON / M3U en flux, Jellyfin paginé, cache chiffré par blocs, recherche indexée | Testée | `ScaleAndResumeTest` : 100 000 films + 20 000 chaînes + 10 000 séries sous 256 Mo (ajout ≈ 2,3 s, relecture ≈ 0,7 s, recherche ≈ 0,4 s sur la machine de build) ; **à mesurer sur la Philips** |
| Contrôle parental : contenus adultes masqués par défaut, code à 4 chiffres (PBKDF2), blocage 30 s après 5 erreurs | Testée | `ParentalTest`, `ParentalUiTest`, captures 25–27 ; détection par catégories/drapeaux, **non exhaustive** |
| Build de production : version 0.2.0, signature par clé externe (variables d'environnement ou `keystore.properties` hors Git), règles R8 kotlinx-serialization | Implémentée | APK release construit et signé avec une clé de test, sérialiseurs vérifiés dans le dex ; **APK minifié non lancé sur un appareil** (pas d'émulateur ici) |
| Catégories et pays masquables (Réglages › Catégories), « Tout afficher » | Testée | `CatalogFilterTest` (dont relecture après redémarrage), `FeaturesUiTest`, capture 28 |
| Films en double regroupés (Standard / VOSTFR / 4K) avec choix de version sur la fiche | Testée | `CatalogFilterTest`, capture 29 ; détection par libellés du titre, **non exhaustive** |
| Chaînes favorites (appui long sur OK), filtre « Favoris », favoris en tête de l'accueil | Testée | `CatalogFilterTest`, capture 30 ; appui long **non vérifié sur la télécommande Philips** |
| Lecteur : liste des chaînes (◀ pendant le direct), épisode suivant automatique, reconnexion auto, langues préférées, pause en veille | Implémentée | Captures 31–32 ; **comportement réel du flux non vérifié** |
| Synchro automatique (> 12 h, au démarrage et au retour), progression d'import affichée, squelettes de chargement | Testée | `SourcesUiTest`, tests `core:sources` |
| Mise à jour de l'app depuis Réglages (HTTPS + SHA-256 + même clé de signature) | Testée | `AppUpdaterTest` (APK falsifié refusé, HTTP refusé), capture 33 ; **installation réelle non vérifiée** ; adresse de publication **à choisir** |
| Passe design (voile de la barre d'onglets, fonds ambiants, affiches de repli teintées, état vide avec action) | Implémentée | Captures 01–33 relues |
| Installation sur la Philips (Downloader → Releases GitHub) et premier lancement | **Validée sur appareil réel** | 13/12/2026 : APK 0.2.2 signé installé et lancé ; défaut trouvé (accueil vide mal affiché sans source), corrigé en 0.2.3 avec tests de régression (captures 34–35) |
| Écran de bienvenue animé avant la première source (fond aurore, logo AURA révélé, panneaux Direct / Guide / Films et séries en 3D, bouton « Ajouter une source » focalisé) | **Validée sur appareil réel** | 13/12/2026 : 0.2.5 affichée sur la Philips (photo), mise en page conforme aux captures 09 et 34 ; test `prodFirstLaunchShowsWelcome` |
| Gros abonnement Xtream : ajout sans attendre le guide, guide en arrière-plan borné (mémoire, durée), rapport du dernier arrêt inattendu dans Réglages | Testée | 13/12/2026 : sur la Philips, l'ajout d'une source Xtream (12 000 films et plus) restait sur « lecture du catalogue » puis l'appli se fermait (probable manque de mémoire au guide). Correctifs 0.2.6 : `GuideLimitsTest`, `ManagerAndCatalogTest` ; **à revalider sur la TV** |
| Ouverture animée AURA avec son original « Élégant » (ou « Prout », ou muet), passable à la télécommande, réglable dans Réglages › Ouverture et son | Testée | `FeaturesUiTest.introPlaysThenOpensTheApp`, `introCanBeSkippedWithTheRemote` ; captures 37, 40 ; à valider sur la TV |
| Réglages refaits : menu des rubriques à gauche, contenu en cartes à droite | Testée | `FeaturesUiTest.settingsSectionsFollowTheMenu` ; captures 40 à 42, 45 ; à valider sur la TV |
| Barre de recherche dans Films, Séries et Direct (nom ou numéro de chaîne), filtre pendant la frappe | Testée | `FeaturesUiTest.searchFiltersMoviesWhileTyping`, `searchFindsChannelsByNameOrNumber` ; captures 38, 39 ; à valider sur la TV |
| Profils par personne : « Qui regarde ? » au lancement, avatar dans la barre du haut, Réglages › Profils (ajouter, renommer, supprimer avec confirmation) ; progression et « Ma liste » séparées par profil, le premier profil garde les données existantes | Testée | `ProfilesTest`, `FeaturesUiTest.whoIsWatchingCreatesAndSwitchesProfiles`, `settingsManagesProfiles` ; captures 43 à 45 ; à valider sur la TV |
| Accueil façon box opérateur : carrousel de toutes les chaînes (logo, numéro, programme en cours) en première rangée, « Pour vous » (suite d'une saga commencée, acteurs et genres des titres vus ou dans « Ma liste », calculé sur le téléviseur pour le profil actif), « Nouveautés » de chaque plateforme, « Avec <acteur> » | Testée | `RecommendationsTest`, `NavigationTest.homeDpadFlow` ; captures 03, 46, 47 ; à valider sur la TV avec le vrai catalogue (logos des chaînes, qualité des recommandations) |
| Aperçu vidéo façon bande-annonce : après 3 s sur un film ou une chaîne de l'accueil, la vidéo de la source joue sans le son en arrière-plan (vers 20 % du film, direct pour une chaîne), coupée dès que le focus bouge, avant la lecture et après 60 s ; désactivable dans Réglages › Catalogue | Implémentée | `FeaturesUiTest.videoPreviewCanBeTurnedOff` (réglage seulement : Robolectric ne lit pas de vidéo). Lecture réelle **non testée** : à valider sur la TV (fluidité, abonnements limités à une connexion) |
| Gros abonnement prêt mais écrans vides (0.2.7) : index du catalogue construit une seule fois même quand Accueil, Films, Direct et Réglages le demandent ensemble ; « Préparation du catalogue » ou message d'erreur au lieu des blocs gris ; plus d'écran « Ajouter une source » quand une source existe ; catégories Xtream lues sous toutes leurs formes (nombre, texte, vide, nul, `category_ids`), titres sans catégorie dans « Autres », liste de catégories en erreur signalée sous la source | Validée sur appareil réel | 13/12/2026, 0.2.8 sur la Philips : accueil, Films (catégories) et Direct affichés après « Préparation du catalogue » (plusieurs minutes). Avant correctif : source prête (12 064 chaînes, 106 897 films, 24 420 séries) mais aucune catégorie, Films et Direct en blocs gris, accueil « Ajouter une source ». `ScaleAndResumeTest.realSizeSubscriptionWithMessyCategoriesIsNeverEmpty` (taille réelle, 4 écrans en parallèle) |
| Préparation du catalogue ~3× plus rapide (0.2.9) : expressions préparées une fois, empreintes et accents sans fonctions lentes ; l'arrivée du guide ne relance plus la préparation | Testée | Mesure interpréteur `CatalogBuildBench` (`-Pbench`) : 101 s → 31 s pour 143 000 éléments ; **durée réelle à mesurer sur la TV** |
| Sortie du menu vers l'accueil à la flèche bas (0.2.9) | Testée | 13/12/2026 sur la Philips : bloqué dans le menu de l'accueil. `NavigationTest.homeTabsGoDownIntoContentWithLargeText` ; **à revalider sur la TV** |
| Préfixes de pays « \|FR\| », « (FR) », « FR – » retirés des catégories et des titres (0.2.9) | Testée | `CountryPrefixTest` |
| Choix des catégories à importer, façon OCTO+ (Xtream, 0.2.9) : Réglages › Sources › Choisir les catégories ; par type, par pays, tout cocher / décocher ; seules les catégories cochées sont téléchargées | Testée | `ImportSelectionTest` (aucune autre requête), `SourcesUiTest.xtreamCategoriesCanBeChosenBeforeImport` (capture 49) ; **à valider sur la TV** |
| Mise à jour depuis Réglages sur la Philips | **Validée sur appareil réel** | 0.2.3 : « Télécharger et installer » renvoyait à l'accueil (bouton focalisé supprimé → focus aux onglets, téléchargement annulé). Corrigé en 0.2.4 (bouton unique conservé, téléchargement indépendant de l'écran, test `updateButtonKeepsFocusDuringDownload`, capture 36) ; 13/12/2026 : passage 0.2.4 → 0.2.5 fait depuis Réglages › Mise à jour sur la Philips (téléchargement, vérification SHA-256, installation) |
| Publication automatique (release `tv-vX.Y.Z` → APK signé + `update.json`) | Testée | Release 0.2.2 : empreinte et signature vérifiées après téléchargement public |
| Portails Stalker / MAG | Exclue | ADR 015 |
| Tout ce qui précède sur la Philips | **Prévue** | Installation adb à faire |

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

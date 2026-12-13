# AURA — Proposition UX/UI (v0.1, wireframes)

## 1. Principes de direction artistique
- **L'image d'abord** : l'affiche et les backdrops portent la couleur ; l'interface reste noire/anthracite et s'efface.
- **Une seule couleur d'accent** : vert profond `#244B3C` / `#547B64` pour l'état actif, la progression et le focus secondaire. Jamais en aplat large.
- **Hiérarchie par la taille et l'espace**, pas par des cadres ou des cartes.
- **Mouvement sobre** : 150–250 ms, courbe ease-out ; zoom de focus 1.08 ; fondu enchaîné du backdrop (400 ms) ; aucune animation en boucle.

### Jetons proposés
| Rôle | Valeur |
|---|---|
| Fond | `#080A09` |
| Surface | `#141816` |
| Surface élevée | `#202622` |
| Texte principal | `#F4F3EF` |
| Texte secondaire | `#9A9F9B` |
| Accent | `#244B3C` (fond) / `#547B64` (trait, progression) |

Typographie : **Inter** (UI, licence OFL, chiffres tabulaires) — option titres : **Fraunces** ou **Instrument Serif** pour une touche cinématographique sur les titres de fiche uniquement (à trancher sur maquette).
Échelle TV (lecture à 3 m ; unités dp/sp du canevas Android TV 960×540, soit ×2 en pixels 1080p) : Display 52 / Titre 32 / Sous-titre 20 / Corps 16 / Libellé 14 / Surtitre 13 — **jamais sous 13 sp sur TV**. Mobile : 34 / 22 / 17 / 15 / 13.
Marges TV : zone sûre 5 % (48 dp horizontal, 27 dp vertical) ; espacement entre rangées 32 dp.

### Focus TV (soin particulier)
Élément focalisé : zoom 1.08, **liseré blanc cassé 2 px** décalé de 4 px, ombre portée douce, titre révélé sous l'affiche ; le backdrop plein écran se met à jour après 300 ms d'arrêt sur un élément (évite le scintillement en défilement rapide). Le focus est **mémorisé par rangée** au retour.

## 2. Accueil TV

```
┌────────────────────────────────────────────────────────────────────────────┐
│ ◉ AURA   Accueil  Films  Séries  Direct  Recherche            👤 Kevin  ⚙ │  ← barre discrète, s'estompe au défilement
│                                                                            │
│   [ BACKDROP PLEIN ÉCRAN du contenu focalisé, dégradé noir vers le bas ]   │
│                                                                            │
│   DUNE : DEUXIÈME PARTIE                                                    │  ← Display 56
│   2024 · Science-fiction · 2 h 46                                           │
│   Paul Atreides s'allie aux Fremen…  (2 lignes max)                         │
│   [ ▶ Reprendre  1 h 12 restantes ]  [ + Ma liste ]                         │
│                                                                            │
│   Reprendre la lecture                                                     │
│   ┌──────┐ ┌──────┐ ┌──────┐ ┌──────┐ ┌──────┐   ← vignettes 16:9          │
│   │▓▓▓▓░░│ │▓▓░░░░│ │▓▓▓▓▓░│ │      │ │      │     + barre de progression  │
│   └──────┘ └──────┘ └──────┘ └──────┘ └──────┘                             │
│   Mes films                                                                │
│   ▯ ▯ ▯ ▯ ▯ ▯ ▯ ▯   ← affiches 2:3                                         │
└────────────────────────────────────────────────────────────────────────────┘
```
Rubriques (ordre par défaut, réorganisables/masquables par profil dans Réglages › Accueil) : À la une · Reprendre · Séries en cours · Mes favoris · Derniers ajouts · Mes films · Mes séries · Direct (vignettes chaîne + programme en cours) · Récemment consultés.
Rubrique vide = masquée (pas de placeholder fictif en production).

## 3. Accueil mobile

```
┌──────────────────────┐
│ AURA            👤   │
│ ┌──────────────────┐ │
│ │  À LA UNE        │ │  ← carrousel affiche large, pagination discrète
│ │  [backdrop]      │ │
│ │  Titre  ▶ Lire   │ │
│ └──────────────────┘ │
│ Reprendre        →   │
│ ▭▭ ▭▭ ▭▭             │
│ Mes séries       →   │
│ ▯ ▯ ▯ ▯              │
│                      │
│ ⌂    ▶︎▶︎   ⌕   ⎚    ⋯ │  ← Accueil · Films/Séries · Recherche · Télécommande · Plus
└──────────────────────┘
   [ bandeau mini-lecteur / « Sur Salon TV » quand une session est active ]
```

## 4. Navigation
- **TV** : barre supérieure (Accueil, Films, Séries, Direct, Recherche) ; `Retour` remonte d'un niveau puis revient à la barre ; `Accueil` = retour accueil AURA ; `Menu` sur un élément = actions (favori, marquer vu, infos). En Direct : `CH+/CH-` zappe, `OK` ouvre la grille EPG mini.
- **Mobile** : barre d'onglets à 5 entrées ; l'onglet Télécommande ouvre directement la TV appairée la plus récente.

## 5. Télécommande mobile

```
┌──────────────────────┐
│ Salon · Philips  ● ▾ │  ← appareil + état connexion
│ Dune : Deuxième…     │
│ ━━━━━━━●─────── 1:12 │  ← état de lecture en direct
│                      │
│        ( ▲ )         │
│   ( ◀ ) ( OK ) ( ▶ ) │  ← pavé directionnel grand, zone pouce
│        ( ▼ )         │
│                      │
│  ↩ Retour  ⌂  ☰ Menu │
│  ⏪   ⏯   ⏩          │
│  CH −   ⌕   CH +     │
│ [ Pavé tactile ⇄ ]   │  ← bascule mode swipe
└──────────────────────┘
```
Retour haptique à chaque appui ; touches désactivées (et non masquées) si la TV est hors ligne, avec message « Reconnexion… ». Volume affiché uniquement si la capacité est détectée ; **pas de bouton d'alimentation** (une app Android TV tierce ne peut pas éteindre le téléviseur).

## 6. Fiche film (TV)

```
┌────────────────────────────────────────────────────────────────────┐
│ [backdrop plein écran, voile noir à gauche]                        │
│  TITRE DU FILM                                  (logo titre si dispo)│
│  2024 · 2 h 46 · Science-fiction, Aventure · VF/VOSTFR · 4K        │
│  Réalisation : …   Avec : …, …, …                                  │
│  Synopsis (4 lignes max, « Plus » ouvre le texte complet)          │
│  [ ▶ Lire ]  [ ↺ Reprendre 1:12 ]  [ ♡ Favori ]  [ ⓘ Audio & ST ]  │
│                                                                    │
│  Distribution  ◯ ◯ ◯ ◯ ◯                                           │
│  Dans le même genre  ▯ ▯ ▯ ▯ ▯                                     │
│                              Métadonnées : TMDb (attribution)      │
└────────────────────────────────────────────────────────────────────┘
```
Métadonnées absentes : titre nettoyé du fournisseur, affiche générée typographique (titre sur fond anthracite + liseré vert), jamais d'image cassée ; action « Corriger la correspondance » (recherche TMDb manuelle).

## 7. Fiche série (TV)

```
┌────────────────────────────────────────────────────────────────────┐
│ [backdrop]  TITRE DE LA SÉRIE · 3 saisons · Drame                  │
│  [ ▶ Reprendre S2:E4 « Titre » ]  [ ♡ ]                            │
│                                                                    │
│  Saison 1   Saison 2 •   Saison 3          ← onglets focusables    │
│  ┌────────┐ ┌────────┐ ┌────────┐ ┌────────┐                       │
│  │ vignet.│ │ vignet.│ │▓▓▓░░░░ │ │        │  ← épisodes 16:9       │
│  └────────┘ └────────┘ └────────┘ └────────┘                       │
│  E3 · Titre · 52 min — résumé de l'épisode focalisé (2 lignes)     │
└────────────────────────────────────────────────────────────────────┘
```
Fin d'épisode : carte « Épisode suivant dans 10 s » en bas à droite (annulable), activable par profil.

## 8. Lecteur (TV)
Plein écran sans chrome ; à l'appui : titre en haut à gauche, barre de progression fine verte, temps écoulé/restant, actions (Audio & sous-titres, Format, Épisodes). Masquage après 4 s. Erreur : message clair + « Réessayer » / « Autre version » — jamais de code d'erreur brut seul ni d'URL.

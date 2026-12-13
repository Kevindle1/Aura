#!/usr/bin/env python3
"""Extrait la numérotation des chaînes Freebox du plan officiel publié par Free.

Source : https://www.free.fr/data/plan-des-chaines-freebox-tv.pdf
Usage  : pdftotext -raw -f 2 plan.pdf plan.txt && python3 free_plan.py plan.txt > free.tsv

Sortie TSV : numero, nom, univers, type, plateforme
  type = channel | mosaic | app | guide
Seule la liste principale est conservée (les pages « packs » répètent des numéros).
Le bloc ADULTE (800) est exclu volontairement.
"""
import re
import sys

HEADER_PREFIXES = ("Liste des chaînes TV", "Gratuit :", "Inclus :", "TV by CANAL :", "Liste de chaînes susceptible")
LEGEND = {"Gratuit", "Inclus", "Option", "TV by CANAL", "UHD / HDR *"}
SECTION = re.compile(r"^([A-ZÉÈÀÔÛÎÏËÇ' /&+\-]{3,}?)(?: (\d+))?$")
NUMBER = re.compile(r"^(\d{1,4})(?: (.*))?$")
REGIONS = {
    "Moyen-Orient", "Europe de l'Ouest", "Europe de l'Est / Europe centrale", "Chaînes paneuropéennes",
    "Chaînes panafricaines", "Asie du Sud/Sud-Ouest", "Asie de l'Est", "Amérique du Sud", "Amérique du Nord",
    "Amérique centrale", "Afrique subsaharienne", "Afrique orientale / Océan Indien", "Afrique du Nord-Est",
    "Afrique du Nord", "Océanie", "Asie centrale", "Asie du Sud-Est", "Caraïbes",
}
# Les régions des chaînes étrangères ne sont pas conservées : l'ordre du texte extrait
# ne permet pas de les attribuer de façon fiable.
UNIVERSES = {
    "TNT": "TNT", "MINI GÉNÉRALISTES": "Généralistes", "MOSAÏQUES": "Généralistes", "PREMIUM": "Premium", "VOD": "Vidéo à la demande",
    "CINÉMA / SÉRIES": "Cinéma / Séries", "SPORT": "Sport", "JEUNESSE": "Jeunesse",
    "DIVERTISSEMENT": "Divertissement", "INFORMATIONS": "Informations", "MUSIQUE": "Musique",
    "LOCALES / RÉGIONALES": "Locales / Régionales", "ETRANGÈRES": "Étrangères",
}
APPS = {"Netflix": "netflix", "Prime Video": "prime", "Disney+": "disney", "HBO Max": "hbomax",
        "Paramount+": "paramount", "Apple TV": "appletv", "CANAL+": "canal", "Application CANAL+": "canal"}


def parse(lines):
    entries, section, region, cur = [], None, None, None
    for raw in lines:
        line = raw.strip()
        if not line or len(line) == 1 or line in LEGEND or line.startswith(HEADER_PREFIXES):
            continue
        if re.match(r"^\d+ \w+ 20\d\d$", line):
            continue
        if line.startswith("Liste des packs"):
            break
        m = NUMBER.match(line)
        if m:
            cur = [int(m.group(1)), m.group(2) or "", section, region]
            entries.append(cur)
            continue
        s = SECTION.match(line)
        if s and not any(c.islower() for c in line):
            section, region, cur = s.group(1).strip(), None, None
            continue
        if line in REGIONS:
            region, cur = line, None
            continue
        if cur is not None:
            cur[1] = f"{cur[1]} {line}".strip()
    return entries


def clean(name):
    name = re.sub(r"\s*\((inclus|option)[^)]*\)?", "", name, flags=re.I)
    name = re.sub(r"(\s+(Freebox Ultra|Freebox|Ultra))+\)?$", "", name)
    name = re.sub(r"(\w)- (\w)", r"\1-\2", name)      # « Basse- Normandie »
    name = re.sub(r"\s+Liste de chaînes susceptible.*$", "", name)
    return re.sub(r"\s+", " ", name).strip()


def main():
    entries = parse(open(sys.argv[1], encoding="utf-8"))
    seen, rows = set(), []
    for number, name, section, region in entries:
        name = clean(name)
        if not name or number in seen:
            continue
        if number >= 1000 and section != "ETRANGÈRES":
            continue
        seen.add(number)
        if section == "ADULTE":
            continue
        kind = "channel"
        if name.startswith("Mosaïque"):
            kind = "mosaic"
        elif name == "Guide des chaînes":
            kind = "guide"
        elif section == "VOD" or name == "Application CANAL+":
            kind = "app"
        rows.append((number, name, UNIVERSES.get(section, section or ""), kind, APPS.get(name, "") if kind == "app" else ""))
    rows.sort()
    print("# Numérotation Freebox TV — source : plan des chaînes officiel Free du 8 décembre 2026")
    print("# numero\tnom\tunivers\ttype\tplateforme")
    for r in rows:
        print("\t".join(str(x) for x in r))


if __name__ == "__main__":
    main()

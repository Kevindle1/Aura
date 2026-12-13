#!/usr/bin/env bash
# Prépare une publication de mise à jour d'AURA TV.
#   tools/make_update_manifest.sh <apk> <url-publique-de-l-apk> [notes] > update.json
# Puis publier l'APK et update.json (update-demo.json pour la variante démo) dans le dossier
# configuré par « aura.updateBase » (ex. une release GitHub publique : …/releases/latest/download).
set -euo pipefail
apk="$1"; url="$2"; notes="${3:-}"
case "$url" in https://*) ;; *) echo "L'adresse de l'APK doit être en HTTPS." >&2; exit 1 ;; esac
aapt2="$(ls -d "${ANDROID_HOME:-/opt/android-sdk}"/build-tools/*/aapt2 | sort -V | tail -1)"
badging="$("$aapt2" dump badging "$apk")"
code="$(sed -n "s/.*versionCode='\([0-9]*\)'.*/\1/p" <<<"$badging" | head -1)"
name="$(sed -n "s/.*versionName='\([^']*\)'.*/\1/p" <<<"$badging" | head -1)"
sha="$(sha256sum "$apk" | cut -d' ' -f1)"
size="$(stat -c %s "$apk")"
python3 -c 'import json,sys; print(json.dumps({"versionCode":int(sys.argv[1]),"versionName":sys.argv[2],"apkUrl":sys.argv[3],"sha256":sys.argv[4],"size":int(sys.argv[5]),"notes":sys.argv[6],"minSdk":26}, ensure_ascii=False, indent=2))' \
  "$code" "$name" "$url" "$sha" "$size" "$notes"

#!/usr/bin/env bash
# Génère le version.json à mettre en ligne à côté de l'APK.
#
# Usage :
#   ./tools/publier_mise_a_jour.sh <apk> <versionCode> <versionName> <url_de_l_apk> ["notes"]
# Exemple :
#   ./tools/publier_mise_a_jour.sh app/build/outputs/apk/release/app-release.apk \
#       2 0.2 https://monsite.fr/gardefou/GardeFou-0.2.apk "Nouveaux sujets interdits"
#
# Mets ensuite en ligne l'APK et version.json à l'adresse de Updater.UPDATE_URL.
set -euo pipefail

if [ $# -lt 4 ]; then
  sed -n '2,10p' "$0"; exit 1
fi

APK="$1"; CODE="$2"; NAME="$3"; URL="$4"; NOTES="${5:-}"
SHA=$(sha256sum "$APK" | cut -d' ' -f1)

python3 - "$CODE" "$NAME" "$URL" "$SHA" "$NOTES" > version.json <<'PY'
import json, sys
code, name, url, sha, notes = sys.argv[1:]
print(json.dumps({"versionCode": int(code), "versionName": name, "apkUrl": url,
                  "sha256": sha, "notes": notes}, ensure_ascii=False, indent=2))
PY

echo "✅ version.json créé :"; cat version.json

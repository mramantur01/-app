#!/bin/bash
# start.sh <folder>: a practice server on this computer with the project's own database rules, and a practice driver.
# The app talks to it only when it is started with PRACTICE_SERVER (debug builds): nothing reaches the real database.
cd "$(dirname "$0")" || exit 1
OUT="${1:-.}"; WORK="${TMPDIR:-/tmp}/kgtaxi-practice"; PROJECT=gen-lang-client-0409944414
DB=ai-studio-android-kgtaxi-68b2dabe-46af-41b4-a972-626508d00f13
mkdir -p "$WORK"; cp ../../firestore.rules "$WORK/"
cat > "$WORK/firebase.json" <<J
{"firestore": [{"database": "$DB", "rules": "firestore.rules"}],
 "emulators": {"auth": {"host": "127.0.0.1", "port": 9099}, "firestore": {"host": "127.0.0.1", "port": 8085},
               "ui": {"enabled": false}, "hub": {"port": 4400}, "logging": {"port": 4500}, "singleProjectMode": false}}
J
FIREBASE="${FIREBASE:-npx --yes firebase-tools@16.0.1}"
(cd "$WORK" && nohup $FIREBASE emulators:start --only auth,firestore --project "$PROJECT" > "$WORK/server.log" 2>&1 &)
for i in $(seq 1 90); do
  curl -s -m 3 -o /dev/null http://127.0.0.1:9099/ && curl -s -m 3 -o /dev/null http://127.0.0.1:8085/ && break
  sleep 2
done
tail -5 "$WORK/server.log"
curl -s -m 3 -o /dev/null http://127.0.0.1:8085/ || { cp "$WORK/server.log" "$OUT/practice-server.log"; echo "the practice server did not start"; exit 1; }
nohup python3 driver.py "$PROJECT" "$DB" "$OUT/practice.json" > "$OUT/practice-driver.log" 2>&1 &
echo "the practice server is ready"

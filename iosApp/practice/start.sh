#!/bin/bash
# start.sh <folder> <driver|passenger>: a practice server on this computer with the project's own database rules, and the
# other person of the ride: a practice driver for KG Taxi, a practice passenger for KG Driver.
# The app talks to it only when it is started with PRACTICE_SERVER (debug builds): nothing reaches the real database.
cd "$(dirname "$0")" || exit 1
OUT="${1:-.}"; WHO="${2:-driver}"; WORK="${TMPDIR:-/tmp}/kgtaxi-practice"; PROJECT=gen-lang-client-0409944414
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
PYTHON=$(command -v python3 || command -v python); export PYTHONIOENCODING=utf-8
rm -f "$WORK/account.txt"
nohup "$PYTHON" "$WHO.py" "$PROJECT" "$DB" "$OUT/practice.json" "$WORK/account.txt" > "$OUT/practice-$WHO.log" 2>&1 &
# The account of the practice driver: the test reads it from here, it is not kept with the results.
[ "$WHO" = driver ] || for i in $(seq 1 20); do [ -s "$WORK/account.txt" ] && break; sleep 1; done
# The check of a lost connection: while the test keeps the file "no-net" in the results, the practice server is silent.
rm -f "$OUT/no-net"; SERVER=$(lsof -ti tcp:8085 -sTCP:LISTEN 2>/dev/null | head -1)
[ -z "$SERVER" ] || nohup bash -c 'was=0; while kill -0 "$1" 2>/dev/null; do
  now=0; [ -f "$0/no-net" ] && now=1
  if [ $now != $was ]; then [ $now = 1 ] && kill -STOP "$1" || kill -CONT "$1"; was=$now; fi
  sleep 1; done' "$OUT" "$SERVER" > /dev/null 2>&1 &
echo "the practice server is ready"

#!/usr/bin/env bash
# Downloads fresh map data and prepares it. The server keeps answering from the old data meanwhile,
# and the old data stays if any step fails.
set -euo pipefail
cd "$(dirname "$0")"

MAP_URL=https://download.geofabrik.de/asia/kyrgyzstan/kyrgyzstan-latest.osm.pbf
# Address data exists for the whole of Central Asia; only Kyrgyzstan is imported.
SEARCH_URL=https://download1.graphhopper.com/public/asia/central-asia/photon-dump-central-asia-1.0-latest.jsonl.zst
OSRM=ghcr.io/project-osrm/osrm-backend:latest

rm -rf data/new
mkdir -p data/new/osrm data/new/photon data/new/download
NEW="$PWD/data/new"

echo "== Roads"
curl -fL --retry 3 -o "$NEW/osrm/kyrgyzstan-latest.osm.pbf" "$MAP_URL"
curl -fsL --retry 3 "$MAP_URL.md5" | awk '{print $1"  '"$NEW"'/osrm/kyrgyzstan-latest.osm.pbf"}' | md5sum -c -
docker run --rm -v "$NEW/osrm:/data" $OSRM osrm-extract -p /opt/car.lua /data/kyrgyzstan-latest.osm.pbf
docker run --rm -v "$NEW/osrm:/data" $OSRM osrm-partition /data/kyrgyzstan-latest.osrm
docker run --rm -v "$NEW/osrm:/data" $OSRM osrm-customize /data/kyrgyzstan-latest.osrm
rm "$NEW/osrm/kyrgyzstan-latest.osm.pbf"

echo "== Addresses"
curl -fL --retry 3 -o "$NEW/download/search.jsonl.zst" "$SEARCH_URL"
zstd --stdout -d "$NEW/download/search.jsonl.zst" | docker run --rm -i -w /data \
  -v "$NEW/photon:/data" -v "$PWD/photon.jar:/app/photon.jar:ro" eclipse-temurin:21-jre \
  java -Xmx1g -jar /app/photon.jar import -import-file - -country-codes kg -languages ru,ky,en

echo "== Switching to the new data"
docker compose stop osrm photon 2>/dev/null || true
rm -rf data/old && mkdir -p data/old
for d in osrm photon; do
  [ -d "data/$d" ] && mv "data/$d" "data/old/$d"
  mv "data/new/$d" "data/$d"
done
rm -rf data/new
docker compose up -d

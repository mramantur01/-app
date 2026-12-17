#!/usr/bin/env bash
# First installation on a clean Ubuntu server.
# Before: point the domain (an "A" record) to this server's address.
# Usage: sudo bash install.sh maps.example.kg
set -euo pipefail
cd "$(dirname "$0")"
DOMAIN="${1:?Usage: sudo bash install.sh <domain>}"
PHOTON_URL=https://github.com/komoot/photon/releases/download/1.3.0/photon-1.3.0.jar
PHOTON_SHA256=a89707c0045e4807b2a1180e132e68e108d998709f48b6c94b98a6e281f571a5

apt-get update
apt-get install -y docker.io docker-compose-v2 curl zstd
systemctl enable --now docker

curl -fL --retry 3 -o photon.jar "$PHOTON_URL"
echo "$PHOTON_SHA256  photon.jar" | sha256sum -c -
echo "DOMAIN=$DOMAIN" > .env

bash build-data.sh

# Fresh roads and addresses every Monday at 04:00 Bishkek time (22:00 UTC on Sunday).
echo "0 22 * * 0 root bash $PWD/build-data.sh >> /var/log/kgtaxi-map.log 2>&1" > /etc/cron.d/kgtaxi-map

echo "Waiting for the certificate and the search to start..."
sleep 90
bash check.sh

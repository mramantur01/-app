#!/usr/bin/env bash
# Asks the server for one route and one address, as the app would.
cd "$(dirname "$0")"
DOMAIN=$(sed -n 's/^DOMAIN=//p' .env)
ok=0
curl -fs --max-time 20 "https://$DOMAIN/route/v1/driving/74.5698,42.8746;74.8500,42.8900?overview=false" | grep -q '"code":"Ok"' \
  && echo "routes: ok" || { echo "routes: FAILED"; ok=1; }
curl -fs --max-time 20 "https://$DOMAIN/api/?q=%D0%9A%D0%B0%D0%BD%D1%82&limit=1" | grep -q '"features":\[{' \
  && echo "search: ok" || { echo "search: FAILED"; ok=1; }
exit $ok

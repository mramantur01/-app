// A driver in trouble asks the drivers near by for help. No Firebase imports here, so it can be tested without a server.

const RADIUS_KM = 3;
const MAX_HELPERS = 10;
// A car that has not reported its place for longer than this is probably off the line.
const FRESH_MS = 3 * 60 * 1000;

const REASONS = {
  conflict: "Конфликт с пассажиром",
  crash: "Попал в ДТП",
  stuck: "Застрял на дороге",
  breakdown: "Поломка, не едет",
  battery: "Сел аккумулятор, нужен прикурить",
  tire: "Прокол колеса",
  fuel: "Кончился бензин",
  threat: "Угрожают или нападают",
  health: "Мне плохо, нужна помощь",
  passenger_unwell: "Пассажир без сознания или пьяный",
  no_pay: "Пассажир не платит",
  other: "Другое",
};

/** Reasons where the person may be in danger: the push is the loudest and the panel shows it red. */
const URGENT = new Set(["threat", "health", "crash", "conflict"]);

function km(a, b) {
  const rad = (x) => (x * Math.PI) / 180;
  const dLat = rad(b.lat - a.lat);
  const dLng = rad(b.lng - a.lng);
  const h = Math.sin(dLat / 2) ** 2 + Math.cos(rad(a.lat)) * Math.cos(rad(b.lat)) * Math.sin(dLng / 2) ** 2;
  return 6371 * 2 * Math.asin(Math.sqrt(h));
}

/** The nearest fresh cars within the radius, never the driver who asks. */
function helpers(call, cars, now = Date.now()) {
  return cars
    .filter((c) => c.id !== call.driverId && now - c.updatedAtMillis <= FRESH_MS)
    .map((c) => ({ ...c, km: km({ lat: call.lat, lng: call.lng }, c) }))
    .filter((c) => c.km <= RADIUS_KM)
    .sort((a, b) => a.km - b.km)
    .slice(0, MAX_HELPERS);
}

const reasonText = (reason) => REASONS[reason] || REASONS.other;

module.exports = { RADIUS_KM, MAX_HELPERS, FRESH_MS, REASONS, URGENT, km, helpers, reasonText };

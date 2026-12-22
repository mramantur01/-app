// Who is offered an order. Pure logic (tested with node --test), no Firebase here.
// The system offers the order to one driver only: among those standing about equally close, the best rated.
// Not taken in time, it moves to the next. The driver app reads only the orders that list it in `offeredTo`.

// The app counts 10 seconds down on the offer; the rest is for the order to reach the phone.
const OFFER_MS = 12 * 1000;
// Drivers this much farther than the closest one still count as "standing next to each other".
const SAME_PLACE_KM = 0.5;
// Nobody left to ask: after this long, start again from the closest.
const ROUND_PAUSE_MS = 60 * 1000;
const FRESH_MS = 3 * 60 * 1000;

function km(aLat, aLng, bLat, bLng) {
  const x = (bLng - aLng) * Math.cos((aLat * Math.PI) / 180);
  const y = bLat - aLat;
  return Math.sqrt(x * x + y * y) * 111.32;
}

// cars: [{id, lat, lng, busy, updatedAtMillis}] from cars_nearby.
// Free ones not asked yet, as {id, d (km), fav}: favourites first, then the closest.
function candidates(ride, cars, now = Date.now()) {
  const blocked = ride.blockedDrivers || [];
  const favorites = ride.favoriteDrivers || [];
  const asked = ride.askedDrivers || [];
  return cars
    .filter((c) => !c.busy && now - c.updatedAtMillis < FRESH_MS)
    .filter((c) => c.id !== ride.passengerId && !blocked.includes(c.id) && !asked.includes(c.id))
    .map((c) => ({ id: c.id, d: km(ride.pickupLat, ride.pickupLng, c.lat, c.lng), fav: favorites.includes(c.id) }))
    .sort((a, b) => (a.fav === b.fav ? a.d - b.d : a.fav ? -1 : 1));
}

// How many from the head of the list compete on rating: a favourite alone, otherwise those next to the closest.
function groupSize(list) {
  if (list.length === 0) return 0;
  if (list[0].fav) return 1;
  const far = list.findIndex((c) => c.d > list[0].d + SAME_PLACE_KM);
  return Math.min(far < 0 ? list.length : far, 10);
}

// Best rating first; the closer one when the rating is the same.
function byRating(group) {
  return [...group].sort((a, b) => b.rating - a.rating || a.d - b.d);
}

// A driver nobody has rated yet starts with five stars.
function average(sum, count) {
  return count > 0 ? Math.round((sum / count) * 100) / 100 : 5;
}

// role: the data of roles/{uid}. An order with a tariff goes only to a driver who has it.
function mayTake(ride, role, car = {}) {
  if (!role || (role.role !== "driver" && role.role !== "admin")) return false;
  // Food and grocery delivery goes only to a courier, or to a driver who switched deliveries on.
  if (ride.serviceType === "FOOD") return (Array.isArray(role.tariffs) && role.tariffs.includes("courier")) || car.delivery === true;
  if (ride.serviceType === "INTERCITY" || !ride.tariffId || !Array.isArray(role.tariffs)) return true;
  return role.tariffs.includes(ride.tariffId);
}

// How far a courier may be sent, by the way they deliver (chosen at registration):
// pickup = from the courier to the venue, trip = from the venue to the customer, both in km.
// A walker gets only the nearest orders; a car goes far. An unknown way means no limit.
// units = how many things the order holds ("Лагман ×2, Чай" is 3): a walker carries a small bag, a car carries everything.
const COURIER_LIMITS = {
  "Пешком": { pickup: 1.5, trip: 3, units: 4 },
  "Велосипед": { pickup: 4, trip: 8, units: 6 },
  // Earlier applications may still say "Самокат"; it is treated like a bicycle.
  "Самокат": { pickup: 4, trip: 8, units: 6 },
  "Электромопед": { pickup: 7, trip: 15, units: 10 },
  "Мотоцикл": { pickup: 10, trip: 25, units: 15 },
  "Авто": { pickup: 20, trip: 60 },
};

// The number of things in a food order, from its text: "Купить (еда): Лагман ×2, Чай • Где купить: …" and the "Ещё: …" parts.
function foodUnits(comment) {
  let total = 0;
  const parts = String(comment || "").split(" • ");
  for (const p of parts) {
    const m = p.match(/^(?:Купить \([^)]*\)|Ещё: .*?\)): (.*)$/);
    if (!m) continue;
    for (const item of m[1].split(",")) {
      if (!item.trim()) continue;
      const q = item.match(/[×x]\s*(\d{1,3})\s*$/);
      total += q ? parseInt(q[1], 10) : 1;
    }
  }
  return total;
}

// Only for food orders and for a courier (not a driver with deliveries switched on).
// The longer nobody takes the order, the farther a courier may be sent: x1.5 after 5 minutes, x2 after 10.
// The size limit stays: a walker is never given a heavy order.
function stretch(ageMs) {
  return ageMs >= 10 * 60 * 1000 ? 2 : ageMs >= 5 * 60 * 1000 ? 1.5 : 1;
}

function courierAllows(ride, role, transport, pickupKm, ageMs = 0) {
  if (ride.serviceType !== "FOOD") return true;
  const tariffs = Array.isArray(role && role.tariffs) ? role.tariffs : [];
  if (!(tariffs.length === 1 && tariffs[0] === "courier")) return true;
  const lim = COURIER_LIMITS[transport];
  if (!lim) return true;
  const more = stretch(ageMs);
  if (pickupKm > lim.pickup * more) return false;
  if (lim.units && foodUnits(ride.comment) > lim.units) return false;
  if (ride.dropoffLat && ride.dropoffLng && ride.pickupLat && ride.pickupLng) {
    if (km(ride.pickupLat, ride.pickupLng, ride.dropoffLat, ride.dropoffLng) > lim.trip * more) return false;
  }
  return true;
}

// How far north and south to look (degrees): about 10 km at first, 55 km for an order nobody takes.
function reach(ageMs) {
  return ageMs < 60 * 1000 ? 0.09 : ageMs < 3 * 60 * 1000 ? 0.2 : 0.5;
}

// Whether an order should be offered now. A pre-order waits until half an hour before its time;
// an order older than two hours is left alone.
function isDue(createdMillis, scheduledMillis, now = Date.now()) {
  if (scheduledMillis) return scheduledMillis - now <= 30 * 60 * 1000 && now - scheduledMillis <= 60 * 60 * 1000;
  return now - createdMillis <= 2 * 60 * 60 * 1000;
}

module.exports = { stretch, foodUnits, courierAllows, COURIER_LIMITS, candidates, groupSize, byRating, average, mayTake, reach, isDue, OFFER_MS, ROUND_PAUSE_MS };

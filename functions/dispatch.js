// Who is offered an order. Pure logic (tested with node --test), no Firebase here.
// The driver app reads only the orders that list it in `offeredTo`, so this decides what drivers read and pay for.
// A new order: 5 closest drivers, 20 s later 10 more, 20 s later 35 more; then 50 more every minute, from farther.
const WAVES = [5, 10, 35];
const WAVE_MS = 20 * 1000;
const SWEEP = 50;
const MAX_OFFERED = 500;
const FRESH_MS = 3 * 60 * 1000;

function km(aLat, aLng, bLat, bLng) {
  const x = (bLng - aLng) * Math.cos((aLat * Math.PI) / 180);
  const y = bLat - aLat;
  return Math.sqrt(x * x + y * y) * 111.32;
}

// cars: [{id, lat, lng, busy, updatedAtMillis}] from cars_nearby.
// Closest free ones that may take the ride and have not been offered it yet; favourites first.
function candidates(ride, cars, now = Date.now()) {
  const blocked = ride.blockedDrivers || [];
  const favorites = ride.favoriteDrivers || [];
  const offered = ride.offeredTo || [];
  return cars
    .filter((c) => !c.busy && now - c.updatedAtMillis < FRESH_MS)
    .filter((c) => c.id !== ride.passengerId && !blocked.includes(c.id) && !offered.includes(c.id))
    .map((c) => ({ id: c.id, d: km(ride.pickupLat, ride.pickupLng, c.lat, c.lng), fav: favorites.includes(c.id) }))
    .sort((a, b) => (a.fav === b.fav ? a.d - b.d : a.fav ? -1 : 1))
    .map((c) => c.id);
}

// role: the data of roles/{uid}. An order with a tariff goes only to a driver who has it.
function mayTake(ride, role) {
  if (!role || role.role !== "driver") return false;
  if (ride.serviceType === "INTERCITY" || !ride.tariffId || !Array.isArray(role.tariffs)) return true;
  return role.tariffs.includes(ride.tariffId);
}

// How far north and south to look (degrees): about 10 km at first, 55 km for an order nobody takes.
function reach(ageMs) {
  return ageMs < 60 * 1000 ? 0.09 : ageMs < 3 * 60 * 1000 ? 0.2 : 0.5;
}

// Whether the every-minute sweep should widen this order. A pre-order waits until half an hour before its time.
function needsSweep(createdMillis, scheduledMillis, now = Date.now()) {
  if (scheduledMillis) return scheduledMillis - now <= 30 * 60 * 1000 && now - scheduledMillis <= 60 * 60 * 1000;
  return now - createdMillis >= 60 * 1000 && now - createdMillis <= 2 * 60 * 60 * 1000;
}

module.exports = { candidates, mayTake, reach, needsSweep, WAVES, WAVE_MS, SWEEP, MAX_OFFERED };

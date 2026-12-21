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

module.exports = { candidates, groupSize, byRating, average, mayTake, reach, isDue, OFFER_MS, ROUND_PAUSE_MS };

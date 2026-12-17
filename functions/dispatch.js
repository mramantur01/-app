// Who is offered a new order first. Pure logic (tested with node --test), no Firebase here.
// The app shows the order to `first` at once, to `next` after 20 seconds, to everyone after 40.
const FIRST = 5;
const NEXT = 10;
const FRESH_MS = 3 * 60 * 1000;

function km(aLat, aLng, bLat, bLng) {
  const x = (bLng - aLng) * Math.cos((aLat * Math.PI) / 180);
  const y = bLat - aLat;
  return Math.sqrt(x * x + y * y) * 111.32;
}

// cars: [{id, lat, lng, busy, updatedAtMillis}] from cars_nearby. Closest free ones that may take the ride.
function candidates(ride, cars, now = Date.now()) {
  const blocked = ride.blockedDrivers || [];
  const favorites = ride.favoriteDrivers || [];
  return cars
    .filter((c) => !c.busy && now - c.updatedAtMillis < FRESH_MS)
    .filter((c) => c.id !== ride.passengerId && !blocked.includes(c.id))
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

function waves(ids) {
  return { first: ids.slice(0, FIRST), next: ids.slice(FIRST, FIRST + NEXT) };
}

module.exports = { candidates, mayTake, waves, FIRST, NEXT };

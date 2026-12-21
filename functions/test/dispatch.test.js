const test = require("node:test");
const assert = require("node:assert");
const { candidates, groupSize, byRating, average, mayTake, reach, isDue } = require("../dispatch");

const now = 1_000_000_000;
const car = (id, lat, extra = {}) => ({ id, lat, lng: 74.6, busy: false, updatedAtMillis: now, ...extra });
const ride = { passengerId: "p", pickupLat: 42.87, pickupLng: 74.6, blockedDrivers: ["bad"], favoriteDrivers: ["fav"] };

test("closest free car first, a favourite ahead of it", () => {
  const cars = [car("far", 42.9), car("near", 42.871), car("busy", 42.87, { busy: true }),
    car("old", 42.87, { updatedAtMillis: 0 }), car("bad", 42.87), car("p", 42.87), car("fav", 42.95)];
  assert.deepStrictEqual(candidates(ride, cars, now).map((c) => c.id), ["fav", "near", "far"]);
  // Those already asked are not asked again in this round.
  assert.deepStrictEqual(candidates({ ...ride, askedDrivers: ["fav", "near"] }, cars, now).map((c) => c.id), ["far"]);
});

test("tariff and role", () => {
  assert.ok(mayTake({ tariffId: "comfort" }, { role: "driver", tariffs: ["comfort"] }));
  assert.ok(!mayTake({ tariffId: "comfort" }, { role: "driver", tariffs: ["econom"] }));
  assert.ok(!mayTake({}, { role: "driver_blocked" }));
  assert.ok(mayTake({}, { role: "admin" }));
  // Food goes to couriers and to drivers with deliveries switched on, nobody else.
  assert.ok(!mayTake({ serviceType: "FOOD" }, { role: "driver", tariffs: ["econom"] }, {}));
  assert.ok(mayTake({ serviceType: "FOOD" }, { role: "driver", tariffs: ["econom"] }, { delivery: true }));
  assert.ok(mayTake({ serviceType: "FOOD" }, { role: "driver", tariffs: ["courier"] }, {}));
  assert.ok(!mayTake({ serviceType: "FOOD" }, { role: "driver_blocked", tariffs: ["courier"] }, { delivery: true }));
});

test("when an order is offered, and how far to look", () => {
  assert.ok(reach(0) < reach(2 * 60_000) && reach(2 * 60_000) < reach(5 * 60_000));
  assert.ok(isDue(now - 90_000, null, now));
  assert.ok(!isDue(now - 3 * 3600_000, null, now));
  assert.ok(!isDue(now, now + 3600_000, now));
  assert.ok(isDue(now, now + 10 * 60_000, now));
});

test("drivers standing together compete on rating, a farther one does not", () => {
  const list = [{ id: "a", d: 0.2, fav: false }, { id: "b", d: 0.5, fav: false }, { id: "c", d: 2, fav: false }];
  assert.strictEqual(groupSize(list), 2);
  assert.strictEqual(groupSize([{ id: "f", d: 3, fav: true }, ...list]), 1);
  const rated = byRating([{ ...list[0], rating: 4.2 }, { ...list[1], rating: 4.9 }]);
  assert.deepStrictEqual(rated.map((c) => c.id), ["b", "a"]);
  assert.strictEqual(average(0, 0), 5);
  assert.strictEqual(average(9, 2), 4.5);
});

const test = require("node:test");
const assert = require("node:assert");
const { candidates, mayTake, waves } = require("../dispatch");

const now = 1_000_000_000;
const car = (id, lat, extra = {}) => ({ id, lat, lng: 74.6, busy: false, updatedAtMillis: now, ...extra });
const ride = { passengerId: "p", pickupLat: 42.87, pickupLng: 74.6, blockedDrivers: ["bad"], favoriteDrivers: ["fav"] };

test("closest free cars first, favourites ahead of them", () => {
  const cars = [car("far", 42.9), car("near", 42.871), car("busy", 42.87, { busy: true }),
    car("old", 42.87, { updatedAtMillis: 0 }), car("bad", 42.87), car("p", 42.87), car("fav", 42.95)];
  assert.deepStrictEqual(candidates(ride, cars, now), ["fav", "near", "far"]);
});

test("tariff and role", () => {
  assert.ok(mayTake({ tariffId: "comfort" }, { role: "driver", tariffs: ["comfort"] }));
  assert.ok(!mayTake({ tariffId: "comfort" }, { role: "driver", tariffs: ["econom"] }));
  assert.ok(!mayTake({}, { role: "driver_blocked" }));
});

test("two waves", () => {
  const ids = Array.from({ length: 30 }, (_, i) => `d${i}`);
  const w = waves(ids);
  assert.strictEqual(w.first.length, 5);
  assert.strictEqual(w.next.length, 10);
});

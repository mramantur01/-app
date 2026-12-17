const test = require("node:test");
const assert = require("node:assert");
const { candidates, mayTake, reach, needsSweep } = require("../dispatch");

const now = 1_000_000_000;
const car = (id, lat, extra = {}) => ({ id, lat, lng: 74.6, busy: false, updatedAtMillis: now, ...extra });
const ride = { passengerId: "p", pickupLat: 42.87, pickupLng: 74.6, blockedDrivers: ["bad"], favoriteDrivers: ["fav"] };

test("closest free cars first, favourites ahead of them", () => {
  const cars = [car("far", 42.9), car("near", 42.871), car("busy", 42.87, { busy: true }),
    car("old", 42.87, { updatedAtMillis: 0 }), car("bad", 42.87), car("p", 42.87), car("fav", 42.95)];
  assert.deepStrictEqual(candidates(ride, cars, now), ["fav", "near", "far"]);
  // The next wave skips those already offered.
  assert.deepStrictEqual(candidates({ ...ride, offeredTo: ["fav", "near"] }, cars, now), ["far"]);
});

test("tariff and role", () => {
  assert.ok(mayTake({ tariffId: "comfort" }, { role: "driver", tariffs: ["comfort"] }));
  assert.ok(!mayTake({ tariffId: "comfort" }, { role: "driver", tariffs: ["econom"] }));
  assert.ok(!mayTake({}, { role: "driver_blocked" }));
});

test("an order nobody takes is looked for farther away", () => {
  assert.ok(reach(0) < reach(2 * 60_000) && reach(2 * 60_000) < reach(5 * 60_000));
  assert.ok(!needsSweep(now - 30_000, null, now));
  assert.ok(needsSweep(now - 90_000, null, now));
  assert.ok(!needsSweep(now - 3 * 3600_000, null, now));
  assert.ok(!needsSweep(now - 90_000, now + 3600_000, now));
  assert.ok(needsSweep(now - 90_000, now + 10 * 60_000, now));
});

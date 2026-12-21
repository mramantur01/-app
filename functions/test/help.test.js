const test = require("node:test");
const assert = require("node:assert");
const { helpers, reasonText, MAX_HELPERS } = require("../help");

const call = { driverId: "me", lat: 42.87, lng: 74.59 };
const now = 1_000_000_000;
const car = (id, dLat, ageMs = 1000) => ({ id, lat: 42.87 + dLat, lng: 74.59, updatedAtMillis: now - ageMs });

test("the nearest come first and the asker is left out", () => {
  const list = helpers(call, [car("far", 0.02), car("me", 0), car("near", 0.005)], now);
  assert.deepStrictEqual(list.map((c) => c.id), ["near", "far"]);
});

test("cars farther than 3 km or silent for minutes are left out", () => {
  const list = helpers(call, [car("too_far", 0.05), car("stale", 0.001, 10 * 60 * 1000), car("ok", 0.01)], now);
  assert.deepStrictEqual(list.map((c) => c.id), ["ok"]);
});

test("at most ten helpers", () => {
  const many = Array.from({ length: 30 }, (_, i) => car(`c${i}`, 0.0001 * i));
  assert.strictEqual(helpers(call, many, now).length, MAX_HELPERS);
});

test("an unknown reason reads as other", () => {
  assert.strictEqual(reasonText("zzz"), "Другое");
  assert.strictEqual(reasonText("tire"), "Прокол колеса");
});

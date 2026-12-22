const test = require("node:test");
const assert = require("node:assert");
const { stretch, foodUnits, courierAllows, candidates, groupSize, byRating, average, mayTake, reach, isDue } = require("../dispatch");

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

test("a walker gets only near orders, a car goes far, a driver with deliveries is not limited", () => {
  const food = { serviceType: "FOOD", pickupLat: 42.87, pickupLng: 74.6, dropoffLat: 42.88, dropoffLng: 74.6 };
  const courier = { role: "driver", tariffs: ["courier"] };
  assert.ok(courierAllows(food, courier, "Пешком", 0.8));
  assert.ok(!courierAllows(food, courier, "Пешком", 3));
  assert.ok(courierAllows(food, courier, "Велосипед", 3));
  assert.ok(!courierAllows(food, courier, "Велосипед", 6));
  assert.ok(courierAllows(food, courier, "Электромопед", 6));
  assert.ok(!courierAllows(food, courier, "Электромопед", 9));
  assert.ok(courierAllows(food, courier, "Мотоцикл", 8));
  assert.ok(courierAllows(food, courier, "Авто", 15));
  assert.ok(!courierAllows(food, courier, "Авто", 25));
  // The way from the venue to the customer is limited too.
  const farTrip = { ...food, dropoffLat: 42.95 };
  assert.ok(!courierAllows(farTrip, courier, "Пешком", 0.5));
  assert.ok(courierAllows(farTrip, courier, "Мотоцикл", 0.5));
  // A driver who switched deliveries on, a taxi order and an unknown way are not limited.
  assert.ok(courierAllows(food, { role: "driver", tariffs: ["econom", "courier"] }, "Пешком", 9));
  assert.ok(courierAllows({ ...food, serviceType: "TAXI" }, courier, "Пешком", 9));
  assert.ok(courierAllows(food, courier, "", 9));
});

test("the size of an order limits who can carry it", () => {
  const small = "PIN 1 • Купить (еда): Лагман, Чай • Где купить: Ала-Тоо • Покупки ≈ 400 сом";
  const big = "Купить (продукты): Молоко ×3, Хлеб ×2, Вода ×6, Сок ×4 • Где купить: Глобус";
  const two = "Купить (еда): Лагман ×2 • Где купить: А + Б • Ещё: Б (№ 1234): Плов, Чай ×2 • PIN 5";
  assert.strictEqual(foodUnits(small), 2);
  assert.strictEqual(foodUnits(big), 15);
  assert.strictEqual(foodUnits(two), 5);
  const food = (comment) => ({ serviceType: "FOOD", comment, pickupLat: 42.87, pickupLng: 74.6, dropoffLat: 42.871, dropoffLng: 74.6 });
  const courier = { role: "driver", tariffs: ["courier"] };
  assert.ok(courierAllows(food(small), courier, "Пешком", 0.5));
  assert.ok(!courierAllows(food(big), courier, "Пешком", 0.5));
  assert.ok(!courierAllows(food(big), courier, "Велосипед", 0.5));
  assert.ok(courierAllows(food(big), courier, "Мотоцикл", 0.5));
  assert.ok(courierAllows(food(big), courier, "Авто", 0.5));
  assert.ok(!courierAllows(food(two), courier, "Пешком", 0.5));
});

test("the longer nobody takes the order, the farther a courier may go; the size limit stays", () => {
  const min = 60 * 1000;
  assert.strictEqual(stretch(0), 1);
  assert.strictEqual(stretch(6 * min), 1.5);
  assert.strictEqual(stretch(11 * min), 2);
  const food = { serviceType: "FOOD", comment: "Купить (еда): Лагман", pickupLat: 42.87, pickupLng: 74.6, dropoffLat: 42.871, dropoffLng: 74.6 };
  const courier = { role: "driver", tariffs: ["courier"] };
  assert.ok(!courierAllows(food, courier, "Пешком", 2, 0));
  assert.ok(courierAllows(food, courier, "Пешком", 2, 6 * min));
  assert.ok(!courierAllows(food, courier, "Пешком", 3.5, 6 * min));
  assert.ok(courierAllows(food, courier, "Пешком", 3, 11 * min));
  const heavy = { ...food, comment: "Купить (продукты): Вода ×9" };
  assert.ok(!courierAllows(heavy, courier, "Пешком", 0.5, 11 * min));
});

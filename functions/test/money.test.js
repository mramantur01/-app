const test = require("node:test");
const assert = require("node:assert");
const { parkPeriods, driverTotals, parkShare, collected, post } = require("../accounting");
const { driverSource, parkSource, withdraw } = require("../withdraw");

const inc = (n) => ({ inc: n });
function fakeDb(docs = new Map()) {
  const write = (path, data, opts) => {
    const next = opts && opts.merge ? { ...docs.get(path) } : {};
    for (const [k, v] of Object.entries(data)) next[k] = v && v.inc !== undefined ? (next[k] || 0) + v.inc : v;
    docs.set(path, next);
  };
  const doc = (path) => ({ path, set: async (data, opts) => write(path, data, opts) });
  const tx = {
    get: async (ref) => ({ exists: docs.has(ref.path), data: () => docs.get(ref.path) }),
    set: (ref, data, opts) => write(ref.path, data, opts),
  };
  return { docs, doc, runTransaction: (fn) => fn(tx) };
}
const writes = { now: () => 1, increment: inc };

const rules = {
  commissionPercent: 10,
  commission: [],
  goalTrips: 0,
  goalBonusSom: 0,
  tax: [{ from: 0, to: 0, income: 1, social: 1 }],
  parks: parkPeriods([{ park: "p1", from: 0, to: 0 }], { p1: [{ from: 0, percent: 5 }] }),
};
const ride = (at, priceSom, paidOnline = false) => ({ kind: "ride", at, priceSom, paidOnline });

test("every order is split into the service, tax and park accounts once", async () => {
  const db = fakeDb();
  const one = { key: "ride_a", driverId: "d1", item: ride(10, 150), rules };
  assert.equal(await post(db, one, writes), "posted");
  assert.equal(await post(db, one, writes), "duplicate");
  await post(db, { ...one, key: "ride_b" }, writes);
  assert.equal(db.docs.get("company_accounts/service").totalSom, 30);
  // 1% + 1% of 300, rounded on the total as in the reports.
  assert.equal(db.docs.get("company_accounts/tax").totalSom, 6);
  assert.equal(db.docs.get("company_accounts/park_p1").totalSom, 15);
});

test("the driver account: cash orders are charged, card orders are earned", () => {
  const cash = driverTotals([ride(1, 1000)], rules);
  assert.deepEqual(cash, { changeSom: -170, cardSom: 0 });
  const card = driverTotals([ride(1, 1000, true)], rules);
  assert.deepEqual(card, { changeSom: 900 - 70, cardSom: 900 });
});

test("only card money can be taken out, and not twice", async () => {
  const db = fakeDb();
  const totals = driverTotals([ride(1, 1000, true)], rules); // 830 on the account, 200 stay
  const sent = [];
  const send = async (p) => sent.push(p);
  const ask = (id, amountSom) => withdraw(db, { id, amountSom, phone: "+996700000000", source: driverSource("d1", totals) }, { ...writes, send });
  assert.deepEqual(await ask("a", 700), { result: "not_enough", availableSom: 630 });
  assert.deepEqual(await ask("b", 500), { result: "sent" });
  assert.deepEqual(await ask("b", 500), { result: "duplicate" });
  assert.deepEqual(await ask("c", 200), { result: "not_enough", availableSom: 130 });
  assert.equal(sent.length, 1);
  assert.equal(db.docs.get("driver_balances/d1").withdrawnSom, 500);
});

test("a top-up cannot be taken out", async () => {
  const db = fakeDb(new Map([["driver_balances/d1", { paidSom: 5000 }]]));
  const totals = driverTotals([ride(1, 1000)], rules);
  const answer = await withdraw(db, { id: "a", amountSom: 500, phone: "x", source: driverSource("d1", totals) }, { ...writes, send: async () => {} });
  assert.deepEqual(answer, { result: "not_enough", availableSom: 0 });
});

test("money returns only when the bank clearly refused", async () => {
  const totals = driverTotals([ride(1, 1000, true)], rules);
  const run = async (error) => {
    const db = fakeDb();
    const answer = await withdraw(db, { id: "a", amountSom: 500, phone: "x", source: driverSource("d1", totals) }, {
      ...writes, send: async () => { throw error; },
    });
    return [answer.result, db.docs.get("driver_balances/d1").withdrawnSom, db.docs.has("support_tickets/payout_a")];
  };
  assert.deepEqual(await run(Object.assign(new Error("no"), { notSent: true })), ["refused", 0, false]);
  assert.deepEqual(await run(new Error("timeout")), ["checking", 500, true]);
});

test("a park takes its share once, and only what drivers have covered", async () => {
  assert.equal(parkShare([ride(1, 1000), ride(2, 1000, true)], rules, "p1"), 100);
  assert.equal(collected(100, 50), 100);
  assert.equal(collected(100, -30), 70);
  assert.equal(collected(100, -500), 0);
  // The owner already handed over 200 by hand; 100 is carried over from a driver who left.
  const db = fakeDb(new Map([["park_balances/p1", { paidSom: 200, carriedSom: 100 }]]));
  const ask = (id, amountSom) => withdraw(db, { id, amountSom, phone: "x", source: parkSource("p1", 400) }, { ...writes, send: async () => {} });
  assert.deepEqual(await ask("a", 400), { result: "not_enough", availableSom: 300 });
  assert.deepEqual(await ask("b", 300), { result: "sent" });
  assert.deepEqual(await ask("c", 100), { result: "not_enough", availableSom: 0 });
  assert.equal(db.docs.get("park_balances/p1").paidSom, 200);
});


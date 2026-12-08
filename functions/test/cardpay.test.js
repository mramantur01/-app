const test = require("node:test");
const assert = require("node:assert");
const { open, settle } = require("../cardpay");

function fakeDb(entries) {
  const docs = new Map(entries);
  const write = (path, data, opts) => docs.set(path, opts && opts.merge ? { ...docs.get(path), ...data } : data);
  const tx = {
    get: async (ref) => ({ exists: docs.has(ref.path), data: () => docs.get(ref.path) }),
    set: (ref, data, opts) => write(ref.path, data, opts),
  };
  return { docs, doc: (path) => ({ path, set: async (d, o) => write(path, d, o) }), runTransaction: (fn) => fn(tx) };
}
const setup = async () => {
  const db = fakeDb([["rides/r1", { status: "SEARCHING", priceSom: 200 }], ["card_tokens/u1", { token: "t" }]]);
  const moves = [];
  const bank = {
    now: () => 1,
    charge: async (c) => { moves.push(c.amountSom); return { txId: c.id }; },
    refund: async (r) => { moves.push(-r.amountSom); return { txId: r.id }; },
  };
  await open(db, "r1", "u1", bank);
  const ride = (changes) => db.docs.set("rides/r1", { ...db.docs.get("rides/r1"), ...changes });
  return { db, moves, bank, ride };
};

test("the card is charged when ordering, once", async () => {
  const { db, moves, bank } = await setup();
  assert.equal(await settle(db, "r1", bank), "moved");
  assert.equal(await settle(db, "r1", bank), "settled");
  assert.deepEqual(moves, [200]);
  assert.equal(db.docs.get("rides/r1").paidOnline, true);
});

test("a higher price takes the difference, a cancellation returns everything", async () => {
  const { db, moves, bank, ride } = await setup();
  await settle(db, "r1", bank);
  ride({ priceSom: 240 });
  await settle(db, "r1", bank);
  ride({ status: "CANCELLED" });
  await settle(db, "r1", bank);
  assert.deepEqual(moves, [200, 40, -240]);
  assert.equal(db.docs.get("rides/r1").paidOnline, false);
});

test("a refused card leaves the ride for cash", async () => {
  const { db, bank } = await setup();
  const refusing = { ...bank, charge: async () => { throw Object.assign(new Error("no"), { notSent: true }); } };
  assert.equal(await settle(db, "r1", refusing), "refused");
  assert.equal(db.docs.get("rides/r1").paidOnline, undefined);
  assert.equal(db.docs.has("support_tickets/card_r1"), false);
});

test("when the bank does not answer nothing is charged again", async () => {
  const { db, moves, bank } = await setup();
  const silent = { ...bank, charge: async () => { throw new Error("timeout"); } };
  assert.equal(await settle(db, "r1", silent), "checking");
  assert.equal(await settle(db, "r1", bank), "busy");
  assert.deepEqual(moves, []);
  assert.equal(db.docs.has("support_tickets/card_r1"), true);
});

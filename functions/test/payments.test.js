const test = require("node:test");
const assert = require("node:assert");
const crypto = require("crypto");
const { creditPayment } = require("../payments");
const { providers, BadSignature } = require("../providers");

// A tiny stand-in for Firestore: documents in a map.
function fakeDb(docs) {
  const ref = (path) => ({ path });
  return {
    docs,
    doc: ref,
    runTransaction: (run) => run({
      get: async (r) => ({ exists: docs.has(r.path), data: () => docs.get(r.path) }),
      set: (r, value, options) => {
        const old = options && options.merge ? docs.get(r.path) || {} : {};
        const next = { ...old };
        for (const [k, v] of Object.entries(value)) next[k] = v && v.add !== undefined ? (old[k] || 0) + v.add : v;
        docs.set(r.path, next);
      },
    }),
  };
}
const helpers = { now: () => 1, increment: (n) => ({ add: n }) };
const pay = (db, extra) => creditPayment(db, { provider: "hmac", txId: "T1", accountNo: "100245", amountSom: 500, ...extra }, helpers);
const world = () => fakeDb(new Map([["account_numbers/100245", { uid: "azamat" }], ["driver_balances/azamat", { paidSom: 100 }]]));

test("a payment lands on the account of the number", async () => {
  const db = world();
  assert.equal(await pay(db), "credited");
  assert.equal(db.docs.get("driver_balances/azamat").paidSom, 600);
  assert.equal(db.docs.get("driver_balances/azamat/topups/hmac_T1").source, "bank");
});

test("the same operation twice is credited once", async () => {
  const db = world();
  await pay(db);
  assert.equal(await pay(db), "duplicate");
  assert.equal(db.docs.get("driver_balances/azamat").paidSom, 600);
});

test("an unknown number is shown to the owner, not lost", async () => {
  const db = world();
  assert.equal(await pay(db, { accountNo: "999999" }), "unknown_account");
  assert.equal(db.docs.get("support_tickets/pay_hmac_T1").status, "open");
  assert.equal(db.docs.get("driver_balances/azamat").paidSom, 100);
});

test("odd sums wait for the owner and nonsense is refused", async () => {
  assert.equal(await pay(world(), { amountSom: 500.5 }), "review");
  assert.equal(await pay(world(), { amountSom: -5 }), "bad_request");
  assert.equal(await pay(world(), { txId: "a/b" }), "bad_request");
});

test("only a correctly signed message is read", () => {
  const rawBody = Buffer.from(JSON.stringify({ status: "paid", txId: "T1", account: "100245", amount: 500 }));
  const sign = crypto.createHmac("sha256", "s3cret").update(rawBody).digest("hex");
  const read = (signature, secret) => providers.hmac.parseNotification({ rawBody, headers: { "x-signature": signature } }, secret);
  assert.deepEqual(read(sign, "s3cret"), { txId: "T1", accountNo: "100245", amountSom: 500 });
  assert.throws(() => read("0".repeat(64), "s3cret"), BadSignature);
  assert.throws(() => read(sign, ""), BadSignature);
});

test("a card payment marks the ride once and only for the right sum", async () => {
  const rides = () => fakeDb(new Map([["rides/r1", { status: "COMPLETED", priceSom: 200 }]]));
  const card = (db, amountSom) => pay(db, { accountNo: "ride_r1", amountSom });
  const db = rides();
  assert.equal(await card(db, 200), "ride_paid");
  assert.equal(db.docs.get("rides/r1").paidOnline, true);
  assert.equal(await card(db, 200), "duplicate");
  const short = rides();
  assert.equal(await card(short, 20), "review");
  assert.equal(short.docs.get("rides/r1").paidOnline, undefined);
});

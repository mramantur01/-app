const test = require("node:test");
const assert = require("node:assert");
const { addCard, selectCard, removeCard, MAX_CARDS } = require("../cards");

function fakeDb(entries = []) {
  const docs = new Map(entries);
  const tx = {
    get: async (ref) => ({ data: () => docs.get(ref.path) }),
    set: (ref, data) => docs.set(ref.path, data),
    delete: (ref) => docs.delete(ref.path),
  };
  return { docs, doc: (path) => ({ path }), runTransaction: (fn) => fn(tx) };
}
const deps = { now: () => 1 };
const token = (db) => db.docs.get("card_tokens/u").token;
const masks = (db) => db.docs.get("passenger_cards/u").cards.map((c) => c.mask);

test("a second card is added and chosen; the first can be chosen again", async () => {
  const db = fakeDb();
  await addCard(db, "u", "t1", "1111", deps);
  await addCard(db, "u", "t2", "2222", deps);
  assert.deepEqual(masks(db), ["1111", "2222"]);
  assert.equal(token(db), "t2");
  await selectCard(db, "u", "c1", deps);
  assert.equal(token(db), "t1");
  assert.equal(db.docs.get("passenger_cards/u").mask, "1111");
});

test("removing the chosen card moves to another, removing the last clears all", async () => {
  const db = fakeDb();
  await addCard(db, "u", "t1", "1111", deps);
  await addCard(db, "u", "t2", "2222", deps);
  await removeCard(db, "u", "c2", deps);
  assert.equal(token(db), "t1");
  await removeCard(db, "u", "c1", deps);
  assert.equal(db.docs.size, 0);
});

test("a card linked before stays, and there is a limit", async () => {
  const db = fakeDb([["card_tokens/u", { token: "old" }], ["passenger_cards/u", { mask: "0000" }]]);
  await addCard(db, "u", "t2", "2222", deps);
  assert.deepEqual(masks(db), ["0000", "2222"]);
  for (let i = 0; i < 10; i++) await addCard(db, "u", `x${i}`, `${i}`, deps);
  assert.equal(masks(db).length, MAX_CARDS);
  assert.equal(Object.keys(db.docs.get("card_tokens/u").cards).length, MAX_CARDS);
  assert.equal(await selectCard(db, "u", "c1", deps), false);
});

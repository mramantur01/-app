// The passenger's linked cards. The bank's tokens stay in card_tokens (server only); the app sees only
// the last digits in passenger_cards. "token" is always the chosen card's, so charging needs no change.
// No Firebase imports here.

const MAX_CARDS = 5;

async function change(db, uid, edit, { now }) {
  const secret = db.doc(`card_tokens/${uid}`);
  const shown = db.doc(`passenger_cards/${uid}`);
  return db.runTransaction(async (tx) => {
    const had = (await tx.get(secret)).data() || {};
    const seen = (await tx.get(shown)).data() || {};
    let cards = seen.cards || (had.token ? [{ id: "c1", mask: seen.mask || "" }] : []);
    const tokens = { ...(had.cards || (had.token ? { c1: had.token } : {})) };
    let active = seen.active || (cards[0] && cards[0].id) || null;
    const next = edit({ cards, tokens, active });
    if (!next) return false;
    ({ cards, active } = next);
    if (cards.length === 0) {
      tx.delete(secret);
      tx.delete(shown);
      return true;
    }
    const chosen = cards.find((c) => c.id === active) || cards[cards.length - 1];
    tx.set(secret, { token: next.tokens[chosen.id], cards: next.tokens, createdAt: now() });
    tx.set(shown, { mask: chosen.mask, active: chosen.id, cards, createdAt: now() });
    return true;
  });
}

/** A card the bank has just accepted becomes the chosen one. Above the limit the oldest goes. */
const addCard = (db, uid, token, mask, deps) => change(db, uid, ({ cards, tokens }) => {
  const same = cards.find((c) => tokens[c.id] === token);
  if (same) return { cards, tokens, active: same.id };
  const id = `c${cards.reduce((n, c) => Math.max(n, Number(c.id.slice(1)) || 0), 0) + 1}`;
  const kept = [...cards, { id, mask }].slice(-MAX_CARDS);
  const all = { ...tokens, [id]: token };
  return { cards: kept, tokens: Object.fromEntries(kept.map((c) => [c.id, all[c.id]])), active: id };
}, deps);

const selectCard = (db, uid, id, deps) => change(db, uid, ({ cards, tokens }) =>
  (cards.some((c) => c.id === id) ? { cards, tokens, active: id } : null), deps);

const removeCard = (db, uid, id, deps) => change(db, uid, ({ cards, tokens, active }) => {
  if (!cards.some((c) => c.id === id)) return null;
  const kept = cards.filter((c) => c.id !== id);
  const left = { ...tokens };
  delete left[id];
  return { cards: kept, tokens: left, active: active === id ? (kept.length ? kept[kept.length - 1].id : null) : active };
}, deps);

module.exports = { addCard, selectCard, removeCard, MAX_CARDS };

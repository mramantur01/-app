// A driver takes out money that passengers paid by card, a taxi park takes out its share. Money is first set aside on the account,
// then sent; it comes back only when the bank clearly says it was not sent.
// No Firebase imports here, so the rules can be tested without a server.

const MIN_SOM = 100;
// Always left on the account, so the driver can take orders the next day without topping up.
// The owner may change it: config/payments.keepSom.
const KEEP_SOM = 200;

/** What may be taken out: only card earnings, and [keepSom] always stays on the account. */
function available({ paidSom, withdrawnSom, changeSom, cardSom, keepSom = KEEP_SOM }) {
  const account = paidSom - withdrawnSom + changeSom;
  return Math.max(0, Math.min(account - keepSom, cardSom - withdrawnSom));
}

/**
 * Where the money is taken from. [can] counts what is allowed from the balance document, which is read
 * inside the transaction, so two requests at once cannot take the same money.
 */
const driverSource = (uid, totals, keepSom) => ({
  balance: `driver_balances/${uid}`,
  history: `driver_balances/${uid}/topups`,
  owner: { uid },
  start: { paidSom: 0 },
  can: (data) => available({ paidSom: data.paidSom || 0, withdrawnSom: data.withdrawnSom || 0, keepSom, ...totals }),
});

/** [openSom] is the share from the park's current drivers; the rest comes from the owner's own records. */
const parkSource = (parkId, openSom) => ({
  balance: `park_balances/${parkId}`,
  history: null,
  owner: { parkId },
  start: {},
  can: (data) => Math.max(0, (data.carriedSom || 0) + openSom - (data.paidSom || 0) - (data.withdrawnSom || 0)),
});

async function reserve(db, { id, amountSom, phone, source }, { now, increment }) {
  const payout = db.doc(`payouts/${id}`);
  const balance = db.doc(source.balance);
  return db.runTransaction(async (tx) => {
    if ((await tx.get(payout)).exists) return { result: "duplicate" };
    const can = source.can((await tx.get(balance)).data() || {});
    if (amountSom > can) return { result: "not_enough", availableSom: can };
    tx.set(payout, {
      ...source.owner, balance: source.balance, history: source.history,
      amountSom, phone, status: "pending", createdAt: now(),
    });
    const added = Object.fromEntries(Object.entries(source.start).map(([k, v]) => [k, increment(v)]));
    tx.set(balance, { ...added, withdrawnSom: increment(amountSom), updatedAt: now() }, { merge: true });
    if (source.history) tx.set(db.doc(`${source.history}/${id}`), { amountSom: -amountSom, createdAt: now(), source: "withdraw" });
    return { result: "reserved" };
  });
}

/** The bank refused: the money returns. Only a pending payout can be returned, once. */
async function giveBack(db, id, { now, increment }) {
  const payout = db.doc(`payouts/${id}`);
  return db.runTransaction(async (tx) => {
    const snap = await tx.get(payout);
    if (!snap.exists || snap.data().status !== "pending") return false;
    const { balance, history, amountSom } = snap.data();
    tx.set(payout, { status: "refused", finishedAt: now() }, { merge: true });
    tx.set(db.doc(balance), { withdrawnSom: increment(-amountSom), updatedAt: now() }, { merge: true });
    if (history) tx.set(db.doc(`${history}/${id}_back`), { amountSom, createdAt: now(), source: "withdraw_back" });
    return true;
  });
}

/**
 * Reserve, send, finish. [send] asks the bank; it throws an error with notSent = true only when the
 * money certainly did not leave. Any other error leaves the payout for a person to check.
 */
async function withdraw(db, request, { now, increment, send }) {
  const reserved = await reserve(db, request, { now, increment });
  if (reserved.result !== "reserved") return reserved;
  const { id, amountSom, phone } = request;
  try {
    await send({ id, amountSom, phone });
  } catch (e) {
    if (e.notSent) {
      await giveBack(db, id, { now, increment });
      return { result: "refused" };
    }
    await db.doc(`support_tickets/payout_${id}`).set({
      userId: "server",
      name: "Проверьте вывод денег",
      phone,
      text: `Вывод ${amountSom} сом на ${phone} (номер ${id}): банк не ответил. Проверьте в банке, ушли ли деньги.`,
      status: "open",
      createdAt: now(),
    });
    return { result: "checking" };
  }
  await db.doc(`payouts/${id}`).set({ status: "sent", finishedAt: now() }, { merge: true });
  return { result: "sent" };
}

module.exports = { MIN_SOM, KEEP_SOM, available, driverSource, parkSource, withdraw };

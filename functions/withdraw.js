// A driver takes out money that passengers paid by card. Money is first set aside on the account,
// then sent; it comes back only when the bank clearly says it was not sent.
// No Firebase imports here, so the rules can be tested without a server.

const MIN_SOM = 100;
// Always left on the account, so the driver can take orders the next day without topping up.
// The owner may change it: config/payments.keepSom.
const KEEP_SOM = 300;

/** What may be taken out: only card earnings, and [keepSom] always stays on the account. */
function available({ paidSom, withdrawnSom, changeSom, cardSom, keepSom = KEEP_SOM }) {
  const account = paidSom - withdrawnSom + changeSom;
  return Math.max(0, Math.min(account - keepSom, cardSom - withdrawnSom));
}

/**
 * [totals] is the driver's history from accounting.driverTotals. The balance document is read inside
 * the transaction, so two requests at once cannot take the same money.
 */
async function reserve(db, { id, uid, amountSom, phone, totals, keepSom }, { now, increment }) {
  const payout = db.doc(`payouts/${id}`);
  const balance = db.doc(`driver_balances/${uid}`);
  return db.runTransaction(async (tx) => {
    if ((await tx.get(payout)).exists) return { result: "duplicate" };
    const data = (await tx.get(balance)).data() || {};
    const can = available({ paidSom: data.paidSom || 0, withdrawnSom: data.withdrawnSom || 0, keepSom, ...totals });
    if (amountSom > can) return { result: "not_enough", availableSom: can };
    tx.set(payout, { uid, amountSom, phone, status: "pending", createdAt: now() });
    tx.set(balance, { paidSom: increment(0), withdrawnSom: increment(amountSom), updatedAt: now() }, { merge: true });
    tx.set(db.doc(`driver_balances/${uid}/topups/${id}`), { amountSom: -amountSom, createdAt: now(), source: "withdraw" });
    return { result: "reserved" };
  });
}

/** The bank refused: the money returns to the account. Only a pending payout can be returned, once. */
async function giveBack(db, id, { now, increment }) {
  const payout = db.doc(`payouts/${id}`);
  return db.runTransaction(async (tx) => {
    const snap = await tx.get(payout);
    if (!snap.exists || snap.data().status !== "pending") return false;
    const { uid, amountSom } = snap.data();
    tx.set(payout, { status: "refused", finishedAt: now() }, { merge: true });
    tx.set(db.doc(`driver_balances/${uid}`), { withdrawnSom: increment(-amountSom), updatedAt: now() }, { merge: true });
    tx.set(db.doc(`driver_balances/${uid}/topups/${id}_back`), { amountSom, createdAt: now(), source: "withdraw_back" });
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

module.exports = { MIN_SOM, KEEP_SOM, available, withdraw };

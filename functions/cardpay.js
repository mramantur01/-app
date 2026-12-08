// A passenger's linked card: the money is taken when the order is made, and the total is kept
// equal to the ride's price: more is taken if the price grows, the difference or all of it is
// returned if the price falls or the order is cancelled. The card itself stays with the bank;
// we keep only the bank's token. No Firebase imports here.

const ticket = (db, rideId, text, now) => db.doc(`support_tickets/card_${rideId}`).set({
  userId: "server",
  name: "Проверьте оплату картой",
  phone: "",
  text: `Поездка «${rideId}»: ${text}`,
  status: "open",
  createdAt: now(),
});

/** Opens the money record of a ride; nothing is taken yet. */
async function open(db, rideId, uid, { now }) {
  const doc = db.doc(`ride_payments/${rideId}`);
  await db.runTransaction(async (tx) => {
    if (!(await tx.get(doc)).exists) tx.set(doc, { uid, paidSom: 0, count: 0, charges: [], createdAt: now() });
  });
}

/**
 * Brings the money taken for a ride to what it should be. [charge] and [refund] ask the bank; they throw
 * an error with notSent = true only when no money certainly moved. After any other error nothing more
 * is done automatically, so money is never taken or returned twice.
 */
async function settle(db, rideId, bank, again = true) {
  const { now, charge, refund } = bank;
  const rideDoc = db.doc(`rides/${rideId}`);
  const payDoc = db.doc(`ride_payments/${rideId}`);
  const mark = (tx, takenSom) => tx.set(rideDoc, {
    paidOnline: takenSom > 0,
    paymentMethod: takenSom > 0 ? "CARD" : "CASH",
    updatedAt: now(),
  }, { merge: true });

  const step = await db.runTransaction(async (tx) => {
    const pay = (await tx.get(payDoc)).data();
    const ride = (await tx.get(rideDoc)).data();
    if (!pay || !ride) return { result: "none" };
    if (pay.pending) return { result: "busy" };
    const targetSom = ride.status === "CANCELLED" ? 0 : ride.priceSom;
    const diffSom = targetSom - pay.paidSom;
    if (diffSom === 0) return { result: "settled" };
    const count = pay.count + 1;
    const pending = { id: `${rideId}_${count}`, amountSom: diffSom };
    tx.set(payDoc, { pending, count }, { merge: true });
    return { result: "move", pay, pending };
  });
  if (step.result !== "move") return step.result;

  const { pay, pending } = step;
  let txId;
  try {
    if (pending.amountSom > 0) {
      const token = (await db.runTransaction(async (tx) => (await tx.get(db.doc(`card_tokens/${pay.uid}`))).data()) || {}).token;
      if (!token) throw Object.assign(new Error("no card"), { notSent: true });
      ({ txId } = await charge({ id: pending.id, token, amountSom: pending.amountSom }));
    } else {
      ({ txId } = await refund({ id: pending.id, amountSom: -pending.amountSom, charges: pay.charges }));
    }
  } catch (e) {
    if (!e.notSent) {
      await ticket(db, rideId, `банк не ответил, сумма ${pending.amountSom} сом. Проверьте в банке.`, now);
      return "checking";
    }
    await payDoc.set({ pending: null }, { merge: true });
    // Nothing taken yet: the passenger simply pays the driver. Otherwise a person has to look.
    if (pay.paidSom > 0) {
      await ticket(db, rideId, pending.amountSom > 0
        ? `не удалось доснять ${pending.amountSom} сом с карты пассажира.`
        : `не удалось вернуть пассажиру ${-pending.amountSom} сом.`, now);
    }
    return "refused";
  }

  await db.runTransaction(async (tx) => {
    const paidSom = pay.paidSom + pending.amountSom;
    const charges = [...pay.charges, { txId: txId || pending.id, amountSom: pending.amountSom }];
    tx.set(payDoc, { paidSom, charges, pending: null }, { merge: true });
    mark(tx, paidSom);
  });
  // The price may have changed while the bank was answering.
  if (again) await settle(db, rideId, bank, false);
  return "moved";
}

module.exports = { open, settle };

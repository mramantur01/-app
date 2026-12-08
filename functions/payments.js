/**
 * Puts a payment reported by the bank onto the driver's account.
 * No Firebase imports here, so it can be tested without the server.
 */
const MAX_SOM = 100000;

/**
 * @returns "credited", "duplicate" (the bank repeated the message), "unknown_account",
 *          "review" (an odd sum, left for the owner) or "bad_request".
 */
async function creditPayment(db, { provider, txId, accountNo, amountSom }, { now, increment }) {
  const id = String(txId || "");
  if (!/^[A-Za-z0-9._-]{1,100}$/.test(id)) return "bad_request";
  if (typeof amountSom !== "number" || !(amountSom > 0)) return "bad_request";
  const key = `${provider}_${id}`;
  const account = String(accountNo || "").slice(0, 80);
  const payment = db.doc(`payments/${key}`);
  if (account.startsWith("ride_")) {
    return payRide(db, { provider, id, key, rideId: account.slice(5), amountSom }, { now });
  }

  return db.runTransaction(async (tx) => {
    // Banks repeat a notification until they get an answer: the same operation is credited once.
    if ((await tx.get(payment)).exists) return "duplicate";
    const number = /^[1-9][0-9]{5}$/.test(account) ? await tx.get(db.doc(`account_numbers/${account}`)) : null;
    const uid = number && number.exists ? number.data().uid : null;
    const normal = Number.isInteger(amountSom) && amountSom <= MAX_SOM;
    const record = { provider, txId: id, accountNo: account, amountSom, createdAt: now() };

    if (!uid || !normal) {
      const status = uid ? "review" : "unknown_account";
      tx.set(payment, { ...record, status });
      // The owner sees it in the panel under «Поддержка»; money must never disappear silently.
      tx.set(db.doc(`support_tickets/pay_${key}`), {
        userId: "server",
        name: "Оплата не зачислена",
        phone: "",
        text: `Пришло ${amountSom} сом на счёт «${account}» (операция ${id}). ` +
          (uid ? "Сумма необычная." : "Такого номера счёта нет.") + " Проверьте в банке и пополните вручную.",
        status: "open",
        createdAt: now(),
      });
      return status;
    }

    tx.set(payment, { ...record, uid, status: "credited" });
    tx.set(db.doc(`driver_balances/${uid}`), { paidSom: increment(amountSom), updatedAt: now() }, { merge: true });
    tx.set(db.doc(`driver_balances/${uid}/topups/${key}`), { amountSom, createdAt: now(), source: "bank" });
    return "credited";
  });
}

/**
 * The passenger paid for a ride by card: the money is with the service, not the driver.
 * Only this mark (written by the server alone) adds the driver's share to the account.
 */
async function payRide(db, { provider, id, key, rideId, amountSom }, { now }) {
  const payment = db.doc(`payments/${key}`);
  return db.runTransaction(async (tx) => {
    if ((await tx.get(payment)).exists) return "duplicate";
    const ride = /^[A-Za-z0-9_-]{1,100}$/.test(rideId) ? db.doc(`rides/${rideId}`) : null;
    const snap = ride ? await tx.get(ride) : null;
    const data = snap && snap.exists ? snap.data() : null;
    const record = { provider, txId: id, rideId, amountSom, createdAt: now() };
    const ok = data && data.status !== "CANCELLED" && data.paidOnline !== true && data.priceSom === amountSom;

    if (!ok) {
      tx.set(payment, { ...record, status: "review" });
      tx.set(db.doc(`support_tickets/pay_${key}`), {
        userId: "server",
        name: "Оплата картой не сошлась",
        phone: "",
        text: `Пришло ${amountSom} сом за поездку «${rideId}» (операция ${id}). Поездка не найдена, отменена, ` +
          "уже оплачена или сумма другая. Проверьте в банке и при необходимости верните деньги.",
        status: "open",
        createdAt: now(),
      });
      return "review";
    }

    tx.set(payment, { ...record, status: "paid" });
    // The money record of the ride, so a cancellation returns it.
    tx.set(db.doc(`ride_payments/${rideId}`), {
      uid: data.passengerId || "", paidSom: amountSom, count: 0, charges: [{ txId: id, amountSom }], createdAt: now(),
    });
    tx.set(ride, { paidOnline: true, paymentMethod: "CARD", updatedAt: now() }, { merge: true });
    return "ride_paid";
  });
}

module.exports = { creditPayment };

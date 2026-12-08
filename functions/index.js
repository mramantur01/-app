/**
 * KG Taxi server: push notifications and automatic account top-up from the bank.
 *
 * - New order  -> push to drivers on the line in the same city (only users with role "driver").
 * - Status change (driver assigned / arrived / finished / cancelled) -> push to the passenger.
 * - New chat message -> push to the other side of the ride.
 * - paymentNotify: the bank reports a payment -> the driver's account grows by itself.
 * - createTopupQr: the driver app asks for a QR to pay into its own account.
 * - createRidePayment: the passenger app asks for the bank's card page for a ride.
 * - requestPayout: a driver takes out card earnings.
 * - postRide / postIntercity: every finished order is split into the service, tax and park accounts.
 *
 * Needs the Firebase Blaze plan. Deploy:  firebase deploy --only functions
 */
const { onDocumentCreated, onDocumentUpdated } = require("firebase-functions/v2/firestore");
const { setGlobalOptions } = require("firebase-functions/v2");
const { onRequest, onCall, HttpsError } = require("firebase-functions/v2/https");
const { defineSecret, defineString } = require("firebase-functions/params");
const { initializeApp } = require("firebase-admin/app");
const { getFirestore, FieldValue } = require("firebase-admin/firestore");
const { getMessaging } = require("firebase-admin/messaging");
const { creditPayment } = require("./payments");
const { providers, NotConnected } = require("./providers");
const { onSchedule } = require("firebase-functions/v2/scheduler");
const { parkPeriods, driverTotals, post } = require("./accounting");
const { MIN_SOM, KEEP_SOM, withdraw } = require("./withdraw");

// The KG Taxi data lives in a named Firestore database (not "(default)").
const DATABASE = "ai-studio-android-kgtaxi-68b2dabe-46af-41b4-a972-626508d00f13";

setGlobalOptions({ region: "asia-southeast1", maxInstances: 5 });
const app = initializeApp();
const db = getFirestore(app, DATABASE);

// Passenger app tokens are in "device_tokens", driver app tokens in "driver_tokens".
async function tokenOf(uid, collection) {
  if (!uid) return null;
  const snap = await db.collection(collection).doc(uid).get();
  return snap.exists ? snap.get("token") : null;
}

async function send(tokens, title, body, data = {}) {
  const list = tokens.filter(Boolean);
  if (list.length === 0) return;
  const res = await getMessaging().sendEachForMulticast({
    tokens: list,
    notification: { title, body },
    data,
    android: { priority: "high", notification: { channelId: "kg_taxi_trips" } },
  });
  // Forget tokens of uninstalled apps.
  const dead = [];
  res.responses.forEach((r, i) => {
    const code = r.error && r.error.code;
    if (code === "messaging/registration-token-not-registered" || code === "messaging/invalid-registration-token") {
      dead.push(list[i]);
    }
  });
  for (const t of dead) {
    for (const collection of ["device_tokens", "driver_tokens"]) {
      const q = await db.collection(collection).where("token", "==", t).get();
      await Promise.all(q.docs.map((d) => d.ref.delete()));
    }
  }
}

// New order -> drivers on the line in that city.
exports.notifyDriversNewRide = onDocumentCreated(
  { document: "rides/{rideId}", database: DATABASE },
  async (event) => {
    const ride = event.data && event.data.data();
    if (!ride || ride.status !== "SEARCHING") return;
    const online = await db.collection("driver_tokens")
      .where("city", "==", ride.city)
      .where("driverOnline", "==", true)
      .limit(200)
      .get();
    const tokens = [];
    for (const d of online.docs) {
      if (d.id === ride.passengerId) continue;
      const role = await db.collection("roles").doc(d.id).get();
      if (role.exists && role.get("role") === "driver") tokens.push(d.get("token"));
    }
    await send(
      tokens,
      `Новый заказ • ${ride.priceSom} сом`,
      `${ride.pickupAddress} → ${ride.dropoffAddress}`,
      { rideId: event.params.rideId, type: "new_ride" }
    );
  }
);

// Status change -> passenger.
const STATUS_TEXT = {
  ASSIGNED: ["Водитель едет", (r) => [r.driverName, r.driverCar, r.driverPlate].filter(Boolean).join(" • ")],
  ARRIVED: ["Машина подъехала!", () => "Назовите водителю PIN из приложения"],
  COMPLETED: ["Поездка завершена", (r) => `К оплате ${r.priceSom} сом`],
  CANCELLED: ["Заказ отменён", () => "Водитель отменил заказ. Попробуйте заказать снова."],
};

exports.notifyPassengerStatus = onDocumentUpdated(
  { document: "rides/{rideId}", database: DATABASE },
  async (event) => {
    const before = event.data.before.data();
    const after = event.data.after.data();
    if (!before || !after || before.status === after.status) return;
    const t = STATUS_TEXT[after.status];
    if (!t) return;
    // A passenger who cancels does not need a push about it.
    if (after.status === "CANCELLED" && !after.driverId) return;
    await send([await tokenOf(after.passengerId, "device_tokens")], t[0], t[1](after), {
      rideId: event.params.rideId,
      type: "status",
      status: after.status,
    });
  }
);

// Chat message -> the other side.
exports.notifyChatMessage = onDocumentCreated(
  { document: "rides/{rideId}/messages/{msgId}", database: DATABASE },
  async (event) => {
    const msg = event.data && event.data.data();
    if (!msg) return;
    const ride = (await db.collection("rides").doc(event.params.rideId).get()).data();
    if (!ride) return;
    const toPassenger = msg.senderId !== ride.passengerId;
    const target = toPassenger ? ride.passengerId : ride.driverId;
    await send(
      [await tokenOf(target, toPassenger ? "device_tokens" : "driver_tokens")],
      toPassenger ? "Сообщение от водителя" : "Сообщение от пассажира",
      String(msg.text).slice(0, 200),
      { rideId: event.params.rideId, type: "chat" }
    );
  }
);

// ---------- payments ----------
// The key from the bank. Typed by the owner at deploy time; never written into the code.
const PAYMENT_SECRET = defineSecret("PAYMENT_SECRET");
// Which entry of providers.js is in use. Empty = no bank yet, and every request is refused.
const PAYMENT_PROVIDER = defineString("PAYMENT_PROVIDER", { default: "" });

// The bank calls this address after a payment.
exports.paymentNotify = onRequest({ secrets: [PAYMENT_SECRET] }, async (req, res) => {
  if (req.method !== "POST") return res.status(405).send("POST only");
  const name = PAYMENT_PROVIDER.value();
  const provider = providers[name];
  if (!provider) return res.status(503).send("not connected");
  let payment;
  try {
    payment = provider.parseNotification(req, PAYMENT_SECRET.value());
  } catch (e) {
    console.warn("rejected payment notification:", e.message);
    return res.status(401).send("rejected");
  }
  if (!payment) return res.json({ result: "ignored" });
  const result = await creditPayment(db, { provider: name, ...payment }, {
    now: () => FieldValue.serverTimestamp(),
    increment: (n) => FieldValue.increment(n),
  });
  console.log("payment", payment.txId, result);
  return res.status(result === "bad_request" ? 400 : 200).json({ result });
});

// The signed-in driver asks for a QR (a payment link) for the chosen sum.
exports.createTopupQr = onCall({ secrets: [PAYMENT_SECRET] }, async (request) => {
  const uid = request.auth && request.auth.uid;
  if (!uid) throw new HttpsError("unauthenticated", "Войдите в аккаунт");
  const amountSom = request.data && request.data.amountSom;
  if (!Number.isInteger(amountSom) || amountSom < 50 || amountSom > 100000) {
    throw new HttpsError("invalid-argument", "Сумма от 50 до 100000 сом");
  }
  const account = (await db.collection("driver_account_ids").doc(uid).get()).get("number");
  if (!account) throw new HttpsError("failed-precondition", "Номер счёта ещё не выдан");
  const provider = providers[PAYMENT_PROVIDER.value()];
  if (!provider) throw new HttpsError("unavailable", "Банк ещё не подключён");
  try {
    const { link } = await provider.createQr({ accountNo: account, amountSom, secret: PAYMENT_SECRET.value() });
    return { link };
  } catch (e) {
    if (e instanceof NotConnected) throw new HttpsError("unavailable", "Банк ещё не подключён");
    console.error("createQr failed:", e.message);
    throw new HttpsError("internal", "Банк не ответил, попробуйте ещё раз");
  }
});

// The passenger pays for their own ride by card. The sum is taken from the ride, never from the phone.
exports.createRidePayment = onCall({ secrets: [PAYMENT_SECRET] }, async (request) => {
  const uid = request.auth && request.auth.uid;
  if (!uid) throw new HttpsError("unauthenticated", "Войдите в аккаунт");
  const rideId = String((request.data && request.data.rideId) || "");
  if (!/^[A-Za-z0-9_-]{1,100}$/.test(rideId)) throw new HttpsError("invalid-argument", "Нет поездки");
  const ride = (await db.collection("rides").doc(rideId).get()).data();
  if (!ride || ride.passengerId !== uid) throw new HttpsError("permission-denied", "Это не ваша поездка");
  if (ride.status === "CANCELLED" || ride.paidOnline === true) throw new HttpsError("failed-precondition", "Оплата не нужна");
  const provider = providers[PAYMENT_PROVIDER.value()];
  if (!provider) throw new HttpsError("unavailable", "Банк ещё не подключён");
  try {
    const { link } = await provider.createCardPayment({ orderId: `ride_${rideId}`, amountSom: ride.priceSom, secret: PAYMENT_SECRET.value() });
    return { link };
  } catch (e) {
    if (e instanceof NotConnected) throw new HttpsError("unavailable", "Банк ещё не подключён");
    console.error("createCardPayment failed:", e.message);
    throw new HttpsError("internal", "Банк не ответил, попробуйте ещё раз");
  }
});

// ---------- automatic distribution and withdrawal ----------
const writes = { now: () => FieldValue.serverTimestamp(), increment: (n) => FieldValue.increment(n) };
const millis = (t) => (t && t.toMillis ? t.toMillis() : 0);

/** Percentages that apply to this driver: commission history, tax, daily bonus and taxi park. */
async function rulesFor(driverId) {
  const [config, commission, tax, role] = await Promise.all(
    ["config/app", "config/commission", "config/tax", `roles/${driverId}`].map((path) => db.doc(path).get())
  );
  const spans = role.get("parkSpans") || [];
  const rates = {};
  for (const park of new Set(spans.map((s) => s.park))) {
    const list = await db.collection(`parks/${park}/rates`).get();
    rates[park] = list.docs.map((d) => ({ percent: d.get("percent") || 0, from: millis(d.get("from")) }));
  }
  return {
    commissionPercent: config.get("commissionPercent") ?? 14,
    goalTrips: config.get("goalTrips") || 0,
    goalBonusSom: config.get("goalBonusSom") || 0,
    commission: [...(commission.get("periods") || [])].sort((a, b) => a.from - b.from),
    tax: tax.get("periods") || [],
    parks: parkPeriods(spans, rates),
  };
}

const rideItem = (r) => ({ kind: "ride", at: millis(r.createdAt), priceSom: r.priceSom || 0, paidOnline: r.paidOnline === true });
const seatsItem = (t) => ({
  kind: "seats",
  at: millis(t.departureAt),
  priceSom: Math.max(0, (t.seatsTotal || 0) - (t.seatsLeft || 0)) * (t.pricePerSeat || 0),
});

// A ride has just finished: split its price between the accounts.
exports.postRide = onDocumentUpdated({ document: "rides/{rideId}", database: DATABASE }, async (event) => {
  const before = event.data.before.data();
  const after = event.data.after.data();
  if (!after || after.status !== "COMPLETED" || before.status === "COMPLETED" || !after.driverId) return;
  await post(db, { key: `ride_${event.params.rideId}`, driverId: after.driverId, item: rideItem(after), rules: await rulesFor(after.driverId) }, writes);
});

// Seats on intercity trips are counted once the car has left.
exports.postIntercity = onSchedule("every 60 minutes", async () => {
  const trips = await db.collection("intercity_trips")
    .where("departureAt", ">", new Date(Date.now() - 3 * 86400000))
    .where("departureAt", "<=", new Date())
    .get();
  for (const d of trips.docs) {
    const t = d.data();
    const item = seatsItem(t);
    if (t.status === "cancelled" || !t.driverId || item.priceSom <= 0) continue;
    await post(db, { key: `trip_${d.id}`, driverId: t.driverId, item, rules: await rulesFor(t.driverId) }, writes);
  }
});

async function historyOf(driverId) {
  const [rides, trips] = await Promise.all(
    ["rides", "intercity_trips"].map((c) => db.collection(c).where("driverId", "==", driverId).limit(20000).get())
  );
  return [
    ...rides.docs.map((d) => d.data()).filter((r) => r.status === "COMPLETED").map(rideItem),
    ...trips.docs.map((d) => d.data())
      .filter((t) => t.status !== "cancelled" && millis(t.departureAt) <= Date.now())
      .map(seatsItem),
  ];
}

// A driver takes out card earnings. The balance is counted here, never taken from the phone.
exports.requestPayout = onCall({ secrets: [PAYMENT_SECRET] }, async (request) => {
  const uid = request.auth && request.auth.uid;
  if (!uid) throw new HttpsError("unauthenticated", "Войдите в аккаунт");
  const { amountSom, phone, requestId } = request.data || {};
  if (!Number.isInteger(amountSom) || amountSom < MIN_SOM || amountSom > 100000) {
    throw new HttpsError("invalid-argument", `Вывести можно от ${MIN_SOM} до 100000 сом`);
  }
  if (!/^\+996\d{9}$/.test(String(phone))) throw new HttpsError("invalid-argument", "Номер телефона: +996 и 9 цифр");
  if (!/^[A-Za-z0-9-]{8,60}$/.test(String(requestId))) throw new HttpsError("invalid-argument", "Повторите ещё раз");
  if ((await db.doc(`roles/${uid}`).get()).get("role") !== "driver") {
    throw new HttpsError("permission-denied", "Напишите в поддержку");
  }
  const provider = providers[PAYMENT_PROVIDER.value()];
  if (!provider) throw new HttpsError("unavailable", "Банк ещё не подключён");
  const totals = driverTotals(await historyOf(uid), await rulesFor(uid));
  const keepSom = (await db.doc("config/payments").get()).get("keepSom") ?? KEEP_SOM;
  const answer = await withdraw(db, { id: `${uid}_${requestId}`, uid, amountSom, phone, totals, keepSom }, {
    ...writes,
    send: (payout) => provider.sendPayout({ ...payout, secret: PAYMENT_SECRET.value() }),
  });
  if (answer.result === "not_enough") {
    throw new HttpsError("failed-precondition", `Сейчас можно вывести не больше ${answer.availableSom} сом`);
  }
  if (answer.result === "refused") throw new HttpsError("unavailable", "Банк не принял перевод. Деньги остались на счёте");
  return { result: answer.result };
});

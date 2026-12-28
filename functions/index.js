/**
 * KG Taxi server: push notifications and automatic account top-up from the bank.
 *
 * - New order  -> push to drivers on the line in the same city (only users with role "driver").
 * - Status change (driver assigned / arrived / finished / cancelled) -> push to the passenger.
 * - New chat message -> push to the other side of the ride.
 * - paymentNotify: the bank reports a payment -> the driver's account grows by itself.
 * - createTopupQr: the driver app asks for a QR to pay into its own account.
 * - createRidePayment: the passenger app asks for the bank's card page for a ride.
 * - bindCard / unbindCard / selectCard / payRideWithCard: a passenger's linked card, charged when ordering.
 * - settleRidePayment: returns or tops up that money when the order is cancelled or its price changes.
 * - requestPayout: a driver takes out card earnings.
 * - requestParkPayout: a taxi park's director takes out the park's share.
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
const { getAuth } = require("firebase-admin/auth");
const { creditPayment } = require("./payments");
const cards = require("./cards");
const cardpay = require("./cardpay");
const { providers, NotConnected } = require("./providers");
const { onSchedule } = require("firebase-functions/v2/scheduler");
const { parkPeriods, driverTotals, parkShare, collected, post } = require("./accounting");
const { MIN_SOM, KEEP_SOM, driverSource, parkSource, withdraw } = require("./withdraw");
const { helpers, reasonText, URGENT } = require("./help");
const phonecode = require("./phonecode");
const { courierAllows, candidates, groupSize, byRating, average, mayTake, reach, isDue, OFFER_MS, ROUND_PAUSE_MS } = require("./dispatch");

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

// An iPhone shows a push by itself, also when the app is closed, so the push names the sound: a file KG Driver keeps on
// the phone (IosDriverSignals.kt) or the usual one. The collapse id lets the app replace and take back its own alert.
const IPHONE_ALERTS = {
  new_ride: { sound: "new_order.wav", id: "new_order" },
  help_call: { sound: "help.wav", id: "help_call" },
};
function forIphone(title, body, type) {
  const loud = IPHONE_ALERTS[type];
  if (!loud) return { payload: { aps: { sound: "default" } } };
  return {
    headers: { "apns-collapse-id": loud.id },
    payload: { aps: { alert: { title, body }, sound: loud.sound, "interruption-level": "time-sensitive" } },
  };
}

async function send(tokens, title, body, data = {}, channelId = "kg_taxi_trips", dataOnly = false) {
  const list = tokens.filter(Boolean);
  if (list.length === 0) return;
  // dataOnly: the app builds the alert itself (siren, full screen), so it runs even when the app is closed.
  const res = await getMessaging().sendEachForMulticast(
    dataOnly
      ? { tokens: list, data: { ...data, title, body }, android: { priority: "high" }, apns: forIphone(title, body, data.type) }
      : {
        tokens: list, notification: { title, body }, data,
        android: { priority: "high", notification: { channelId } },
        apns: forIphone(title, body, data.type),
      }
  );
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

// The system gives each order to one driver at a time (see dispatch.js): the ride names them in `offeredTo`.
// config/dispatch.seenAt tells the driver apps this server is working; without it they read every order of the city.
// By place only, not by town name: the car nearest to the pickup may stand just across a town line.
async function carsAround(ride, degrees) {
  const wide = degrees / Math.cos((ride.pickupLat * Math.PI) / 180);
  const snap = await db.collection("cars_nearby")
    .where("lat", ">=", ride.pickupLat - degrees)
    .where("lat", "<=", ride.pickupLat + degrees)
    .limit(2000)
    .get();
  return snap.docs.filter((d) => Math.abs(d.get("lng") - ride.pickupLng) <= wide).map((d) => ({
    id: d.id,
    lat: d.get("lat"),
    lng: d.get("lng"),
    busy: d.get("busy") === true,
    delivery: d.get("delivery") === true,
    updatedAtMillis: d.get("updatedAt") ? d.get("updatedAt").toMillis() : 0,
  }));
}

const pause = (ms) => new Promise((done) => setTimeout(done, ms));

// The driver's average stars, kept in driver_stats; counted from past rides the first time it is needed.
async function ratingOf(uid) {
  const ref = db.collection("driver_stats").doc(uid);
  const saved = await ref.get();
  if (saved.exists) return average(saved.get("sum"), saved.get("count"));
  const rides = await db.collection("rides").where("driverId", "==", uid).limit(500).get();
  const stars = rides.docs.map((d) => d.get("driverRating")).filter((n) => n > 0);
  const sum = stars.reduce((a, b) => a + b, 0);
  await ref.set({ sum, count: stars.length });
  return average(sum, stars.length);
}

// A passenger has rated the trip: add it to the driver's stars.
exports.countDriverRating = onDocumentUpdated({ document: "rides/{rideId}", database: DATABASE }, async (event) => {
  const before = event.data.before.data();
  const after = event.data.after.data();
  if (!after || !after.driverId || before.driverRating || !(after.driverRating > 0)) return;
  const ref = db.collection("driver_stats").doc(after.driverId);
  // Without a document yet, the first count from past rides will include this one.
  if ((await ref.get()).exists) {
    await ref.update({ sum: FieldValue.increment(after.driverRating), count: FieldValue.increment(1) });
  }
});

// Offers the order to one driver: of those closest, the best rated who may take it and has no other offer on screen.
// Returns how long to wait before looking again, or null when the order no longer needs offering.
async function offerNext(rideRef) {
  const ride = (await rideRef.get()).data();
  if (!ride || ride.status !== "SEARCHING" || !ride.pickupLat) return null;
  const left = millis(ride.offerUntil) - Date.now();
  if (left > 0) return left;
  const age = ride.createdAt ? Date.now() - ride.createdAt.toMillis() : 0;
  let waiting = candidates(ride, await carsAround(ride, reach(age)));
  const ids = [];
  // The closest group with anyone able to take it, best rated first.
  while (waiting.length > 0 && ids.length === 0) {
    const group = waiting.slice(0, groupSize(waiting));
    waiting = waiting.slice(group.length);
    const able = [];
    for (const car of group) {
      const role = await db.collection("roles").doc(car.id).get();
      const offered = await db.collection("driver_offers").doc(car.id).get();
      const elsewhere = millis(offered.get("until")) > Date.now() && offered.get("rideId") !== rideRef.id;
      let near = true;
      if (role.exists && ride.serviceType === "FOOD") {
        const app = await db.collection("driver_applications").doc(car.id).get();
        near = courierAllows(ride, role.data(), app.exists ? app.get("carModel") : "", car.d, age);
      }
      if (role.exists && near && mayTake(ride, role.data(), car) && !elsewhere) able.push({ ...car, rating: await ratingOf(car.id) });
    }
    ids.push(...byRating(able).map((c) => c.id));
  }
  for (const id of ids) {
    // In one transaction: a driver gets one offer at a time, and an order has one driver at a time.
    const busyRef = db.collection("driver_offers").doc(id);
    const taken = await db.runTransaction(async (tx) => {
      const [now, other] = [await tx.get(rideRef), await tx.get(busyRef)];
      if (now.get("status") !== "SEARCHING" || millis(now.get("offerUntil")) > Date.now()) return false;
      if (millis(other.get("until")) > Date.now() && other.get("rideId") !== rideRef.id) return false;
      const until = new Date(Date.now() + OFFER_MS);
      tx.set(busyRef, { rideId: rideRef.id, until });
      tx.update(rideRef, { offeredTo: [id], offerUntil: until, askedDrivers: FieldValue.arrayUnion(id) });
      return true;
    });
    if (!taken) continue;
    await send(
      [await tokenOf(id, "driver_tokens")],
      `Новый заказ • ${ride.priceSom} сом`,
      `${ride.pickupAddress} → ${ride.dropoffAddress}`,
      { rideId: rideRef.id, type: "new_ride" }
    );
    return OFFER_MS;
  }
  // Nobody to ask: take the offer off the last driver, and after a pause start a new round.
  const roundOver = Date.now() - millis(ride.offerUntil) > ROUND_PAUSE_MS;
  if ((ride.offeredTo || []).length > 0) await rideRef.update({ offeredTo: [] });
  if (roundOver && (ride.askedDrivers || []).length > 0) await rideRef.update({ askedDrivers: [] });
  return 5000;
}

// Goes from driver to driver until somebody takes the order, the passenger cancels, or the time is up.
async function dispatchRide(rideRef, budgetMs) {
  const end = Date.now() + budgetMs;
  while (Date.now() < end) {
    const wait = await offerNext(rideRef);
    if (wait === null) return;
    await pause(Math.min(wait + 200, 5000));
  }
}

exports.notifyDriversNewRide = onDocumentCreated(
  { document: "rides/{rideId}", database: DATABASE, timeoutSeconds: 540 },
  async (event) => {
    const ride = event.data && event.data.data();
    // A pre-order is shown in the pre-order list; the sweep offers it shortly before its time.
    if (!ride || ride.status !== "SEARCHING" || ride.scheduledAt) return;
    await dispatchRide(event.data.ref, 8 * 60 * 1000);
  }
);

// Every minute: carry on with orders whose own run has ended (old ones, returned ones, pre-orders),
// and say that dispatching works.
exports.dispatchSweep = onSchedule({ schedule: "every 1 minutes", timeoutSeconds: 120 }, async () => {
  const beat = db.collection("config").doc("dispatch");
  const last = (await beat.get()).get("seenAt");
  if (!last || Date.now() - last.toMillis() > 4 * 60 * 1000) await beat.set({ seenAt: FieldValue.serverTimestamp() });
  const open = await db.collection("rides").where("status", "==", "SEARCHING").limit(1000).get();
  const idle = open.docs.filter((d) =>
    isDue(millis(d.get("createdAt")), millis(d.get("scheduledAt"))) &&
    // Nobody is looking after it: its last offer ran out a while ago, or it never had one.
    Date.now() - (millis(d.get("offerUntil")) || millis(d.get("createdAt"))) > 10 * 1000);
  await Promise.all(idle.map((d) => dispatchRide(d.ref, 50 * 1000)));
});

// Status change -> passenger.
const STATUS_TEXT = {
  ASSIGNED: ["Водитель едет", (r) => [r.driverName, r.driverCar, r.driverPlate].filter(Boolean).join(" • ")],
  ARRIVED: ["Машина подъехала!", () => "Назовите водителю PIN из приложения"],
  COMPLETED: ["Поездка завершена", (r) => (r.paidOnline ? `Оплачено картой: ${r.priceSom} сом` : `К оплате ${r.priceSom} сом`)],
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
  if (payment.cardFor) {
    if (!/^[A-Za-z0-9_-]{1,128}$/.test(payment.cardFor)) return res.status(400).json({ result: "bad_request" });
    await cards.addCard(db, payment.cardFor, payment.token, payment.mask, writes);
    return res.json({ result: "card_saved" });
  }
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
  // No sum = the permanent QR of the account: the driver pays any sum, the bank reports it with the account number.
  const asked = request.data && request.data.amountSom;
  const amountSom = asked == null ? null : asked;
  if (amountSom !== null && (!Number.isInteger(amountSom) || amountSom < 50 || amountSom > 100000)) {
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
  // Only while driving: later the driver may already have taken cash.
  if (ride.status !== "IN_PROGRESS" || ride.paidOnline === true) throw new HttpsError("failed-precondition", "Оплата не нужна");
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
/** The sum, the phone and the request number must be well formed. */
function payoutRequest(data) {
  const { amountSom, phone, requestId } = data || {};
  if (!Number.isInteger(amountSom) || amountSom < MIN_SOM || amountSom > 100000) {
    throw new HttpsError("invalid-argument", `Вывести можно от ${MIN_SOM} до 100000 сом`);
  }
  if (!/^\+996\d{9}$/.test(String(phone))) throw new HttpsError("invalid-argument", "Номер телефона: +996 и 9 цифр");
  if (!/^[A-Za-z0-9-]{8,60}$/.test(String(requestId))) throw new HttpsError("invalid-argument", "Повторите ещё раз");
  return { amountSom, phone, requestId };
}

function connectedBank() {
  const provider = providers[PAYMENT_PROVIDER.value()];
  if (!provider) throw new HttpsError("unavailable", "Банк ещё не подключён");
  return provider;
}

async function sendOut(provider, request) {
  const answer = await withdraw(db, request, {
    ...writes,
    send: (payout) => provider.sendPayout({ ...payout, secret: PAYMENT_SECRET.value() }),
  });
  if (answer.result === "not_enough") {
    throw new HttpsError("failed-precondition", `Сейчас можно вывести не больше ${answer.availableSom} сом`);
  }
  if (answer.result === "refused") throw new HttpsError("unavailable", "Банк не принял перевод. Деньги остались на счёте");
  return { result: answer.result };
}

exports.requestPayout = onCall({ secrets: [PAYMENT_SECRET] }, async (request) => {
  const uid = request.auth && request.auth.uid;
  if (!uid) throw new HttpsError("unauthenticated", "Войдите в аккаунт");
  const { amountSom, phone, requestId } = payoutRequest(request.data);
  if ((await db.doc(`roles/${uid}`).get()).get("role") !== "driver") {
    throw new HttpsError("permission-denied", "Напишите в поддержку");
  }
  const provider = connectedBank();
  const totals = driverTotals(await historyOf(uid), await rulesFor(uid));
  const keepSom = (await db.doc("config/payments").get()).get("keepSom") ?? KEEP_SOM;
  return sendOut(provider, { id: `${uid}_${requestId}`, amountSom, phone, source: driverSource(uid, totals, keepSom) });
});

/** The park's share from its current drivers, counting only what those drivers have covered. */
async function parkOpenShare(parkId) {
  const drivers = await db.collection("roles").where("parkId", "==", parkId).get();
  let total = 0;
  for (const d of drivers.docs) {
    const rules = await rulesFor(d.id);
    const items = await historyOf(d.id);
    const open = (d.get("parkSpans") || []).filter((s) => s.park === parkId && !s.to);
    const rates = await db.collection(`parks/${parkId}/rates`).get();
    const list = rates.docs.map((r) => ({ percent: r.get("percent") || 0, from: millis(r.get("from")) }));
    const share = parkShare(items, { ...rules, parks: parkPeriods(open, { [parkId]: list }) }, parkId);
    const money = (await db.doc(`driver_balances/${d.id}`).get()).data() || {};
    const account = (money.paidSom || 0) - (money.withdrawnSom || 0) + driverTotals(items, rules).changeSom;
    total += collected(share, account);
  }
  return total;
}

// The director of a taxi park takes out the park's share.
exports.requestParkPayout = onCall({ secrets: [PAYMENT_SECRET] }, async (request) => {
  const token = request.auth && request.auth.token;
  if (!token || !token.email || !token.email_verified) throw new HttpsError("unauthenticated", "Войдите через Google");
  // A park never takes money out by itself: it sends a request and the KG Taxi owner approves it.
  throw new HttpsError("failed-precondition", "Парк выводит деньги по заявке владельцу KG Taxi");
  // eslint-disable-next-line no-unreachable
  const { amountSom, phone, requestId } = payoutRequest(request.data);
  const parkId = (await db.doc(`park_invites/${token.email.toLowerCase()}`).get()).get("parkId");
  const park = parkId ? (await db.doc(`parks/${parkId}`).get()).data() : null;
  if (!park || park.active !== true || (park.perms || {}).withdraw !== true) {
    throw new HttpsError("permission-denied", "Вывод закрыт. Напишите владельцу KG Taxi");
  }
  const provider = connectedBank();
  const source = parkSource(parkId, await parkOpenShare(parkId));
  return sendOut(provider, { id: `park_${parkId}_${requestId}`, amountSom, phone, source });
});

// ---------- the passenger's linked card ----------
const bankFor = (provider) => ({
  now: () => FieldValue.serverTimestamp(),
  charge: (c) => provider.chargeCard({ ...c, secret: PAYMENT_SECRET.value() }),
  refund: (r) => provider.refund({ ...r, secret: PAYMENT_SECRET.value() }),
});

// Opens the bank's page where the card is typed once. Card numbers never pass through us.
exports.bindCard = onCall({ secrets: [PAYMENT_SECRET] }, async (request) => {
  const uid = request.auth && request.auth.uid;
  if (!uid) throw new HttpsError("unauthenticated", "Войдите в аккаунт");
  const provider = connectedBank();
  try {
    const { link } = await provider.createCardBinding({ orderId: `card_${uid}`, secret: PAYMENT_SECRET.value() });
    return { link };
  } catch (e) {
    if (e instanceof NotConnected) throw new HttpsError("unavailable", "Банк ещё не подключён");
    console.error("createCardBinding failed:", e.message);
    throw new HttpsError("internal", "Банк не ответил, попробуйте ещё раз");
  }
});

exports.unbindCard = onCall(async (request) => {
  const uid = request.auth && request.auth.uid;
  if (!uid) throw new HttpsError("unauthenticated", "Войдите в аккаунт");
  const cardId = String((request.data && request.data.cardId) || "");
  if (cardId) await cards.removeCard(db, uid, cardId, writes);
  // No card named (the account is being deleted): all of them go.
  else await Promise.all([db.doc(`card_tokens/${uid}`).delete(), db.doc(`passenger_cards/${uid}`).delete()]);
  return { result: "removed" };
});

// Which of the linked cards pays from now on.
exports.selectCard = onCall(async (request) => {
  const uid = request.auth && request.auth.uid;
  if (!uid) throw new HttpsError("unauthenticated", "Войдите в аккаунт");
  if (!(await cards.selectCard(db, uid, String((request.data && request.data.cardId) || ""), writes))) {
    throw new HttpsError("not-found", "Такой карты нет");
  }
  return { result: "selected" };
});

// Takes the price of the passenger's own order from the linked card.
exports.payRideWithCard = onCall({ secrets: [PAYMENT_SECRET] }, async (request) => {
  const uid = request.auth && request.auth.uid;
  if (!uid) throw new HttpsError("unauthenticated", "Войдите в аккаунт");
  const rideId = String((request.data && request.data.rideId) || "");
  if (!/^[A-Za-z0-9_-]{1,100}$/.test(rideId)) throw new HttpsError("invalid-argument", "Нет поездки");
  const ride = (await db.doc(`rides/${rideId}`).get()).data();
  if (!ride || ride.passengerId !== uid) throw new HttpsError("permission-denied", "Это не ваша поездка");
  if (["COMPLETED", "CANCELLED"].includes(ride.status)) throw new HttpsError("failed-precondition", "Оплата не нужна");
  const provider = connectedBank();
  await cardpay.open(db, rideId, uid, writes);
  const result = await cardpay.settle(db, rideId, bankFor(provider));
  if (result === "refused") throw new HttpsError("failed-precondition", "С карты снять не удалось. Оплатите водителю наличными");
  return { result };
});

// The order was cancelled, finished or its price changed: make the money match.
exports.settleRidePayment = onDocumentUpdated(
  { document: "rides/{rideId}", database: DATABASE, secrets: [PAYMENT_SECRET] },
  async (event) => {
    const before = event.data.before.data();
    const after = event.data.after.data();
    if (!after || (before.status === after.status && before.priceSom === after.priceSom)) return;
    const provider = providers[PAYMENT_PROVIDER.value()];
    if (provider) await cardpay.settle(db, event.params.rideId, bankFor(provider));
  }
);

// ---------- a driver asks the drivers near by for help ----------
// The park and the dispatcher see it as an SOS alert; the nearest cars get a loud push.
exports.notifyHelpCall = onDocumentCreated({ document: "help_calls/{id}", database: DATABASE }, async (event) => {
  const call = event.data.data();
  const id = event.params.id;
  const reason = reasonText(call.reason);
  await db.doc(`sos_alerts/help_${id}`).set({
    userId: call.driverId,
    lat: call.lat,
    lng: call.lng,
    address: String(call.address || "").slice(0, 200),
    city: String(call.city || "").slice(0, 50),
    driverName: call.name || "",
    carInfo: [call.car, call.plate].filter(Boolean).join(" ").slice(0, 80),
    reason: call.reason,
    note: String(call.note || "").slice(0, 120),
    resolved: false,
    createdAt: FieldValue.serverTimestamp(),
  });
  const near = helpers(call, await carsAround({ pickupLat: call.lat, pickupLng: call.lng }, 0.05));
  const tokens = [];
  for (const car of near) tokens.push(await tokenOf(car.id, "driver_tokens"));
  await send(
    tokens,
    URGENT.has(call.reason) ? "Водителю рядом нужна срочная помощь" : "Водителю рядом нужна помощь",
    `${call.name || "Водитель"}: ${reason}. ${call.address || ""}`.trim(),
    { type: "help_call", helpId: id },
    "kg_taxi_help_v1",
    true
  );
  await event.data.ref.set({ notified: near.length }, { merge: true });
});

// The driver says it is over: the alert in the panel is closed too.
exports.closeHelpCall = onDocumentUpdated({ document: "help_calls/{id}", database: DATABASE }, async (event) => {
  const [before, after] = [event.data.before.data(), event.data.after.data()];
  if (before.status === "open" && after.status !== "open") {
    await db.doc(`sos_alerts/help_${event.params.id}`).set({ resolved: true, resolvedAt: FieldValue.serverTimestamp(), resolvedBy: "driver" }, { merge: true });
  }
});


// --- Phone confirmation by SMS through Nikita (smspro.nikita.kg) ---
// sendPhoneCode: sends a 6-digit code. confirmPhoneCode: checks it; for a signed-out caller it returns a sign-in token,
// so the confirmed phone is the sign-in itself. The code is stored only as a hash in "phone_codes" (closed to apps).
const NIKITA_LOGIN = defineSecret("NIKITA_LOGIN");
const NIKITA_PASSWORD = defineSecret("NIKITA_PASSWORD");
// Sender name approved by Nikita. NIKITA_TEST "1" = Nikita accepts the request but sends nothing and charges nothing.
const NIKITA_SENDER = defineString("NIKITA_SENDER", { default: "KGTaxi" });
const NIKITA_TEST = defineString("NIKITA_TEST", { default: "1" });

exports.sendPhoneCode = onCall({ secrets: [NIKITA_LOGIN, NIKITA_PASSWORD], maxInstances: 3 }, async (request) => {
  const phone = phonecode.normalizePhone(request.data && request.data.phone);
  if (!phone) throw new HttpsError("invalid-argument", "Введите номер: 0555 123 456");
  const ref = db.collection("phone_codes").doc(phone);
  const snap = await ref.get();
  const sentAt = snap.exists ? (snap.get("sentAt") || []) : [];
  const now = Date.now();
  const may = phonecode.maySend(sentAt, now);
  if (may === "wait") throw new HttpsError("resource-exhausted", "Подождите минуту и запросите код ещё раз.");
  if (may === "too_many") throw new HttpsError("resource-exhausted", "Слишком много кодов. Попробуйте через час.");
  const code = phonecode.newCode();
  const salt = require("crypto").randomBytes(8).toString("hex");
  const test = NIKITA_TEST.value() !== "0";
  let status = -1;
  try {
    const res = await fetch("https://smspro.nikita.kg/api/message", {
      method: "POST",
      headers: { "Content-Type": "application/xml" },
      body: phonecode.buildXml({ login: NIKITA_LOGIN.value(), password: NIKITA_PASSWORD.value(), id: phonecode.messageId(),
        sender: NIKITA_SENDER.value(), text: phonecode.smsText(code), phone, test }),
    });
    status = phonecode.parseStatus(await res.text());
  } catch (e) {
    console.error("Nikita request failed:", e.message);
  }
  if (status !== 0 && status !== 11) {
    console.error("Nikita refused, status", status);
    throw new HttpsError("unavailable", "Не удалось отправить SMS. Попробуйте позже.");
  }
  await ref.set({ phone, hash: phonecode.hashCode(code, salt), salt, expiresAt: now + phonecode.CODE_TTL_MS, tries: 0,
    sentAt: [...sentAt.filter((t) => now - t < 60 * 60 * 1000), now] });
  return { sent: true };
});

exports.confirmPhoneCode = onCall({ maxInstances: 3 }, async (request) => {
  const phone = phonecode.normalizePhone(request.data && request.data.phone);
  if (!phone) throw new HttpsError("invalid-argument", "Введите номер: 0555 123 456");
  const ref = db.collection("phone_codes").doc(phone);
  const snap = await ref.get();
  const stored = snap.exists ? snap.data() : null;
  const result = phonecode.check(stored, phone, request.data && request.data.code, Date.now());
  if (result === "none" || result === "expired") throw new HttpsError("failed-precondition", "Код устарел. Запросите новый.");
  if (result === "locked") throw new HttpsError("resource-exhausted", "Слишком много неверных кодов. Запросите новый.");
  if (result === "wrong") {
    await ref.update({ tries: FieldValue.increment(1) });
    throw new HttpsError("permission-denied", "Неверный код. Проверьте SMS и попробуйте ещё раз.");
  }
  await ref.delete();
  const uid = request.auth && request.auth.uid;
  if (uid) {
    // Already signed in (Google): remember the confirmed number on the account.
    await getAuth().setCustomUserClaims(uid, { phone });
    return { confirmed: true, signedIn: true };
  }
  // Signed out: the confirmed phone is the account. Same number = same account every time.
  const token = await getAuth().createCustomToken(`ph_${phone}`, { phone });
  return { confirmed: true, token };
});

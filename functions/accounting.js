// Who gets what from every order: the driver, the service, the tax and the taxi park.
// The same formula as the app (DriverBalance) and the owner panel, so the numbers agree.
// No Firebase imports here, so the rules can be tested without a server.

const DAY = 86400000;
const BISHKEK = 6 * 3600000;

const driverNet = (price, pct) =>
  price - Math.min(price, Math.max(0, Math.round(price * (Math.min(35, Math.max(1, pct)) / 100))));

/** Percent in force when the order was made. */
function commissionAt(rules, at) {
  const list = rules.commission || [];
  if (!list.length) return rules.commissionPercent;
  let found = list[0];
  for (const p of list) if (p.from <= at) found = p;
  return found.percent;
}

const covers = (p, at) => at >= p.from && (!p.to || at < p.to);

/** Where the driver's membership in a park and the park's percent overlap. */
function parkPeriods(spans, rates) {
  const out = [];
  for (const span of spans || []) {
    const list = [...(rates[span.park] || [])].sort((a, b) => a.from - b.from);
    list.forEach((rate, i) => {
      const from = Math.max(span.from, rate.from);
      const ends = [span.to, list[i + 1] ? list[i + 1].from : 0].filter((n) => n > 0);
      const to = ends.length ? Math.min(...ends) : 0;
      if (rate.percent > 0 && (!to || to > from)) out.push({ park: span.park, from, to, percent: rate.percent });
    });
  }
  return out;
}

const emptyState = () => ({ bases: {}, days: {} });

/**
 * Splits one finished order. [item]: {kind: "ride" | "seats", at, priceSom, paidOnline}.
 * Percentages are rounded on the running total of the period (not order by order), as in the reports.
 * Returns the shares and the new running totals.
 */
function split(state, item, rules) {
  const bases = { ...state.bases };
  const days = { ...state.days };
  const price = item.priceSom;
  const net = driverNet(price, commissionAt(rules, item.at));
  const commissionSom = price - net;

  const grow = (key, percent) => {
    const before = bases[key] || 0;
    bases[key] = before + price;
    return Math.round((bases[key] * percent) / 100) - Math.round((before * percent) / 100);
  };

  let incomeSom = 0;
  let socialSom = 0;
  for (const p of rules.tax || []) {
    if (!covers(p, item.at)) continue;
    const base = bases[`tax_${p.from}`] || 0;
    incomeSom += grow(`tax_${p.from}`, p.income);
    socialSom += Math.round(((base + price) * p.social) / 100) - Math.round((base * p.social) / 100);
  }

  const parks = {};
  for (const p of rules.parks || []) {
    if (!covers(p, item.at)) continue;
    parks[p.park] = (parks[p.park] || 0) + grow(`park_${p.park}_${p.from}`, p.percent);
  }
  const parkSom = Object.values(parks).reduce((a, b) => a + b, 0);

  // The daily goal bonus is paid out of the service's commission.
  let bonusSom = 0;
  if (item.kind === "ride" && rules.goalTrips > 0 && rules.goalBonusSom > 0) {
    const day = Math.floor((item.at + BISHKEK) / DAY);
    days[day] = (days[day] || 0) + 1;
    if (days[day] === rules.goalTrips) bonusSom = rules.goalBonusSom;
  }

  // Money the service already holds for the driver (card), minus what the driver is charged.
  const cardSom = item.paidOnline ? net : 0;
  const driverChangeSom = (item.paidOnline ? net : -commissionSom) - incomeSom - socialSom - parkSom + bonusSom;

  return {
    serviceSom: commissionSom - bonusSom, incomeSom, socialSom, parks, cardSom, driverChangeSom,
    state: { bases, days },
  };
}

/** The whole history of one driver: what the orders added to the account and how much came by card. */
function driverTotals(items, rules) {
  let state = emptyState();
  let changeSom = 0;
  let cardSom = 0;
  for (const item of [...items].sort((a, b) => a.at - b.at)) {
    const s = split(state, item, rules);
    state = s.state;
    changeSom += s.driverChangeSom;
    cardSom += s.cardSom;
  }
  return { changeSom, cardSom };
}

/** What a park has earned on one driver's orders ([rules.parks] says which periods count). */
function parkShare(items, rules, park) {
  let state = emptyState();
  let som = 0;
  for (const item of [...items].sort((a, b) => a.at - b.at)) {
    const s = split(state, item, rules);
    state = s.state;
    som += s.parks[park] || 0;
  }
  return som;
}

/**
 * Only what the driver has really covered can be sent to the park: while a driver's account is
 * below zero, that much of the park's share has not reached the company yet.
 */
const collected = (shareSom, accountSom) => Math.max(0, shareSom - Math.max(0, -accountSom));

/**
 * Automatic distribution: writes one finished order into the books exactly once and adds the
 * shares to the company's separate accounts (service, tax, each park).
 */
async function post(db, { key, driverId, item, rules }, { now, increment }) {
  const line = db.doc(`ledger/${key}`);
  const stateDoc = db.doc(`ledger_state/${driverId}`);
  return db.runTransaction(async (tx) => {
    if ((await tx.get(line)).exists) return "duplicate";
    const saved = await tx.get(stateDoc);
    const s = split(saved.exists ? saved.data() : emptyState(), item, rules);
    tx.set(line, {
      driverId, at: item.at, priceSom: item.priceSom,
      serviceSom: s.serviceSom, incomeSom: s.incomeSom, socialSom: s.socialSom, parks: s.parks,
      createdAt: now(),
    });
    tx.set(stateDoc, s.state);
    tx.set(db.doc("company_accounts/service"), { totalSom: increment(s.serviceSom), updatedAt: now() }, { merge: true });
    tx.set(db.doc("company_accounts/tax"), {
      totalSom: increment(s.incomeSom + s.socialSom),
      incomeSom: increment(s.incomeSom),
      socialSom: increment(s.socialSom),
      updatedAt: now(),
    }, { merge: true });
    for (const [park, som] of Object.entries(s.parks)) {
      tx.set(db.doc(`company_accounts/park_${park}`), { totalSom: increment(som), updatedAt: now() }, { merge: true });
    }
    return "posted";
  });
}

module.exports = { driverNet, parkPeriods, split, driverTotals, parkShare, collected, post, emptyState };

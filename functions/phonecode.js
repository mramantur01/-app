/**
 * Phone confirmation by an SMS code. Pure logic here; index.js sends the SMS and keeps the state in Firestore.
 * The SMS goes through smspro.nikita.kg (HTTP/XML protocol).
 */
const crypto = require("crypto");

const CODE_TTL_MS = 10 * 60 * 1000;
const RESEND_GAP_MS = 60 * 1000;
const MAX_PER_HOUR = 3;
const MAX_TRIES = 5;
const HOUR_MS = 60 * 60 * 1000;

// "0555 12-34-56", "+996555123456", "555123456" -> "996555123456"; anything else -> null (Kyrgyz numbers only).
function normalizePhone(raw) {
  let d = String(raw || "").replace(/\D/g, "");
  if (d.length === 10 && d.startsWith("0")) d = "996" + d.slice(1);
  else if (d.length === 9) d = "996" + d;
  return /^996\d{9}$/.test(d) ? d : null;
}

function newCode() { return String(crypto.randomInt(0, 1000000)).padStart(6, "0"); }

function hashCode(code, salt) { return crypto.createHash("sha256").update(`${salt}:${code}`).digest("hex"); }

function same(a, b) {
  const x = Buffer.from(String(a)); const y = Buffer.from(String(b));
  return x.length === y.length && crypto.timingSafeEqual(x, y);
}

// state = { sentAt: [millis...] } for this user; null/"ok" or the reason a new code may not be sent now.
function maySend(sentAt, now) {
  const recent = (sentAt || []).filter((t) => now - t < HOUR_MS);
  if (recent.length && now - Math.max(...recent) < RESEND_GAP_MS) return "wait";
  if (recent.length >= MAX_PER_HOUR) return "too_many";
  return "ok";
}

// stored = { phone, hash, salt, expiresAt, tries }; returns "ok" | "wrong" | "expired" | "locked" | "none".
function check(stored, phone, code, now) {
  if (!stored || stored.phone !== phone) return "none";
  if (now > stored.expiresAt) return "expired";
  if ((stored.tries || 0) >= MAX_TRIES) return "locked";
  return same(hashCode(String(code || "").trim(), stored.salt), stored.hash) ? "ok" : "wrong";
}

const esc = (s) => String(s).replace(/[<>&"']/g, (c) => ({ "<": "&lt;", ">": "&gt;", "&": "&amp;", '"': "&quot;", "'": "&apos;" }[c]));

// The sender name and the text must be approved by Nikita in advance (names@nikita.kg).
function buildXml({ login, password, id, sender, text, phone, test }) {
  return `<?xml version="1.0" encoding="UTF-8"?><message><login>${esc(login)}</login><pwd>${esc(password)}</pwd>` +
    `<id>${esc(id)}</id><sender>${esc(sender)}</sender><text>${esc(text)}</text>` +
    `<phones><phone>${esc(phone)}</phone></phones>${test ? "<test>1</test>" : ""}</message>`;
}

// <response><status>0</status>…; 11 = accepted in test mode.
function parseStatus(xml) {
  const m = /<status>\s*(\d+)\s*<\/status>/.exec(String(xml || ""));
  return m ? Number(m[1]) : -1;
}

const smsText = (code) => `Kod KG Taxi: ${code}`;

// Message id: up to 12 Latin letters and digits, unique for every sending.
const messageId = () => "K" + crypto.randomBytes(5).toString("hex").toUpperCase();

module.exports = { normalizePhone, newCode, hashCode, maySend, check, buildXml, parseStatus, smsText, messageId,
  CODE_TTL_MS, MAX_TRIES };

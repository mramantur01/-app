const test = require("node:test");
const assert = require("node:assert");
const p = require("../phonecode");

test("normalizePhone accepts Kyrgyz forms only", () => {
  assert.strictEqual(p.normalizePhone("+996 555 12-34-56"), "996555123456");
  assert.strictEqual(p.normalizePhone("0555123456"), "996555123456");
  assert.strictEqual(p.normalizePhone("555123456"), "996555123456");
  assert.strictEqual(p.normalizePhone("79161234567"), null);
  assert.strictEqual(p.normalizePhone(""), null);
});

test("code is 6 digits and checked", () => {
  const code = p.newCode();
  assert.match(code, /^\d{6}$/);
  const stored = { phone: "996555123456", salt: "s", hash: p.hashCode(code, "s"), expiresAt: 1000, tries: 0 };
  assert.strictEqual(p.check(stored, "996555123456", code, 500), "ok");
  assert.strictEqual(p.check(stored, "996555123456", "000000" === code ? "111111" : "000000", 500), "wrong");
  assert.strictEqual(p.check(stored, "996555123456", code, 2000), "expired");
  assert.strictEqual(p.check(stored, "996700000000", code, 500), "none");
  assert.strictEqual(p.check({ ...stored, tries: 5 }, "996555123456", code, 500), "locked");
  assert.strictEqual(p.check(null, "996555123456", code, 500), "none");
});

test("maySend: gap of a minute and three an hour", () => {
  const now = 10_000_000;
  assert.strictEqual(p.maySend([], now), "ok");
  assert.strictEqual(p.maySend([now - 30_000], now), "wait");
  assert.strictEqual(p.maySend([now - 70_000], now), "ok");
  assert.strictEqual(p.maySend([now - 70_000, now - 200_000, now - 300_000], now), "too_many");
  assert.strictEqual(p.maySend([now - 3_700_000, now - 3_800_000, now - 3_900_000], now), "ok");
});

test("xml is escaped and status parsed", () => {
  const x = p.buildXml({ login: "a&b", password: "<p>", id: "K1", sender: "KGTaxi", text: "Kod: 1", phone: "996555123456", test: true });
  assert.ok(x.includes("a&amp;b") && x.includes("&lt;p&gt;") && x.includes("<test>1</test>"));
  assert.strictEqual(p.parseStatus("<response><id>K1</id><status>0</status></response>"), 0);
  assert.strictEqual(p.parseStatus("junk"), -1);
  assert.match(p.messageId(), /^K[0-9A-F]{10}$/);
});

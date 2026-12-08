/**
 * One entry per bank or payment service. Nothing is accepted until the PAYMENT_PROVIDER setting names one.
 * When the bank sends its documentation, add its entry here: how it signs a notification,
 * which fields hold the operation, the account number and the sum, and how a QR is created.
 */
const crypto = require("crypto");

// notSent: the money certainly did not leave, so it may be returned to the driver's account.
class NotConnected extends Error {
  get notSent() { return true; }
}
class BadSignature extends Error {}

function signedWith(secret, rawBody, signature) {
  if (!secret || !rawBody) return false;
  const expected = Buffer.from(crypto.createHmac("sha256", secret).update(rawBody).digest("hex"));
  const given = Buffer.from(String(signature || ""));
  return given.length === expected.length && crypto.timingSafeEqual(given, expected);
}

const providers = {
  // A common scheme, used for trials: the body signed with a shared secret (HMAC-SHA256, header "x-signature").
  hmac: {
    parseNotification({ rawBody, headers }, secret) {
      if (!signedWith(secret, rawBody, headers["x-signature"])) throw new BadSignature("bad signature");
      const body = JSON.parse(rawBody.toString("utf8"));
      if (body.status === "card_saved") {
      // The passenger linked a card on the bank's page; "account" is "card_<user id>".
      const account = String(body.account || "");
      if (!account.startsWith("card_") || !body.token) return null;
      return { cardFor: account.slice(5), token: String(body.token), mask: String(body.mask || "").slice(-4) };
    }
    if (body.status !== "paid") return null;
      return { txId: body.txId, accountNo: String(body.account || ""), amountSom: body.amount };
    },
    // Only the bank can create a QR that takes money: written from its documentation.
    async createQr() {
      throw new NotConnected("bank not connected");
    },
    // Money from the company account to the driver's phone-linked card. When the bank is connected:
    // throw an error with notSent = true only if the bank clearly refused.
    async sendPayout() {
      throw new NotConnected("bank not connected");
    },
    // Linked cards. The bank keeps the card and gives a token; charge and refund return { txId } and throw
    // an error with notSent = true only if no money certainly moved.
    async createCardBinding() {
      throw new NotConnected("bank not connected");
    },
    async chargeCard() {
      throw new NotConnected("bank not connected");
    },
    async refund() {
      throw new NotConnected("bank not connected");
    },
    // The page of the bank where the passenger types the card. Card numbers never pass through our app or server.
    async createCardPayment() {
      throw new NotConnected("bank not connected");
    },
  },
};

module.exports = { providers, NotConnected, BadSignature };

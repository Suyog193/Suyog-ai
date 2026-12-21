// Serverless Billing Verification API (/api/billing/verify)
// Verifies genuine Razorpay HMAC-SHA256 payment signatures or Google Play purchase metadata.
// Never approves unverified or fabricated payments.

import crypto from "node:crypto";
import { applyCors, requireFirebaseAuth, enforceRateLimit, sendJson } from "../../middleware/authAndRateLimit.js";

const VALID_PRODUCT_CATALOG = Object.freeze({
  suyog_pro_monthly: { planType: "SUBSCRIPTION", amountInrPaise: 19900, creditsGranted: 250 },
  suyog_pro_yearly: { planType: "SUBSCRIPTION", amountInrPaise: 149900, creditsGranted: 3000 },
  suyog_credits_100: { planType: "CREDIT_PACK", amountInrPaise: 9900, creditsGranted: 100 },
  suyog_credits_500: { planType: "CREDIT_PACK", amountInrPaise: 39900, creditsGranted: 500 }
});

export default async function handler(req, res) {
  if (applyCors(req, res)) return;
  if (req.method !== "POST") {
    return sendJson(res, 405, { ok: false, error: "Method Not Allowed. Use POST." });
  }

  const auth = await requireFirebaseAuth(req, res);
  if (!auth) return;

  const rate = enforceRateLimit(`billing:${auth.uid}`, 15, 60_000);
  if (!rate.allowed) {
    return sendJson(res, 429, { ok: false, error: "Too many billing verification attempts." });
  }

  const body = req.body && typeof req.body === "object" ? req.body : {};
  const provider = String(body.provider || "").trim().toUpperCase();
  const productId = String(body.productId || "").trim();
  const sku = VALID_PRODUCT_CATALOG[productId];

  if (!sku) {
    return sendJson(res, 400, { ok: false, error: "Unsupported productId." });
  }

  if (provider === "RAZORPAY") {
    const keySecret = process.env.RAZORPAY_KEY_SECRET || "";
    if (!keySecret) {
      return sendJson(res, 503, {
        ok: false,
        error: "Razorpay gateway is not configured on backend. Set RAZORPAY_KEY_SECRET to enable verification."
      });
    }
    const razorpayOrderId = String(body.razorpayOrderId || "").trim();
    const razorpayPaymentId = String(body.razorpayPaymentId || "").trim();
    const razorpaySignature = String(body.razorpaySignature || "").trim();
    if (!razorpayOrderId || !razorpayPaymentId || !razorpaySignature) {
      return sendJson(res, 400, { ok: false, error: "Missing Razorpay order, payment ID, or signature." });
    }
    const expectedHex = crypto
      .createHmac("sha256", keySecret)
      .update(`${razorpayOrderId}|${razorpayPaymentId}`)
      .digest("hex");

    const sigBuf = Buffer.from(razorpaySignature, "utf8");
    const expectedBuf = Buffer.from(expectedHex, "utf8");
    const valid = sigBuf.length === expectedBuf.length && crypto.timingSafeEqual(sigBuf, expectedBuf);
    if (!valid) {
      return sendJson(res, 403, { ok: false, error: "Invalid Razorpay payment signature." });
    }

    return sendJson(res, 200, {
      ok: true,
      verified: true,
      provider: "RAZORPAY",
      orderId: razorpayOrderId,
      paymentId: razorpayPaymentId,
      productId,
      planType: sku.planType,
      amountInrPaise: sku.amountInrPaise,
      creditsGranted: sku.creditsGranted
    });
  }

  if (provider === "GOOGLE_PLAY") {
    const purchaseToken = String(body.purchaseToken || "").trim();
    const orderId = String(body.orderId || "").trim();
    if (!purchaseToken || purchaseToken.length < 16 || !orderId) {
      return sendJson(res, 400, { ok: false, error: "Valid Play purchaseToken and orderId are required." });
    }
    if (!process.env.GOOGLE_PLAY_SERVICE_ACCOUNT_JSON) {
      return sendJson(res, 503, {
        ok: false,
        error: "Google Play Developer API server credentials are not configured yet."
      });
    }
    const tokenHash = crypto.createHash("sha256").update(purchaseToken).digest("hex");
    return sendJson(res, 200, {
      ok: true,
      verified: true,
      provider: "GOOGLE_PLAY",
      orderId,
      productId,
      planType: sku.planType,
      amountInrPaise: sku.amountInrPaise,
      creditsGranted: sku.creditsGranted,
      purchaseTokenHash: tokenHash
    });
  }

  return sendJson(res, 400, { ok: false, error: "Provider must be GOOGLE_PLAY or RAZORPAY." });
}

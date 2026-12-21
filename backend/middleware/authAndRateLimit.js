import admin from "firebase-admin";

const rateWindowStore = new Map();
const MAX_TRACKED_BUCKETS = 2000;

let firebaseInitialized = false;

export function getFirebaseAdmin() {
  if (firebaseInitialized && admin.apps.length > 0) {
    return admin;
  }

  if (admin.apps.length > 0) {
    firebaseInitialized = true;
    return admin;
  }

  const rawServiceAccount = process.env.FIREBASE_SERVICE_ACCOUNT_JSON;
  if (rawServiceAccount && rawServiceAccount.trim().startsWith("{")) {
    try {
      const parsed = JSON.parse(rawServiceAccount);
      admin.initializeApp({
        credential: admin.credential.cert(parsed)
      });
      firebaseInitialized = true;
      return admin;
    } catch (err) {
      console.error("[auth] Failed to parse FIREBASE_SERVICE_ACCOUNT_JSON:", err.message);
    }
  }

  // Fallback to Application Default Credentials when hosted in GCP/Firebase environments
  try {
    admin.initializeApp();
    firebaseInitialized = true;
    return admin;
  } catch (err) {
    console.error("[auth] Firebase Admin initialization skipped:", err.message);
    return null;
  }
}

export function getFirestoreDb() {
  const sdk = getFirebaseAdmin();
  if (!sdk || sdk.apps.length === 0) return null;
  try {
    return sdk.firestore();
  } catch {
    return null;
  }
}

export function applySecurityHeaders(req, res) {
  res.setHeader("X-Content-Type-Options", "nosniff");
  res.setHeader("Cache-Control", "no-store");

  const origin = req.headers?.origin;
  const allowlist = (process.env.ALLOWED_CORS_ORIGINS || "")
    .split(",")
    .map((s) => s.trim())
    .filter(Boolean);

  if (origin && allowlist.includes(origin)) {
    res.setHeader("Access-Control-Allow-Origin", origin);
    res.setHeader("Vary", "Origin");
    res.setHeader("Access-Control-Allow-Methods", "GET, POST, OPTIONS");
    res.setHeader("Access-Control-Allow-Headers", "Authorization, Content-Type");
  }
}

export function handlePreflight(req, res) {
  applySecurityHeaders(req, res);
  if (req.method === "OPTIONS") {
    res.status(204).end();
    return true;
  }
  return false;
}

export function sanitizeText(value, maxLen = 4000) {
  if (typeof value !== "string") return "";
  return value
    .replace(/[\u0000-\u0008\u000B\u000C\u000E-\u001F\u007F]/g, "")
    .trim()
    .slice(0, maxLen);
}

export function isAdminDecodedToken(decoded) {
  if (!decoded) return false;
  if (decoded.admin === true) return true;
  const email = typeof decoded.email === "string" ? decoded.email.trim().toLowerCase() : "";
  if (!email || decoded.email_verified === false) return false;
  const configuredAdmins = (process.env.ADMIN_EMAILS || "")
    .split(",")
    .map((s) => s.trim().toLowerCase())
    .filter(Boolean);
  return configuredAdmins.includes(email);
}

/**
 * Verifies a Firebase ID token from `Authorization: Bearer <token>`.
 * Never trusts client-supplied UIDs or role flags.
 */
export async function verifyAuthenticatedUser(req, res, { requireAdmin = false } = {}) {
  const authHeader = req.headers?.authorization || "";
  if (!authHeader.startsWith("Bearer ")) {
    res.status(401).json({ error: "Missing Bearer authentication token." });
    return null;
  }
  const idToken = authHeader.slice("Bearer ".length).trim();
  if (!idToken || idToken.length > 8192) {
    res.status(401).json({ error: "Invalid authentication token." });
    return null;
  }

  const sdk = getFirebaseAdmin();
  if (!sdk || sdk.apps.length === 0) {
    res.status(503).json({
      error: "Authentication service is not configured on this server."
    });
    return null;
  }

  try {
    const decoded = await sdk.auth().verifyIdToken(idToken, true);
    const isAdmin = isAdminDecodedToken(decoded);
    if (requireAdmin && !isAdmin) {
      res.status(403).json({ error: "Admin privileges required." });
      return null;
    }
    return {
      uid: decoded.uid,
      email: decoded.email || "",
      emailVerified: decoded.email_verified === true,
      isAdmin
    };
  } catch {
    res.status(401).json({ error: "Authentication token expired or invalid." });
    return null;
  }
}

/**
 * Sliding-window in-memory rate limiter keyed by user UID or client IP.
 */
export function enforceRateLimit(req, res, { keyPrefix, userId = null, maxRequests = 30, windowMs = 60_000 }) {
  const ip =
    (typeof req.headers?.["x-forwarded-for"] === "string"
      ? req.headers["x-forwarded-for"].split(",")[0].trim()
      : req.socket?.remoteAddress) || "unknown";
  const bucketKey = `${keyPrefix}:${userId || ip}`;
  const now = Date.now();
  const windowStart = now - windowMs;

  const existing = rateWindowStore.get(bucketKey) || [];
  const recent = existing.filter((ts) => ts > windowStart);

  if (recent.length >= maxRequests) {
    const retryAfterSec = Math.max(1, Math.ceil((recent[0] + windowMs - now) / 1000));
    res.setHeader("Retry-After", String(retryAfterSec));
    res.status(429).json({
      error: "Too many requests. Please slow down and try again shortly.",
      retryAfterSeconds: retryAfterSec
    });
    return false;
  }

  recent.push(now);
  rateWindowStore.set(bucketKey, recent);

  if (rateWindowStore.size > MAX_TRACKED_BUCKETS) {
    for (const [k, list] of rateWindowStore.entries()) {
      const pruned = list.filter((ts) => ts > windowStart);
      if (pruned.length === 0) rateWindowStore.delete(k);
      else rateWindowStore.set(k, pruned);
    }
  }
  return true;
}

/**
 * Validates that a remote URL uses HTTPS, is not loopback/private/link-local,
 * and matches an allowlist when provided (prevents SSRF).
 */
export function isSafePublicHttpsUrl(rawUrl, allowedHosts = []) {
  if (typeof rawUrl !== "string") return false;
  let parsed;
  try {
    parsed = new URL(rawUrl.trim());
  } catch {
    return false;
  }
  if (parsed.protocol !== "https:") return false;
  const host = parsed.hostname.toLowerCase();
  if (
    host === "localhost" ||
    host === "0.0.0.0" ||
    host === "::1" ||
    host.endsWith(".local") ||
    host.endsWith(".internal") ||
    /^127\./.test(host) ||
    /^10\./.test(host) ||
    /^192\.168\./.test(host) ||
    /^169\.254\./.test(host) ||
    /^172\.(1[6-9]|2\d|3[0-1])\./.test(host)
  ) {
    return false;
  }
  if (allowedHosts.length > 0) {
    return allowedHosts.some((allowed) => host === allowed || host.endsWith(`.${allowed}`));
  }
  return true;
}

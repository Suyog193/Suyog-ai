import {
  applySecurityHeaders,
  enforceRateLimit,
  getFirestoreDb,
  handlePreflight,
  isSafePublicHttpsUrl,
  sanitizeText,
  verifyAuthenticatedUser
} from "../../middleware/authAndRateLimit.js";

const SHA256_REGEX = /^[a-f0-9]{64}$/;

export default async function handler(req, res) {
  if (handlePreflight(req, res)) return;
  applySecurityHeaders(req, res);

  // GET: Returns verified download metadata + SHA-256 checksum (never proxies arbitrary URLs)
  if (req.method === "GET") {
    if (!enforceRateLimit(req, res, { keyPrefix: "update_download", maxRequests: 30, windowMs: 60_000 })) {
      return;
    }

    const db = getFirestoreDb();
    if (!db) {
      return res.status(503).json({ error: "Update metadata store unavailable." });
    }

    try {
      const snap = await db.collection("app_updates").doc("latest").get();
      if (!snap.exists) {
        return res.status(404).json({ error: "No published update available." });
      }
      const data = snap.data() || {};
      const allowlist = (process.env.UPDATE_DOWNLOAD_ALLOWLIST || "")
        .split(",")
        .map((s) => s.trim().toLowerCase())
        .filter(Boolean);

      if (!isSafePublicHttpsUrl(data.downloadUrl, allowlist)) {
        return res.status(502).json({ error: "Published download URL failed security validation." });
      }

      return res.status(200).json({
        packageName: data.packageName || "com.aistudio.suyogaistudio.kvnqrx",
        latestVersionCode: Number(data.latestVersionCode || 1),
        latestVersionName: data.latestVersionName || "1.0.0",
        minSupportedSdk: Number(data.minSupportedSdk || 24),
        downloadUrl: data.downloadUrl,
        sha256Checksum: String(data.sha256Checksum || "").toLowerCase(),
        releaseNotes: data.releaseNotes || ""
      });
    } catch (err) {
      console.error("[update/download] read failed:", err.message);
      return res.status(500).json({ error: "Unable to load update package metadata." });
    }
  }

  // POST: Admin-only manifest publishing with strict server-side validation
  if (req.method === "POST") {
    const adminUser = await verifyAuthenticatedUser(req, res, { requireAdmin: true });
    if (!adminUser) return;

    if (!enforceRateLimit(req, res, { keyPrefix: "update_publish", userId: adminUser.uid, maxRequests: 10, windowMs: 60_000 })) {
      return;
    }

    const latestVersionCode = Number(req.body?.latestVersionCode);
    const latestVersionName = sanitizeText(req.body?.latestVersionName, 40);
    const minSupportedSdk = Number(req.body?.minSupportedSdk || 24);
    const downloadUrl = sanitizeText(req.body?.downloadUrl, 1024);
    const sha256Checksum = sanitizeText(req.body?.sha256Checksum, 64).toLowerCase();
    const releaseNotes = sanitizeText(req.body?.releaseNotes, 2000);
    const mandatory = req.body?.mandatory === true;

    const allowlist = (process.env.UPDATE_DOWNLOAD_ALLOWLIST || "")
      .split(",")
      .map((s) => s.trim().toLowerCase())
      .filter(Boolean);

    if (!Number.isInteger(latestVersionCode) || latestVersionCode < 1) {
      return res.status(400).json({ error: "latestVersionCode must be a positive integer." });
    }
    if (!latestVersionName) {
      return res.status(400).json({ error: "latestVersionName is required." });
    }
    if (!isSafePublicHttpsUrl(downloadUrl, allowlist)) {
      return res.status(400).json({ error: "downloadUrl must be a valid public HTTPS URL matching allowlist." });
    }
    if (sha256Checksum && !SHA256_REGEX.test(sha256Checksum)) {
      return res.status(400).json({ error: "sha256Checksum must be a 64-character lowercase hex digest." });
    }

    const db = getFirestoreDb();
    if (!db) {
      return res.status(503).json({ error: "Update store unavailable." });
    }

    const manifest = {
      packageName: "com.aistudio.suyogaistudio.kvnqrx",
      latestVersionCode,
      latestVersionName,
      minSupportedSdk: Math.max(24, Math.min(36, minSupportedSdk)),
      downloadUrl,
      sha256Checksum,
      releaseNotes,
      mandatory,
      publishedBy: adminUser.email || adminUser.uid,
      publishedAt: new Date().toISOString()
    };

    await db.collection("app_updates").doc("latest").set(manifest, { merge: true });
    return res.status(200).json({ published: true, manifest });
  }

  return res.status(405).json({ error: "Method not allowed" });
}

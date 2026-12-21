import {
  applySecurityHeaders,
  enforceRateLimit,
  getFirestoreDb,
  handlePreflight,
  isSafePublicHttpsUrl
} from "../../middleware/authAndRateLimit.js";

const DEFAULT_MANIFEST = {
  packageName: "com.aistudio.suyogaistudio.kvnqrx",
  latestVersionCode: 1,
  latestVersionName: "1.0.0",
  minSupportedSdk: 24,
  releaseNotes: "Suyog AI Studio is up to date.",
  mandatory: false,
  downloadUrl: "",
  sha256Checksum: ""
};

export default async function handler(req, res) {
  if (handlePreflight(req, res)) return;
  applySecurityHeaders(req, res);

  if (req.method !== "GET") {
    return res.status(405).json({ error: "Method not allowed" });
  }

  if (!enforceRateLimit(req, res, { keyPrefix: "update_check", maxRequests: 60, windowMs: 60_000 })) {
    return;
  }

  const currentVersionCode = Math.max(0, Number(req.query?.versionCode || 0));
  const deviceSdk = Math.max(1, Number(req.query?.sdk || 24));

  let manifest = { ...DEFAULT_MANIFEST };
  const db = getFirestoreDb();
  if (db) {
    try {
      const snap = await db.collection("app_updates").doc("latest").get();
      if (snap.exists) {
        const data = snap.data() || {};
        const allowlist = (process.env.UPDATE_DOWNLOAD_ALLOWLIST || "")
          .split(",")
          .map((s) => s.trim().toLowerCase())
          .filter(Boolean);
        const safeUrl = isSafePublicHttpsUrl(data.downloadUrl, allowlist) ? data.downloadUrl : "";
        manifest = {
          packageName: typeof data.packageName === "string" ? data.packageName : DEFAULT_MANIFEST.packageName,
          latestVersionCode: Number(data.latestVersionCode || DEFAULT_MANIFEST.latestVersionCode),
          latestVersionName: typeof data.latestVersionName === "string" ? data.latestVersionName : DEFAULT_MANIFEST.latestVersionName,
          minSupportedSdk: Number(data.minSupportedSdk || 24),
          releaseNotes: typeof data.releaseNotes === "string" ? data.releaseNotes : "",
          mandatory: Boolean(data.mandatory),
          downloadUrl: safeUrl,
          sha256Checksum: typeof data.sha256Checksum === "string" ? data.sha256Checksum.toLowerCase() : ""
        };
      }
    } catch (err) {
      console.error("[update/check] Firestore read failed:", err.message);
    }
  }

  const updateAvailable =
    manifest.latestVersionCode > currentVersionCode &&
    deviceSdk >= manifest.minSupportedSdk &&
    Boolean(manifest.downloadUrl);

  return res.status(200).json({
    updateAvailable,
    ...manifest
  });
}

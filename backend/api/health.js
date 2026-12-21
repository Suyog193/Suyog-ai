import { applySecurityHeaders, getFirebaseAdmin } from "../middleware/authAndRateLimit.js";

export default async function handler(req, res) {
  applySecurityHeaders(req, res);
  if (req.method !== "GET") {
    return res.status(405).json({ error: "Method not allowed" });
  }

  const firebaseReady = Boolean(getFirebaseAdmin());

  return res.status(200).json({
    status: "ok",
    service: "suyog-ai-studio-backend",
    timestamp: new Date().toISOString(),
    capabilities: {
      auth: firebaseReady,
      chat: Boolean(process.env.OPENAI_API_KEY || process.env.GEMINI_API_KEY),
      image: Boolean(process.env.OPENAI_API_KEY || process.env.STABILITY_API_KEY),
      video: Boolean(process.env.FAL_API_KEY || process.env.VIDEO_PROVIDER_URL),
      voiceTts: Boolean(process.env.OPENAI_API_KEY)
    }
  });
}

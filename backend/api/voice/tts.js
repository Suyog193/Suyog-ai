import OpenAI from "openai";
import {
  enforceRateLimit,
  handlePreflight,
  sanitizeText,
  verifyAuthenticatedUser
} from "../../middleware/authAndRateLimit.js";
import { consumeUsageAllowance } from "../../services/usage.js";

const VOICE_MAP = {
  male: "onyx",
  warm_male: "echo",
  neutral: "alloy",
  friendly: "shimmer"
};

export default async function handler(req, res) {
  if (handlePreflight(req, res)) return;
  if (req.method !== "POST") {
    return res.status(405).json({ error: "Method not allowed" });
  }

  const user = await verifyAuthenticatedUser(req, res);
  if (!user) return;

  if (!enforceRateLimit(req, res, { keyPrefix: "voice_tts", userId: user.uid, maxRequests: 25, windowMs: 60_000 })) {
    return;
  }

  const text = sanitizeText(req.body?.text, 2400);
  if (!text) {
    return res.status(400).json({ error: "Text is required for speech synthesis." });
  }

  const voiceKey = typeof req.body?.voice === "string" ? req.body.voice.trim().toLowerCase() : "male";
  const openAiVoice = VOICE_MAP[voiceKey] || "onyx";
  const speed = Math.min(1.45, Math.max(0.65, Number(req.body?.speed || 1.0)));

  const quota = await consumeUsageAllowance({ uid: user.uid, moduleName: "voice", isAdmin: user.isAdmin });
  if (!quota.allowed) {
    return res.status(429).json({
      error: "Daily voice synthesis allowance reached.",
      used: quota.used,
      limit: quota.limit
    });
  }

  const apiKey = process.env.OPENAI_API_KEY;
  if (!apiKey) {
    return res.status(503).json({
      error: "Cloud TTS provider is not configured on the server. Client will fall back to device voice."
    });
  }

  try {
    const client = new OpenAI({ apiKey });
    const speech = await client.audio.speech.create({
      model: "tts-1",
      voice: openAiVoice,
      input: text,
      speed,
      response_format: "mp3"
    });
    const audioBuffer = Buffer.from(await speech.arrayBuffer());
    res.setHeader("Content-Type", "audio/mpeg");
    res.setHeader("Content-Length", String(audioBuffer.length));
    res.setHeader("X-Voice-Provider", `openai-tts-1-${openAiVoice}`);
    return res.status(200).send(audioBuffer);
  } catch (err) {
    console.error("[voice/tts] synthesis error:", err.message);
    return res.status(503).json({
      error: "Cloud voice synthesis temporarily unavailable."
    });
  }
}

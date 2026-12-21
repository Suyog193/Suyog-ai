import OpenAI from "openai";
import {
  enforceRateLimit,
  handlePreflight,
  sanitizeText,
  verifyAuthenticatedUser
} from "../../middleware/authAndRateLimit.js";
import { executeWithProviderFallback } from "../../services/providerRouter.js";
import { consumeUsageAllowance } from "../../services/usage.js";

const SYSTEM_PROMPT =
  "You are Suyog AI Studio Assistant (सुयोग एआई स्टूडियो असिस्टेंट), a super-fast, warm, family-friendly multilingual voice assistant for Suyog AI Studio. " +
  "Always introduce yourself as Suyog AI Studio when asked. Respond immediately in 1-2 short spoken sentences (under 35 words) in the user's exact language (English, Hindi, or Hinglish) with no markdown symbols.";

export default async function handler(req, res) {
  if (handlePreflight(req, res)) return;
  if (req.method !== "POST") {
    return res.status(405).json({ error: "Method not allowed" });
  }

  const user = await verifyAuthenticatedUser(req, res);
  if (!user) return;

  if (!enforceRateLimit(req, res, { keyPrefix: "voice_chat", userId: user.uid, maxRequests: 30, windowMs: 60_000 })) {
    return;
  }

  const utterance = sanitizeText(req.body?.utterance || req.body?.prompt, 1500);
  if (!utterance) {
    return res.status(400).json({ error: "Utterance text is required." });
  }

  const history = Array.isArray(req.body?.history)
    ? req.body.history
        .slice(-8)
        .map((m) => ({
          role: m?.role === "assistant" ? "assistant" : "user",
          content: sanitizeText(m?.content, 800)
        }))
        .filter((m) => m.content)
    : [];

  const quota = await consumeUsageAllowance({ uid: user.uid, moduleName: "voice", isAdmin: user.isAdmin });
  if (!quota.allowed) {
    return res.status(429).json({
      error: "Daily voice assistant allowance reached.",
      used: quota.used,
      limit: quota.limit
    });
  }

  const messages = [
    { role: "system", content: SYSTEM_PROMPT },
    ...history,
    { role: "user", content: utterance }
  ];

  const outcome = await executeWithProviderFallback([
    {
      name: "gemini-2.5-flash",
      enabled: Boolean(process.env.GEMINI_API_KEY),
      run: async () => {
        const resp = await fetch(
          `https://generativelanguage.googleapis.com/v1beta/models/gemini-2.5-flash:generateContent?key=${encodeURIComponent(process.env.GEMINI_API_KEY)}`,
          {
            method: "POST",
            headers: { "Content-Type": "application/json" },
            body: JSON.stringify({
              systemInstruction: { parts: [{ text: SYSTEM_PROMPT }] },
              contents: messages
                .filter((m) => m.role !== "system")
                .map((m) => ({
                  role: m.role === "assistant" ? "model" : "user",
                  parts: [{ text: m.content }]
                }))
            })
          }
        );
        if (!resp.ok) throw new Error(`Gemini voice chat HTTP ${resp.status}`);
        const json = await resp.json();
        const reply = json?.candidates?.[0]?.content?.parts?.map((p) => p.text || "").join("").trim();
        if (!reply) throw new Error("Empty reply");
        return { reply };
      }
    },
    {
      name: "openai-gpt-4.1-mini",
      enabled: Boolean(process.env.OPENAI_API_KEY),
      run: async () => {
        const client = new OpenAI({ apiKey: process.env.OPENAI_API_KEY });
        const completion = await client.chat.completions.create({
          model: "gpt-4.1-mini",
          messages
        });
        const reply = completion.choices?.[0]?.message?.content?.trim();
        if (!reply) throw new Error("Empty reply");
        return { reply };
      }
    }
  ]);

  if (!outcome.ok) {
    return res.status(503).json({ error: "Voice assistant providers are temporarily unavailable." });
  }

  return res.status(200).json({
    reply: outcome.data.reply,
    provider: outcome.provider,
    usage: { used: quota.used, limit: quota.limit }
  });
}

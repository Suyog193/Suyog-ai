import OpenAI from "openai";
import {
  enforceRateLimit,
  handlePreflight,
  sanitizeText,
  verifyAuthenticatedUser
} from "../middleware/authAndRateLimit.js";
import { executeWithProviderFallback } from "../services/providerRouter.js";
import { consumeUsageAllowance } from "../services/usage.js";

const ALLOWED_ROLES = new Set(["system", "user", "assistant"]);

function normalizeMessages(rawMessages) {
  if (!Array.isArray(rawMessages) || rawMessages.length === 0) return [];
  return rawMessages
    .slice(-24)
    .map((msg) => {
      const role = ALLOWED_ROLES.has(msg?.role) ? msg.role : "user";
      const content = sanitizeText(msg?.content, 4000);
      return content ? { role, content } : null;
    })
    .filter(Boolean);
}

async function callGeminiChat(messages) {
  const apiKey = process.env.GEMINI_API_KEY;
  if (!apiKey) throw new Error("Gemini provider unavailable");

  const contents = messages
    .filter((m) => m.role !== "system")
    .map((m) => ({
      role: m.role === "assistant" ? "model" : "user",
      parts: [{ text: m.content }]
    }));

  const systemInstruction = messages
    .filter((m) => m.role === "system")
    .map((m) => m.content)
    .join("\n");

  const body = { contents };
  if (systemInstruction) {
    body.systemInstruction = { parts: [{ text: systemInstruction }] };
  }

  const response = await fetch(
    `https://generativelanguage.googleapis.com/v1beta/models/gemini-2.5-flash:generateContent?key=${encodeURIComponent(apiKey)}`,
    {
      method: "POST",
      headers: { "Content-Type": "application/json" },
      body: JSON.stringify(body)
    }
  );
  if (!response.ok) {
    throw new Error(`Gemini chat HTTP ${response.status}`);
  }
  const payload = await response.json();
  const text = payload?.candidates?.[0]?.content?.parts?.map((p) => p.text || "").join("").trim();
  if (!text) throw new Error("Empty Gemini response");
  return { reply: text, model: "gemini-2.5-flash" };
}

async function callOpenAiChat(messages, streamRes = null) {
  const apiKey = process.env.OPENAI_API_KEY;
  if (!apiKey) throw new Error("OpenAI provider unavailable");
  const client = new OpenAI({ apiKey });

  if (streamRes) {
    const stream = await client.chat.completions.create({
      model: "gpt-4.1-mini",
      messages,
      stream: true
    });
    streamRes.setHeader("Content-Type", "text/plain; charset=utf-8");
    streamRes.setHeader("Transfer-Encoding", "chunked");
    for await (const chunk of stream) {
      const delta = chunk.choices?.[0]?.delta?.content || "";
      if (delta) streamRes.write(delta);
    }
    streamRes.end();
    return { streamed: true, model: "gpt-4.1-mini" };
  }

  const completion = await client.chat.completions.create({
    model: "gpt-4.1-mini",
    messages
  });
  const reply = completion.choices?.[0]?.message?.content?.trim();
  if (!reply) throw new Error("Empty OpenAI response");
  return { reply, model: "gpt-4.1-mini" };
}

export default async function handler(req, res) {
  if (handlePreflight(req, res)) return;
  if (req.method !== "POST") {
    return res.status(405).json({ error: "Method not allowed" });
  }

  const user = await verifyAuthenticatedUser(req, res);
  if (!user) return;

  if (!enforceRateLimit(req, res, { keyPrefix: "chat", userId: user.uid, maxRequests: 30, windowMs: 60_000 })) {
    return;
  }

  const messages = normalizeMessages(req.body?.messages);
  if (messages.length === 0) {
    return res.status(400).json({ error: "Provide at least one non-empty message." });
  }

  const quota = await consumeUsageAllowance({ uid: user.uid, moduleName: "chat", isAdmin: user.isAdmin });
  if (!quota.allowed) {
    return res.status(429).json({
      error: "Daily chat allowance reached. Please try again tomorrow.",
      used: quota.used,
      limit: quota.limit
    });
  }

  const wantsStream = req.body?.stream === true;
  if (wantsStream && process.env.OPENAI_API_KEY) {
    try {
      await callOpenAiChat(messages, res);
      return;
    } catch (err) {
      if (res.headersSent) {
        res.end();
        return;
      }
      console.error("[chat] streaming fallback:", err.message);
    }
  }

  const outcome = await executeWithProviderFallback([
    {
      name: "gemini-2.5-flash",
      enabled: Boolean(process.env.GEMINI_API_KEY),
      run: () => callGeminiChat(messages)
    },
    {
      name: "openai-gpt-4.1-mini",
      enabled: Boolean(process.env.OPENAI_API_KEY),
      run: () => callOpenAiChat(messages, null)
    }
  ]);

  if (!outcome.ok) {
    return res.status(503).json({
      error: "AI chat providers are temporarily unavailable. Please try again."
    });
  }

  return res.status(200).json({
    reply: outcome.data.reply,
    provider: outcome.provider,
    model: outcome.data.model,
    usage: { used: quota.used, limit: quota.limit }
  });
}

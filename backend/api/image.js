import OpenAI from "openai";
import {
  enforceRateLimit,
  handlePreflight,
  sanitizeText,
  verifyAuthenticatedUser
} from "../middleware/authAndRateLimit.js";
import { executeWithProviderFallback } from "../services/providerRouter.js";
import { consumeUsageAllowance } from "../services/usage.js";

const ALLOWED_SIZES = new Set(["1024x1024", "1024x1536", "1536x1024"]);

export default async function handler(req, res) {
  if (handlePreflight(req, res)) return;
  if (req.method !== "POST") {
    return res.status(405).json({ error: "Method not allowed" });
  }

  const user = await verifyAuthenticatedUser(req, res);
  if (!user) return;

  if (!enforceRateLimit(req, res, { keyPrefix: "image", userId: user.uid, maxRequests: 12, windowMs: 60_000 })) {
    return;
  }

  const prompt = sanitizeText(req.body?.prompt, 1500);
  if (!prompt) {
    return res.status(400).json({ error: "A non-empty image prompt is required." });
  }

  const size = ALLOWED_SIZES.has(req.body?.size) ? req.body.size : "1024x1024";
  const quota = await consumeUsageAllowance({ uid: user.uid, moduleName: "image", isAdmin: user.isAdmin });
  if (!quota.allowed) {
    return res.status(429).json({
      error: "Daily image generation allowance reached.",
      used: quota.used,
      limit: quota.limit
    });
  }

  const outcome = await executeWithProviderFallback([
    {
      name: "openai-gpt-image-1",
      enabled: Boolean(process.env.OPENAI_API_KEY),
      run: async () => {
        const client = new OpenAI({ apiKey: process.env.OPENAI_API_KEY });
        const generated = await client.images.generate({
          model: "gpt-image-1",
          prompt,
          size
        });
        const first = generated.data?.[0];
        if (!first?.b64_json && !first?.url) {
          throw new Error("Empty image payload");
        }
        return {
          imageBase64: first.b64_json || null,
          imageUrl: first.url || null,
          mimeType: "image/png"
        };
      }
    },
    {
      name: "stability-core",
      enabled: Boolean(process.env.STABILITY_API_KEY),
      run: async () => {
        const form = new FormData();
        form.append("prompt", prompt);
        form.append("output_format", "png");
        const resp = await fetch("https://api.stability.ai/v2beta/stable-image/generate/core", {
          method: "POST",
          headers: {
            Authorization: `Bearer ${process.env.STABILITY_API_KEY}`,
            Accept: "image/*"
          },
          body: form
        });
        if (!resp.ok) throw new Error(`Stability HTTP ${resp.status}`);
        const buffer = Buffer.from(await resp.arrayBuffer());
        return {
          imageBase64: buffer.toString("base64"),
          imageUrl: null,
          mimeType: "image/png"
        };
      }
    }
  ]);

  if (!outcome.ok) {
    return res.status(503).json({
      error: "Image generation providers are currently unavailable. Configure OPENAI_API_KEY or STABILITY_API_KEY on the server."
    });
  }

  return res.status(200).json({
    ...outcome.data,
    provider: outcome.provider,
    usage: { used: quota.used, limit: quota.limit }
  });
}

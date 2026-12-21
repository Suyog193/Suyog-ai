import {
  enforceRateLimit,
  handlePreflight,
  sanitizeText,
  verifyAuthenticatedUser
} from "../middleware/authAndRateLimit.js";
import { createMediaJob, getMediaJob, updateMediaJob } from "../services/queue.js";
import { consumeUsageAllowance } from "../services/usage.js";

const ALLOWED_ASPECTS = new Set(["16:9", "9:16", "1:1"]);

export default async function handler(req, res) {
  if (handlePreflight(req, res)) return;

  const user = await verifyAuthenticatedUser(req, res);
  if (!user) return;

  // Poll job status
  if (req.method === "GET") {
    const jobId = sanitizeText(req.query?.jobId, 64);
    if (!jobId) {
      return res.status(400).json({ error: "jobId query parameter is required." });
    }
    const job = await getMediaJob(jobId, user.uid);
    if (!job) {
      return res.status(404).json({ error: "Video job not found." });
    }
    return res.status(200).json({ job });
  }

  if (req.method !== "POST") {
    return res.status(405).json({ error: "Method not allowed" });
  }

  if (!enforceRateLimit(req, res, { keyPrefix: "video", userId: user.uid, maxRequests: 6, windowMs: 60_000 })) {
    return;
  }

  const prompt = sanitizeText(req.body?.prompt, 1500);
  if (!prompt) {
    return res.status(400).json({ error: "A non-empty video prompt is required." });
  }

  const aspectRatio = ALLOWED_ASPECTS.has(req.body?.aspectRatio) ? req.body.aspectRatio : "16:9";
  const durationSeconds = Math.min(10, Math.max(3, Number(req.body?.durationSeconds || 5)));
  const requestedEngine = sanitizeText(req.body?.engine, 32).toLowerCase();
  const engine = requestedEngine === "youtube_engine" ? "youtube_engine" : "google_flow";

  const quota = await consumeUsageAllowance({ uid: user.uid, moduleName: "video", isAdmin: user.isAdmin });
  if (!quota.allowed) {
    return res.status(429).json({
      error: "Daily video generation allowance reached.",
      used: quota.used,
      limit: quota.limit
    });
  }

  const job = await createMediaJob({
    uid: user.uid,
    type: "video",
    prompt,
    options: { aspectRatio, durationSeconds, engine },
    provider: engine === "google_flow" ? "google-flow-veo3" : "youtube-studio-on-device"
  });

  if (engine === "youtube_engine") {
    return res.status(200).json({
      job: (await updateMediaJob(job.jobId, { status: "ready_local", progress: 100 })) || job,
      note: "YouTube has no public video-generation API. Render smooth 30 FPS MP4 + stereo audio on-device with YouTube Studio Engine, then share directly to YouTube.",
      usage: { used: quota.used, limit: quota.limit }
    });
  }

  // Google Flow (Veo 3.1 via fal.ai queue) when FAL_API_KEY is configured on server
  const falKey = process.env.FAL_API_KEY;
  if (falKey) {
    try {
      const upstream = await fetch("https://queue.fal.run/fal-ai/veo3.1", {
        method: "POST",
        headers: {
          "Content-Type": "application/json",
          Authorization: `Key ${falKey}`
        },
        body: JSON.stringify({
          prompt,
          aspect_ratio: aspectRatio === "9:16" ? "9:16" : "16:9",
          duration: durationSeconds <= 5 ? "4s" : durationSeconds <= 7 ? "6s" : "8s",
          generate_audio: true
        })
      });
      if (upstream.ok) {
        const data = await upstream.json();
        const updated = await updateMediaJob(job.jobId, {
          status: data.status || "processing",
          progress: 35,
          externalTaskId: typeof data.request_id === "string" ? data.request_id : null
        });
        return res.status(202).json({
          job: updated || job,
          usage: { used: quota.used, limit: quota.limit }
        });
      }
    } catch (err) {
      console.error("[video] Google Flow (Veo 3.1) dispatch failed:", err.message);
    }
  }

  return res.status(202).json({
    job,
    note: "Job queued. Configure FAL_API_KEY in Vercel for Google Flow (Veo 3.1) cloud rendering, or use the YouTube Studio 30 FPS on-device renderer.",
    usage: { used: quota.used, limit: quota.limit }
  });
}

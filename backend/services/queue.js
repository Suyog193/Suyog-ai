import crypto from "node:crypto";
import { getFirestoreDb } from "../middleware/authAndRateLimit.js";

const localJobStore = new Map();

export async function createMediaJob({ uid, type, prompt, options = {}, provider = "pending" }) {
  const jobId = `job_${crypto.randomBytes(12).toString("hex")}`;
  const nowIso = new Date().toISOString();
  const record = {
    jobId,
    uid,
    type,
    prompt,
    options,
    provider,
    status: "queued",
    progress: 10,
    outputUrl: null,
    error: null,
    createdAt: nowIso,
    updatedAt: nowIso
  };

  const db = getFirestoreDb();
  if (db) {
    try {
      await db.collection("ai_jobs").doc(jobId).set(record);
      return record;
    } catch (err) {
      console.error("[queue] Firestore createMediaJob fallback:", err.message);
    }
  }
  localJobStore.set(jobId, record);
  return record;
}

export async function updateMediaJob(jobId, patch) {
  const updatedPatch = {
    ...patch,
    updatedAt: new Date().toISOString()
  };
  const db = getFirestoreDb();
  if (db) {
    try {
      await db.collection("ai_jobs").doc(jobId).set(updatedPatch, { merge: true });
      const snap = await db.collection("ai_jobs").doc(jobId).get();
      return snap.exists ? snap.data() : null;
    } catch (err) {
      console.error("[queue] Firestore updateMediaJob fallback:", err.message);
    }
  }
  const existing = localJobStore.get(jobId);
  if (!existing) return null;
  const merged = { ...existing, ...updatedPatch };
  localJobStore.set(jobId, merged);
  return merged;
}

export async function getMediaJob(jobId, uid) {
  const db = getFirestoreDb();
  let job = null;
  if (db) {
    try {
      const snap = await db.collection("ai_jobs").doc(jobId).get();
      if (snap.exists) job = snap.data();
    } catch (err) {
      console.error("[queue] Firestore getMediaJob fallback:", err.message);
    }
  }
  if (!job) {
    job = localJobStore.get(jobId) || null;
  }
  if (!job || job.uid !== uid) {
    return null;
  }
  return job;
}

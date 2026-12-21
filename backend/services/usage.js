import { getFirestoreDb } from "../middleware/authAndRateLimit.js";

const DEFAULT_DAILY_LIMITS = {
  chat: Number(process.env.DAILY_FREE_CHAT_LIMIT || 120),
  image: Number(process.env.DAILY_FREE_IMAGE_LIMIT || 25),
  video: Number(process.env.DAILY_FREE_VIDEO_LIMIT || 8),
  voice: Number(process.env.DAILY_FREE_VOICE_LIMIT || 60)
};

const inMemoryUsageFallback = new Map();

function todayKey() {
  return new Date().toISOString().slice(0, 10);
}

/**
 * Checks and increments daily per-user usage counters in Firestore (with in-memory fallback).
 * Admin accounts receive elevated operational ceilings instead of unguarded infinite loops.
 */
export async function consumeUsageAllowance({ uid, moduleName, isAdmin = false }) {
  const baseLimit = DEFAULT_DAILY_LIMITS[moduleName] ?? 50;
  const effectiveLimit = isAdmin ? baseLimit * 10 : baseLimit;
  const day = todayKey();
  const db = getFirestoreDb();

  if (db) {
    try {
      const docRef = db.collection("usage_daily").doc(`${uid}_${day}`);
      const outcome = await db.runTransaction(async (tx) => {
        const snap = await tx.get(docRef);
        const data = snap.exists ? snap.data() || {} : {};
        const used = Number(data[moduleName] || 0);
        if (used >= effectiveLimit) {
          return { allowed: false, used, limit: effectiveLimit };
        }
        tx.set(
          docRef,
          {
            uid,
            day,
            [moduleName]: used + 1,
            updatedAt: new Date().toISOString()
          },
          { merge: true }
        );
        return { allowed: true, used: used + 1, limit: effectiveLimit };
      });
      return outcome;
    } catch (err) {
      console.error("[usage] Firestore transaction failed, using memory counter:", err.message);
    }
  }

  const memKey = `${uid}:${day}:${moduleName}`;
  const used = inMemoryUsageFallback.get(memKey) || 0;
  if (used >= effectiveLimit) {
    return { allowed: false, used, limit: effectiveLimit };
  }
  inMemoryUsageFallback.set(memKey, used + 1);
  return { allowed: true, used: used + 1, limit: effectiveLimit };
}

const breakerRegistry = new Map();

function getBreaker(name) {
  if (!breakerRegistry.has(name)) {
    breakerRegistry.set(name, {
      failures: 0,
      openedAt: 0,
      threshold: 3,
      resetMs: 30_000
    });
  }
  return breakerRegistry.get(name);
}

function canCallProvider(name) {
  const b = getBreaker(name);
  if (b.failures < b.threshold) return true;
  if (Date.now() - b.openedAt >= b.resetMs) {
    // Half-open probe
    return true;
  }
  return false;
}

function markProviderSuccess(name) {
  const b = getBreaker(name);
  b.failures = 0;
  b.openedAt = 0;
}

function markProviderFailure(name) {
  const b = getBreaker(name);
  b.failures += 1;
  if (b.failures >= b.threshold) {
    b.openedAt = Date.now();
  }
}

function sleep(ms) {
  return new Promise((resolve) => setTimeout(resolve, ms));
}

/**
 * Executes an ordered list of AI provider handlers with:
 * - Per-provider circuit breaker protection
 * - Exponential backoff retries
 * - Automatic failover to the next configured provider
 */
export async function executeWithProviderFallback(providers, { maxRetries = 1, baseDelayMs = 600 } = {}) {
  const errors = [];

  for (let i = 0; i < providers.length; i++) {
    const provider = providers[i];
    if (!provider || typeof provider.run !== "function") continue;
    if (provider.enabled === false) continue;

    const hasRemaining = i < providers.length - 1;
    if (!canCallProvider(provider.name) && hasRemaining) {
      errors.push(`${provider.name}: circuit open`);
      continue;
    }

    for (let attempt = 0; attempt <= maxRetries; attempt++) {
      if (attempt > 0) {
        await sleep(baseDelayMs * Math.pow(2, attempt - 1));
      }
      try {
        const result = await provider.run();
        markProviderSuccess(provider.name);
        return {
          ok: true,
          provider: provider.name,
          data: result
        };
      } catch (err) {
        markProviderFailure(provider.name);
        errors.push(`${provider.name} (attempt ${attempt + 1}): ${err?.message || "request failed"}`);
      }
    }
  }

  return {
    ok: false,
    provider: null,
    errors
  };
}

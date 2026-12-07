(() => {
  const APP_VERSION = "1.2.0";
  const STORAGE_KEY = "suyog_ai_studio_creations_v1";
  let deferredInstallPrompt = null;
  let waitingWorker = null;

  const $ = (id) => document.getElementById(id);

  function dismissKeyboard() {
    if (document.activeElement && typeof document.activeElement.blur === "function") {
      document.activeElement.blur();
    }
  }

  function loadCreations() {
    try {
      const raw = localStorage.getItem(STORAGE_KEY);
      const parsed = raw ? JSON.parse(raw) : [];
      return Array.isArray(parsed) ? parsed : [];
    } catch {
      return [];
    }
  }

  function saveCreation(item) {
    const list = loadCreations();
    list.unshift({ ...item, id: String(Date.now()), createdAt: new Date().toLocaleString() });
    try {
      localStorage.setItem(STORAGE_KEY, JSON.stringify(list.slice(0, 40)));
    } catch {
      // Ignore storage quota issues
    }
    renderCreations();
  }

  // Tab navigation
  document.querySelectorAll(".tab-btn").forEach((btn) => {
    btn.addEventListener("click", () => {
      dismissKeyboard();
      const target = btn.getAttribute("data-tab");
      document.querySelectorAll(".tab-btn").forEach((b) => b.classList.remove("active"));
      document.querySelectorAll(".panel").forEach((p) => p.classList.remove("active"));
      btn.classList.add("active");
      const panel = $(`panel-${target}`);
      if (panel) panel.classList.add("active");
    });
  });

  // Safe DOM chat bubble append (no innerHTML)
  function appendChatBubble(role, engineLabel, text) {
    const feed = $("chat-feed");
    const box = document.createElement("div");
    box.className = `bubble ${role === "user" ? "user" : "ai"}`;

    const meta = document.createElement("div");
    meta.className = "meta";
    meta.textContent = engineLabel;

    const body = document.createElement("div");
    body.textContent = text;

    box.appendChild(meta);
    box.appendChild(body);
    feed.appendChild(box);
    feed.scrollTop = feed.scrollHeight;
  }

  // Multi-Engine 3P AI Chatbot
  async function handleChatSend() {
    const input = $("chat-input");
    const prompt = input.value.trim();
    if (!prompt) return;
    dismissKeyboard();

    const engineSelect = $("chat-engine");
    const model = engineSelect.value;
    const engineName = engineSelect.options[engineSelect.selectedIndex].text;

    input.value = "";
    appendChatBubble("user", "You", prompt);

    const status = $("chat-status");
    const sendBtn = $("chat-send-btn");
    sendBtn.disabled = true;
    status.textContent = `Thinking via ${engineName}...`;

    try {
      const response = await fetch("https://text.pollinations.ai/openai", {
        method: "POST",
        headers: { "Content-Type": "application/json" },
        body: JSON.stringify({
          model,
          messages: [
            {
              role: "system",
              content:
                "You are SUYOG AI STUDIO, a helpful universal AI assistant. Answer any question clearly in the user's language (English, Hindi, or Hinglish)."
            },
            { role: "user", content: prompt }
          ]
        })
      });
      if (!response.ok) throw new Error(`HTTP ${response.status}`);
      const data = await response.json();
      const answer = data?.choices?.[0]?.message?.content?.trim();
      if (!answer) throw new Error("Empty AI reply");
      appendChatBubble("ai", engineName, answer);
      status.textContent = "";
    } catch {
      appendChatBubble(
        "ai",
        "SUYOG AI STUDIO",
        "Server busy right now. Please tap Send again or switch AI engine above."
      );
      status.textContent = "";
    } finally {
      sendBtn.disabled = false;
    }
  }

  $("chat-send-btn").addEventListener("click", handleChatSend);
  $("chat-input").addEventListener("keydown", (e) => {
    if (e.key === "Enter" && !e.shiftKey) {
      e.preventDefault();
      handleChatSend();
    }
  });

  // Unlimited 3P AI Photo Generator
  let lastImageUrl = "";
  let lastImagePrompt = "";

  function dimensionsForRatio(ratio) {
    if (ratio === "9:16") return { w: 768, h: 1344 };
    if (ratio === "1:1") return { w: 1024, h: 1024 };
    return { w: 1280, h: 720 };
  }

  $("photo-generate-btn").addEventListener("click", () => {
    const prompt = $("photo-prompt").value.trim();
    if (!prompt) return;
    dismissKeyboard();

    const style = $("photo-style").value;
    const ratio = $("photo-ratio").value;
    const model = $("photo-model").value;
    const { w, h } = dimensionsForRatio(ratio);
    const seed = Math.floor(Math.random() * 1_000_000_000);
    const fullPrompt = `${prompt}, ${style} style, ultra detailed, cinematic lighting, crisp 8k quality`;

    const url =
      `https://image.pollinations.ai/prompt/${encodeURIComponent(fullPrompt)}` +
      `?width=${w}&height=${h}&model=${encodeURIComponent(model)}&seed=${seed}&nologo=true`;

    const img = $("photo-preview");
    const status = $("photo-status");
    const dlBtn = $("photo-download-btn");

    status.textContent = `Generating via 3P ${model.toUpperCase()}...`;
    img.hidden = true;
    dlBtn.hidden = true;

    img.onload = () => {
      lastImageUrl = url;
      lastImagePrompt = prompt;
      img.hidden = false;
      dlBtn.hidden = false;
      status.textContent = `Generated (${w}x${h}) via Unlimited 3P ${model.toUpperCase()}`;
      saveCreation({ type: "photo", title: prompt.slice(0, 60), url, meta: `${ratio} · ${model.toUpperCase()}` });
    };

    img.onerror = () => {
      status.textContent = "3P image server is busy. Tap Generate again or switch to Turbo.";
    };

    img.src = url;
  });

  $("photo-download-btn").addEventListener("click", async () => {
    if (!lastImageUrl) return;
    try {
      const res = await fetch(lastImageUrl);
      const blob = await res.blob();
      const objUrl = URL.createObjectURL(blob);
      const a = document.createElement("a");
      a.href = objUrl;
      a.download = `suyog-ai-${Date.now()}.png`;
      document.body.appendChild(a);
      a.click();
      a.remove();
      URL.revokeObjectURL(objUrl);
    } catch {
      window.open(lastImageUrl, "_blank", "noopener,noreferrer");
    }
  });

  // Unlimited 3P AI Video Storyboard Generator
  $("video-generate-btn").addEventListener("click", () => {
    const concept = $("video-prompt").value.trim();
    if (!concept) return;
    dismissKeyboard();

    const style = $("video-style").value;
    const status = $("video-status");
    const list = $("video-scenes");
    list.textContent = "";
    status.textContent = "Creating 4-shot storyboard via Unlimited 3P Engine...";

    const shots = [
      { label: "Shot 01 · Establishing", angle: "wide cinematic establishing shot" },
      { label: "Shot 02 · Hero Focus", angle: "medium hero close-up dramatic rim lighting" },
      { label: "Shot 03 · Action Motion", angle: "dynamic low-angle action frame" },
      { label: "Shot 04 · Grand Finale", angle: "epic panoramic closing shot" }
    ];

    const seedBase = Math.floor(Math.random() * 100000);
    shots.forEach((shot, idx) => {
      const card = document.createElement("div");
      card.className = "card";

      const title = document.createElement("div");
      title.className = "meta";
      title.textContent = shot.label;

      const img = document.createElement("img");
      img.className = "preview-img";
      img.alt = `${shot.label} - ${concept}`;
      const shotPrompt = `${concept}, ${shot.angle}, ${style} style, film frame ${idx + 1}`;
      const shotUrl =
        `https://image.pollinations.ai/prompt/${encodeURIComponent(shotPrompt)}` +
        `?width=960&height=540&model=flux&seed=${seedBase + idx}&nologo=true`;
      img.src = shotUrl;

      const cap = document.createElement("p");
      cap.textContent = shotPrompt;

      card.appendChild(title);
      card.appendChild(img);
      card.appendChild(cap);
      list.appendChild(card);

      if (idx === 0) {
        saveCreation({ type: "video", title: concept.slice(0, 60), url: shotUrl, meta: `4-Shot Storyboard · ${style}` });
      }
    });

    status.textContent = "Storyboard frames loading via Unlimited 3P FLUX.";
  });

  // My Creations Grid
  function renderCreations() {
    const grid = $("creations-grid");
    const empty = $("creations-empty");
    const query = ($("creations-search").value || "").trim().toLowerCase();
    const items = loadCreations().filter(
      (i) => !query || i.title.toLowerCase().includes(query) || (i.meta || "").toLowerCase().includes(query)
    );

    grid.textContent = "";
    empty.hidden = items.length > 0;

    items.forEach((item) => {
      const card = document.createElement("div");
      card.className = "card";

      const badge = document.createElement("div");
      badge.className = "meta";
      badge.textContent = `${item.type.toUpperCase()} · ${item.meta || ""}`;

      const img = document.createElement("img");
      img.className = "preview-img";
      img.src = item.url;
      img.alt = item.title;

      const title = document.createElement("div");
      title.style.marginTop = "8px";
      title.style.fontWeight = "600";
      title.textContent = item.title;

      const date = document.createElement("div");
      date.style.fontSize = "0.78rem";
      date.style.color = "#94a3b8";
      date.textContent = item.createdAt || "";

      card.appendChild(badge);
      card.appendChild(img);
      card.appendChild(title);
      card.appendChild(date);
      grid.appendChild(card);
    });
  }

  $("creations-search").addEventListener("input", renderCreations);
  $("creations-search").addEventListener("keydown", (e) => {
    if (e.key === "Enter") dismissKeyboard();
  });

  // Centralized Software Update Checker (version.json + Service Worker)
  async function checkSoftwareUpdate() {
    const status = $("update-status");
    const notes = $("update-notes");
    const applyBtn = $("update-apply-btn");
    status.textContent = "Checking central version.json...";
    try {
      const res = await fetch(`/version.json?ts=${Date.now()}`, { cache: "no-store" });
      if (!res.ok) throw new Error("Unable to fetch version.json");
      const cfg = await res.json();
      $("latest-version").textContent = cfg.latestVersion || APP_VERSION;
      notes.textContent = cfg.releaseNotes || "Performance and stability improvements.";
      if (cfg.latestVersion && cfg.latestVersion !== APP_VERSION) {
        status.textContent = `New update available: v${cfg.latestVersion}`;
        applyBtn.hidden = false;
      } else {
        status.textContent = `You are up to date (v${APP_VERSION}) · Checked ${new Date().toLocaleTimeString()}`;
        applyBtn.hidden = !waitingWorker;
      }
    } catch {
      status.textContent = `Installed v${APP_VERSION} · Offline mode active`;
    }
  }

  $("update-check-btn").addEventListener("click", checkSoftwareUpdate);
  $("update-apply-btn").addEventListener("click", () => {
    if (waitingWorker) {
      waitingWorker.postMessage({ type: "SKIP_WAITING" });
    } else {
      window.location.reload();
    }
  });

  // PWA Install & Service Worker registration
  window.addEventListener("beforeinstallprompt", (e) => {
    e.preventDefault();
    deferredInstallPrompt = e;
    $("install-pwa-btn").hidden = false;
  });

  $("install-pwa-btn").addEventListener("click", async () => {
    if (!deferredInstallPrompt) return;
    deferredInstallPrompt.prompt();
    await deferredInstallPrompt.userChoice;
    deferredInstallPrompt = null;
    $("install-pwa-btn").hidden = true;
  });

  if ("serviceWorker" in navigator) {
    window.addEventListener("load", () => {
      navigator.serviceWorker
        .register("/sw.js")
        .then((reg) => {
          if (reg.waiting) {
            waitingWorker = reg.waiting;
            $("update-apply-btn").hidden = false;
          }
          reg.addEventListener("updatefound", () => {
            const newWorker = reg.installing;
            if (!newWorker) return;
            newWorker.addEventListener("statechange", () => {
              if (newWorker.state === "installed" && navigator.serviceWorker.controller) {
                waitingWorker = newWorker;
                $("update-apply-btn").hidden = false;
                $("update-status").textContent = "Update downloaded and ready to activate.";
              }
            });
          });
        })
        .catch(() => {});

      navigator.serviceWorker.addEventListener("controllerchange", () => {
        window.location.reload();
      });
    });
  }

  // Footer info dialogs (safe alert/panel toggle)
  const infoMap = {
    about: "SUYOG AI STUDIO unites Multi-Engine AI Chat, Unlimited 3P AI Photo Creation, and Storyboard Video Studio.",
    contact: "Official support & creator contact: suyogssawant15@gmail.com",
    privacy: "Your creations stay saved in your browser storage; no third-party tracking cookies are used.",
    terms: "Generated artwork is original AI output. Please follow local copyright and platform guidelines."
  };
  document.querySelectorAll("[data-info]").forEach((btn) => {
    btn.addEventListener("click", () => {
      const key = btn.getAttribute("data-info");
      $("footer-info-box").textContent = infoMap[key] || "";
    });
  });

  $("installed-version").textContent = APP_VERSION;
  renderCreations();
  checkSoftwareUpdate();

  const introSplash = $("intro-splash");
  if (introSplash) {
    window.requestAnimationFrame(() => {
      window.setTimeout(() => {
        introSplash.classList.add("hide");
        window.setTimeout(() => introSplash.remove(), 460);
      }, 3550);
    });
  }
})();

// D-Day WhatsApp Web watcher (opt-in; off by default).
// Forward a message on your phone to your own "Message yourself" chat (or a chat
// you name in the D-Day popup). While that chat is open in WhatsApp Web on this
// PC, new messages in it are sent to the local D-Day inbox, where the local model
// reads them. Nothing else is read: only the watched chat, and only messages that
// arrive after you switched this on. Nothing is saved to your calendar until you
// confirm it in the D-Day dashboard.
"use strict";

(() => {
  const TICK_MS = 2500;
  const MAX_SEEN = 400;
  let config = { enabled: false, chat: "" };
  let busy = false;

  chrome.storage.local.get({ waWatch: config }, (r) => { config = r.waWatch || config; });
  chrome.storage.onChanged.addListener((changes, area) => {
    if (area === "local" && changes.waWatch) config = changes.waWatch.newValue || { enabled: false, chat: "" };
  });

  function chatTitle() {
    const header = document.querySelector("#main header");
    if (!header) return "";
    const named = header.querySelector("span[title]");
    return ((named && named.getAttribute("title")) || header.innerText.split("\n")[0] || "").trim();
  }

  function isWatched(title) {
    if (!title) return false;
    const want = (config.chat || "").trim().toLowerCase();
    if (want) return title.toLowerCase() === want;
    return /\((you|आप)\)\s*$/i.test(title);  // your own "Message yourself" chat
  }

  function messages() {
    const out = [];
    for (const row of document.querySelectorAll("#main [data-id]")) {
      const id = row.getAttribute("data-id");
      const body = row.querySelector(".copyable-text[data-pre-plain-text]");
      if (!id || !body) continue;
      const textEl = body.querySelector("span.selectable-text") || body;
      const text = (textEl.innerText || "").trim();
      if (text) out.push({ id, text });
    }
    return out;
  }

  function toast(text, ok = true) {
    const t = document.createElement("div");
    t.textContent = text;
    t.style.cssText = "position:fixed;right:16px;bottom:16px;z-index:99999;padding:10px 14px;border-radius:10px;"
      + "font:14px system-ui,sans-serif;color:#fff;box-shadow:0 2px 8px rgba(0,0,0,.3);"
      + `background:${ok ? "#1e8e3e" : "#b3261e"}`;
    document.body.appendChild(t);
    setTimeout(() => t.remove(), 3500);
  }

  async function tick() {
    if (!config.enabled || busy || document.hidden) return;
    const title = chatTitle();
    if (!isWatched(title)) return;
    const msgs = messages();
    if (!msgs.length) return;
    busy = true;
    try {
      const key = "waSeen:" + title;
      const stored = (await chrome.storage.local.get(key))[key];
      if (!Array.isArray(stored)) {
        // First time this chat is watched: start from now, never import its history.
        await chrome.storage.local.set({ [key]: msgs.map((m) => m.id).slice(-MAX_SEEN) });
        toast(`D-Day is watching “${title}”. New messages here go to your D-Day inbox.`);
        return;
      }
      const seen = new Set(stored);
      for (const m of msgs.filter((x) => !seen.has(x.id))) {
        const res = await chrome.runtime.sendMessage({ type: "wa-import", text: m.text });
        if (!res || !res.ok) {
          toast(res && res.message ? `D-Day: ${res.message}` : "D-Day couldn't take the message; will retry.", false);
          break;  // keep it unseen, so it is retried on the next tick
        }
        seen.add(m.id);
        await chrome.storage.local.set({ [key]: [...seen].slice(-MAX_SEEN) });
        toast("Sent to D-Day ✓");
      }
    } catch {
      // Extension reloaded or service worker asleep; the next tick retries.
    } finally {
      busy = false;
    }
  }

  setInterval(tick, TICK_MS);
})();

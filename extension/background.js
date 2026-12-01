// D-Day service worker: context menu + keyboard shortcut -> review window.
import { api, cleanSelection, newId, putDraft, pruneDrafts, sourceFromTab } from "./common.js";

const MENU_ID = "dday-add";

chrome.runtime.onInstalled.addListener(() => {
  chrome.contextMenus.removeAll(() => {
    chrome.contextMenus.create({
      id: MENU_ID,
      title: "Add to D-Day",
      contexts: ["selection"],
    });
  });
  pruneDrafts();
});

chrome.runtime.onStartup.addListener(() => pruneDrafts());

// WhatsApp Web watcher (whatsapp.js) -> local D-Day inbox.
chrome.runtime.onMessage.addListener((msg, sender, reply) => {
  if (!msg || msg.type !== "wa-import" || !sender.tab || !/^https:\/\/web\.whatsapp\.com\//.test(sender.url || "")) return false;
  const text = typeof msg.text === "string" ? msg.text.trim().slice(0, 20000) : "";
  if (!text) { reply({ ok: false, message: "Empty message." }); return false; }
  api("/api/inbox", { method: "POST", body: { text, source: "whatsapp", reference_time: new Date().toISOString() }, autoStart: true })
    .then(() => reply({ ok: true }))
    .catch((err) => reply({ ok: false, message: err.message }));
  return true; // reply asynchronously
});

chrome.contextMenus.onClicked.addListener(async (info, tab) => {
  if (info.menuItemId !== MENU_ID) return;
  // Prefer the live selection (keeps line breaks); fall back to the menu's
  // selectionText, which works even where scripts can't run (PDF viewer, etc.).
  let text = await readSelection(tab, info.frameId);
  if (!text || !text.trim()) text = info.selectionText || "";
  await openReview(text, tab);
});

chrome.commands.onCommand.addListener(async (command, tab) => {
  if (command !== "add-selection") return;
  const text = await readSelection(tab, undefined);
  await openReview(text || "", tab);
});

/** Reads only the user's current selection; never the rest of the page. */
async function readSelection(tab, frameId) {
  if (!tab || tab.id === undefined || tab.id < 0) return "";
  try {
    const target = { tabId: tab.id };
    if (typeof frameId === "number") target.frameIds = [frameId];
    else target.allFrames = true;
    const results = await chrome.scripting.executeScript({
      target,
      func: () => {
        const sel = window.getSelection ? window.getSelection().toString() : "";
        if (sel) return sel;
        const a = document.activeElement;
        if (a && (a.tagName === "TEXTAREA" || (a.tagName === "INPUT" && a.type === "text"))) {
          return a.value.substring(a.selectionStart || 0, a.selectionEnd || 0);
        }
        return "";
      },
    });
    const found = (results || []).map((r) => r && r.result).find((t) => typeof t === "string" && t.trim());
    return found || "";
  } catch {
    // Restricted page (chrome://, Web Store) or missing permission: use fallback.
    return "";
  }
}

/**
 * The email/page the selection came from. The tab passed to the menu handler
 * doesn't always carry its URL, so fall back to asking Chrome again (activeTab
 * is granted by the click) and finally to the page's own address and title.
 */
async function findSource(tab) {
  let source = sourceFromTab(tab);
  if (source || !tab || tab.id === undefined || tab.id < 0) return source;
  try {
    source = sourceFromTab(await chrome.tabs.get(tab.id));
  } catch { /* tab closed */ }
  if (source) return source;
  try {
    const [res] = await chrome.scripting.executeScript({
      target: { tabId: tab.id, frameIds: [0] },
      func: () => ({ url: location.href, title: document.title }),
    });
    source = sourceFromTab(res && res.result);
  } catch { /* restricted page */ }
  return source;
}

async function openReview(rawText, tab) {
  const { text, truncated } = cleanSelection(rawText);
  const source = await findSource(tab);
  const draft = {
    id: newId(),
    text,
    truncated,
    source, // the email/page it came from; linked in the event
    link_source: true,
    created_at: Date.now(),
    reference_time: new Date().toISOString(),
    status: "new", // new | extracted | done
    tasks: null,
  };
  await putDraft(draft);
  const url = chrome.runtime.getURL(`review.html?draft=${draft.id}`);
  try {
    await chrome.windows.create({ url, type: "popup", width: 460, height: 760, focused: true });
  } catch {
    await chrome.tabs.create({ url });
  }
}

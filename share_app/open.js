// Opens a Gmail message from a D-Day calendar event in the right Gmail:
// phones -> Gmail's mobile site, computers -> desktop Gmail.
// Link format: open.html#a=<account email>&v=<view, e.g. inbox>&m=<message id>
// Everything is read from the #fragment, which browsers never send to the server.
"use strict";

const CONSONANTS = "BCDFGHJKLMNPQRSTVWXZbcdfghjklmnpqrstvwxz";
const B64 = "ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz0123456789+/";

/** Gmail's desktop ids (FMfcg...) encode "f:<decimal id>"; the mobile site wants that id in hex. */
function legacyId(id) {
  if (/^[0-9a-f]{16}$/.test(id)) return id;
  try {
    let n = 0n;
    for (const ch of id) {
      const d = CONSONANTS.indexOf(ch);
      if (d < 0) return null;
      n = n * 40n + BigInt(d);
    }
    let b64 = "";
    while (n > 0n) { b64 = B64[Number(n % 64n)] + b64; n /= 64n; }
    while (b64.length % 4) b64 += "=";
    const m = /(?:^|[-:])f:(\d{6,25})/.exec(atob(b64));
    return m ? BigInt(m[1]).toString(16) : null;
  } catch {
    return null;
  }
}

function isPhone() {
  if (navigator.userAgentData && typeof navigator.userAgentData.mobile === "boolean") {
    return navigator.userAgentData.mobile;
  }
  return /Android|iPhone|iPad|iPod|Mobi/i.test(navigator.userAgent);
}

function main() {
  const q = new URLSearchParams(location.hash.slice(1));
  const account = q.get("a") || "";
  const view = q.get("v") || "all";
  const msg = q.get("m") || "";
  const title = document.getElementById("title");
  if (!/^[^\s@/#?&]+@[^\s@/#?&]+\.[^\s@/#?&]+$/.test(account) || !/^[A-Za-z0-9]{16,}$/.test(msg)
      || !/^[A-Za-z0-9_%^.+-]+(\/[A-Za-z0-9_%^.+-]+)*$/.test(view)) {
    title.textContent = "This link is incomplete.";
    return;
  }
  const who = encodeURIComponent(account).replace("%40", "@");
  const desktop = `https://mail.google.com/mail/?authuser=${who}#${view}/${msg}`;
  const hex = legacyId(msg);
  const mobile = hex ? `https://mail.google.com/mail/mu/mp/?authuser=${who}#cv/priority/%5Esmartlabel_personal/${hex}` : null;

  document.getElementById("desktop").href = desktop;
  if (mobile) document.getElementById("mobile").href = mobile;
  else document.getElementById("mobile").hidden = true;
  document.getElementById("detail").textContent = `In ${account}. If nothing happens, choose below.`;
  document.getElementById("links").hidden = false;

  location.replace(isPhone() && mobile ? mobile : desktop);
}

main();

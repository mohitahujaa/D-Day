"""Links from a saved task back to the email (or page) it came from.

When the user right-clicks "Add to D-Day", the extension sends the tab's URL
and title. This module validates them and, for Gmail, rewrites the link so it
names the *account* instead of its position in the browser:

    https://mail.google.com/mail/u/1/#inbox/FMfcg...      (2nd signed-in account)
 -> https://mail.google.com/mail/u/me@college.edu/#inbox/FMfcg...

so a mail from a student account opens in that account even when the event
lives in a personal calendar, whatever order the accounts are signed in.
Gmail shows the account address in the tab title ("Subject - me@x.edu - Mail"),
which is where it is read from. Only the link is stored, never the email body.
"""

from __future__ import annotations

import re
import urllib.parse
from typing import Any, Dict, Optional

MAX_URL = 2048
MAX_TITLE = 200

_EMAIL_RE = re.compile(r"[A-Za-z0-9._%+-]+@[A-Za-z0-9-]+(?:\.[A-Za-z0-9-]+)+")
_GMAIL_PATH_RE = re.compile(r"^/mail(?:/u/([^/]+))?/?$")
_OUTLOOK_HOSTS = {"outlook.office.com", "outlook.office365.com", "outlook.live.com"}
_CONTROL_RE = re.compile(r"[\x00-\x1f\x7f]")


def _clean(text: Any, limit: int) -> str:
    if not isinstance(text, str):
        return ""
    return re.sub(r"\s+", " ", _CONTROL_RE.sub(" ", text)).strip()[:limit]


def _split_gmail_title(title: str):
    """'Subject - me@x.edu - College Mail' -> ('Subject', 'me@x.edu')."""
    parts = title.split(" - ")
    for i in range(len(parts) - 1, -1, -1):
        if _EMAIL_RE.fullmatch(parts[i].strip()):
            return " - ".join(parts[:i]).strip(), parts[i].strip()
    return title, None


def _gmail(parsed: urllib.parse.SplitResult, title: str) -> Optional[Dict[str, Any]]:
    m = _GMAIL_PATH_RE.match(parsed.path)
    if not m:
        return None
    current = urllib.parse.unquote(m.group(1) or "0")
    subject, account = _split_gmail_title(title)
    if not account and _EMAIL_RE.fullmatch(current):
        account = current  # already account-specific (e.g. re-sent by the client)
    fragment = parsed.fragment.split("?", 1)[0]  # drop "?compose=..." etc.
    segment = fragment.rsplit("/", 1)[-1] if "/" in fragment else ""
    has_message = bool(re.fullmatch(r"[A-Za-z0-9]{16,}", segment))
    who = urllib.parse.quote(account, safe="@") if account else urllib.parse.quote(current, safe="")
    url = f"https://mail.google.com/mail/u/{who}/" + (f"#{fragment}" if fragment else "")
    return {
        "url": url,
        "title": subject or ("Gmail" if not has_message else "Email"),
        "kind": "mail" if has_message else "page",
        "account": account,
    }


def normalize(link: Any) -> Optional[Dict[str, Any]]:
    """Validate a {url, title} source link; None if unusable.

    Returns {url, title, kind: "mail"|"page", account: str|None}.
    """
    if not isinstance(link, dict):
        return None
    raw = link.get("url")
    if not isinstance(raw, str) or len(raw) > MAX_URL or _CONTROL_RE.search(raw) or " " in raw:
        return None
    try:
        parsed = urllib.parse.urlsplit(raw)
    except ValueError:
        return None
    host = (parsed.hostname or "").lower()
    if parsed.scheme not in ("https", "http") or not host or host in ("localhost", "127.0.0.1", "::1"):
        return None
    title = _clean(link.get("title"), MAX_TITLE)

    if host == "mail.google.com":
        g = _gmail(parsed, title)
        if g:
            g["title"] = g["title"][:MAX_TITLE]
            return g
    if host in _OUTLOOK_HOSTS and parsed.path.startswith("/mail"):
        has_message = "/id/" in parsed.path
        return {"url": raw, "title": title if has_message and title else ("Email" if has_message else "Outlook"),
                "kind": "mail" if has_message else "page", "account": None}
    return {"url": raw, "title": title or host, "kind": "page", "account": None}


def describe(link: Dict[str, Any]) -> str:
    """One line for the event description."""
    if link["kind"] == "mail":
        who = f" (opens in {link['account']})" if link.get("account") else ""
        return f"Source email{who}: {link['url']}"
    return f"Source page: {link['url']}"

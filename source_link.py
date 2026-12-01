"""Links from a saved task back to the email (or page) it came from.

When the user right-clicks "Add to D-Day", the extension sends the tab's URL
and title. This module validates them and, for Gmail, rewrites the link so it
names the *account* instead of its position in the browser:

    https://mail.google.com/mail/u/1/#inbox/FMfcg...      (2nd signed-in account)
 -> https://mail.google.com/mail/?authuser=me@college.edu#inbox/FMfcg...

(Gmail answers /mail/u/<email>/ with a 404; ?authuser=<email> is the
supported way to pick an account, and the #fragment survives its redirect.)

so a mail from a student account opens in that account even when the event
lives in a personal calendar, whatever order the accounts are signed in.
Gmail shows the account address in the tab title ("Subject - me@x.edu - Mail"),
which is where it is read from. Only the link is stored, never the email body.

Phones: Gmail's mobile site can't open the desktop message ids (FMfcg...), so
events link to a tiny "opener" page (open.html, published with the share app)
that sends phones to the mobile site and computers to the desktop link. The
account and message id travel in the #fragment, which browsers never send to
the server hosting that page.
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
_MSG_ID_RE = re.compile(r"[A-Za-z0-9]{16,}")
_VIEW_RE = re.compile(r"[A-Za-z0-9_%^.+-]+(?:/[A-Za-z0-9_%^.+-]+)*")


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
    authuser = urllib.parse.parse_qs(parsed.query).get("authuser", [""])[0]
    if not account and _EMAIL_RE.fullmatch(authuser):
        account = authuser  # already account-specific (re-sent or stored link)
    if not account and _EMAIL_RE.fullmatch(current):
        account = current  # older /mail/u/<email>/ links, which Gmail now rejects
    fragment = parsed.fragment.split("?", 1)[0]  # drop "?compose=..." etc.
    segment = fragment.rsplit("/", 1)[-1] if "/" in fragment else ""
    has_message = bool(_MSG_ID_RE.fullmatch(segment))
    tail = f"#{fragment}" if fragment else ""
    if account:
        url = f"https://mail.google.com/mail/?authuser={urllib.parse.quote(account, safe='@')}{tail}"
    else:
        url = f"https://mail.google.com/mail/u/{urllib.parse.quote(current, safe='')}/{tail}"
    return {
        "url": url,
        "title": subject or ("Gmail" if not has_message else "Email"),
        "kind": "mail" if has_message else "page",
        "account": account,
    }


def _gmail_parts(link: Dict[str, Any]):
    """(account, view, message id) of an account-specific Gmail message link, else None."""
    if link.get("kind") != "mail" or not link.get("account"):
        return None
    parsed = urllib.parse.urlsplit(link["url"])
    if parsed.hostname != "mail.google.com" or "/" not in parsed.fragment:
        return None
    view, msg = parsed.fragment.rsplit("/", 1)
    if not (_MSG_ID_RE.fullmatch(msg) and _VIEW_RE.fullmatch(view)):
        return None
    return link["account"], view, msg


def opener_url(link: Dict[str, Any], opener: Optional[str]) -> Optional[str]:
    """Phone-friendly link via the opener page, or None when not applicable."""
    if not isinstance(opener, str) or not re.fullmatch(r"https://[^\s#?]+/", opener):
        return None
    parts = _gmail_parts(link)
    if not parts:
        return None
    account, view, msg = parts
    query = urllib.parse.urlencode({"a": account, "v": view, "m": msg}, safe="@/^%")
    return f"{opener}open.html#{query}"


def _from_opener(parsed: urllib.parse.SplitResult, title: str) -> Optional[Dict[str, Any]]:
    """Read back a link stored as <opener>open.html#a=..&v=..&m=.."""
    if not parsed.path.endswith("/open.html") or parsed.scheme != "https":
        return None
    q = urllib.parse.parse_qs(parsed.fragment)
    account, view, msg = (q.get(k, [""])[0] for k in ("a", "v", "m"))
    if not (_EMAIL_RE.fullmatch(account) and _VIEW_RE.fullmatch(view) and _MSG_ID_RE.fullmatch(msg)):
        return None
    url = f"https://mail.google.com/mail/?authuser={urllib.parse.quote(account, safe='@')}#{view}/{msg}"
    return {"url": url, "title": title or "Email", "kind": "mail", "account": account}


def normalize(link: Any) -> Optional[Dict[str, Any]]:
    """Validate a {url, title} source link; None if unusable.

    Returns {url, title, kind: "mail"|"page", account: str|None}. Links to the
    opener page are turned back into the direct Gmail link.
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

    via_opener = _from_opener(parsed, title)
    if via_opener:
        return via_opener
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


def describe(link: Dict[str, Any], url: Optional[str] = None) -> str:
    """One line for the event description."""
    if link["kind"] == "mail":
        who = f" (opens in {link['account']})" if link.get("account") else ""
        return f"Source email{who}: {url or link['url']}"
    return f"Source page: {url or link['url']}"

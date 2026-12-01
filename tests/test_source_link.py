import pytest

import source_link as sl

MSG = "FMfcgzQXJWDsKmGcZbHbJcVrNnBkQKhT"


def test_gmail_link_names_the_account_not_its_slot():
    link = sl.normalize({"url": f"https://mail.google.com/mail/u/1/#inbox/{MSG}",
                         "title": "Placement Drive - Acme - me@college.edu - College Mail"})
    assert link == {"url": f"https://mail.google.com/mail/?authuser=me@college.edu#inbox/{MSG}",
                    "title": "Placement Drive - Acme", "kind": "mail", "account": "me@college.edu"}


def test_gmail_label_and_search_views_keep_their_path():
    link = sl.normalize({"url": f"https://mail.google.com/mail/u/0/#label/CDC/{MSG}?compose=new",
                         "title": "Test - me@college.edu - Gmail"})
    assert link["url"] == f"https://mail.google.com/mail/?authuser=me@college.edu#label/CDC/{MSG}"


def test_gmail_without_account_in_title_keeps_slot():
    link = sl.normalize({"url": f"https://mail.google.com/mail/u/2/#inbox/{MSG}", "title": "Gmail"})
    assert link["url"] == f"https://mail.google.com/mail/u/2/#inbox/{MSG}" and link["account"] is None
    assert link["kind"] == "mail"


def test_gmail_inbox_list_is_a_page_not_a_mail():
    link = sl.normalize({"url": "https://mail.google.com/mail/u/0/#inbox", "title": "Inbox (3) - me@x.com - Gmail"})
    assert link["kind"] == "page" and link["url"] == "https://mail.google.com/mail/?authuser=me@x.com#inbox"


def test_normalize_is_idempotent():
    first = sl.normalize({"url": f"https://mail.google.com/mail/u/1/#inbox/{MSG}", "title": "Hi - me@x.com - Gmail"})
    again = sl.normalize({"url": first["url"], "title": first["title"]})
    assert again["url"] == first["url"] and again["account"] == "me@x.com"


def test_outlook_and_other_pages():
    o = sl.normalize({"url": "https://outlook.office.com/mail/inbox/id/AAQkAD%2F", "title": "Mail - Me - Outlook"})
    assert o["kind"] == "mail" and o["url"].endswith("AAQkAD%2F")
    p = sl.normalize({"url": "https://classroom.google.com/c/123", "title": ""})
    assert p == {"url": "https://classroom.google.com/c/123", "title": "classroom.google.com",
                 "kind": "page", "account": None}


@pytest.mark.parametrize("link", [
    None, "https://x.com", {}, {"url": "javascript:alert(1)"}, {"url": "chrome://settings"},
    {"url": "file:///C:/a.txt"}, {"url": "http://127.0.0.1:8765/app/"}, {"url": "https://x.com/a b"},
    {"url": "https://x.com/\n"}, {"url": "https://x.com/" + "a" * 3000},
])
def test_rejects_unusable_links(link):
    assert sl.normalize(link) is None


def test_describe():
    mail = sl.normalize({"url": f"https://mail.google.com/mail/u/1/#inbox/{MSG}", "title": "Hi - me@x.com - Gmail"})
    assert sl.describe(mail).startswith("Source email (opens in me@x.com): https://mail.google.com/")
    assert sl.describe(sl.normalize({"url": "https://a.com/x"})) == "Source page: https://a.com/x"


def test_old_account_path_links_are_repaired():
    link = sl.normalize({"url": f"https://mail.google.com/mail/u/me@x.com/#starred/{MSG}", "title": "Hi"})
    assert link["url"] == f"https://mail.google.com/mail/?authuser=me@x.com#starred/{MSG}"
    assert link["account"] == "me@x.com" and link["title"] == "Hi"


OPENER = "https://mohitahujaa.github.io/D-Day/"


def test_opener_url_round_trips_to_direct_gmail_link():
    mail = sl.normalize({"url": f"https://mail.google.com/mail/u/1/#label/CDC+Drives/{MSG}",
                         "title": "Drive - me@college.edu - College Mail"})
    url = sl.opener_url(mail, OPENER)
    assert url == f"{OPENER}open.html#a=me@college.edu&v=label/CDC%2BDrives&m={MSG}"
    back = sl.normalize({"url": url, "title": "Drive"})
    assert back == {**mail, "title": "Drive"}


@pytest.mark.parametrize("opener", [None, "", "http://x.io/", "https://x.io", "https://x.io/a b/", "javascript:x/"])
def test_no_opener_url_without_valid_opener(opener):
    mail = sl.normalize({"url": f"https://mail.google.com/mail/u/1/#inbox/{MSG}", "title": "A - me@x.com - Gmail"})
    assert sl.opener_url(mail, opener) is None


def test_no_opener_url_for_pages_or_unknown_account():
    page = sl.normalize({"url": "https://mail.google.com/mail/u/0/#inbox", "title": "Inbox - me@x.com - Gmail"})
    no_acct = sl.normalize({"url": f"https://mail.google.com/mail/u/2/#inbox/{MSG}", "title": "Gmail"})
    assert sl.opener_url(page, OPENER) is None and sl.opener_url(no_acct, OPENER) is None


def test_bad_opener_fragment_is_just_a_page():
    link = sl.normalize({"url": f"{OPENER}open.html#a=not-an-email&v=inbox&m={MSG}"})
    assert link["kind"] == "page"

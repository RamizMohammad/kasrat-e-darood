"""The HTML of the public pages: no JavaScript, no outside files, three
languages. Everything that people typed goes through ``esc``."""
from __future__ import annotations

import html
import secrets
from datetime import date

from app.config.settings import settings
from app.schemas.khatm import KhatmDetail

LANGS = ("en", "hi", "ur")
_NAMES = {"en": "English", "hi": "हिन्दी", "ur": "اردو"}

HEADERS = {
    "Cache-Control": "no-store",
    "X-Robots-Tag": "noindex",
    "Referrer-Policy": "no-referrer",
    "X-Content-Type-Options": "nosniff",
    "Content-Security-Policy": ("default-src 'none'; style-src 'unsafe-inline'; form-action 'self'; "
                                "base-uri 'none'; frame-ancestors 'none'"),
}

_TEXT = {
    "en": {
        "by": "Shared khatm by {name}", "of": "of {n}", "people": "{n} people", "person": "1 person",
        "ends": "Ends {day}.", "last_day": "Ends today.", "over": "This khatm has ended.",
        "complete": "Complete, alhamdulillah. You can still add.",
        "add": "Add what you recited", "name": "Your name", "count": "How many",
        "send": "Add my count", "seen": "Everyone with this link can see your name and number.",
        "done": "{n} added. May Allah accept it.",
        "again": "You can add more whenever you recite.",
        "app_only": "Counts for this khatm are added in the app.",
        "who": "Who recited", "open_app": "Open in the app", "get_app": "Get the app on Google Play",
        "bad_name": "Please write your name.", "bad_count": "Please write how many, from 1 to {n}.",
        "rate_limited": "Too many counts were added just now. Please try again in an hour.",
        "bad_form": "Please send it once more.",
        "khatm_not_found": "This link isn't valid any more.", "khatm_deleted": "This khatm was deleted.",
        "khatm_hidden": "This page is not available right now.",
        "member": "A member", "code": "In the app: Groups, then Join with code",
        "invite_gone": "This invite link isn't valid any more.", "group_deleted": "This group was deleted.",
        "members": "{n} members", "member_1": "1 member", "week": "{n} recited this week",
        "join": "You are invited to join",
    },
    "hi": {
        "by": "{name} का साझा ख़त्म", "of": "{n} में से", "people": "{n} लोग", "person": "1 व्यक्ति",
        "ends": "आख़िरी दिन {day}।", "last_day": "आज आख़िरी दिन है।", "over": "यह ख़त्म पूरा हो चुका है।",
        "complete": "मुकम्मल हो गया, अल्हम्दुलिल्लाह। आप अब भी जोड़ सकते हैं।",
        "add": "आपने जो पढ़ा, जोड़ें", "name": "आपका नाम", "count": "कितनी बार",
        "send": "मेरी गिनती जोड़ें", "seen": "जिसके पास यह लिंक है, वह आपका नाम और गिनती देख सकता है।",
        "done": "{n} जोड़ दिए गए। अल्लाह क़बूल फ़रमाए।",
        "again": "जब भी पढ़ें, और जोड़ सकते हैं।",
        "app_only": "इस ख़त्म की गिनती ऐप में जोड़ी जाती है।",
        "who": "किसने पढ़ा", "open_app": "ऐप में खोलें", "get_app": "Google Play से ऐप लें",
        "bad_name": "कृपया अपना नाम लिखें।", "bad_count": "कृपया 1 से {n} तक गिनती लिखें।",
        "rate_limited": "अभी बहुत सारी गिनती जोड़ी गई है। एक घंटे बाद फिर कोशिश करें।",
        "bad_form": "कृपया एक बार फिर भेजें।",
        "khatm_not_found": "यह लिंक अब काम नहीं करता।", "khatm_deleted": "यह ख़त्म हटा दिया गया है।",
        "khatm_hidden": "यह पेज अभी उपलब्ध नहीं है।",
        "member": "एक सदस्य", "code": "ऐप में: ग्रुप, फिर कोड से जुड़ें",
        "invite_gone": "यह लिंक अब काम नहीं करता।", "group_deleted": "यह ग्रुप हटा दिया गया है।",
        "members": "{n} सदस्य", "member_1": "1 सदस्य", "week": "इस हफ़्ते {n} पढ़े गए",
        "join": "आपको इस ग्रुप में बुलाया गया है",
    },
    "ur": {
        "by": "{name} کا مشترکہ ختم", "of": "{n} میں سے", "people": "{n} لوگ", "person": "1 فرد",
        "ends": "آخری دن {day}۔", "last_day": "آج آخری دن ہے۔", "over": "یہ ختم مکمل ہو چکا ہے۔",
        "complete": "مکمل ہو گیا، الحمد للہ۔ آپ اب بھی شامل کر سکتے ہیں۔",
        "add": "جو آپ نے پڑھا، شامل کریں", "name": "آپ کا نام", "count": "کتنی بار",
        "send": "میری گنتی شامل کریں", "seen": "جس کے پاس یہ لنک ہے، وہ آپ کا نام اور گنتی دیکھ سکتا ہے۔",
        "done": "{n} شامل ہو گئے۔ اللہ قبول فرمائے۔",
        "again": "جب بھی پڑھیں، مزید شامل کر سکتے ہیں۔",
        "app_only": "اس ختم کی گنتی ایپ میں شامل کی جاتی ہے۔",
        "who": "کس نے پڑھا", "open_app": "ایپ میں کھولیں", "get_app": "Google Play سے ایپ لیں",
        "bad_name": "براہ کرم اپنا نام لکھیں۔", "bad_count": "براہ کرم 1 سے {n} تک گنتی لکھیں۔",
        "rate_limited": "ابھی بہت سی گنتی شامل کی گئی ہے۔ ایک گھنٹے بعد دوبارہ کوشش کریں۔",
        "bad_form": "براہ کرم ایک بار پھر بھیجیں۔",
        "khatm_not_found": "یہ لنک اب کام نہیں کرتا۔", "khatm_deleted": "یہ ختم حذف کر دیا گیا ہے۔",
        "khatm_hidden": "یہ صفحہ ابھی دستیاب نہیں ہے۔",
        "member": "ایک رکن", "code": "ایپ میں: گروپ، پھر کوڈ سے شامل ہوں",
        "invite_gone": "یہ لنک اب کام نہیں کرتا۔", "group_deleted": "یہ گروپ حذف کر دیا گیا ہے۔",
        "members": "{n} ارکان", "member_1": "1 رکن", "week": "اس ہفتے {n} پڑھے گئے",
        "join": "آپ کو اس گروپ میں بلایا گیا ہے",
    },
}

_MONTHS = {
    "en": "January February March April May June July August September October November December".split(),
    "hi": "जनवरी फ़रवरी मार्च अप्रैल मई जून जुलाई अगस्त सितंबर अक्टूबर नवंबर दिसंबर".split(),
    "ur": "جنوری فروری مارچ اپریل مئی جون جولائی اگست ستمبر اکتوبر نومبر دسمبر".split(),
}
_DAYS = {
    "en": "Monday Tuesday Wednesday Thursday Friday Saturday Sunday".split(),
    "hi": "सोमवार मंगलवार बुधवार गुरुवार शुक्रवार शनिवार रविवार".split(),
    "ur": "پیر منگل بدھ جمعرات جمعہ ہفتہ اتوار".split(),
}

_CSS = """
*{box-sizing:border-box}
body{margin:0;background:#fff;color:#0b0f0e;font:17px/1.45 system-ui,-apple-system,"Segoe UI",Roboto,sans-serif}
main{max-width:480px;margin:0 auto}
.top{background:#0f5e55;color:#fff;padding:14px 20px 22px;border-radius:0 0 28px 28px}
.langs{display:flex;gap:18px;font-size:15px;margin-bottom:12px}
.langs a{color:#cfe5e1;text-decoration:none;padding:8px 0}.langs a[aria-current]{color:#fff;font-weight:700}
.dim{color:#cfe5e1}
h1{font-size:29px;line-height:1.2;margin:2px 0 4px;overflow-wrap:anywhere;unicode-bidi:plaintext}
.num{font-size:44px;font-weight:800;line-height:1.1;margin-top:14px}
.num span{font-size:17px;font-weight:500;color:#cfe5e1}
.bar{height:12px;border-radius:6px;background:#3f7e77;margin:12px 0 10px;overflow:hidden}
.bar i{display:block;height:100%;background:#f4be4e;border-radius:6px}
.in{padding:20px 16px 32px}
h2{font-size:22px;margin:0 0 14px}
label{display:block;font-weight:700;margin:14px 0 6px}
input[type=text]{width:100%;font-family:inherit;font-size:20px;font-weight:600;padding:15px 16px;border:1.5px solid #6d7a78;border-radius:16px;background:#fff;color:#0b0f0e}
button,.btn{display:block;width:100%;margin-top:18px;padding:17px;border:0;border-radius:20px;background:#0f5e55;color:#fff;font-family:inherit;font-size:18px;font-weight:700;text-align:center;text-decoration:none;cursor:pointer}
.soft{background:#e7f1ef;color:#0b4a43}
.note{color:#4a5654;font-size:15px;margin:12px 2px 0}
.ok,.bad{border-radius:18px;padding:14px 16px;margin:0 0 18px;font-weight:700}
.ok{background:#e7f1ef;color:#0b4a43}.bad{background:#fde7e1;color:#8a2210}
.ok small{display:block;font-size:15px;font-weight:500}
.who{list-style:none;margin:28px 0 0;padding:0}
.who li{display:flex;gap:16px;justify-content:space-between;padding:14px 2px;border-bottom:1px solid #e3e9e8}
.who b{white-space:nowrap}.who span{overflow-wrap:anywhere;unicode-bidi:plaintext}
.code{font:800 32px/1 ui-monospace,Menlo,monospace;letter-spacing:6px;text-align:center;margin:8px 0;direction:ltr}
.sec{font-size:19px;margin:28px 0 4px}.sec+p{margin:0}.in p a{color:#0f5e55;overflow-wrap:anywhere}
.rules{list-style:none;margin:0;padding:0}.rules li{padding:14px 2px;border-bottom:1px solid #e3e9e8}
.trap{position:absolute;width:1px;height:1px;overflow:hidden;clip-path:inset(50%);opacity:0}
[dir=rtl] h1,[dir=rtl] .words{text-align:right}
:focus-visible{outline:3px solid #f4be4e;outline-offset:2px}
@media (prefers-color-scheme:dark){
 body{background:#000;color:#fff}input[type=text]{background:#111;color:#fff;border-color:#7d8a88}
 .note{color:#b6c2c0}.who li,.rules li{border-color:#262e2d}.in p a{color:#8fd0c5}.soft,.ok{background:#12302c;color:#cfe5e1}.bad{background:#3a1710;color:#ffcabd}
}
"""


def esc(v) -> str:
    return html.escape(str(v), quote=True)


def pick_lang(asked: str | None, accept: str | None) -> str:
    """?lang= first, then the phone's own languages, then English."""
    if asked in LANGS:
        return asked
    for part in (accept or "")[:200].split(","):
        code = part.split(";")[0].strip().lower()[:2]
        if code in LANGS:
            return code
    return "en"


def grouped(n: int) -> str:
    """12,34,567 — the way the app writes numbers."""
    s = str(n)
    head, tail = s[:-3], s[-3:]
    parts = []
    while head:
        parts.insert(0, head[-2:])
        head = head[:-2]
    return ",".join([*parts, tail])


def _day(d: date, lang: str) -> str:
    sep = ", " if lang != "ur" else "، "
    return f"{_DAYS[lang][d.weekday()]}{sep}{d.day} {_MONTHS[lang][d.month - 1]}"


def new_token() -> str:
    return secrets.token_urlsafe(18)


def _shell(lang: str, path: str, title: str, preview: str, top: str, body: str, *,
           langs: bool = True) -> str:
    links = "" if not langs else "".join(
        f'<a href="{esc(path)}?lang={c}" lang="{c}"{" aria-current=true" if c == lang else ""}>{_NAMES[c]}</a>'
        for c in LANGS)
    return f"""<!doctype html>
<html lang="{lang}" dir="{'rtl' if lang == 'ur' else 'ltr'}"><head><meta charset="utf-8">
<meta name="viewport" content="width=device-width,initial-scale=1">
<meta name="theme-color" content="#0f5e55">
<title>{esc(title)} · Kasrat-e-Darood</title>
<meta property="og:title" content="{esc(title)}">
<meta property="og:description" content="{esc(preview)}">
<meta property="og:site_name" content="Kasrat-e-Darood">
<style>{_CSS}</style></head>
<body><main><div class="top"><nav class="langs">{links}</nav>{top}</div>
<div class="in">{body}</div></main></body></html>"""


def _app_button(t: dict, link: str, agent: str, *, soft: bool) -> str:
    """Android: opens the app, or Google Play when it isn't installed. The app
    isn't on other phones, so there the store is only a link to look at."""
    cls = "btn soft" if soft else "btn"
    if "Android" in agent:
        host_path = link.split("://", 1)[-1]
        intent = (f"intent://{host_path}#Intent;scheme=https;package={settings.ANDROID_PACKAGE};"
                  f"S.browser_fallback_url={settings.PLAY_STORE_URL};end")
        return f'<a class="{cls}" href="{esc(intent)}">{t["open_app"]}</a>'
    return f'<a class="{cls}" href="{esc(settings.PLAY_STORE_URL)}">{t["get_app"]}</a>'


# ── /k/{code} ───────────────────────────────────────────────────────────────

def khatm_page(k: KhatmDetail, lang: str, agent: str, *, done: int | None = None,
               error: str | None = None, name: str = "", count: str = "", today: date) -> str:
    t = _TEXT[lang]
    people = t["person"] if k.people == 1 else t["people"].format(n=grouped(k.people))
    if k.state != "open":
        when = t["over"]
    elif k.ends_on == today:
        when = t["last_day"]
    else:
        when = t["ends"].format(day=_day(k.ends_on, lang))
    recitation = {"ur": k.urdu_name, "hi": k.hindi_name}.get(lang) or k.recitation_name
    width = min(100, max(1 if k.total else 0, k.total * 100 // k.target))
    top = f"""
<div class="dim">{esc(t["by"].format(name=k.owner_name))}</div>
<h1>{esc(k.title)}</h1>
<div class="dim">{esc(recitation)}</div>
<div class="num">{grouped(k.total)} <span>{t["of"].format(n=grouped(k.target))}</span></div>
<div class="bar"><i style="width:{width}%"></i></div>
<div>{people}. {when}</div>"""
    body = ""
    if done:
        body += (f'<p class="ok" role="status">{t["done"].format(n=grouped(done))}'
                 f'<small>{t["again"]}</small></p>')
    if k.note:
        body += f'<p class="words" style="margin-top:0;unicode-bidi:plaintext">{esc(k.note)}</p>'
    if k.state == "open" and k.completed_at is not None and not done:
        body += f'<p class="ok">{t["complete"]}</p>'
    if k.state == "open" and k.guests:
        if error:
            body += f'<p class="bad" role="alert">{t[error].format(n=grouped(settings.SUBMISSION_MAX_COUNT))}</p>'
        body += f"""<h2>{t["add"]}</h2>
<form method="post" action="/k/{esc(k.code)}?lang={lang}">
<label for="name">{t["name"]}</label>
<input type="text" id="name" name="name" maxlength="40" autocomplete="name" required value="{esc(name)}">
<label for="count">{t["count"]}</label>
<input type="text" id="count" name="count" inputmode="numeric" maxlength="9" autocomplete="off" required value="{esc(count)}">
<div class="trap" aria-hidden="true"><input type="text" name="website" tabindex="-1" autocomplete="off"></div>
<input type="hidden" name="token" value="{new_token()}">
<button type="submit">{t["send"]}</button></form>
<p class="note">{t["seen"]}</p>"""
    elif k.state == "open":
        body += f'<p>{t["app_only"]}</p>'
    if k.who:
        rows = "".join(
            f'<li><span>{esc(t["member"] if p.name == "A member" else p.name)}</span><b>{grouped(p.total)}</b></li>'
            for p in k.who)
        body += f'<h2 style="margin:32px 0 -18px">{t["who"]}</h2><ul class="who">{rows}</ul>'
    body += _app_button(t, k.link, agent, soft=k.state == "open" and k.guests)
    preview = f'{grouped(k.total)} {t["of"].format(n=grouped(k.target))} · {recitation}'
    return _shell(lang, f"/k/{k.code}", k.title, preview, top, body)


def message_page(key: str, lang: str, agent: str, path: str) -> str:
    """Something that isn't there (any more)."""
    t = _TEXT[lang]
    return _shell(lang, path, "Kasrat-e-Darood", t[key], f"<h1>{t[key]}</h1>",
                  f'<a class="btn" href="{esc(settings.PLAY_STORE_URL)}">{t["get_app"]}</a>')


# ── /j/{code} ───────────────────────────────────────────────────────────────

def invite_page(code: str, link: str, name: str, members: int, week_total: int, lang: str, agent: str) -> str:
    t = _TEXT[lang]
    count = t["member_1"] if members == 1 else t["members"].format(n=grouped(members))
    line = f'{count} · {t["week"].format(n=grouped(week_total))}'
    top = f'<div class="dim">{t["join"]}</div><h1>{esc(name)}</h1><div class="dim">{line}</div>'
    body = (f'{_app_button(t, link, agent, soft=False)}'
            f'<p class="note" style="text-align:center;margin-top:28px">{t["code"]}</p>'
            f'<div class="code">{esc(code)}</div>')
    if "Android" in agent:
        body += f'<a class="btn soft" href="{esc(settings.PLAY_STORE_URL)}">{t["get_app"]}</a>'
    return _shell(lang, f"/j/{code}", name, line, top, body)

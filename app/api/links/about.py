"""The app's rules (terms of use), the privacy policy and how to delete an
account: /rules, /privacy and /delete-account. Google Play and the app link to
them. The rules are the same as in the app (values*/strings_p4.xml): change
both together, and raise RULES_VERSION in the app's data/Rules.java so that
everyone is asked again.

The privacy policy must say what the app and this server really do. Change it
with the code.
"""
from __future__ import annotations

from app.api.links.pages import _shell, esc
from app.config.settings import settings

UPDATED = {"en": "31 December 2026", "hi": "31 दिसंबर 2026", "ur": "31 دسمبر 2026"}

_RULES = {
    "en": ("Our rules", "Last changed: {day}",
           "Other people see your name, your groups and your khatms. By using Kasrat-e-Darood you agree to these rules.",
           [("Be kind", "No rude words, fights or insults in names and messages."),
            ("Be true", "Add only the darood you recited. Do not pretend to be someone else."),
            ("Keep it about darood", "No adverts, selling or asking for money."),
            ("Keep everyone safe", "Nothing sexual or violent, no hate, and nothing that harms a child. "
                                   "We report child abuse to the authorities.")],
           [("When someone breaks a rule",
             "In the app you can report a group, a khatm or a person, and you can choose not to see them again. "
             "We look at every report. We can remove a name, a group or a khatm, and close an account."),
            ("What is yours", "What you write stays yours. You let us show it in the app to the people it is meant for."),
            ("The app itself",
             "The app is free and comes as it is. Prayer times, the Qibla and Islamic dates are worked out by a "
             "computer: if your masjid says something else, follow your masjid."),
            ("Questions", "Write to {mail}.")]),
    "hi": ("हमारे नियम", "आख़िरी बदलाव: {day}",
           "दूसरे लोग आपका नाम, आपके ग्रुप और आपके ख़त्म देखते हैं। कसरत-ए-दरूद इस्तेमाल करके आप ये नियम मानते हैं।",
           [("अच्छा बर्ताव करें", "नाम और संदेशों में बुरे शब्द, झगड़ा या बेइज़्ज़ती नहीं।"),
            ("सच्चे रहें", "सिर्फ़ वही दरूद जोड़ें जो आपने पढ़ा है। किसी और के नाम से न आएँ।"),
            ("बात दरूद की रखें", "विज्ञापन, बेचना या पैसे माँगना नहीं।"),
            ("सबको महफ़ूज़ रखें", "कुछ भी अश्लील, हिंसक या नफ़रत वाला नहीं, और ऐसा कुछ नहीं जिससे बच्चे को नुक़सान हो। "
                               "बच्चों के शोषण की ख़बर हम अधिकारियों को देते हैं।")],
           [("जब कोई नियम तोड़े",
             "ऐप में आप किसी ग्रुप, ख़त्म या व्यक्ति की शिकायत कर सकते हैं, और उसे दोबारा न देखना चुन सकते हैं। "
             "हम हर शिकायत देखते हैं। हम नाम, ग्रुप या ख़त्म हटा सकते हैं और अकाउंट बंद कर सकते हैं।"),
            ("जो आपका है", "आप जो लिखते हैं वह आपका ही रहता है। आप हमें इजाज़त देते हैं कि ऐप में वह उन लोगों को दिखे जिनके लिए है।"),
            ("ऐप के बारे में",
             "ऐप मुफ़्त है और जैसा है वैसा मिलता है। नमाज़ के वक़्त, क़िबला और इस्लामी तारीख़ें कंप्यूटर से निकाली जाती हैं: "
             "अगर आपकी मस्जिद कुछ और कहे, तो मस्जिद की मानें।"),
            ("सवाल", "{mail} पर लिखें।")]),
    "ur": ("ہمارے اصول", "آخری تبدیلی: {day}",
           "دوسرے لوگ آپ کا نام، آپ کے گروپ اور آپ کے ختم دیکھتے ہیں۔ کثرتِ درود استعمال کر کے آپ یہ اصول مانتے ہیں۔",
           [("اچھا برتاؤ کریں", "ناموں اور پیغاموں میں برے الفاظ، جھگڑا یا بے عزتی نہیں۔"),
            ("سچے رہیں", "صرف وہی درود شامل کریں جو آپ نے پڑھا ہے۔ کسی اور کے نام سے نہ آئیں۔"),
            ("بات درود کی رکھیں", "اشتہار، فروخت یا پیسے مانگنا نہیں۔"),
            ("سب کو محفوظ رکھیں", "کچھ بھی فحش، پرتشدد یا نفرت والا نہیں، اور ایسا کچھ نہیں جس سے بچے کو نقصان ہو۔ "
                                "بچوں کے استحصال کی خبر ہم حکام کو دیتے ہیں۔")],
           [("جب کوئی اصول توڑے",
             "ایپ میں آپ کسی گروپ، ختم یا شخص کی شکایت کر سکتے ہیں، اور اسے دوبارہ نہ دیکھنا چن سکتے ہیں۔ "
             "ہم ہر شکایت دیکھتے ہیں۔ ہم نام، گروپ یا ختم ہٹا سکتے ہیں اور اکاؤنٹ بند کر سکتے ہیں۔"),
            ("جو آپ کا ہے", "آپ جو لکھتے ہیں وہ آپ ہی کا رہتا ہے۔ آپ ہمیں اجازت دیتے ہیں کہ ایپ میں وہ ان لوگوں کو دکھے جن کے لیے ہے۔"),
            ("ایپ کے بارے میں",
             "ایپ مفت ہے اور جیسی ہے ویسی ملتی ہے۔ نماز کے اوقات، قبلہ اور اسلامی تاریخیں کمپیوٹر سے نکالی جاتی ہیں: "
             "اگر آپ کی مسجد کچھ اور کہے، تو مسجد کی مانیں۔"),
            ("سوال", "{mail} پر لکھیں۔")]),
}

_DELETE = {
    "en": ("Delete your account", "Kasrat-e-Darood",
           [("In the app", "1. Tap Me, then All settings.\n2. At the bottom, tap Delete my account.\n"
                           "3. We email you a code. Write it in the app, and the account is deleted at once."),
            ("Without the app", "Write to {mail} from the email address of your account and ask us to delete it. "
                                "We do it within 7 days."),
            ("What is deleted", "Your name, email, password, date of birth, gender, phone number, picture, settings, reminders, your place in groups, your khatms "
                                "with every name in them, and what links your phone to us."),
            ("What stays", "The number of darood you recited stays in the total of everyone and of your groups, without "
                           "your name. Our backups still hold your data for up to 14 days.")]),
    "hi": ("अपना अकाउंट हटाएँ", "कसरत-ए-दरूद",
           [("ऐप में", "1. मैं पर दबाएँ, फिर सारी सेटिंग्स।\n2. सबसे नीचे मेरा अकाउंट हटाएँ पर दबाएँ।\n"
                      "3. हम आपको ईमेल से कोड भेजते हैं। उसे ऐप में लिखें, अकाउंट तुरंत हट जाता है।"),
            ("ऐप के बिना", "अपने अकाउंट के ईमेल से {mail} पर लिखें और हटाने को कहें। हम 7 दिन के अंदर हटा देते हैं।"),
            ("क्या हटता है", "आपका नाम, ईमेल, पासवर्ड, जन्म की तारीख़, जेंडर, फ़ोन नंबर, तस्वीर, सेटिंग्स, रिमाइंडर, ग्रुप में आपकी जगह, आपके ख़त्म और उनके सारे नाम, "
                            "और वह सब जो आपके फ़ोन को हमसे जोड़ता है।"),
            ("क्या रहता है", "आपने जितने दरूद पढ़े, वह गिनती सबके और आपके ग्रुप के कुल में बिना नाम के रहती है। "
                            "हमारे बैकअप में आपका डेटा 14 दिन तक रहता है।")]),
    "ur": ("اپنا اکاؤنٹ حذف کریں", "کثرتِ درود",
           [("ایپ میں", "1. میں پر دبائیں، پھر تمام سیٹنگز۔\n2. سب سے نیچے میرا اکاؤنٹ حذف کریں پر دبائیں۔\n"
                       "3. ہم آپ کو ای میل سے کوڈ بھیجتے ہیں۔ اسے ایپ میں لکھیں، اکاؤنٹ فوراً حذف ہو جاتا ہے۔"),
            ("ایپ کے بغیر", "اپنے اکاؤنٹ کے ای میل سے {mail} پر لکھیں اور حذف کرنے کو کہیں۔ ہم 7 دن کے اندر حذف کر دیتے ہیں۔"),
            ("کیا حذف ہوتا ہے", "آپ کا نام، ای میل، پاس ورڈ، تاریخِ پیدائش، جنس، فون نمبر، تصویر، سیٹنگز، یاد دہانیاں، گروپ میں آپ کی جگہ، آپ کے ختم اور ان کے سارے نام، "
                               "اور وہ سب جو آپ کے فون کو ہم سے جوڑتا ہے۔"),
            ("کیا رہتا ہے", "آپ نے جتنے درود پڑھے، وہ گنتی سب کے اور آپ کے گروپ کے کل میں بغیر نام کے رہتی ہے۔ "
                           "ہمارے بیک اپ میں آپ کا ڈیٹا 14 دن تک رہتا ہے۔")]),
}

# In English only, so there is one text that counts.
_PRIVACY = [
    ("Who we are", "Kasrat-e-Darood is made by Mohammad Ramiz. For anything about your data, write to {mail}."),
    ("Without an account", "You can use the app without signing in. Then your counts stay on your phone and we do not get them. "
                           "They come to us only if you sign in later and choose to add them."),
    ("What we keep", "Your name and email address. If you sign in with Google, also the picture of your Google account. "
                     "If you use a password, only a scrambled form of it that nobody can read.\n"
                     "Your date of birth, gender (you can choose not to say) and, only if you write it, your phone number.\n"
                     "What you do in the app: the darood you count and when, your groups, khatms, picture and settings, "
                     "and what you send us in a report.\n"
                     "A code from Google that lets us send notifications to your phone.\n"
                     "How the app is doing: when it stops working, how fast it is, which pages are opened, that something was done "
                     "(for example that a count was saved, not which darood or how many), and the kind of phone, its Android version, "
                     "the language and the country or city Google works out from the internet address. This goes to Google Firebase "
                     "without your name, your email or your account.\n"
                     "When you use the app, our server notes your internet address and which page was asked for, to keep "
                     "the service safe and find faults."),
    ("Why we ask about you", "Your date of birth: to check that you are 13 or older. Your gender: to start your picture with a cap or a scarf. "
                             "Your phone number: to reach you about your account. Nobody else in the app sees these three, and you can "
                             "change them in Settings, under My details."),
    ("Your location", "It is used for prayer times and the Qibla, and only if you allow it. You can choose a city by hand instead. "
                      "Your location stays on your phone. Only a rounded position (about 1 km) goes to the prayer-time service "
                      "AlAdhan (aladhan.com), without your name. It is not sent to our server."),
    ("Who can see it", "People in your groups see your name, picture and counts. Everyone who uses the app can see them on "
                       "everyone's board. To show \"A member\" there instead, turn off \"Show my name to everyone\" in Settings.\n"
                       "Everyone who has the link of a shared khatm can see the names and counts in it, also without the app. "
                       "This is also true for a name you write on a khatm's web page. The person who started the khatm can remove it."),
    ("Who helps us", "Google: signing in with Google, notifications (Firebase Cloud Messaging), sending our emails (Gmail), "
                     "reports about crashes, use and speed (Firebase Crashlytics, Google Analytics, Firebase Performance), and Google Play, "
                     "which confirms when you sign in that the app is the real one. "
                     "AlAdhan: prayer times. We do not sell your data.{adverts}"),
    ("How long", "As long as you have an account. When you delete it, your name and everything that points to you is removed at "
                 "once, and from our backups after 14 days. See /delete-account on this site."),
    ("How it is kept safe", "Everything between the app and our server is encrypted. On your phone, your session is kept in encrypted form."),
    ("Your choices", "In the app you can see your data, change your name, picture and details, stop notifications and delete your account. "
                     "To stop the reports about crashes, use and speed, turn off \"Help make the app better\" in Settings, More settings. "
                     "To get a copy of your data or correct something else, write to us."),
    ("Children", "The app is not made for children under 13. If the date of birth of a new account shows a younger child, we do not keep that date, "
                 "and the account is deleted at once when they confirm it. If a child gave us data in another way, write to us and we delete it."),
    ("Changes", "When this page changes, the date at the top changes too. We tell you in the app about big changes."),
]


# On the page only while there are any (ADS_ENABLED).
_ADVERTS = ("Adverts", "There may be a few adverts from Google AdMob, at the end of some pages. They are not chosen by who you are or what "
                "you do in this app or in others, and the app does not read your phone's advertising ID. To show one, Google gets your "
                "internet address, the kind of phone, its language and which adverts were shown or touched. Where the law asks for it, you are asked first.\n"
                "We do not accept adverts for dating, betting, trading or anything indecent. If you touch \"Don't show this ad\", we get "
                "the words of that advert. Accounts of people under 18 see none.")
_NO_ADVERTS = " There are no adverts, and nobody follows what you do in the app to show you adverts elsewhere."


def _words(text: str) -> str:
    mail = esc(settings.CONTACT_EMAIL)
    out = esc(text).replace("{mail}", f'<a href="mailto:{mail}" dir="ltr">{mail}</a>')
    return out.replace("\n", "<br>")


def _parts(parts: list[tuple[str, str]]) -> str:
    return "".join(f'<h2 class="sec">{esc(h)}</h2><p class="words">{_words(p)}</p>' for h, p in parts)


def rules_page(lang: str) -> str:
    title, changed, intro, rules, more = _RULES[lang]
    top = f'<h1>{title}</h1><div class="dim">{changed.format(day=UPDATED[lang])}</div>'
    items = "".join(f"<li><div><b>{esc(a)}</b><br>{esc(b)}</div></li>" for a, b in rules)
    return _shell(lang, "/rules", title, intro, top,
                  f'<p class="words">{esc(intro)}</p><ol class="rules">{items}</ol>{_parts(more)}')


def delete_page(lang: str) -> str:
    title, name, parts = _DELETE[lang]
    return _shell(lang, "/delete-account", title, name, f'<h1>{title}</h1><div class="dim">{name}</div>', _parts(parts))


def _privacy() -> list[tuple[str, str]]:
    ads = settings.ADS_ENABLED
    parts = [(h, p.replace("{adverts}", "" if ads else _NO_ADVERTS)) for h, p in _PRIVACY]
    if ads:
        parts.insert([h for h, _ in parts].index("Who helps us") + 1, _ADVERTS)
    return parts


def privacy_page() -> str:
    top = f'<h1>Privacy policy</h1><div class="dim">Last changed: {UPDATED["en"]}</div>'
    return _shell("en", "/privacy", "Privacy policy", "What Kasrat-e-Darood keeps about you, and why.", top,
                  _parts(_privacy()), langs=False)

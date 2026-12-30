# Data safety form, for 3.2

What the app and server send, in the words of Google's form. Read it through before you submit: the form is
your statement, and it has to match https://api.darood.mohammadramiz.in/privacy.

**Does the app collect or share user data?** Yes. **Encrypted in transit?** Yes.
**Can people ask for deletion?** Yes: https://api.darood.mohammadramiz.in/delete-account

| Data type | Why | Optional? |
|---|---|---|
| Name | App functionality, account | Yes, the app works without an account |
| Email address | App functionality, account | Yes, the same |
| User IDs | App functionality, account | Yes, the same |
| Phone number | Account | Yes |
| Other info (date of birth, gender) | App functionality, account | Yes, only with an account |
| Approximate location | App functionality (prayer times; goes to AlAdhan, rounded to about 1 km) | Yes, or choose a city |
| App interactions | Analytics | Yes, switch in Settings |
| Other user-generated content (counts, groups, khatms, notes) | App functionality | Yes |
| Crash logs, Diagnostics | Analytics | Yes, switch in Settings |
| Device or other IDs (notification token, Firebase app-instance ID) | App functionality, analytics | No |

**Shared with others:** approximate location (AlAdhan). Google (Firebase, sign-in, email) works for you as a
service provider, which Google's form doesn't count as sharing. Names and counts that people see of each other
in groups and boards are shown because people choose to join them.

**Ads:** "No, my app does not contain ads." **Advertising ID:** "No."

**Target age:** 13 and older (the app deletes an account that says it is younger).

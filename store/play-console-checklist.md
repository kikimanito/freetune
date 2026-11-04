# FreeTune — Google Play publishing checklist

What's already done locally (in this repo):
- ✅ `app/build/outputs/bundle/release/app-release.aab` — signed release App Bundle
- ✅ Upload key `freetune-upload.keystore` + `keystore.properties` (both git-ignored) — ⚠️ back both up to a second location today; losing them means losing the ability to update the app
- ✅ `store/play-icon-512.png` (512×512)
- ✅ `store/feature-graphic.png` (1024×500)
- ✅ `store/phone-screenshots/` (2 shots, 1080×2400)
- ✅ `store/listing-copy.md` (title / short / full description, all within limits)
- ✅ `store/privacy-policy.html` (content final — needs hosting per step 3)

---

## 0. Understand the release tracks (your "I have no testers" concern)

| Track | Who can join | Review needed? | Notes |
|---|---|---|---|
| Internal | Up to 100 people added by email (you count) | No — live in minutes | Sanity-check that the build installs and works |
| Closed | Anyone who clicks your tester link | First upload reviewed | **Required before production** for new personal accounts: ≥12 testers opted in and installed, continuously, for 14 days |
| Production | Everyone | Full review | Unlocked after the closed-test requirement |

"Testers" are ordinary people with a Google account: they click a link, install the app from Play, and keep it there. Family, friends, bandmates and colleagues all count. Nobody writes reports — Google just wants real installs. The 14-day clock starts when the 12th tester has opted in (and installed), and it resets/pauses if the count drops below 12, so recruit 12–15 people *before* starting so you have slack.

(Paid tester-farm services exist online; they're a grey area with Google's review form, which asks what feedback you got. Real acquaintances are free and safer.)

## 1. Create the developer account (~30 min, $25 once)

1. Sign in at https://play.google.com/console with the Google account you want as the *permanent publisher identity* (it's hard to change later).
2. Accept the agreements → choose **Personal** developer account (an Organisation account needs a D-U-N-S number).
3. Verify with your phone number and your own payment card ($25 registration fee).
4. Complete the **ID verification** (passport or national ID upload). Approval is usually within about 48 hours.

## 2. Create the app

1. Play Console → **Create app**
2. App name: `FreeTune: Guitar & Bass Tuner` · Default language: `English (United States)`
3. Type: **App** · Free or paid: **Free** ⚠️ once free, an app can never become paid
4. Declarations: tick that it's a real app (no ad SDKs, no gambling/finance/health specialities)

## 3. Host the privacy policy on Google Sites (10 min)

Play requires a public URL because the app requests a sensitive permission (microphone). GitHub Pages was tried and rejected (public repo + developer email exposure concerns) — use Google Sites instead, under the **same Google account as the Play Console developer account**:

1. Open https://sites.google.com/new → blank template.
2. Rename the site "FreeTune Privacy Policy" (top-left).
3. Page title `FreeTune — Privacy Policy`, smaller line "Last updated: 2 November 2026".
4. **Insert → Text box** → paste the policy body from `store/privacy-policy.html` (bold the section headings; bullets render as lists; contact line: plain-text `vegachronos@gmail.com`).
5. **Publish** → web-address slug (e.g. `freetune-privacy`) → final URL: `https://sites.google.com/view/freetune-privacy`
6. Verify in an incognito window — must open fully without a sign-in prompt.
7. ⚠️ Once live, never rename or delete the site (the Play form URL must stay valid forever); editing content is fine, same URL.

## 4. Store listing assets

1. Grow → **Main store listing**: paste title, short description and full description from `store/listing-copy.md`
2. Upload the icon, the feature graphic and the 2 phone screenshots (paths in that file)
3. Set App category → **Music & Audio**; contact email: `vegachronos@gmail.com` (same as the privacy policy)

## 5. App content — policy questionnaires

| Form | Your answers |
|---|---|
| **Ads** | "Does your app contain ads?" → **No** |
| **Content rating** | Answer the IARC questionnaire (all "no" for FreeTune — no violence, gambling, purchases, UGC…) → rating comes out as **Everyone** |
| **Data safety** | "Does your app collect or share any of the required user data types?" → **No**, with justification: *"The microphone signal is processed in memory on the device only, never stored and never sent off the device. The app makes no network requests and contains no third-party SDKs."* |
| **Privacy policy** | URL from step 3 |
| **Target audience** | Age groups **18 and over only** (a tuner is a 13+/adults utility; selecting under-13 groups triggers a Families-policy review) |
| **Government / health / financial** | All **No** |
| **EU trader status (DSA)** | If you publish as an individual without monetising, declare you are **not a trader**; read the prompt after the first release review — you confirm per release |
| **App availability / countries** | Leave the default: all countries |

## 6. First build: Internal testing (do this today)

1. Release → **Testing → Internal testing** → create the track, add testers by email (your own Google accounts are allowed)
2. Create a new release → upload `app/build/outputs/bundle/release/app-release.aab`
3. Release name `1.0` → **Save → Review release → Start rollout to Internal testing** (no review; live in minutes)
4. Play enrolls the app in **Play App Signing** on the first upload — Google generates and keeps the real release key; your `freetune-upload.keystore` is then only your *upload key* used to sign future bundles
5. Open the test link on a real phone → install → allow mic → strum each string and check the needle, note name and level meter respond correctly

## 7. Closed testing — start your 14-day clock

1. Release → **Testing → Closed testing** → create a track (e.g. `closed`)
2. Upload the same release bundle, add release notes "Initial closed release of FreeTune"
3. Publish once (first upload needs a short review), copy the **tester link**
4. Send it to your groups; each person opts in and installs from Play
5. Keep **≥12 testers** opted in with the app installed for **14 consecutive days** (the app icon can be on the home screen; keeping it installed is what matters)
6. After the 14 days: apply for **production access** via the promotion form you'll see on the track page; approval is usually 1–3 days

## 8. Production release

1. Release → **Production** → create release
2. Upload the unchanged `app-release.aab`, notes e.g. "Initial release"
3. Countries: default (all) — keep
4. **Start rollout** → store review (typically a few hours to a few days) → live 🎸

## Updates later

1. Bump `semanticVersion` in `app/build.gradle` (e.g. `1.0.0` → `1.0.1`); `versionCode` is derived from it automatically (`MAJOR*1000000 + MINOR*1000 + PATCH`), so no manual bump needed
2. `./gradlew bundleRelease` → upload the new bundle (signed automatically via `keystore.properties`)
3. Text/screenshot-only listing changes don't need a new build; they update after a short review

## Watch-outs (common first-time rejections)

- Listing promises don't match the app's real behaviour — FreeTune's copy is factual, keep it that way
- Data-safety answers contradicting requested permissions — we answered honestly: no collection, on-device only
- Missing/looping privacy policy — host it at a stable URL before submitting
- Screenshot claims (frames from other apps, fake UI) — ours are real emulator captures

# Google Play Console Automated Sync Guide

Use [play_store_sync.py](play_store_sync.py) to push **all 18 localized store listings, 306+ graphics (Feature Graphic, 8 Phone, 8 Ten-Inch Tablet, 8 Seven-Inch Tablet), the 512×512 app icon, localized YouTube promo video URLs, and signed `.aab` release bundles + 18-language release notes** to Google Play Console in one command — no more clicking through 18 languages manually.

---

## Part 1 — One-time setup (~5 minutes)

Google Play uses a **Google Cloud Service Account** (a local JSON key file, gitignored) to authorize API uploads.

### 1. Enable the Google Play Android Developer API
1. Open [Google Cloud Console](https://console.cloud.google.com/) and select (or create) a project (for example, `yes-no-randomizer-play`).
2. Go to **APIs & Services → Library**, search for **Google Play Android Developer API**, and click **Enable**.

### 2. Create a Service Account & download its JSON key
1. In Google Cloud Console, go to **IAM & Admin → Service Accounts → + Create Service Account**.
2. Name it `play-console-publisher` (no Google Cloud project IAM roles are required — permissions are granted inside Play Console instead) and click **Done**.
3. Click the newly created service account → **Keys → Add key → Create new key → JSON**.
4. Save the downloaded JSON file to the repo root as:
   ```text
   D:\github\yes-no-randomizer\play-api-key.json
   ```
   *(Already listed in `.gitignore` — never commit or share this key file!)*
5. Copy the service account's email address (looks like `play-console-publisher@your-project.iam.gserviceaccount.com`).

### 3. Invite the Service Account in Google Play Console
1. Open [Google Play Console](https://play.google.com/console/) → **Users and permissions → Invite new users**.
2. Paste the service account email address.
3. Under **App permissions**, add **Random Decision Picker: Dice** (`com.sblashkov.yesnorandomizer`) and grant:
   - **View app information and download bulk reports (read-only)**
   - **Manage store presence** *(for titles, descriptions, screenshots, feature graphics, icon, and promo video URLs)*
   - **Release to production, exclude devices, and use Play App Signing** *(and **Release apps to testing tracks** if uploading `.aab` bundles)*
4. Click **Invite user → Send invite** (service accounts accept automatically — wait 1–2 minutes for permissions to propagate).

---

## Part 2 — Local Python environment (one-time)

From the repo root in PowerShell:

```powershell
python -m venv tools\.venv-play
.\tools\.venv-play\Scripts\pip.exe install -r tools\requirements.txt
```

Verify authentication (creates and immediately deletes an empty test edit — makes zero changes):

```powershell
.\tools\.venv-play\Scripts\python.exe tools\play_store_sync.py --verify-auth
```

---

## Part 3 — Uploading localized YouTube promo videos (optional)

Google Play Console accepts a separate YouTube URL per localized store listing. To avoid cluttering your channel and stay compliant with Play Store policies:

1. Upload each 16:9 (`1920×1080`) video from `store-assets/2026-09/localized/video/` to YouTube as **Unlisted** (or **Public**).
   - Keep **Allow embedding** enabled.
   - Keep **monetization / ads OFF** (Google Play requires promo videos to be ad-free).
   - Use standard `https://www.youtube.com/watch?v=...` URLs (not `/shorts/` URLs).
2. Paste each locale's URL into [video-urls.json](../store-assets/2026-09/localized/video-urls.json). Any locale left blank (`""`) keeps whatever video URL is already set in Play Console.

---

## Part 4 — Running end-to-end syncs

### Step A — Always preview with `--dry-run` first
Validates every text limit (`30 / 80 / 4000`), verifies all 306+ PNGs and icon exist, and prints the exact plan without making any API call:

```powershell
.\tools\.venv-play\Scripts\python.exe tools\play_store_sync.py --dry-run
```

### Step B — Sync all 18 store listings, 306+ images (Phone + 10" + 7" Tablet), Feature Graphics, Video URLs & App Icon
By default, changes are committed with `changesNotSentForReview=True` so they land safely in **Play Console → Publishing overview** for your final visual glance before you hit **Send changes for review**:

```powershell
.\tools\.venv-play\Scripts\python.exe tools\play_store_sync.py --listings --images --icon
```

Test a single language first if you want:
```powershell
.\tools\.venv-play\Scripts\python.exe tools\play_store_sync.py --locales en-US --listings --images --icon
```

### Step C — End-to-end release (Signed `.aab` + 18-language Release Notes + Store Assets)
Build your signed release bundle in Android Studio (**Build → Generate Signed App Bundle / APK → Android App Bundle**), then upload everything together in one atomic Play Console edit:

```powershell
# Upload signed .aab as a draft to production + 18-language release notes + all store assets:
.\tools\.venv-play\Scripts\python.exe tools\play_store_sync.py `
  --aab app\release\app-release.aab `
  --track production `
  --release-status draft `
  --listings --images --icon
```

Or publish a 20% staged rollout directly (sending for review):
```powershell
.\tools\.venv-play\Scripts\python.exe tools\play_store_sync.py `
  --aab app\release\app-release.aab `
  --track production `
  --release-status inProgress --rollout 0.2 `
  --listings --images --icon `
  --send-for-review
```

---

## What the API handles vs. Play Console UI notes

- **Automated by `play_store_sync.py`:** All 18 titles, short descriptions, full descriptions, YouTube video URLs, 18 feature graphics, 144 phone screenshots, 144 ten-inch tablet screenshots, 144 seven-inch tablet screenshots, the 512×512 app icon, `.aab` bundle upload, track assignment, staged rollout fraction, and all 18 release notes from `release-notes-3.8.xml`.
- **Not exposed by Google Play's API yet:** Screenshot alt-text fields (optional in Play Console — still available with 1-click Copy buttons in [index.html](../store-assets/2026-09/localized/index.html) if you want them).
- **Atomic safety:** If any upload or validation step fails, the script automatically deletes the open Play Console edit so your live store listing is never left half-updated.

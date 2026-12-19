"""Rename all 18 localized YouTube promo videos listed in video-urls.json.

Uses OAuth 2.0 Desktop credentials (youtube-oauth-client.json, gitignored) via
YouTube Data API v3. Renaming never changes the YouTube watch URLs.
"""
from __future__ import annotations

import argparse
import json
from pathlib import Path
import re
import sys
import urllib.parse

REPO_ROOT = Path(__file__).resolve().parent.parent
ASSETS_DIR = REPO_ROOT / "store-assets" / "play-store"
DEFAULT_VIDEO_URLS = ASSETS_DIR / "video-urls.json"
DEFAULT_I18N = ASSETS_DIR / "i18n.json"
DEFAULT_CLIENT = REPO_ROOT / "youtube-oauth-client.json"
DEFAULT_TOKEN = REPO_ROOT / "youtube-oauth-token.json"
SCOPES = ["https://www.googleapis.com/auth/youtube"]
PLAY_STORE_URL = "https://play.google.com/store/apps/details?id=com.sblashkov.yesnorandomizer"
WEBSITE_URL = "https://yesno.apps.marserlabs.com"

PREVIEW_SUFFIX = {
    "en-US": "Official Preview",
    "es-ES": "Avance oficial",
    "fr-FR": "Aperçu officiel",
    "ar": "العرض الرسمي",
    "es-419": "Avance oficial",
    "de-DE": "Offizielle Vorschau",
    "hi-IN": "आधिकारिक प्रीव्यू",
    "id": "Pratinjau Resmi",
    "it-IT": "Anteprima ufficiale",
    "ja-JP": "公式プレビュー",
    "ko-KR": "공식 미리보기",
    "pl-PL": "Oficjalny zwiastun",
    "pt-BR": "Prévia oficial",
    "ru-RU": "Официальный обзор",
    "th": "ตัวอย่างอย่างเป็นทางการ",
    "tr-TR": "Resmi Önizleme",
    "vi": "Giới thiệu chính thức",
    "zh-CN": "官方预览",
}

YT_LANG = {
    "en-US": "en",
    "es-ES": "es",
    "fr-FR": "fr",
    "ar": "ar",
    "es-419": "es-419",
    "de-DE": "de",
    "hi-IN": "hi",
    "id": "id",
    "it-IT": "it",
    "ja-JP": "ja",
    "ko-KR": "ko",
    "pl-PL": "pl",
    "pt-BR": "pt",
    "ru-RU": "ru",
    "th": "th",
    "tr-TR": "tr",
    "vi": "vi",
    "zh-CN": "zh-CN",
}


def extract_video_id(url: str) -> str:
    parsed = urllib.parse.urlparse(url)
    if parsed.hostname in ("youtu.be",):
        vid = parsed.path.lstrip("/")
        if vid:
            return vid
    qs = urllib.parse.parse_qs(parsed.query)
    if "v" in qs and qs["v"]:
        return qs["v"][0]
    m = re.search(r"([A-Za-z0-9_-]{11})", url)
    if m:
        return m.group(1)
    raise ValueError(f"Could not extract YouTube video ID from: {url}")


def build_youtube_service(client_path: Path, token_path: Path):
    from google.auth.transport.requests import Request
    from google.oauth2.credentials import Credentials
    from google_auth_oauthlib.flow import InstalledAppFlow
    from googleapiclient.discovery import build

    creds = None
    if token_path.is_file():
        creds = Credentials.from_authorized_user_file(str(token_path), SCOPES)
    if not creds or not creds.valid:
        if creds and creds.expired and creds.refresh_token:
            creds.refresh(Request())
        else:
            if not client_path.is_file():
                raise SystemExit(f"OAuth desktop client JSON not found: {client_path}")
            flow = InstalledAppFlow.from_client_secrets_file(str(client_path), SCOPES)
            creds = flow.run_local_server(port=0, open_browser=True)
        token_path.write_text(creds.to_json(), encoding="utf-8")
    return build("youtube", "v3", credentials=creds, cache_discovery=False)


def main() -> int:
    parser = argparse.ArgumentParser(description="Rename localized YouTube promo videos via YouTube Data API v3.")
    parser.add_argument("--video-urls", type=Path, default=DEFAULT_VIDEO_URLS)
    parser.add_argument("--i18n", type=Path, default=DEFAULT_I18N)
    parser.add_argument("--client", type=Path, default=DEFAULT_CLIENT)
    parser.add_argument("--token", type=Path, default=DEFAULT_TOKEN)
    parser.add_argument("--dry-run", action="store_true", help="Preview planned titles & descriptions without API calls")
    args = parser.parse_args()

    urls = json.loads(args.video_urls.read_text(encoding="utf-8"))
    i18n_rows = {row["locale"]: row for row in json.loads(args.i18n.read_text(encoding="utf-8"))}

    plans = []
    for loc, url in urls.items():
        row = i18n_rows[loc]
        vid_id = extract_video_id(url)
        suffix = PREVIEW_SUFFIX[loc]
        title = f"{row['title']} — {suffix}"
        assert len(title) <= 100, f"YouTube title > 100 chars for {loc}: {title}"
        desc = f"{row['short']}\n\n{row['paragraphs'][0]}\n\nGoogle Play: {PLAY_STORE_URL}\n{WEBSITE_URL}"
        assert len(desc) <= 5000, f"YouTube description > 5000 chars for {loc}"
        plans.append((loc, vid_id, title, desc, YT_LANG[loc]))

    if args.dry_run:
        for loc, vid_id, title, _desc, lang in plans:
            print(f"  {loc:6s} | {vid_id} | lang={lang:6s} | {title}")
        print(f"DRY RUN OK: {len(plans)} videos planned.")
        return 0

    yt = build_youtube_service(args.client, args.token)

    # Fetch existing snippets in one batch (up to 50 IDs) so categoryId & tags are preserved
    id_list = [p[1] for p in plans]
    existing_resp = yt.videos().list(part="snippet", id=",".join(id_list)).execute()
    existing_by_id = {item["id"]: item["snippet"] for item in existing_resp.get("items", [])}

    updated = 0
    for loc, vid_id, title, desc, lang in plans:
        old = existing_by_id.get(vid_id)
        if not old:
            raise RuntimeError(f"Video not found or not owned by authenticated channel: {loc} ({vid_id})")
        body = {
            "id": vid_id,
            "snippet": {
                "title": title,
                "description": desc,
                "categoryId": old.get("categoryId", "28"),
                "defaultLanguage": lang,
            },
        }
        if old.get("tags"):
            body["snippet"]["tags"] = old["tags"]
        yt.videos().update(part="snippet", body=body).execute()
        updated += 1
        print(f"[{updated:2d}/{len(plans)}] Renamed {loc:6s} ({vid_id}) -> {title}")

    print(f"\nDONE: Renamed {updated} YouTube videos cleanly.")
    return 0


if __name__ == "__main__":
    sys.exit(main())

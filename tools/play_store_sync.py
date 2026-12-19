"""End-to-end Google Play Console sync CLI for Random Picker: Dice & Wheel.

Updates localized store listings (title, short/full descriptions, optional YouTube video URLs),
graphics (feature graphic, 8 phone screenshots, 8 10-inch + 7-inch tablet screenshots, app icon),
and optionally uploads a signed .aab App Bundle with localized release notes in a single API edit.

Run with --dry-run first to inspect every planned operation without touching Play Console.
See tools/PLAY_CONSOLE_API_GUIDE.md for one-time Service Account setup instructions.
"""
from __future__ import annotations

import argparse
import json
import os
from pathlib import Path
import re
import socket
import sys
import time

REPO_ROOT = Path(__file__).resolve().parent.parent
DEFAULT_PACKAGE = "com.sblashkov.yesnorandomizer"
DEFAULT_ASSETS_DIR = REPO_ROOT / "store-assets" / "play-store"
DEFAULT_ICON_PATH = DEFAULT_ASSETS_DIR / "icon" / "play-store-icon-editorial-512.png"
DEFAULT_KEY_PATH = REPO_ROOT / "play-api-key.json"
DEFAULT_NOTES_PATH = DEFAULT_ASSETS_DIR / "release-notes.xml"
DEFAULT_VIDEO_URLS_PATH = DEFAULT_ASSETS_DIR / "video-urls.json"
SCOPES = ["https://www.googleapis.com/auth/androidpublisher"]


def parse_release_notes(xml_path: Path) -> list[dict[str, str]]:
    """Parse Play Console XML format (<en-US>...</en-US>) into API releaseNotes entries."""
    raw = xml_path.read_text(encoding="utf-8")
    notes = []
    for match in re.finditer(r"<([A-Za-z0-9-]+)>\s*(.*?)\s*</\1>", raw, flags=re.DOTALL):
        lang, text = match.group(1), match.group(2).strip()
        if len(text) > 500:
            raise ValueError(f"Release notes for {lang} exceed 500 chars ({len(text)})")
        notes.append({"language": lang, "text": text})
    if not notes:
        raise ValueError(f"No <locale>...</locale> blocks found in {xml_path}")
    return notes


def load_locales(assets_dir: Path, selected: list[str] | None) -> list[str]:
    i18n = json.loads((assets_dir / "i18n.json").read_text(encoding="utf-8"))
    all_codes = [row["locale"] for row in i18n]
    if not selected:
        return all_codes
    unknown = [c for c in selected if c not in all_codes]
    if unknown:
        raise ValueError(f"Unknown locale(s): {', '.join(unknown)}. Valid: {', '.join(all_codes)}")
    return selected


def load_video_urls(path: Path) -> dict[str, str]:
    if not path.is_file():
        return {}
    raw = json.loads(path.read_text(encoding="utf-8"))
    out = {}
    for locale, url in raw.items():
        url = (url or "").strip()
        if url:
            if not re.match(r"^https://(www\.)?(youtube\.com/watch\?v=|youtu\.be/)", url):
                raise ValueError(
                    f"Invalid YouTube promo URL for {locale}: {url!r}. "
                    "Google Play requires a standard watch URL (not /shorts/)."
                )
            out[locale] = url
    return out


def collect_locale_plan(assets_dir: Path, locale: str, video_urls: dict[str, str]) -> dict:
    folder = assets_dir / "locales" / locale
    title = (folder / "title.txt").read_text(encoding="utf-8").strip()
    short_desc = (folder / "short-description.txt").read_text(encoding="utf-8").strip()
    full_desc = (folder / "full-description.txt").read_text(encoding="utf-8").strip()
    if not (0 < len(title) <= 30):
        raise ValueError(f"{locale}: title length {len(title)}/30")
    if not (0 < len(short_desc) <= 80):
        raise ValueError(f"{locale}: short-description length {len(short_desc)}/80")
    if not (0 < len(full_desc) <= 4000):
        raise ValueError(f"{locale}: full-description length {len(full_desc)}/4000")

    feature = folder / f"00-{locale}-feature-1024x500.png"
    phones = sorted((folder / "phone").glob(f"*-{locale}-phone-1080x1920.png"))
    tablets = sorted((folder / "tablet-10-landscape").glob(f"*-{locale}-tablet-10in-landscape-1920x1080.png"))
    if not feature.is_file():
        raise FileNotFoundError(feature)
    if not phones:
        raise FileNotFoundError(f"No phone screenshots in {folder / 'phone'}")
    if not tablets:
        raise FileNotFoundError(f"No tablet screenshots in {folder / 'tablet-10-landscape'}")

    return {
        "locale": locale,
        "title": title,
        "shortDescription": short_desc,
        "fullDescription": full_desc,
        "video": video_urls.get(locale, ""),
        "featureGraphic": feature,
        "phoneScreenshots": phones,
        "tenInchScreenshots": tablets,
        "sevenInchScreenshots": tablets,
    }


def build_service(key_path: Path):
    try:
        from google.oauth2 import service_account
        import google_auth_httplib2
        from googleapiclient.discovery import build
        import httplib2
    except ImportError as exc:
        raise SystemExit(
            "Missing Google API dependencies. Create tools/.venv-play and run:\n"
            "  pip install -r tools/requirements.txt\n"
            f"(Original error: {exc})"
        )
    if not key_path.is_file():
        raise SystemExit(
            f"Service account JSON key not found: {key_path}\n"
            "See tools/PLAY_CONSOLE_API_GUIDE.md for setup steps, or pass --key <path>."
        )
    socket.setdefaulttimeout(90)
    creds = service_account.Credentials.from_service_account_file(str(key_path), scopes=SCOPES)
    authed_http = google_auth_httplib2.AuthorizedHttp(creds, http=httplib2.Http(timeout=90))
    return build("androidpublisher", "v3", http=authed_http, cache_discovery=False)


def exec_with_retry(request_factory, label: str = "API call", max_attempts: int = 6):
    from googleapiclient.errors import HttpError
    import httplib2

    for attempt in range(1, max_attempts + 1):
        try:
            return request_factory().execute(num_retries=2)
        except HttpError as exc:
            status = getattr(exc.resp, "status", None)
            detail = (exc.content or b"").decode("utf-8", "replace")
            transient_400 = status == 400 and "not supported for translation" in detail
            if (status in (429, 500, 502, 503, 504) or transient_400) and attempt < max_attempts:
                wait = min(2 ** attempt, 32)
                print(
                    f"  [retry {attempt}/{max_attempts - 1}] {label} got HTTP {status}; waiting {wait}s...",
                    flush=True,
                )
                time.sleep(wait)
                continue
            raise
        except (OSError, TimeoutError, httplib2.HttpLib2Error) as exc:
            if attempt < max_attempts:
                wait = min(2 ** attempt, 32)
                print(
                    f"  [retry {attempt}/{max_attempts - 1}] {label} got {type(exc).__name__}; waiting {wait}s...",
                    flush=True,
                )
                time.sleep(wait)
                continue
            raise


def upload_image(service, package: str, edit_id: str, locale: str, image_type: str, file_path: Path):
    from googleapiclient.http import MediaFileUpload

    def _build():
        media = MediaFileUpload(str(file_path), mimetype="image/png", resumable=False)
        return service.edits().images().upload(
            packageName=package,
            editId=edit_id,
            language=locale,
            imageType=image_type,
            media_body=media,
        )

    return exec_with_retry(_build, label=f"upload {locale}/{image_type}/{file_path.name}")


def main() -> int:
    parser = argparse.ArgumentParser(
        description="Sync localized store listings, graphics, app icon, and optional .aab to Google Play Console."
    )
    parser.add_argument("--package", default=DEFAULT_PACKAGE, help=f"Android package name (default: {DEFAULT_PACKAGE})")
    parser.add_argument("--key", type=Path, default=Path(os.environ.get("GOOGLE_PLAY_API_KEY", str(DEFAULT_KEY_PATH))),
                        help="Path to Service Account JSON key (or set GOOGLE_PLAY_API_KEY)")
    parser.add_argument("--assets-dir", type=Path, default=DEFAULT_ASSETS_DIR)
    parser.add_argument("--locales", nargs="*", help="Subset of locales to sync (default: all 18)")
    parser.add_argument("--listings", action="store_true", help="Update title, short/full descriptions, and video URLs")
    parser.add_argument("--images", action="store_true", help="Replace feature graphic, phone, 10-inch, and 7-inch screenshots")
    parser.add_argument("--skip-7in", action="store_true", help="Skip uploading tablet screenshots to the 7-inch slot")
    parser.add_argument("--icon", action="store_true", help="Upload 512x512 Editorial app icon (to en-US default listing)")
    parser.add_argument("--icon-path", type=Path, default=DEFAULT_ICON_PATH)
    parser.add_argument("--video-urls", type=Path, default=DEFAULT_VIDEO_URLS_PATH)
    parser.add_argument("--aab", type=Path, help="Optional signed release .aab bundle to upload")
    parser.add_argument("--track", default="internal", choices=["internal", "alpha", "beta", "production"],
                        help="Track for --aab release (default: internal)")
    parser.add_argument("--release-status", default="draft", choices=["draft", "completed", "inProgress"],
                        help="Release status for --aab (default: draft; use inProgress with --rollout)")
    parser.add_argument("--rollout", type=float, help="Staged rollout fraction (0.01..0.99) when --release-status=inProgress")
    parser.add_argument("--release-notes", type=Path, default=DEFAULT_NOTES_PATH,
                        help="Localized release notes XML attached when --aab is supplied")
    parser.add_argument("--send-for-review", action="store_true",
                        help="Commit AND send changes for review immediately (default: keep in Publishing overview)")
    parser.add_argument("--verify-auth", action="store_true",
                        help="Test Service Account auth by creating & validating an empty edit (makes zero changes)")
    parser.add_argument("--dry-run", action="store_true",
                        help="Validate all local files and print the exact sync plan without calling Google Play API")
    args = parser.parse_args()

    # Default to syncing listings + images + icon if no explicit action flag was given (unless --verify-auth)
    if not any([args.listings, args.images, args.icon, args.aab, args.verify_auth]):
        args.listings = True
        args.images = True
        args.icon = True

    if args.verify_auth:
        service = build_service(args.key)
        edit = service.edits().insert(packageName=args.package, body={}).execute()
        edit_id = edit["id"]
        service.edits().delete(packageName=args.package, editId=edit_id).execute()
        print(f"AUTH OK: Successfully created and cleaned up test edit {edit_id} for {args.package}.")
        return 0

    locales = load_locales(args.assets_dir, args.locales)
    video_urls = load_video_urls(args.video_urls)
    plans = [collect_locale_plan(args.assets_dir, loc, video_urls) for loc in locales]

    if args.icon and not args.icon_path.is_file():
        raise FileNotFoundError(f"Icon not found: {args.icon_path}")

    release_notes = None
    if args.aab:
        if not args.aab.is_file():
            raise FileNotFoundError(f"AAB not found: {args.aab}")
        if args.release_notes and args.release_notes.is_file():
            release_notes = parse_release_notes(args.release_notes)
        if args.release_status == "inProgress" and not (args.rollout and 0.0 < args.rollout < 1.0):
            raise ValueError("--rollout (e.g., 0.1) is required when --release-status=inProgress")

    total_images = 0
    if args.images:
        for p in plans:
            total_images += 1 + len(p["phoneScreenshots"]) + len(p["tenInchScreenshots"])
            if not args.skip_7in:
                total_images += len(p["sevenInchScreenshots"])
    if args.icon:
        total_images += 1

    print(f"Package:        {args.package}")
    print(f"Locales ({len(plans):2d}):   {', '.join(locales)}")
    print(f"Update text:    {args.listings} (video URLs set: {sum(1 for p in plans if p['video'])}/{len(plans)})")
    print(f"Replace images: {args.images} ({total_images} total PNG uploads; 7-inch slot: {not args.skip_7in})")
    print(f"Upload icon:    {args.icon} ({args.icon_path.name if args.icon else '-'})")
    print(f"Upload AAB:     {args.aab or '-'} (track={args.track}, status={args.release_status}, notes={len(release_notes) if release_notes else 0} langs)")
    print(f"Commit mode:    {'SEND FOR REVIEW' if args.send_for_review else 'SAFE (changesNotSentForReview=True)'}")

    if args.dry_run:
        print("\n--- DRY RUN DETAIL ---")
        for p in plans:
            vid_info = f" | video={p['video']}" if p["video"] else ""
            print(
                f"  {p['locale']:6s} | title={len(p['title']):2d}/30 | short={len(p['shortDescription']):2d}/80 | "
                f"full={len(p['fullDescription']):4d}/4000 | phone={len(p['phoneScreenshots'])} | "
                f"tab={len(p['tenInchScreenshots'])}{vid_info}"
            )
        print("\nDRY RUN PASSED: All local files validated. Zero API calls were made.")
        return 0

    from googleapiclient.http import MediaFileUpload

    service = build_service(args.key)
    t0 = time.monotonic()
    edit = service.edits().insert(packageName=args.package, body={}).execute()
    edit_id = edit["id"]
    print(f"\nOpened Play Console edit: {edit_id}")

    try:
        if args.aab:
            print(f"Uploading bundle {args.aab.name} ({args.aab.stat().st_size / 1_048_576:.2f} MB)...", flush=True)
            def _upload_bundle():
                media = MediaFileUpload(str(args.aab), mimetype="application/octet-stream", resumable=True)
                return service.edits().bundles().upload(
                    packageName=args.package, editId=edit_id, media_body=media
                )
            bundle = exec_with_retry(_upload_bundle, label=f"upload bundle {args.aab.name}")
            vcode = bundle["versionCode"]
            print(f"Uploaded AAB versionCode={vcode}", flush=True)
            release_body: dict = {
                "versionCodes": [str(vcode)],
                "status": args.release_status,
            }
            if release_notes:
                release_body["releaseNotes"] = release_notes
            if args.release_status == "inProgress":
                release_body["userFraction"] = args.rollout
            service.edits().tracks().update(
                packageName=args.package,
                editId=edit_id,
                track=args.track,
                body={"track": args.track, "releases": [release_body]},
            ).execute()
            print(f"Assigned versionCode={vcode} to track '{args.track}' ({args.release_status}).")

        if args.icon:
            icon_locale = "en-US" if "en-US" in locales else locales[0]
            print(f"Uploading 512x512 app icon ({args.icon_path.name}) to {icon_locale}...")
            exec_with_retry(
                lambda: service.edits().images().deleteall(
                    packageName=args.package, editId=edit_id, language=icon_locale, imageType="icon"
                ),
                label=f"deleteall {icon_locale}/icon",
            )
            upload_image(service, args.package, edit_id, icon_locale, "icon", args.icon_path)

        for idx, p in enumerate(plans, start=1):
            loc = p["locale"]
            print(f"[{idx:2d}/{len(plans)}] Syncing {loc}...")

            if args.listings:
                body = {
                    "language": loc,
                    "title": p["title"],
                    "shortDescription": p["shortDescription"],
                    "fullDescription": p["fullDescription"],
                }
                if p["video"]:
                    body["video"] = p["video"]
                else:
                    # Preserve any existing YouTube video URL already configured in Play Console
                    try:
                        existing = exec_with_retry(
                            lambda: service.edits().listings().get(
                                packageName=args.package, editId=edit_id, language=loc
                            ),
                            label=f"get listing {loc}",
                        )
                        if existing.get("video"):
                            body["video"] = existing["video"]
                    except Exception:
                        pass
                exec_with_retry(
                    lambda: service.edits().listings().update(
                        packageName=args.package, editId=edit_id, language=loc, body=body
                    ),
                    label=f"update listing {loc}",
                )

            if args.images:
                slots = [
                    ("featureGraphic", [p["featureGraphic"]]),
                    ("phoneScreenshots", p["phoneScreenshots"]),
                    ("tenInchScreenshots", p["tenInchScreenshots"]),
                ]
                if not args.skip_7in:
                    slots.append(("sevenInchScreenshots", p["sevenInchScreenshots"]))

                for image_type, files in slots:
                    exec_with_retry(
                        lambda it=image_type: service.edits().images().deleteall(
                            packageName=args.package, editId=edit_id, language=loc, imageType=it
                        ),
                        label=f"deleteall {loc}/{image_type}",
                    )
                    for img in files:
                        upload_image(service, args.package, edit_id, loc, image_type, img)

        print("\nValidating edit with Google Play...")
        exec_with_retry(
            lambda: service.edits().validate(packageName=args.package, editId=edit_id),
            label="validate edit",
        )

        print("Committing edit...")
        commit_kwargs = {"packageName": args.package, "editId": edit_id}
        if not args.send_for_review:
            commit_kwargs["changesNotSentForReview"] = True
        exec_with_retry(
            lambda: service.edits().commit(**commit_kwargs),
            label="commit edit",
        )
        elapsed = time.monotonic() - t0
        print(f"DONE in {elapsed:.1f}s! Edit {edit_id} committed to Play Console.")
        if not args.send_for_review:
            print("Changes are queued in Play Console -> Publishing overview for your final review.")
        return 0
    except Exception:
        print(f"\nERROR: Aborting and deleting edit {edit_id} (Play Console remains unchanged).")
        try:
            service.edits().delete(packageName=args.package, editId=edit_id).execute()
        except Exception:
            pass
        raise


if __name__ == "__main__":
    sys.exit(main())

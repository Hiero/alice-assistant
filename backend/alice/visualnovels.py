"""Japanese visual novels that came out in English, officially or as a fan translation, from VNDB (no key needed).

Machine translations and nukige are left out. Editions of one visual novel are shown as one entry, and the ones
that are in English for the first time come before new ports, patches and editions of older translations.
"""

import asyncio
import json
import os
import urllib.request
from datetime import date, timedelta
from pathlib import Path

API = "https://api.vndb.org/kana/release"
NUKIGE = "g214"
MAX_DAYS = 365
MAX_PAGES = 10
SHOWN_TO_HER = 20
SHOWN_AS_LINKS = 40
MORNING_DAYS = 14  # VNDB entries are often added some days after the release.
MORNING_NAMED = 3
SEEN_FILE = Path(os.environ.get("XDG_DATA_HOME", Path.home() / ".local/share")) / "alice/visual-novels.json"
FIELDS = (
    "title,released,languages.lang,languages.mtl,platforms,official,has_ero,"
    "vns.id,vns.title,vns.rtype,vns.olang,vns.votecount,vns.rating,vns.tags.id"
)
PLATFORMS = {
    "win": "Windows", "lin": "Linux", "mac": "Mac", "and": "Android", "ios": "iOS", "web": "browser", "swi": "Switch", "sw2": "Switch 2",
    "ps2": "PS2", "ps3": "PS3", "ps4": "PS4", "ps5": "PS5", "psp": "PSP", "psv": "PS Vita", "nds": "DS", "n3d": "3DS",
    "xb3": "Xbox 360", "xbo": "Xbox One", "xxs": "Xbox Series", "oth": "other",
}


def query(filters: list, fields: str, sort_newest: bool = True) -> list[dict]:
    """Every release that matches, page by page."""
    found = []
    for page in range(1, MAX_PAGES + 1):
        body = {"filters": filters, "fields": fields, "sort": "released", "reverse": sort_newest, "results": 100, "page": page}
        request = urllib.request.Request(
            API, data=json.dumps(body).encode(), headers={"Content-Type": "application/json", "User-Agent": "Alice assistant"}
        )
        with urllib.request.urlopen(request, timeout=15) as response:
            reply = json.load(response)
        found += reply["results"]
        if not reply.get("more"):
            break
    return found


def human_english(release: dict) -> bool:
    return any(language["lang"] == "en" and not language["mtl"] for language in release["languages"])


def already_in_english(ids: list[str], before: str) -> set[str]:
    """Which of these had a complete English release, not machine translated, before that day."""
    done = set()
    for start in range(0, len(ids), 50):
        some = ids[start:start + 50]
        older = query(
            ["and", ["lang", "=", "en"], ["released", "<", before], ["vn", "=", ["or", *(["id", "=", i] for i in some)]]],
            "languages.lang,languages.mtl,vns.id,vns.rtype",
        )
        done |= {vn["id"] for release in older if human_english(release) for vn in release["vns"] if vn["rtype"] == "complete"}
    return done & set(ids)


def releases(first: date, last: date) -> list[dict]:
    """The matching visual novels with an English release between two days, best first."""
    found = query(
        [
            "and", ["lang", "=", "en"], ["released", ">=", first.isoformat()], ["released", "<=", last.isoformat()],
            ["vn", "=", ["and", ["olang", "=", "ja"], ["tag", "!=", NUKIGE]]],
        ],
        FIELDS,
    )
    novels: dict[str, dict] = {}
    for release in found:
        if not human_english(release):
            continue
        for vn in release["vns"]:
            # A bundle may also hold visual novels that don't match.
            if vn["olang"] != "ja" or any(tag["id"] == NUKIGE for tag in vn["tags"]):
                continue
            novel = novels.setdefault(vn["id"], {
                "id": vn["id"], "title": vn["title"], "votes": vn["votecount"], "rating": vn["rating"], "released": release["released"],
                "kinds": set(), "official": set(), "platforms": [], "adult": False, "releases": [],
            })
            novel["released"] = max(novel["released"], release["released"])
            novel["kinds"].add(vn["rtype"])
            novel["official"].add(bool(release["official"]))
            novel["platforms"] += [p for p in release["platforms"] if p not in novel["platforms"]]
            novel["adult"] |= bool(release["has_ero"])
            novel["releases"].append(release["id"])
    known = already_in_english(list(novels), min(first, date.today()).isoformat()) if novels else set()
    for novel in novels.values():
        novel["first"] = novel["id"] not in known
    # Complete first-time translations, then partial ones, then new versions; the best known first in each.
    return sorted(novels.values(), key=lambda n: (not n["first"], "complete" not in n["kinds"], -n["votes"]))


def describe(novel: dict) -> str:
    if "complete" in novel["kinds"]:
        what = "first time in English" if novel["first"] else "new version, was already in English"
    else:
        what = "demo only" if novel["kinds"] == {"trial"} else "partial"
        what += "" if novel["first"] else ", was already in English"
    source = {(True,): "official", (False,): "fan-made"}.get(tuple(novel["official"]), "official and fan-made")
    when = novel["released"] if len(novel["released"]) == 10 else f"sometime in {novel['released']}"
    parts = [when, what, source, ", ".join(PLATFORMS.get(p, p) for p in novel["platforms"])]
    if novel["rating"]:
        parts.append(f"VNDB {novel['rating'] / 10:.1f}/10 ({novel['votes']} votes)")
    if novel["adult"]:
        parts.append("18+")
    return " | ".join(filter(None, parts))


def report(when: str = "recent", days: int = 30) -> tuple[str, dict]:
    days = max(1, min(int(days or 30), MAX_DAYS))
    today = date.today()
    upcoming = when.strip().lower() == "upcoming"
    if upcoming:
        novels = releases(today + timedelta(days=1), today + timedelta(days=days))
        period = f"coming out in English in the next {days} days"
    else:
        novels = releases(today - timedelta(days=days), today)
        period = f"released in English in the last {days} days"
    new = sum(n["first"] for n in novels)
    lines = [f"{n['title']} | {describe(n)}" for n in novels[:SHOWN_TO_HER]]
    event = {
        "type": "links",
        "title": f"Visual novels {period} ({len(novels)})",
        "items": [
            {"name": n["title"], "url": f"https://vndb.org/{n['id']}", "detail": describe(n).replace(" | ", " · ")}
            for n in novels[:SHOWN_AS_LINKS]
        ],
    }
    text = (
        f"From VNDB: {len(novels)} Japanese visual novels {period}, {new} of them for the first time. Machine translations and "
        "nukige are left out. They are shown to the user as clickable links, so name only two or three. First-time translations "
        "come first, best known first, as title | date | what it is | who made it | platforms | rating:\n" + ("\n".join(lines) or "none")
    )
    return text, event


async def visual_novels(when: str = "recent", days: int = 30) -> tuple[str, dict]:
    try:
        return await asyncio.to_thread(report, when, days)
    except OSError as error:
        raise RuntimeError(f"Couldn't reach VNDB: {error}") from error


def novels_alert() -> str:
    """For the morning summary: matching releases it hasn't mentioned yet, checked once a day."""
    try:
        state = json.loads(SEEN_FILE.read_text())
    except (OSError, ValueError):
        state = {}
    today = date.today()
    if state.get("day") == today.isoformat():
        return ""
    novels = releases(today - timedelta(days=MORNING_DAYS), today)
    seen = set(state.get("seen", []))
    fresh = [n for n in novels if not seen.issuperset(n["releases"])]
    SEEN_FILE.parent.mkdir(parents=True, exist_ok=True)
    SEEN_FILE.write_text(json.dumps({"day": today.isoformat(), "seen": sorted(r for n in novels for r in n["releases"])}))
    # The first check only learns what is already out.
    if not state or not fresh:
        return ""
    named = ", ".join(n["title"] + (" (first time)" if n["first"] and "complete" in n["kinds"] else "") for n in fresh[:MORNING_NAMED])
    more = f" and {len(fresh) - MORNING_NAMED} more" if len(fresh) > MORNING_NAMED else ""
    return f"New in English on VNDB: {named}{more}."

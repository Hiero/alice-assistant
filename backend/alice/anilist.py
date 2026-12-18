"""The user's AniList: what they're watching and reading, and updates to it.

Needs a token in ~/.config/alice/env as ANILIST_TOKEN (see the wiki's Configuration page). Moving progress forward on
something already on the list needs no approval; anything else that changes the list does.
"""

import asyncio
import json
import os
import re
import urllib.error
import urllib.request

API = "https://graphql.anilist.co"
LISTED = 25
STATUSES = {
    "current": "CURRENT", "watching": "CURRENT", "reading": "CURRENT", "planning": "PLANNING", "completed": "COMPLETED",
    "dropped": "DROPPED", "paused": "PAUSED", "repeating": "REPEATING",
    "in progress": "CURRENT", "planned": "PLANNING", "on hold": "PAUSED",  # as her own replies name them
}
NAMES = {
    "CURRENT": "in progress", "PLANNING": "planned", "COMPLETED": "completed", "DROPPED": "dropped", "PAUSED": "paused",
    "REPEATING": "repeating",
}
# When a title fits several entries, like the seasons of a series, the one in progress is meant.
PRIORITY = ["CURRENT", "REPEATING", "PAUSED", "PLANNING", "COMPLETED", "DROPPED"]
MEDIA = "id type format title{romaji english native} synonyms episodes chapters volumes siteUrl"
ENTRY = "id status progress progressVolumes score(format:POINT_100)"


def request(query: str, **variables) -> dict:
    token = os.environ.get("ANILIST_TOKEN", "").strip()
    if not token:
        raise ValueError("AniList isn't connected yet: set ANILIST_TOKEN in ~/.config/alice/env.")
    call = urllib.request.Request(
        API,
        data=json.dumps({"query": query, "variables": variables}).encode(),
        headers={"Content-Type": "application/json", "Accept": "application/json", "Authorization": f"Bearer {token}", "User-Agent": "Alice assistant"},
    )
    try:
        with urllib.request.urlopen(call, timeout=15) as response:
            reply = json.load(response)
    except urllib.error.HTTPError as error:
        try:
            message = json.load(error)["errors"][0]["message"]
        except (ValueError, KeyError, IndexError, TypeError):
            message = str(error)
        if error.code == 401 or "token" in message.lower():
            raise ValueError("AniList refused the token in ANILIST_TOKEN. It lasts a year, so it may need renewing.") from error
        raise RuntimeError(f"AniList said: {message}") from error
    if reply.get("errors"):
        raise RuntimeError(f"AniList said: {reply['errors'][0].get('message', 'unknown error')}")
    return reply["data"]


def media_kind(kind: str) -> str:
    kind = kind.strip().upper()
    return kind if kind in ("ANIME", "MANGA") else ""


def entries(kind: str) -> list[dict]:
    """The user's whole list of anime or manga, each entry once even if it's also on custom lists."""
    viewer = request("{Viewer{id}}")["Viewer"]["id"]
    found, chunk = {}, 1
    while True:
        reply = request(
            f"query($user:Int,$type:MediaType,$chunk:Int){{MediaListCollection(userId:$user,type:$type,chunk:$chunk,perChunk:500)"
            f"{{hasNextChunk lists{{entries{{{ENTRY} updatedAt media{{{MEDIA}}}}}}}}}}}",
            user=viewer, type=kind, chunk=chunk,
        )["MediaListCollection"]
        for group in reply["lists"]:
            for entry in group["entries"]:
                found[entry["id"]] = entry
        if not reply["hasNextChunk"]:
            return sorted(found.values(), key=lambda e: -(e["updatedAt"] or 0))
        chunk += 1


def plain(title: str) -> str:
    return " ".join(re.sub(r"[^\w]+", " ", title.casefold()).split())


def titles(media: dict) -> list[str]:
    return [plain(t) for t in (*media["title"].values(), *(media.get("synonyms") or [])) if t]


def name_of(media: dict) -> str:
    return media["title"].get("english") or media["title"].get("romaji") or media["title"].get("native") or "?"


def find(title: str, kind: str = "") -> tuple[dict, dict | None]:
    """The anime or manga meant, and its list entry if it's on the list. What is on the list is tried first."""
    wanted = plain(title)
    if not wanted:
        raise ValueError("Say which anime or manga.")
    kinds = [media_kind(kind)] if media_kind(kind) else ["ANIME", "MANGA"]
    listed = [e for k in kinds for e in entries(k)]
    exact = [e for e in listed if wanted in titles(e["media"])]
    in_progress = [e for e in listed if e["status"] in ("CURRENT", "REPEATING") and any(f" {wanted} " in f" {t} " for t in titles(e["media"]))]
    # An exact title wins, unless that one is finished and another season with the same words is in progress.
    going = [e for e in exact if e["status"] in ("CURRENT", "REPEATING")]
    matches = going or in_progress or exact or [e for e in listed if any(f" {wanted} " in f" {t} " for t in titles(e["media"]))]
    if matches:
        best = min(PRIORITY.index(e["status"]) for e in matches)
        same = [e for e in matches if PRIORITY.index(e["status"]) == best]
        if len(same) > 1:
            names = "; ".join(f"{name_of(e['media'])} ({e['media']['type'].lower()}, {progress_text(e, e['media'])})" for e in same[:6])
            raise ValueError(f"Several entries on the list fit {title}: {names}. Ask the user which one, then use its full title and kind.")
        return same[0]["media"], same[0]
    reply = request(
        f"query($search:String{',$type:MediaType' if len(kinds) == 1 else ''}){{Page(perPage:5){{media(search:$search"
        f"{',type:$type' if len(kinds) == 1 else ''},sort:SEARCH_MATCH){{{MEDIA} mediaListEntry{{{ENTRY}}}}}}}}}",
        search=title, **({"type": kinds[0]} if len(kinds) == 1 else {}),
    )["Page"]["media"]
    if not reply:
        raise ValueError(f"I couldn't find an anime or manga called {title} on AniList.")
    media = next((m for m in reply if wanted in titles(m)), reply[0])
    return media, media.get("mediaListEntry")


def total_of(media: dict, volumes: bool = False) -> int:
    return (media["episodes"] if media["type"] == "ANIME" else media["volumes"] if volumes else media["chapters"]) or 0


def unit_of(media: dict, volumes: bool = False) -> str:
    return "episode" if media["type"] == "ANIME" else "volume" if volumes else "chapter"


def progress_text(entry: dict | None, media: dict) -> str:
    if entry is None:
        return "not on the list"
    total = total_of(media)
    text = f"{NAMES[entry['status']]}, {unit_of(media)} {entry['progress'] or 0}" + (f" of {total}" if total else "")
    if entry.get("progressVolumes"):
        text += f", volume {entry['progressVolumes']}"
    if entry.get("score"):
        text += f", score {entry['score'] / 10:g}/10"
    return text


def save(media: dict, **changes) -> dict:
    declared = {"status": "MediaListStatus", "scoreRaw": "Int", "progress": "Int", "progressVolumes": "Int"}
    given = {k: v for k, v in changes.items() if v is not None}
    head = "".join(f",${k}:{declared[k]}" for k in given)
    body = "".join(f",{k}:${k}" for k in given)
    return request(f"mutation($mediaId:Int{head}){{SaveMediaListEntry(mediaId:$mediaId{body}){{{ENTRY}}}}}", mediaId=media["id"], **given)["SaveMediaListEntry"]


def link(media: dict, detail: str) -> dict:
    return {"type": "links", "title": "AniList", "items": [{"name": name_of(media), "url": media["siteUrl"], "detail": detail}]}


def plan_progress(title: str, count: str = "+1", kind: str = "", unit: str = "") -> dict:
    """What a progress update would do: the values to save, and whether it only moves forward on a listed title."""
    count = str(count).strip() or "+1"
    if not re.fullmatch(r"[+]?\d+", count):
        raise ValueError('Give the episode or chapter reached as a number like "5", or "+1" for one more.')
    volumes = unit.strip().lower().startswith("vol")
    media, entry = find(title, kind or ("manga" if unit.strip().lower()[:3] in ("vol", "cha") else "anime" if unit.strip().lower().startswith("ep") else ""))
    volumes = volumes and media["type"] == "MANGA"
    field = "progressVolumes" if volumes else "progress"
    before = (entry or {}).get(field) or 0
    after = before + int(count) if count.startswith("+") else int(count)
    total = total_of(media, volumes)
    if total and after > total:
        raise ValueError(f"{name_of(media)} only has {total} {unit_of(media, volumes)}s, so nothing was changed.")
    changes = {field: after}
    finishes = bool(total) and after == total
    if finishes:
        changes["status"] = "COMPLETED"
        if volumes and media["chapters"]:
            changes["progress"] = media["chapters"]
    elif entry is None or entry["status"] in ("PLANNING", "PAUSED", "DROPPED"):
        changes["status"] = "CURRENT"
    small = entry is not None and entry["status"] in ("CURRENT", "REPEATING") and after >= before and not finishes
    return {"media": media, "entry": entry, "changes": changes, "small": small}


def plan_change(title: str, status: str = "", score: float | None = None, kind: str = "") -> dict:
    if not status and score is None:
        raise ValueError("Say what to change: a status, a score, or both.")
    changes: dict = {}
    if status:
        changes["status"] = STATUSES.get(status.strip().lower())
        if changes["status"] is None:
            raise ValueError(f"Unknown status {status}. Use one of: current, planning, completed, paused, dropped, repeating.")
    if score is not None:
        if not 0 <= float(score) <= 10:
            raise ValueError("A score goes from 0 to 10.")
        changes["scoreRaw"] = round(float(score) * 10)
    media, entry = find(title, kind)
    if changes.get("status") == "COMPLETED":
        changes["progress"] = total_of(media) or None
        if media["type"] == "MANGA":
            changes["progressVolumes"] = media["volumes"] or None
    elif entry is None and "status" not in changes:
        raise ValueError(f"{name_of(media)} isn't on the user's list, so it needs a status as well as a score.")
    return {"media": media, "entry": entry, "changes": {k: v for k, v in changes.items() if v is not None}, "small": False}


def describe_plan(plan: dict) -> str:
    media, changes = plan["media"], plan["changes"]
    after = {"status": "CURRENT", "progress": 0, **(plan["entry"] or {}), **{k: v for k, v in changes.items() if k != "scoreRaw"}}
    if "scoreRaw" in changes:
        after["score"] = changes["scoreRaw"]
    return f"{name_of(media)} ({media['type'].lower()})\nNow: {progress_text(plan['entry'], media)}\nAfter: {progress_text(after, media)}"


def apply(plan: dict) -> tuple[str, dict]:
    media = plan["media"]
    saved = save(media, **plan["changes"])
    now = progress_text(saved, media)
    return f"Updated on AniList: {name_of(media)} ({media['type'].lower()}). Before: {progress_text(plan['entry'], media)}. Now: {now}.", link(media, now)


def listing(kind: str = "", status: str = "", title: str = "") -> tuple[str, dict]:
    if title.strip():
        media, entry = find(title, kind)
        text = progress_text(entry, media)
        return f"On the user's AniList, {name_of(media)} ({media['type'].lower()}): {text}.", link(media, text)
    wanted = STATUSES.get(status.strip().lower() or "current")
    if wanted is None:
        raise ValueError(f"Unknown status {status}. Use one of: current, planning, completed, paused, dropped, repeating.")
    kinds = [media_kind(kind)] if media_kind(kind) else ["ANIME", "MANGA"]
    found = [e for k in kinds for e in entries(k) if e["status"] == wanted]
    rows = [(e["media"], progress_text(e, e["media"])) for e in found]
    event = {
        "type": "links",
        "title": f"AniList: {NAMES[wanted]} ({len(rows)})",
        "items": [{"name": name_of(m), "url": m["siteUrl"], "detail": f"{m['type'].lower()} · {text}"} for m, text in rows[:40]],
    }
    lines = [f"{name_of(m)} | {m['type'].lower()} | {text}" for m, text in rows[:LISTED]]
    return (
        f"The user's AniList has {len(rows)} titles that are {NAMES[wanted]}, shown to them as clickable links. Most recently updated "
        "first, as title | kind | progress:\n" + ("\n".join(lines) or "none"),
        event,
    )


def removal(title: str, kind: str = "") -> tuple[dict, dict]:
    media, entry = find(title, kind)
    if entry is None:
        raise ValueError(f"{name_of(media)} isn't on the user's AniList.")
    return media, entry


async def in_thread(function, *arguments):
    try:
        return await asyncio.to_thread(function, *arguments)
    except OSError as error:
        raise RuntimeError(f"Couldn't reach AniList: {error}") from error


async def anilist_list(kind: str = "", status: str = "", title: str = ""):
    return await in_thread(listing, kind, status, title)


async def anilist_progress(title: str, count: str = "+1", kind: str = "", unit: str = ""):
    return await in_thread(lambda: apply(plan_progress(title, count, kind, unit)))


async def preview_anilist_progress(title: str, count: str = "+1", kind: str = "", unit: str = "") -> str | None:
    plan = await in_thread(plan_progress, title, count, kind, unit)
    return None if plan["small"] else describe_plan(plan)


async def anilist_change(title: str, status: str = "", score: float | None = None, kind: str = ""):
    return await in_thread(lambda: apply(plan_change(title, status, score, kind)))


async def preview_anilist_change(title: str, status: str = "", score: float | None = None, kind: str = "") -> str:
    return describe_plan(await in_thread(plan_change, title, status, score, kind))


async def anilist_remove(title: str, kind: str = "") -> str:
    media, entry = await in_thread(removal, title, kind)
    reply = await in_thread(lambda: request("mutation($id:Int){DeleteMediaListEntry(id:$id){deleted}}", id=entry["id"]))
    if not reply["DeleteMediaListEntry"]["deleted"]:
        raise RuntimeError(f"AniList didn't remove {name_of(media)}.")
    return f"Removed {name_of(media)} from the user's AniList."


async def preview_anilist_remove(title: str, kind: str = "") -> str:
    media, entry = await in_thread(removal, title, kind)
    return f"{name_of(media)} ({media['type'].lower()})\nNow: {progress_text(entry, media)}\nAfter: not on the list"

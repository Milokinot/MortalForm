#!/usr/bin/env python3
"""Install a MAS track from any audio file.

The track is converted to Ogg Vorbis, then written into a local resource pack
(``run/resourcepacks/mf-mas``) together with its descriptor. The pack is added
to ``options.txt`` and the track's code is appended to ``mas-seeds.json`` as a
new seed bit (allowed everywhere except the title screen, unless changed later).

    python tools/import_track.py "C:\\Music\\Blind Spots.mp3"
    python tools/import_track.py "C:\\Music\\Blind Spots.mp3" --title "Blind Spots" --priority 30
    python tools/import_track.py --help

Requires ffmpeg on PATH, or the copy that ships with some Python installs. A
``.ogg`` source is accepted without ffmpeg only if it is already Vorbis.
Close Minecraft before running this: it edits ``options.txt``.
"""

import argparse
import glob
import hashlib
import json
import os
import re
import shutil
import subprocess
import sys
import tempfile
from pathlib import Path

from seed_wizard import (
    CODE_PATTERN,
    DEFAULT_LOCATIONS,
    PROJECT_ROOT,
    load_config,
    seed_parts,
    write_config,
)

# Minecraft 1.21.10 resource pack format. Bump with the game version.
RESOURCE_PACK_FORMAT = 69
DESCRIPTOR_PATTERNS = (
    "src/main/resources/assets/*/mas/tracks/*.json",
    "run/resourcepacks/*/assets/*/mas/tracks/*.json",
)


# ------------------------------------------------------------------------ audio


def find_ffmpeg():
    candidates = []
    found = shutil.which("ffmpeg")
    if found:
        candidates.append(Path(found))
    local = os.environ.get("LOCALAPPDATA")
    if local:
        for version in ("Python313", "Python312", "Python311", "Python310"):
            candidates.append(
                Path(local) / "Programs" / "Python" / version / "Scripts" / "ffmpeg.exe"
            )
    candidates.append(Path("C:/ffmpeg/bin/ffmpeg.exe"))
    for candidate in candidates:
        if candidate.is_file():
            return candidate
    return None


def run_ffmpeg(arguments):
    return subprocess.run(
        [str(arguments[0])] + [str(item) for item in arguments[1:]],
        capture_output=True,
        text=True,
        encoding="utf-8",
        errors="replace",
        timeout=900,
    )


def convert(ffmpeg, source, target):
    target.parent.mkdir(parents=True, exist_ok=True)
    try:
        result = run_ffmpeg([
            ffmpeg, "-loglevel", "error", "-y",
            "-i", source, "-vn", "-ac", "2", "-ar", "44100",
            "-c:a", "libvorbis", "-q:a", "5", target,
        ])
    except (OSError, subprocess.TimeoutExpired) as exc:
        raise SystemExit("ffmpeg could not run: {}".format(exc))
    if result.returncode != 0:
        message = (result.stderr or result.stdout or "").strip()
        raise SystemExit(
            "ffmpeg could not convert the file:\n{}\n"
            "If it mentions libvorbis, install a build that has it, or convert "
            "to an Ogg Vorbis .ogg yourself and pass that file.".format(message)
        )


def probe_duration(ffmpeg, path):
    result = run_ffmpeg([ffmpeg, "-i", path])
    match = re.search(r"Duration:\s*(\d+):(\d+):(\d+(?:\.\d+)?)", result.stderr or "")
    if not match:
        return None
    hours, minutes, seconds = match.groups()
    return int(hours) * 3600 + int(minutes) * 60 + float(seconds)


def require_ogg_vorbis(path):
    """Minecraft's Ogg loader reads Vorbis, not Opus. Fail here, not in the log."""
    try:
        with path.open("rb") as handle:
            header = handle.read(128)
    except OSError as exc:
        raise SystemExit("Could not read {}: {}".format(path, exc))
    if not header.startswith(b"OggS") or b"vorbis" not in header:
        try:
            path.unlink()
        except OSError:
            pass
        raise SystemExit(
            "{} is not an Ogg Vorbis file. Convert it with a current ffmpeg "
            "(-c:a libvorbis) and try again.".format(path)
        )


# --------------------------------------------------------------------- registry


def read_codes(run_dir):
    """Map every installed code to the descriptor file(s) that declare it."""
    found = {}
    patterns = (
        PROJECT_ROOT / DESCRIPTOR_PATTERNS[0],
        run_dir / DESCRIPTOR_PATTERNS[1],
    )
    for pattern in patterns:
        for match in sorted(glob.glob(str(pattern))):
            path = Path(match)
            try:
                data = json.loads(path.read_text(encoding="utf-8"))
            except (OSError, ValueError):
                continue
            if not isinstance(data, dict):
                continue
            code = data.get("code")
            if isinstance(code, str) and code.strip():
                found.setdefault(code.strip(), []).append(path)
    return found


def next_code(codes, context):
    pattern = re.compile(r"^MAS-{}-(\d{{4}})$".format(context))
    highest = 0
    for code in codes:
        match = pattern.match(code)
        if match:
            highest = max(highest, int(match.group(1)))
    return "MAS-{}-{:04d}".format(context, highest + 1)


def installed_codes(run_dir):
    return sorted(read_codes(run_dir))


# ------------------------------------------------------------------------ seeds


def register_in_seeds(config_path, run_dir, code, mute_menu):
    """Append the code as a new bit. Returns a one-line description of what changed."""
    if not config_path.exists():
        data = {
            "tracks": [code],
            "locations": [
                {"name": name, "when": when, "seed": "1"} for name, when in DEFAULT_LOCATIONS
            ],
        }
        if mute_menu:
            for entry in data["locations"]:
                if entry["name"] == "main_menu":
                    entry["seed"] = "0"
        write_config(config_path, data)
        return "created {} with {} as bit 1".format(config_path.name, code)

    data = load_config(config_path)
    raw_tracks = data.get("tracks")
    if isinstance(raw_tracks, list):
        order = []
        for entry in raw_tracks:
            if isinstance(entry, str) and entry.strip() and entry.strip() not in order:
                order.append(entry.strip())
    else:
        # No explicit order: the game falls back to installed codes, sorted. Keep
        # those positions intact and append the new track last.
        order = [existing for existing in installed_codes(run_dir) if existing != code]

    if code in order:
        return "{} is already listed under \"tracks\"".format(code)

    order.append(code)
    count = len(order)
    data["tracks"] = order

    locations = data.get("locations")
    if not isinstance(locations, list):
        locations = []
        data["locations"] = locations
    for entry in locations:
        if not isinstance(entry, dict):
            continue
        head, tail, _ = seed_parts(entry.get("seed", ""), count)
        if mute_menu and str(entry.get("name", "")).strip().lower() == "main_menu":
            head = head[:-1] + "0"
        entry["seed"] = head + tail

    write_config(config_path, data)
    note = "allowed everywhere; main_menu set to 0" if mute_menu else "allowed everywhere"
    return "{} added as bit {} of {} ({})".format(code, count, count, note)


# ---------------------------------------------------------------------- options


def enable_pack(options_path, entry):
    if not options_path.exists():
        return "options.txt not found"
    original = options_path.read_text(encoding="utf-8", errors="replace")
    lines = original.splitlines()
    for index, line in enumerate(lines):
        if not line.startswith("resourcePacks:"):
            continue
        payload = line[len("resourcePacks:"):]
        try:
            packs = json.loads(payload)
        except ValueError:
            return "options.txt resourcePacks line is not JSON"
        if not isinstance(packs, list):
            return "options.txt resourcePacks line is not a list"
        if entry in packs:
            return "already enabled"
        packs.append(entry)
        lines[index] = "resourcePacks:" + json.dumps(packs, separators=(",", ":"))
        text = "\n".join(lines)
        if original.endswith(("\n", "\r")):
            text += "\n"
        try:
            shutil.copy2(options_path, options_path.with_name(options_path.name + ".bak"))
            options_path.write_text(text, encoding="utf-8")
        except OSError as exc:
            return "could not write options.txt ({})".format(exc)
        return "enabled"
    return "options.txt has no resourcePacks line"


# ------------------------------------------------------------------------- main


def read_line(prompt):
    try:
        return input(prompt).strip()
    except (EOFError, KeyboardInterrupt):
        print()
        raise SystemExit("Cancelled. Nothing was changed.")


def strip_quotes(text):
    return text.strip().strip('"').strip("'")


def parse_args(argv):
    parser = argparse.ArgumentParser(
        description="Convert an audio file and install it as a MAS track."
    )
    parser.add_argument("audio", nargs="?", help="source audio file (any format ffmpeg reads)")
    parser.add_argument("--code", help="music code, MAS-XXX-0000 (default: next free MAS-AMB)")
    parser.add_argument("--title", help="display title (default: from the file name)")
    parser.add_argument("--author", default="", help="attribution (optional)")
    parser.add_argument("--priority", type=int, default=30,
                        help="selection priority, higher wins (default: 30)")
    parser.add_argument("--run-dir", default=None,
                        help="Minecraft run directory (default: <project>/run)")
    parser.add_argument("--pack", default="mf-mas",
                        help="resource pack folder name under run/resourcepacks (default: mf-mas)")
    parser.add_argument("--no-enable", action="store_true",
                        help="do not touch options.txt; enable the pack in game yourself")
    parser.add_argument("--force", action="store_true",
                        help="overwrite an existing track with the same code")
    return parser.parse_args(argv)


def main(argv=None):
    args = parse_args(argv)
    run_dir = Path(args.run_dir).expanduser() if args.run_dir else PROJECT_ROOT / "run"
    run_dir = run_dir.resolve()
    config_path = run_dir / "config" / "mortal-form" / "mas-seeds.json"
    options_path = run_dir / "options.txt"

    source_text = args.audio or read_line("Audio file: ")
    source = Path(strip_quotes(source_text)).expanduser()
    if not source.is_file():
        raise SystemExit("No such file: {}".format(source))

    ffmpeg = find_ffmpeg()
    if ffmpeg is None and source.suffix.lower() != ".ogg":
        raise SystemExit(
            "ffmpeg was not found. Install it (winget install Gyan.FFmpeg) or pass an "
            "Ogg Vorbis file."
        )

    codes = read_codes(run_dir)

    default_code = next_code(codes, "AMB")
    if args.code:
        code = args.code.strip().upper()
    else:
        code = read_line("Code [{}]: ".format(default_code)).upper() or default_code
    if not CODE_PATTERN.match(code):
        raise SystemExit("'{}' is not a valid code; expected MAS-XXX-0000.".format(code))

    default_title = source.stem.replace("_", " ").replace("-", " ").strip().title()
    if args.title:
        title = args.title.strip()
    else:
        title = read_line("Title [{}]: ".format(default_title)).strip() or default_title
    if not title:
        raise SystemExit("A title is required.")

    lower_code = code.lower()
    pack_dir = run_dir / "resourcepacks" / args.pack
    descriptor_path = pack_dir / "assets" / "mortal-form" / "mas" / "tracks" / (lower_code + ".json")
    audio_path = pack_dir / "assets" / "mortal-form" / "sounds" / "mas" / "tracks" / (lower_code + ".ogg")

    owners = codes.get(code, [])
    outside = [path for path in owners if pack_dir not in path.parents]
    if outside:
        raise SystemExit(
            "{} is already declared outside {}:\n  {}\n"
            "Pick another code; --force only replaces this tool's own pack.".format(
                code, pack_dir, "\n  ".join(str(path) for path in outside))
        )
    if (owners or descriptor_path.exists() or audio_path.exists()) and not args.force:
        answer = read_line("{} already exists in the pack. Overwrite? [y/N]: ".format(code)).lower()
        if answer not in ("y", "yes"):
            raise SystemExit("Nothing was changed.")

    pack_meta = pack_dir / "pack.mcmeta"
    if not pack_meta.exists():
        pack_meta.parent.mkdir(parents=True, exist_ok=True)
        pack_meta.write_text(
            json.dumps(
                {"pack": {"pack_format": RESOURCE_PACK_FORMAT,
                          "description": "Mortal Form - MAS tracks"}},
                indent=2,
            ) + "\n",
            encoding="utf-8",
        )

    audio_path.parent.mkdir(parents=True, exist_ok=True)
    if ffmpeg is not None:
        with tempfile.TemporaryDirectory(dir=str(audio_path.parent)) as temporary:
            converted = Path(temporary) / (lower_code + ".ogg")
            print("Converting {} ...".format(source.name))
            convert(ffmpeg, source, converted)
            if not converted.is_file() or converted.stat().st_size == 0:
                raise SystemExit("ffmpeg produced no audio.")
            shutil.move(str(converted), str(audio_path))
    else:
        # ffmpeg is absent and the source is already .ogg: accept it as-is.
        shutil.copy2(source, audio_path)

    require_ogg_vorbis(audio_path)

    seconds = None
    if ffmpeg is not None:
        try:
            seconds = probe_duration(ffmpeg, audio_path)
        except (OSError, subprocess.TimeoutExpired):
            seconds = None
    if seconds is None or seconds <= 0:
        seconds = 240.0
        print("warning: could not read the duration; assuming 4:00")
    length_ticks = max(1, int(round(seconds * 20)))

    descriptor = {
        "code": code,
        "title": title,
        "author": args.author.strip(),
        "lengthTicks": length_ticks,
        "loop": False,
        "fadeInTicks": 60,
        "fadeOutTicks": 120,
        "volume": 0.7,
        "priority": args.priority,
        "weight": 1.0,
        "conditions": {},
        "contentHash": hashlib.sha1(audio_path.read_bytes()).hexdigest(),
    }
    descriptor_path.parent.mkdir(parents=True, exist_ok=True)
    descriptor_path.write_text(json.dumps(descriptor, indent=2) + "\n", encoding="utf-8")

    seed_note = register_in_seeds(config_path, run_dir, code, mute_menu=True)

    if args.no_enable:
        enable_note = "not touched (--no-enable)"
    else:
        enable_note = enable_pack(options_path, "file/" + args.pack)

    minutes, remainder = divmod(int(round(seconds)), 60)
    print("")
    print("Installed {}".format(code))
    print("  title       {} ({}:{:02d}, {} ticks, priority {})".format(
        title, minutes, remainder, length_ticks, args.priority))
    print("  descriptor  {}".format(descriptor_path))
    print("  audio       {} ({:.1f} MB)".format(audio_path, audio_path.stat().st_size / 1048576.0))
    print("  resource    {} -> {}".format("file/" + args.pack, enable_note))
    print("  seeds       {}".format(seed_note))
    print("")
    print("The track is eligible everywhere except the title screen. Run "
          "tools/seed_wizard.py")
    print("to choose each location's bits. Start Minecraft (or press F3+T if it is "
          "already running")
    print("with the pack enabled) and watch for:")
    print("  MAS registry loaded: 2 track(s)")
    print("  MAS location: game_start - seed \"...\" allows ...")
    return 0


if __name__ == "__main__":
    sys.exit(main())

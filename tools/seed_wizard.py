#!/usr/bin/env python3
"""MAS permission-seed wizard.

Walks every location in ``run/config/mortal-form/mas-seeds.json`` and asks one
question per track: may this track play here?  The answer becomes that
location's 1/0 seed, in the exact bit order of the file's ``"tracks"`` array.

    python tools/seed_wizard.py            # interview and save
    python tools/seed_wizard.py --print    # show the current table, write nothing

No dependencies, no game launch, no network.  The file is backed up to
``mas-seeds.json.bak`` before it is overwritten, and a corrupt file is never
touched.
"""

import argparse
import json
import re
import shutil
import sys
from pathlib import Path

PROJECT_ROOT = Path(__file__).resolve().parent.parent
DEFAULT_CONFIG = PROJECT_ROOT / "run" / "config" / "mortal-form" / "mas-seeds.json"

# Track titles are user data; never crash a prompt because the console is cp1252.
for _stream in (sys.stdout, sys.stderr):
    if hasattr(_stream, "reconfigure"):
        try:
            _stream.reconfigure(encoding="utf-8", errors="replace")
        except (OSError, ValueError):
            pass

# Mirrors morltal.mas.seed.LocationRule.defaults(bitCount). Keep the order.
DEFAULT_LOCATIONS = (
    ("main_menu", {"inWorld": False}),
    ("game_start", {"inWorld": True, "worldTicks": {"max": 600}}),
    ("sleeping", {"inWorld": True, "situation": ["SLEEPING"]}),
    ("combat", {"inWorld": True, "situation": ["COMBAT"]}),
    ("in_game_menu", {"inWorld": True, "screen": True}),
    ("mining", {"inWorld": True, "situation": ["MINING"]}),
    ("cave", {"inWorld": True, "y": {"max": 59}}),
    ("storm", {"inWorld": True, "weather": ["THUNDER"]}),
    ("rain", {"inWorld": True, "weather": ["RAIN"]}),
    ("underwater", {"inWorld": True, "inWater": True}),
    ("night", {"inWorld": True, "night": True}),
    ("day", {"inWorld": True, "night": False}),
    ("default", {}),
)

DESCRIPTOR_PATTERNS = (
    "src/main/resources/assets/*/mas/tracks/*.json",
    "run/resourcepacks/*/assets/*/mas/tracks/*.json",
)

SITUATIONS = ("COMBAT", "MINING", "SLEEPING", "MENU", "IDLE")
WEATHERS = ("clear", "rain", "thunder")
CODE_PATTERN = re.compile(r"^MAS-[A-Z]{3}-[0-9]{4}$")
RANGE_PATTERN = re.compile(r"^(-?\d+)\s*(?:\.\.|-|to)\s*(-?\d+)$")

# Returned by the optional-condition prompts so "q" never looks like "no answer".
CANCEL = object()


# --------------------------------------------------------------------------- IO


def load_config(path):
    """Read the JSON document, or exit with a readable message. Never guesses."""
    try:
        text = path.read_text(encoding="utf-8")
    except OSError as exc:
        raise SystemExit("Could not read {}: {}".format(path, exc))
    try:
        data = json.loads(text)
    except ValueError as exc:
        raise SystemExit(
            "{} is not valid JSON: {}\nFix it first; nothing was written.".format(path, exc)
        )
    if not isinstance(data, dict):
        raise SystemExit("{}: the root must be a JSON object.".format(path))
    return data


def write_config(path, data):
    """Pretty-print with a trailing newline, keeping a one-level backup."""
    path.parent.mkdir(parents=True, exist_ok=True)
    if path.exists():
        shutil.copy2(path, path.with_name(path.name + ".bak"))
    text = json.dumps(data, indent=2, ensure_ascii=False) + "\n"
    path.write_text(text, encoding="utf-8")


def fresh_config():
    return {
        "tracks": [],
        "locations": [
            {"name": name, "when": when, "seed": "1"} for name, when in DEFAULT_LOCATIONS
        ],
    }


# ------------------------------------------------------------------------ seeds


def seed_parts(raw, count):
    """Return (head of exactly ``count`` bits, untouched tail, invalid characters).

    The game ignores whitespace inside a seed. Anything that is not 0 or 1 makes
    the rule invalid, so the wizard replaces it with an allowed bit and says so.
    """
    text = "".join(("" if raw is None else str(raw)).split())
    bad = sorted({char for char in text if char not in "01"})
    if bad:
        text = "".join(char if char in "01" else "1" for char in text)
    head = text[:count].ljust(count, "1")
    tail = text[count:]
    return head, tail, bad


def compact(when):
    try:
        return json.dumps(when, separators=(",", ":"), ensure_ascii=False)
    except (TypeError, ValueError):
        return str(when)


# ----------------------------------------------------------------------- tracks


def read_descriptor(path):
    try:
        data = json.loads(path.read_text(encoding="utf-8"))
    except (OSError, ValueError):
        return None
    if not isinstance(data, dict):
        return None
    code = data.get("code")
    if not isinstance(code, str) or not code.strip():
        return None
    title = data.get("title")
    if not isinstance(title, str) or not title.strip():
        title = code.strip()
    return code.strip(), title.strip()


def track_table(config_order):
    """Config order first (it is the bit order), then installed codes not listed."""
    titles = {}
    installed = []
    for pattern in DESCRIPTOR_PATTERNS:
        for path in sorted(PROJECT_ROOT.glob(pattern)):
            found = read_descriptor(path)
            if found is None:
                continue
            code, title = found
            titles.setdefault(code, title)
            if code not in installed:
                installed.append(code)

    table = [(code, titles.get(code, "(descriptor not found)")) for code in config_order]
    for code in sorted(installed):
        if code not in config_order:
            table.append((code, titles[code]))
    return table


# --------------------------------------------------------------------- prompts


def read_line(prompt):
    try:
        return input(prompt).strip()
    except (EOFError, KeyboardInterrupt):
        print()
        return "q"


def ask_yes_no(prompt, default=True):
    hint = "Y/n" if default else "y/N"
    while True:
        answer = read_line("{} [{}]: ".format(prompt, hint)).lower()
        if answer == "q":
            return None
        if not answer:
            return default
        if answer in ("y", "yes"):
            return True
        if answer in ("n", "no"):
            return False


def ask_tristate(prompt):
    """None = no constraint, True/False = the boolean condition."""
    while True:
        answer = read_line("{} [y/n/Enter=any]: ".format(prompt)).lower()
        if answer == "q":
            return CANCEL
        if not answer:
            return None
        if answer in ("y", "yes"):
            return True
        if answer in ("n", "no"):
            return False


def ask_choice_list(prompt, choices):
    allowed = {choice.lower(): choice for choice in choices}
    while True:
        answer = read_line("{} (comma separated, blank=none): ".format(prompt))
        if not answer:
            return []
        if answer == "q":
            return CANCEL
        picked = []
        bad = []
        for piece in answer.replace(" ", ",").split(","):
            piece = piece.strip()
            if not piece:
                continue
            match = allowed.get(piece.lower())
            if match is None:
                bad.append(piece)
            elif match not in picked:
                picked.append(match)
        if bad:
            print("  unknown: {} - choose from {}".format(", ".join(bad), ", ".join(choices)))
            continue
        return picked


def ask_string_list(prompt):
    answer = read_line("{} (comma separated, blank=none): ".format(prompt))
    if not answer:
        return []
    if answer == "q":
        return CANCEL
    values = []
    for piece in answer.split(","):
        piece = piece.strip()
        if piece and piece not in values:
            values.append(piece)
    return values


def ask_range(prompt):
    """None, an int for an exact value, or {"min": n} / {"max": n} / {"min","max"}."""
    while True:
        answer = read_line("{} (e.g. 64, \"max 59\", \"40-120\"; blank=any): ".format(prompt))
        if not answer:
            return None
        if answer == "q":
            return CANCEL
        text = answer.lower().replace(" ", "")
        if text.startswith("max"):
            number = text[3:]
            if re.fullmatch(r"-?\d+", number):
                return {"max": int(number)}
        elif text.startswith("min"):
            number = text[3:]
            if re.fullmatch(r"-?\d+", number):
                return {"min": int(number)}
        elif re.fullmatch(r"-?\d+", text):
            return int(text)
        else:
            match = RANGE_PATTERN.match(text)
            if match:
                low, high = int(match.group(1)), int(match.group(2))
                if low > high:
                    low, high = high, low
                return {"min": low, "max": high}
        print("  ? use a number, \"min N\", \"max N\" or \"A-B\"")


# ------------------------------------------------------------------ bit editor


def edit_bits(tracks, head):
    """Ask per track. Returns the new head, or None when the user quits."""
    bits = list(head)
    index = 0
    while index < len(bits):
        code, title = tracks[index]
        answer = read_line(
            "  {:>2}. {} ({}) [{}]  1=yes 0=no Enter=keep a=all x=none s=skip q=quit: ".format(
                index + 1, title, code, bits[index]
            )
        ).lower()

        if not answer:
            index += 1
        elif answer in ("1", "y", "yes"):
            bits[index] = "1"
            index += 1
        elif answer in ("0", "n", "no"):
            bits[index] = "0"
            index += 1
        elif answer == "a":
            for position in range(index, len(bits)):
                bits[position] = "1"
            break
        elif answer == "x":
            for position in range(index, len(bits)):
                bits[position] = "0"
            break
        elif answer == "s":
            print("  keeping the answers given so far for this location")
            break
        elif answer == "q":
            return None
        else:
            print("  ? type 1, 0, a, x, s or q")

    return "".join(bits)


# --------------------------------------------------------------- new locations


def build_location(existing_names, track_count):
    print("\nNew location")
    while True:
        name = read_line("  name (blank = cancel): ")
        if name == "q" or not name:
            return None
        if name.lower() in existing_names:
            print("  that name already exists")
            continue
        break

    when = {}
    value = ask_tristate("  only while a world is loaded?")
    if value is CANCEL:
        return None
    if value is not None:
        when["inWorld"] = value
    value = ask_tristate("  only while a screen is open?")
    if value is CANCEL:
        return None
    if value is not None:
        when["screen"] = value
    value = ask_range("  worldTicks range?")
    if value is CANCEL:
        return None
    if value is not None:
        when["worldTicks"] = value

    situations = ask_choice_list("  situations?", SITUATIONS)
    if situations is CANCEL:
        return None
    if situations:
        when["situation"] = situations
    weather = ask_choice_list("  weather?", WEATHERS)
    if weather is CANCEL:
        return None
    if weather:
        when["weather"] = weather
    biomes = ask_string_list("  biomes? (ids or #tags)")
    if biomes is CANCEL:
        return None
    if biomes:
        when["biomes"] = biomes
    dimensions = ask_string_list("  dimensions?")
    if dimensions is CANCEL:
        return None
    if dimensions:
        when["dimension"] = dimensions
    value = ask_range("  y range?")
    if value is CANCEL:
        return None
    if value is not None:
        when["y"] = value
    value = ask_range("  light range?")
    if value is CANCEL:
        return None
    if value is not None:
        when["light"] = value
    value = ask_range("  dayTime range?")
    if value is CANCEL:
        return None
    if value is not None:
        when["dayTime"] = value
    value = ask_tristate("  only at night?")
    if value is CANCEL:
        return None
    if value is not None:
        when["night"] = value
    value = ask_tristate("  only while touching water?")
    if value is CANCEL:
        return None
    if value is not None:
        when["inWater"] = value

    return {"name": name, "when": when, "seed": "1" * track_count}


def insert_location(locations, location):
    """Insert before the catch-all, so a new row is reachable."""
    for index, entry in enumerate(locations):
        if isinstance(entry, dict) and str(entry.get("name", "")).strip().lower() == "default":
            locations.insert(index, location)
            return
    locations.append(location)


# ------------------------------------------------------------------------- main


def parse_args(argv):
    parser = argparse.ArgumentParser(
        description="Interview for MAS permission seeds and write mas-seeds.json."
    )
    parser.add_argument(
        "--config",
        default=None,
        help="path to mas-seeds.json (default: run/config/mortal-form/mas-seeds.json)",
    )
    parser.add_argument(
        "--print",
        dest="print_only",
        action="store_true",
        help="show the current table and exit; write nothing",
    )
    return parser.parse_args(argv)


def print_tracks(tracks):
    print("Tracks, in bit order (leftmost seed character = first row):")
    if not tracks:
        print("  (none yet - install a track or list one under \"tracks\")")
        return
    width = max(len(code) for code, _ in tracks)
    for index, (code, title) in enumerate(tracks, 1):
        print("  {:>2}  {}  {}".format(index, code.ljust(width), title))


def print_table(locations, tracks):
    name_width = max([len("location")] + [len(str(entry.get("name", "?")))
                                         for entry in locations if isinstance(entry, dict)])
    seed_width = max(len("seed"), len(tracks))
    print("")
    print("{:>3}  {}  {}  {}".format("#", "location".ljust(name_width),
                                     "seed".ljust(seed_width), "allows"))
    for index, entry in enumerate(locations, 1):
        if not isinstance(entry, dict):
            print("{:>3}  {}  (not an object - untouched)".format(index, "?".ljust(name_width)))
            continue
        name = str(entry.get("name", "?"))
        head, _, _ = seed_parts(entry.get("seed", ""), len(tracks))
        print("{:>3}  {}  {}  {}/{}".format(index, name.ljust(name_width),
                                            head.ljust(seed_width), head.count("1"), len(tracks)))


def main(argv=None):
    args = parse_args(argv)
    config_path = Path(args.config).expanduser() if args.config else DEFAULT_CONFIG
    exists = config_path.exists()

    data = load_config(config_path) if exists else fresh_config()

    raw_tracks = data.get("tracks")
    if raw_tracks is None:
        order = []
    elif isinstance(raw_tracks, list):
        order = []
        seen = set()
        for code in raw_tracks:
            if not isinstance(code, str):
                continue
            code = code.strip()
            if code and code not in seen:
                seen.add(code)
                order.append(code)
    else:
        raise SystemExit("'tracks' in {} must be an array of codes.".format(config_path))

    tracks = track_table(order)
    for code, _ in tracks:
        if not CODE_PATTERN.match(code):
            print("warning: '{}' is not a valid code (MAS-XXX-0000)".format(code))

    locations = data.get("locations")
    if locations is None:
        locations = []
        data["locations"] = locations
    if not isinstance(locations, list):
        raise SystemExit("'locations' in {} must be an array.".format(config_path))

    print("")
    print("MORTALFORM - MAS seed wizard")
    print("Config: {}{}".format(config_path, "" if exists else "  (new file)"))
    print("")
    print_tracks(tracks)
    print("")
    print("Locations are checked top to bottom; the FIRST matching rule applies.")
    print("1 = that track may play there, 0 = it may not. Nothing is muted by default.")

    for entry in locations:
        if not isinstance(entry, dict) or not str(entry.get("name", "")).strip():
            print("warning: a location without a name will be left untouched")
            continue
        _, _, bad = seed_parts(entry.get("seed", ""), len(tracks))
        if bad:
            print("warning: {} seed contains {} - replaced with 1".format(
                entry.get("name"), "".join(bad)))

    if args.print_only:
        print_table(locations, tracks)
        print("")
        print("(read-only run - nothing written)")
        return 0

    if not tracks:
        print("")
        print("No tracks found. Install one with tools/import_track.py or add a code")
        print("under \"tracks\" first; a seed needs a track to point at.")
        return 1

    for position, entry in enumerate(list(locations), 1):
        if not isinstance(entry, dict) or not str(entry.get("name", "")).strip():
            continue
        name = str(entry.get("name")).strip()
        when = entry.get("when")
        if when is None:
            when = {}
        head, tail, _ = seed_parts(entry.get("seed", ""), len(tracks))

        print("")
        print("[{}/{}] {}   when {}".format(position, len(locations), name, compact(when)))
        if not isinstance(when, dict):
            print("  warning: 'when' is not an object; the game will reject this rule")
        result = edit_bits(tracks, head)
        if result is None:
            print("\nAborted. Nothing was written.")
            return 0
        entry["seed"] = result + tail
        print("  = \"{}\"  ({}/{} allowed)".format(entry["seed"], result.count("1"), len(tracks)))

    existing_names = {str(entry.get("name", "")).strip().lower()
                      for entry in locations if isinstance(entry, dict)}
    while True:
        add = ask_yes_no("\nAdd a new location?", default=False)
        if add is None:
            print("\nAborted. Nothing was written.")
            return 0
        if not add:
            break
        location = build_location(existing_names, len(tracks))
        if location is None:
            break
        print("")
        print("New location {}   when {}".format(location["name"], compact(location["when"])))
        result = edit_bits(tracks, location["seed"])
        if result is None:
            print("\nAborted. Nothing was written.")
            return 0
        location["seed"] = result
        insert_location(locations, location)
        existing_names.add(location["name"].lower())
        print("  = \"{}\"  ({}/{} allowed)".format(location["seed"], result.count("1"),
                                                     len(tracks)))

    print_table(locations, tracks)

    confirmed = ask_yes_no("\nSave to {}?".format(config_path))
    if confirmed is None:
        print("Aborted. Nothing was written.")
        return 0
    if not confirmed:
        print("Nothing was written.")
        return 0

    data["tracks"] = [code for code, _ in tracks]
    data["locations"] = locations
    try:
        write_config(config_path, data)
    except OSError as exc:
        raise SystemExit("Could not write {}: {}".format(config_path, exc))

    print("")
    print("Saved {} ({} tracks, {} locations)".format(config_path, len(tracks), len(locations)))
    if exists:
        print("Backup: {}.bak".format(config_path))
    print("In game: press F3+T to reload, or restart. The game rewrites mas-seeds.txt.")
    return 0


if __name__ == "__main__":
    sys.exit(main())

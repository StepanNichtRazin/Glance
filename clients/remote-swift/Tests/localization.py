"""Check the localized resources shipped by the built client."""
import json
from pathlib import Path
import re
import subprocess


ROOT = Path(__file__).resolve().parents[1]
CONTENTS = ROOT / "build" / "Glance Remote.app" / "Contents"


def plist(path):
    data = subprocess.check_output(["plutil", "-convert", "json", "-o", "-", str(path)])
    return json.loads(data)


def strings(language, name):
    relative = Path(f"{language}.lproj", f"{name}.strings")
    source = ROOT / "Resources" / relative
    built = CONTENTS / "Resources" / relative
    assert built.read_bytes() == source.read_bytes(), f"Rebuild stale resource {relative}"
    entries = plist(built)
    assert all(value.strip() for value in entries.values()), f"Empty translation in {relative}"
    return entries


def main():
    info = plist(CONTENTS / "Info.plist")
    assert info["CFBundleDevelopmentRegion"] == "en"
    keys = {
        key
        for path in (ROOT / "Sources").glob("*.swift")
        for key in re.findall(r'String\(localized: "([^"]+)"\)', path.read_text())
    }
    descriptions = {key for key in info if key.endswith("UsageDescription")}
    assert "NSLocalNetworkUsageDescription" in descriptions
    for language in ("en", "ru"):
        labels = strings(language, "Localizable")
        prompts = strings(language, "InfoPlist")
        assert labels.keys() == keys, (language, labels.keys() ^ keys)
        assert prompts.keys() == descriptions, (language, prompts.keys() ^ descriptions)
        for key, label in labels.items():
            placeholders = ["%@"] if key in {"wake.probeError", "server.via"} else []
            assert re.findall(r"%.", label) == placeholders, (language, key)
        if language == "en":
            assert all(info[key] == prompts[key] for key in descriptions)
    print(f"English and Russian resources verified ({len(keys)} labels and {len(descriptions)} prompts)")


if __name__ == "__main__":
    main()

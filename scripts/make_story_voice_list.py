#!/usr/bin/env python3
"""Every sentence spoken by the pop-up books and the evening story, per language.

Reads app/src/main/assets/stories/<lang>.json and writes scripts/story_voice_lines.json:
{"en": ["...", ...], "fr": [...], ...}. Titles are included (they are read aloud on the cover).
The clips belong to the soft voice ("s_<key>.ogg"); until they exist the phone's own voice reads the text.
Run it again after changing a story text; StoryTextTest checks that the list is up to date.
"""
import json
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent
LANGS = ["en", "fr", "it", "es", "ru"]


def texts(node):
    if isinstance(node, str):
        yield " ".join(node.split())
    elif isinstance(node, dict):
        for value in node.values():
            yield from texts(value)
    else:
        for value in node:
            yield from texts(value)


out = {}
for lang in LANGS:
    data = json.loads((ROOT / f"app/src/main/assets/stories/{lang}.json").read_text(encoding="utf-8"))
    out[lang] = list(dict.fromkeys(texts(data)))
target = ROOT / "scripts/story_voice_lines.json"
target.write_text(json.dumps(out, ensure_ascii=False, indent=1) + "\n", encoding="utf-8", newline="\n")
print({lang: (len(lines), sum(map(len, lines))) for lang, lines in out.items()})

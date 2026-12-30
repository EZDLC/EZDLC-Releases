import re
import subprocess
import sys
from pathlib import Path

SECTION_PREFIXES = ("✔️", "⚠️", "❌", "❗️", "❗")
SECTION_PREFIX_MAP = {
    "✔️": "[+]",
    "⚠️": "[/]",
    "❌": "[-]",
}
EMOJI_PATTERN = re.compile(
    "["
    "\U0001F300-\U0001FAFF"
    "\u2600-\u27BF"
    "\u2B00-\u2BFF"
    "\uFE0E\uFE0F"
    "]+",
    flags=re.UNICODE,
)


def strip_emoji(text: str) -> str:
    return re.sub(r"\s{2,}", " ", EMOJI_PATTERN.sub("", text)).strip()


def format_section_heading(stripped: str) -> str:
    prefix = ""
    for emoji, tag in SECTION_PREFIX_MAP.items():
        if stripped.startswith(emoji):
            prefix = tag + " "
            break

    cleaned = strip_emoji(stripped.rstrip(":"))
    if not prefix:
        lower = cleaned.lower()
        if lower.startswith("добавлено"):
            prefix = "[+] "
        elif lower.startswith("изменено"):
            prefix = "[/] "
        elif lower.startswith("удалено"):
            prefix = "[-] "

    return f"## {prefix}{cleaned}"


def read_clipboard() -> str:
    try:
        res = subprocess.run(
            ["powershell", "-NoProfile", "-Command", "Get-Clipboard -Raw"],
            capture_output=True,
            text=True,
            encoding="utf-8",
            check=False,
        )
        return res.stdout or ""
    except Exception:
        return ""


def convert_to_markdown(raw: str) -> str:
    lines = raw.replace("\r\n", "\n").replace("\u00a0", " ").split("\n")
    out: list[str] = []
    in_section = False

    for index, raw_line in enumerate(lines):
        stripped = raw_line.strip()
        if not stripped:
            if out and out[-1] != "":
                out.append("")
            continue

        if index == 0 and (stripped.startswith("⚡") or "Обновление" in stripped):
            out.append(f"# {strip_emoji(stripped)}")
            continue

        if stripped.startswith(SECTION_PREFIXES):
            if out and out[-1] != "":
                out.append("")
            out.append(format_section_heading(stripped))
            in_section = True
            continue

        bullet_match = re.match(r"^(\s*)[·•]\s+(.*)$", raw_line)
        if bullet_match:
            indent_len = len(bullet_match.group(1))
            content = strip_emoji(bullet_match.group(2))

            is_tag_item = content.startswith(("[+]", "[/]", "[-]", "[!]"))
            if content.endswith(":") and not is_tag_item:
                label = content.rstrip(":")
                if indent_len <= 2:
                    if out and out[-1] != "":
                        out.append("")
                    out.append(f"### {label}")
                else:
                    out.append(f"- **{label}**")
                continue

            if indent_len >= 5:
                out.append(f"  - {content}")
            else:
                out.append(f"- {content}")
            continue

        cleaned = strip_emoji(stripped)
        if cleaned:
            out.append(cleaned)

    while out and out[-1] == "":
        out.pop()

    return "\n".join(out) + "\n"


def main() -> int:
    if len(sys.argv) > 1:
        raw = Path(sys.argv[1]).read_text(encoding="utf-8")
    elif not sys.stdin.isatty():
        raw = sys.stdin.read()
    else:
        raw = read_clipboard()

    if not raw.strip():
        print("Clipboard/input is empty. Copy changelog or pass a file path.")
        return 1

    md = convert_to_markdown(raw)
    target = Path(__file__).resolve().parent / "CHANGELOG.md"
    target.write_text(md, encoding="utf-8")
    print(f"Updated {target}")
    return 0


if __name__ == "__main__":
    raise SystemExit(main())

#!/usr/bin/env python3
import datetime
import re
import subprocess
import sys

version, prev, repo = sys.argv[1], sys.argv[2], sys.argv[3].rstrip("/")

rng = f"{prev}..HEAD" if prev else "HEAD"
raw = subprocess.check_output(
    ["git", "log", "--no-merges", "--pretty=format:%H%x1f%s%x1f%b%x1e", rng],
    text=True,
)

SECTIONS = [
    ("breaking", "Breaking Changes"),
    ("feat", "New Features"),
    ("fix", "Bug Fixes"),
    ("perf", "Performance"),
    ("refactor", "Improvements"),
    ("style", "Improvements"),
    ("docs", "Documentation"),
    ("build", "Build and CI"),
    ("ci", "Build and CI"),
    ("chore", "Build and CI"),
    ("test", "Build and CI"),
    ("other", "Other Changes"),
]
ORDER = []
for _, label in SECTIONS:
    if label not in ORDER:
        ORDER.append(label)
LABEL = dict(SECTIONS)

conv = re.compile(r"^(\w+)(?:\(([^)]*)\))?(!)?:\s*(.+)$")
groups = {label: [] for label in ORDER}

for entry in raw.split("\x1e"):
    entry = entry.strip("\n")
    if not entry:
        continue
    sha, subject, body = (entry.split("\x1f") + ["", ""])[:3]
    subject = subject.strip()
    if "[skip ci]" in subject or subject.startswith("chore(release)"):
        continue
    m = conv.match(subject)
    if m:
        kind, scope, bang, text = m.group(1).lower(), (m.group(2) or "").strip(), m.group(3), m.group(4).strip()
        if kind not in LABEL:
            kind = "other"
    else:
        kind, scope, bang, text = "other", "", None, subject
    if bang or "BREAKING CHANGE" in body:
        kind = "breaking"
    line = "* "
    if scope:
        line += f"**{scope}:** "
    line += f"{text} ([{sha[:7]}]({repo}/commit/{sha}))"
    groups[LABEL[kind]].append(line)

title = f"[{version}]({repo}/compare/{prev}...V{version})" if prev else version
out = [f"## {title} ({datetime.datetime.now(datetime.timezone.utc):%Y-%m-%d})"]
any_items = False
for label in ORDER:
    items = groups[label]
    if not items:
        continue
    any_items = True
    out.append(f"\n### {label}\n")
    out.extend(items)
if not any_items:
    out.append("\nNo user-facing changes.")
print("\n".join(out))

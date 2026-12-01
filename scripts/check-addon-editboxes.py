#!/usr/bin/env python3
"""Fail closed on EditBoxes outside the add-on's explicit hidden-parent idiom."""

import re
import sys
from pathlib import Path


def code_only(source):
    # Keep offsets/newlines, but prevent comments and string contents from
    # masquerading as calls. Only the literal frame type matters below.
    tokens = r'--\[(=*)\[.*?\]\1\]|--[^\n]*|\[(=*)\[.*?\]\2\]|"(?:\\.|[^"\\])*"|\'(?:\\.|[^\'\\])*\''

    def mask(match):
        value = match.group()
        if value in ('"EditBox"', "'EditBox'"):
            return value
        return re.sub(r"[^\n]", " ", value)

    return re.sub(tokens, mask, source, flags=re.DOTALL)


def violations(path):
    code = code_only(path.read_text())
    for call in re.finditer(r'\bCreateFrame\s*\(\s*[\"\']EditBox[\"\']', code):
        line = code.count("\n", 0, call.start()) + 1
        assignment = re.search(r'(\w+)\s*=\s*$', code[:call.start()])
        arguments = re.match(
            # name, parent, then an optional template such as "InputBoxTemplate".
            r'\s*,\s*[^,()]*,\s*([A-Za-z_]\w*)\s*(?:,[^,()]*)?\)', code[call.end():]
        )
        parent = arguments.group(1) if arguments else None
        visibility = list(re.finditer(
            rf'\b{re.escape(parent)}\s*:\s*(Hide|Show)\s*\(\s*\)',
            code[:call.start()],
        )) if parent else []
        hidden = visibility and visibility[-1].group(1) == "Hide"
        # Include the creation line and the next five physical source lines.
        nearby = "\n".join(code.splitlines()[line - 1:line + 5])
        autofocus = assignment and re.search(
            rf'\b{re.escape(assignment.group(1))}\s*:\s*SetAutoFocus\s*\(\s*false\s*\)',
            nearby[call.start() - code.rfind("\n", 0, call.start()) - 1:],
        )
        if not hidden or not autofocus:
            yield f"{path}:{line}: EditBox needs a hidden parent and SetAutoFocus(false) within 5 lines"


if __name__ == "__main__":
    errors = [error for path in sorted(Path("addon").rglob("*.lua"))
              for error in violations(path)]
    for error in errors:
        print(error, file=sys.stderr)
    sys.exit(bool(errors))

#!/usr/bin/env python3
"""Claude Code hook (RC-128): asks before any git push except a plain push of
an RC- ticket branch to origin, which automatic runs need. Everything else
about permissions, such as the force-push block, is in settings.json.

Reads the tool call as JSON on stdin. Prints an "ask" decision, or nothing to
leave the call to the normal permission rules. When in doubt, it asks.
"""
import json
import re
import sys

# "git push", also with options before the subcommand, such as "git -C dir push".
PUSH = re.compile(r"\bgit(?:\s+-\S+(?:\s+[^\s-]\S*)?)*\s+push\b")
# Only the branch itself, with nothing after it but the end, another command or a redirect.
TICKET_BRANCH = re.compile(
    r"git push(?: -u| --set-upstream)? origin RC-\d+-[A-Za-z0-9-]+(?=[ \t]*(?:$|[;&|\n]|2>&1))"
)


def needs_asking(command: str) -> bool:
    return any(not TICKET_BRANCH.match(command, push.start()) for push in PUSH.finditer(command))


def main() -> None:
    try:
        ask = needs_asking(json.load(sys.stdin)["tool_input"]["command"])
    except Exception:
        ask = True
    if ask:
        print(json.dumps({
            "hookSpecificOutput": {
                "hookEventName": "PreToolUse",
                "permissionDecision": "ask",
                "permissionDecisionReason": "Only a plain push of an RC-<n>-… branch to origin goes without asking.",
            }
        }))


if __name__ == "__main__":
    main()

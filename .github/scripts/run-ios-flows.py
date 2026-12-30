#!/usr/bin/env python3
"""Runs the Maestro flows on the iOS simulator, a second time if need be (RC-135).

The simulator sometimes cancels a touch before it ends, so a tap is lost and a
flow fails although the app works. backboardd logs that in the flow's
device-simulator.log. When the log of a flow that failed has such a line, all
failed flows run once more: one that stopped early can make others fail. Other
failures are never tried again, since that would hide real bugs.

  run-ios-flows.py run <maestro output folder> <maestro arguments…>
      Runs `maestro <arguments>` on app/maestro. A second run's output goes in
      second-run/ in that folder. Ends with 1 when a flow failed for good.
  run-ios-flows.py decide <maestro output folder>
      Only says what `run` would do after a run with that output, as
      "rerun: <reason>" or "leave: <reason>", then names the failed flows.

test/ios-flows-test.sh tests it on saved logs.
"""
import os
import pathlib
import subprocess
import sys
import xml.etree.ElementTree as ElementTree

FLOWS = "app/maestro"


def read_results(output):
    """The report's flows by name, or none if Maestro wrote no report."""
    report = output / "report.xml"
    if not report.is_file():
        return {}
    return {case.get("name"): case for case in ElementTree.parse(report).iter("testcase")}


def failed(case):
    return case.get("status") not in ("SUCCESS", "WARNING")


def has_cancelled_touch(output, flow):
    # Maestro names a flow's folder after it, inside one named after the time.
    for folder in output.glob("*/"):
        log = folder / flow / "logs" / "device-simulator.log"
        if log.is_file():
            with log.open(encoding="utf-8", errors="replace") as lines:
                if any(" backboardd[" in line and "canceling paths" in line for line in lines):
                    return True
    return False


def decide(output):
    """Whether to run the failed flows again, why, and which flows failed."""
    failures = [case for case in read_results(output).values() if failed(case)]
    if not failures:
        return False, "the report names no failed flow", failures
    cancelled = sum(has_cancelled_touch(output, case.get("name")) for case in failures)
    if cancelled == 0:
        return False, f"no cancelled touch in the logs of the {len(failures)} failed flow(s)", failures
    return True, f"the simulator cancelled a touch in {cancelled} of the {len(failures)} failed flow(s)", failures


def describe(case):
    if case is None:
        return "no result"
    if not failed(case):
        return "passed"
    return "failed: " + " ".join((case.findtext("failure") or "no message").split())


def write_summary(lines):
    text = "\n".join(lines) + "\n"
    print(text, flush=True)
    if os.environ.get("GITHUB_STEP_SUMMARY"):
        with open(os.environ["GITHUB_STEP_SUMMARY"], "a", encoding="utf-8") as summary:
            summary.write(text)


def maestro(arguments, output, flows):
    output.mkdir(parents=True, exist_ok=True)
    return subprocess.run([
        "maestro", *arguments, *flows, "--test-output-dir", str(output),
        "--format", "junit", "--output", str(output / "report.xml"),
    ]).returncode


def run(output, arguments):
    if maestro(arguments, output, [FLOWS]) == 0:
        return 0
    rerun, reason, failures = decide(output)
    if not rerun:
        write_summary(["### iOS flows", "", f"Not run again: {reason}."])
        return 1

    print(f"Running {len(failures)} failed flow(s) again: {reason}", flush=True)
    second_output = output / "second-run"
    status = maestro(arguments, second_output, [case.get("file") for case in failures])
    second = read_results(second_output)
    rows = [
        [case.get("name"), describe(case), describe(second.get(case.get("name")))]
        for case in failures
    ]
    write_summary([
        "### iOS flows run again", "",
        f"All failed flows ran a second time, because {reason} (RC-135).", "",
        "| Flow | First run | Second run |", "| --- | --- | --- |",
        *("| " + " | ".join(cell.replace("|", "\\|") for cell in row) + " |" for row in rows),
    ])
    # A flow missing from the second report didn't pass, whatever Maestro says.
    return 0 if status == 0 and all(row[2] == "passed" for row in rows) else 1


def main(arguments):
    if len(arguments) == 2 and arguments[0] == "decide":
        rerun, reason, failures = decide(pathlib.Path(arguments[1]))
        print(f"{'rerun' if rerun else 'leave'}: {reason}")
        for case in failures:
            print(case.get("file"))
        return 0
    if len(arguments) > 2 and arguments[0] == "run":
        return run(pathlib.Path(arguments[1]), arguments[2:])
    print(__doc__, file=sys.stderr)
    return 2


if __name__ == "__main__":
    sys.exit(main(sys.argv[1:]))

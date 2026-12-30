#!/usr/bin/env python3
"""Fixture tests for scripts/quality-baseline: asserts every total adds up."""

import json
import math
import subprocess
import sys
from pathlib import Path

REPO = Path(__file__).resolve().parent.parent
SCRIPT = REPO / "scripts" / "quality-baseline"
MODALITY_FIXTURE = REPO / "test" / "fixtures" / "quality-baseline-modality.jsonl"
VOICE_FIXTURE = REPO / "test" / "fixtures" / "quality-baseline-voice.jsonl"


def run_script(*args: str) -> dict:
    proc = subprocess.run(
        [sys.executable, str(SCRIPT), *args],
        check=True,
        capture_output=True,
        text=True,
    )
    return json.loads(proc.stdout)


def assert_totals_agree(data: dict) -> None:
    sessions = data["wow_sessions"]
    mix = data["input_mix"]
    kb = data["keyboard_key_class"]
    fb = data["fallback_episodes"]
    per_hour = data["per_hour"]
    voice = data["voice_outcomes"]

    # Every total is derived from the same parsed rows.
    assert sessions["total_events"] == mix["total"]
    assert mix["total"] == sum(mix["by_modality"].values())
    assert math.isclose(sum(mix["share"].values()), 1.0, rel_tol=1e-9)

    assert kb["total"] == mix["by_modality"]["keyboard"]
    assert kb["total"] == sum(kb["by_class"].values())
    assert math.isclose(sum(kb["share"].values()), 1.0, rel_tol=1e-9)

    assert fb["total_episodes"] == sum(fb["by_kind"].values())
    assert fb["total_events"] == sum(fb["events_by_kind"].values())
    expected_fb_events = (
        mix["by_modality"]["keyboard"]
        + mix["by_modality"]["pointer"]
        + mix["by_modality"]["osk"]
    )
    assert fb["total_events"] == expected_fb_events
    assert math.isclose(
        fb["mean_events_per_episode"],
        fb["total_events"] / fb["total_episodes"],
        rel_tol=1e-9,
    )
    for kind, ep_count in fb["by_kind"].items():
        expected_mean = fb["events_by_kind"][kind] / ep_count if ep_count else 0.0
        assert math.isclose(fb["mean_events_by_kind"][kind], expected_mean, rel_tol=1e-9)

    hours = sessions["total_hours"]
    assert math.isclose(hours, sessions["total_duration_ms"] / 3_600_000.0, rel_tol=1e-9)
    assert math.isclose(per_hour["inputs"], mix["total"] / hours, rel_tol=1e-9)
    assert math.isclose(
        sum(per_hour["by_modality"].values()), per_hour["inputs"], rel_tol=1e-9
    )
    assert math.isclose(
        sum(per_hour["fallback_episodes_by_kind"].values()),
        per_hour["fallback_episodes"],
        rel_tol=1e-9,
    )

    assert voice["total"] == sum(voice["by_outcome"].values())
    assert voice["total"] == sum(voice["by_category"].values())
    matrix_sum = sum(
        sum(cats.values()) for cats in voice["by_outcome_and_category"].values()
    )
    assert voice["total"] == matrix_sum


def main() -> int:
    # 1. With voice outcomes file present
    with_voice = run_script(
        "--modality-glob",
        str(MODALITY_FIXTURE),
        "--voice-outcomes",
        str(VOICE_FIXTURE),
    )
    assert_totals_agree(with_voice)

    # Exact fixture expectations:
    # Session 1: t=1,001,000..1,901,000 (900,000 ms = 0.25 h), 9 WoW inputs (kitty ignored)
    #   pad(2), kb(3: text_entry*2, editing*1), pad(1), pointer(1)+kb(1: shortcut) [mixed], pad(1)
    # Session 2: t=2,101,000..3,001,000 (900,000 ms = 0.25 h), 5 WoW inputs
    #   pad(1), pointer(2), [44s gap > 30s] osk(1), pad(1)
    # Total: 2 sessions, 1,800,000 ms = 0.5 h, 14 WoW inputs
    assert with_voice["source"]["malformed_lines"] == 5
    assert with_voice["wow_sessions"]["count"] == 2
    assert with_voice["wow_sessions"]["total_duration_ms"] == 1_800_000
    assert math.isclose(with_voice["wow_sessions"]["total_hours"], 0.5, rel_tol=1e-9)
    assert with_voice["input_mix"]["total"] == 14
    assert with_voice["input_mix"]["by_modality"] == {
        "pad": 6,
        "keyboard": 4,
        "pointer": 3,
        "osk": 1,
        "voice": 0,
    }
    assert with_voice["keyboard_key_class"]["total"] == 4
    assert with_voice["keyboard_key_class"]["by_class"] == {
        "editing": 1,
        "shortcut": 1,
        "text_entry": 2,
    }
    assert with_voice["fallback_episodes"]["total_episodes"] == 4
    assert with_voice["fallback_episodes"]["total_events"] == 8
    assert with_voice["fallback_episodes"]["by_kind"] == {
        "keyboard": 1,
        "pointer": 1,
        "osk": 1,
        "mixed": 1,
    }
    assert with_voice["fallback_episodes"]["events_by_kind"] == {
        "keyboard": 3,
        "pointer": 2,
        "osk": 1,
        "mixed": 2,
    }
    assert math.isclose(with_voice["per_hour"]["inputs"], 28.0, rel_tol=1e-9)
    assert math.isclose(with_voice["per_hour"]["fallback_episodes"], 8.0, rel_tol=1e-9)

    assert with_voice["voice_outcomes"]["present"] is True
    assert with_voice["voice_outcomes"]["total"] == 5
    assert with_voice["voice_outcomes"]["malformed_lines"] == 5
    assert with_voice["voice_outcomes"]["by_outcome"] == {
        "matched": 3,
        "unmatched": 1,
        "refused": 1,
    }
    assert with_voice["voice_outcomes"]["by_category"] == {
        "channel": 1,
        "fill": 1,
        "action": 1,
        "panel": 1,
        "other": 1,
    }
    assert math.isclose(with_voice["voice_outcomes"]["per_hour"], 10.0, rel_tol=1e-9)

    # 2. Without voice outcomes file
    missing_voice = run_script(
        "--modality-glob",
        str(MODALITY_FIXTURE),
        "--voice-outcomes",
        str(REPO / "test" / "fixtures" / "does-not-exist.jsonl"),
    )
    assert_totals_agree(missing_voice)
    assert missing_voice["source"]["malformed_lines"] == 5
    assert missing_voice["voice_outcomes"]["present"] is False
    assert missing_voice["voice_outcomes"]["total"] == 0
    assert missing_voice["voice_outcomes"]["malformed_lines"] == 0
    assert missing_voice["voice_outcomes"]["per_hour"] is None

    print("quality-baseline fixture tests passed")
    return 0


if __name__ == "__main__":
    raise SystemExit(main())

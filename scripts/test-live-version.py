#!/usr/bin/env python3
"""Fixture tests for scripts/live-version (read-only proc/release inspection)."""

import hashlib
import json
import os
import subprocess
import sys
import tempfile
from pathlib import Path

REPO = Path(__file__).resolve().parent.parent
SCRIPT = REPO / "scripts" / "live-version"


def run_script(*args: str) -> subprocess.CompletedProcess:
    return subprocess.run(
        [sys.executable, str(SCRIPT), *args],
        check=False,
        capture_output=True,
        text=True,
    )


def make_proc(
    proc_root: Path, pid: int, comm: str, exe_target=None, ppid=None, cmdline=None
) -> None:
    pdir = proc_root / str(pid)
    pdir.mkdir(parents=True, exist_ok=True)
    (pdir / "comm").write_text(comm + "\n", encoding="utf-8")
    if ppid is not None:
        (pdir / "status").write_text(f"Name:\t{comm}\nPPid:\t{ppid}\n", encoding="utf-8")
    if exe_target is not None:
        os.symlink(exe_target, pdir / "exe")
    if cmdline is not None:
        if isinstance(cmdline, (list, tuple)):
            raw = b"\x00".join(arg.encode("utf-8") for arg in cmdline) + b"\x00"
        else:
            raw = cmdline.encode("utf-8") + b"\x00"
        (pdir / "cmdline").write_bytes(raw)


def write_manifest(installed: Path, start: str) -> None:
    manifest = {
        "id": "mimiron",
        "executable": "./mimiron",
        "app_ids": ["steam_proton"],
        "start": start,
    }
    (installed.parent / "mimiron.json").write_text(
        json.dumps(manifest) + "\n", encoding="utf-8"
    )


def main() -> int:
    with tempfile.TemporaryDirectory() as tmp:
        root = Path(tmp)
        installed = root / "plugins" / "mimiron"
        installed.parent.mkdir(parents=True, exist_ok=True)
        payload = b"mimiron-fixture-binary-v1\n"
        installed.write_bytes(payload)
        expected_sha = hashlib.sha256(payload).hexdigest()
        other_sha = hashlib.sha256(b"different-binary\n").hexdigest()

        # 1. Fresh running tehuti child matching installed binary and newest release sha256
        proc_fresh = root / "proc-fresh"
        make_proc(proc_fresh, 100, "tehuti", "/usr/bin/tehuti", ppid=1)
        make_proc(proc_fresh, 101, "mimiron", str(installed), ppid=100)
        make_proc(proc_fresh, 102, "bash", "/bin/bash", ppid=1)

        release_dir = root / "release"
        old_rel = release_dir / "old" / "mimiron.sha256"
        old_rel.parent.mkdir(parents=True, exist_ok=True)
        old_rel.write_text(f"{other_sha}  mimiron\n", encoding="utf-8")
        os.utime(old_rel, (1_000_000, 1_000_000))

        new_rel = release_dir / "mimiron.sha256"
        new_rel.write_text(f"{expected_sha}  mimiron\n", encoding="utf-8")
        os.utime(new_rel, (2_000_000, 2_000_000))

        res = run_script(
            "--installed",
            str(installed),
            "--proc-root",
            str(proc_fresh),
            "--release-dir",
            str(release_dir),
        )
        assert res.returncode == 0, res.stdout + res.stderr
        assert expected_sha in res.stdout
        assert "pid 101:" in res.stdout
        assert "pid 102:" not in res.stdout
        assert "STALE" not in res.stdout
        assert "matches_installed: yes" in res.stdout
        assert "matches_running: yes" in res.stdout

        # 2. Stale running process ((deleted)) exits 1 and flags stale
        proc_stale = root / "proc-stale"
        make_proc(proc_stale, 200, "tehuti", "/usr/bin/tehuti", ppid=1)
        make_proc(proc_stale, 202, "mimiron", f"{installed} (deleted)", ppid=200)

        res_stale = run_script(
            "--installed",
            str(installed),
            "--proc-root",
            str(proc_stale),
            "--release-dir",
            str(release_dir),
        )
        assert res_stale.returncode == 1, res_stale.stdout + res_stale.stderr
        assert "pid 202:" in res_stale.stdout
        assert "STALE (deleted)" in res_stale.stdout
        assert "matches_installed: yes" in res_stale.stdout
        assert "matches_running: stale" in res_stale.stdout

        # 3. No running process and no release file exits 2 with a one-line reason
        proc_empty = root / "proc-empty"
        proc_empty.mkdir()
        res_empty = run_script(
            "--installed",
            str(installed),
            "--proc-root",
            str(proc_empty),
            "--release-dir",
            str(root / "no-release"),
        )
        assert res_empty.returncode == 2, res_empty.stdout + res_empty.stderr
        assert "running: none" in res_empty.stdout
        assert "release: not present" in res_empty.stdout
        empty_reason = [line for line in res_empty.stderr.splitlines() if line.strip()]
        assert len(empty_reason) == 1, res_empty.stderr
        assert "tehuti" in empty_reason[0], res_empty.stderr

        # 3b. No running process with release file prints matches_running: not_running and exits 2
        res_not_running = run_script(
            "--installed",
            str(installed),
            "--proc-root",
            str(proc_empty),
            "--release-dir",
            str(release_dir),
        )
        assert res_not_running.returncode == 2, res_not_running.stdout + res_not_running.stderr
        assert "running: none" in res_not_running.stdout
        assert "matches_installed: yes" in res_not_running.stdout
        assert "matches_running: not_running" in res_not_running.stdout
        not_running_reason = [line for line in res_not_running.stderr.splitlines() if line.strip()]
        assert len(not_running_reason) == 1, res_not_running.stderr
        assert "tehuti" in not_running_reason[0], res_not_running.stderr

        # 3c. Mimiron running under non-tehuti parent exits 2 with a one-line reason
        proc_non_tehuti = root / "proc-non-tehuti"
        make_proc(proc_non_tehuti, 300, "bash", "/bin/bash", ppid=1)
        make_proc(proc_non_tehuti, 301, "mimiron", str(installed), ppid=300)
        res_non_tehuti = run_script(
            "--installed",
            str(installed),
            "--proc-root",
            str(proc_non_tehuti),
            "--release-dir",
            str(release_dir),
        )
        assert res_non_tehuti.returncode == 2, res_non_tehuti.stdout + res_non_tehuti.stderr
        non_tehuti_reason = [line for line in res_non_tehuti.stderr.splitlines() if line.strip()]
        assert len(non_tehuti_reason) == 1, res_non_tehuti.stderr

        # 3d. Tehuti child running a different binary path exits 2 with a one-line reason
        other_bin = root / "other" / "mimiron"
        other_bin.parent.mkdir(parents=True, exist_ok=True)
        other_bin.write_bytes(payload)
        proc_other_exe = root / "proc-other-exe"
        make_proc(proc_other_exe, 400, "tehuti", "/usr/bin/tehuti", ppid=1)
        make_proc(proc_other_exe, 401, "mimiron", str(other_bin), ppid=400)
        res_other_exe = run_script(
            "--installed",
            str(installed),
            "--proc-root",
            str(proc_other_exe),
            "--release-dir",
            str(release_dir),
        )
        assert res_other_exe.returncode == 2, res_other_exe.stdout + res_other_exe.stderr
        other_exe_reason = [line for line in res_other_exe.stderr.splitlines() if line.strip()]
        assert len(other_exe_reason) == 1, res_other_exe.stderr

        # 3e. on_focus manifest with WoW not running exits 0 and prints on_focus status
        installed_on_focus = root / "plugins-on-focus" / "mimiron"
        installed_on_focus.parent.mkdir(parents=True, exist_ok=True)
        installed_on_focus.write_bytes(payload)
        write_manifest(installed_on_focus, "on_focus")

        proc_no_wow = root / "proc-no-wow"
        make_proc(proc_no_wow, 500, "tehuti", "/usr/bin/tehuti", ppid=1)
        make_proc(
            proc_no_wow,
            501,
            "grep",
            "/usr/bin/grep",
            ppid=1,
            cmdline=["grep", "Wow.exe", "notes.txt"],
        )

        res_on_focus_idle = run_script(
            "--installed",
            str(installed_on_focus),
            "--proc-root",
            str(proc_no_wow),
            "--release-dir",
            str(release_dir),
        )
        assert res_on_focus_idle.returncode == 0, res_on_focus_idle.stdout + res_on_focus_idle.stderr
        assert "running: none" in res_on_focus_idle.stdout
        assert "matches_installed: yes" in res_on_focus_idle.stdout
        assert (
            "matches_running: not_running (on_focus, WoW not running)"
            in res_on_focus_idle.stdout
        ), res_on_focus_idle.stdout
        assert res_on_focus_idle.stderr.strip() == "", res_on_focus_idle.stderr

        # 3f. on_focus manifest with WoW not running and no release file still exits 0
        res_on_focus_no_rel = run_script(
            "--installed",
            str(installed_on_focus),
            "--proc-root",
            str(proc_no_wow),
            "--release-dir",
            str(root / "no-release"),
        )
        assert res_on_focus_no_rel.returncode == 0, (
            res_on_focus_no_rel.stdout + res_on_focus_no_rel.stderr
        )
        assert "running: none" in res_on_focus_no_rel.stdout
        assert "release: not present" in res_on_focus_no_rel.stdout
        assert res_on_focus_no_rel.stderr.strip() == "", res_on_focus_no_rel.stderr

        # 3g. on_focus manifest with Wow.exe alive and no tehuti mimiron child exits 2
        proc_wow_retail = root / "proc-wow-retail"
        make_proc(proc_wow_retail, 600, "tehuti", "/usr/bin/tehuti", ppid=1)
        make_proc(
            proc_wow_retail,
            601,
            "wine64-preloade",
            "/usr/bin/wine64-preloader",
            ppid=1,
            cmdline=[r"C:\Program Files (x86)\World of Warcraft\_retail_\Wow.exe"],
        )
        res_wow_retail = run_script(
            "--installed",
            str(installed_on_focus),
            "--proc-root",
            str(proc_wow_retail),
            "--release-dir",
            str(release_dir),
        )
        assert res_wow_retail.returncode == 2, res_wow_retail.stdout + res_wow_retail.stderr
        assert "running: none" in res_wow_retail.stdout
        assert "matches_running: not_running\n" in res_wow_retail.stdout, res_wow_retail.stdout
        wow_retail_reason = [
            line for line in res_wow_retail.stderr.splitlines() if line.strip()
        ]
        assert len(wow_retail_reason) == 1, res_wow_retail.stderr
        assert "tehuti" in wow_retail_reason[0], res_wow_retail.stderr

        # 3h. on_focus manifest with Proton WowClassic.exe alive and no tehuti mimiron child exits 2
        proc_wow_classic = root / "proc-wow-classic"
        make_proc(proc_wow_classic, 700, "tehuti", "/usr/bin/tehuti", ppid=1)
        make_proc(
            proc_wow_classic,
            701,
            "python3",
            "/usr/bin/python3",
            ppid=1,
            cmdline=[
                "python3",
                "/home/user/.steam/Proton/proton",
                "waitforexitandrun",
                "/games/World of Warcraft/_classic_era_/WowClassic.exe",
            ],
        )
        res_wow_classic = run_script(
            "--installed",
            str(installed_on_focus),
            "--proc-root",
            str(proc_wow_classic),
            "--release-dir",
            str(release_dir),
        )
        assert res_wow_classic.returncode == 2, res_wow_classic.stdout + res_wow_classic.stderr
        assert "matches_running: not_running\n" in res_wow_classic.stdout, res_wow_classic.stdout
        wow_classic_reason = [
            line for line in res_wow_classic.stderr.splitlines() if line.strip()
        ]
        assert len(wow_classic_reason) == 1, res_wow_classic.stderr

        # 3i. on_focus manifest with WoW alive and tehuti child running installed mimiron exits 0
        proc_wow_ok = root / "proc-wow-ok"
        make_proc(proc_wow_ok, 800, "tehuti", "/usr/bin/tehuti", ppid=1)
        make_proc(proc_wow_ok, 801, "mimiron", str(installed_on_focus), ppid=800)
        make_proc(
            proc_wow_ok,
            802,
            "Wow.exe",
            "/usr/bin/wine64-preloader",
            ppid=1,
            cmdline=[r"C:\WoW\Wow.exe"],
        )
        res_wow_ok = run_script(
            "--installed",
            str(installed_on_focus),
            "--proc-root",
            str(proc_wow_ok),
            "--release-dir",
            str(release_dir),
        )
        assert res_wow_ok.returncode == 0, res_wow_ok.stdout + res_wow_ok.stderr
        assert "matches_running: yes" in res_wow_ok.stdout
        assert res_wow_ok.stderr.strip() == "", res_wow_ok.stderr

        # 3j. always manifest with WoW not running and no mimiron still exits 2
        installed_always = root / "plugins-always" / "mimiron"
        installed_always.parent.mkdir(parents=True, exist_ok=True)
        installed_always.write_bytes(payload)
        write_manifest(installed_always, "always")
        res_always = run_script(
            "--installed",
            str(installed_always),
            "--proc-root",
            str(proc_no_wow),
            "--release-dir",
            str(release_dir),
        )
        assert res_always.returncode == 2, res_always.stdout + res_always.stderr
        assert "matches_running: not_running\n" in res_always.stdout, res_always.stdout
        always_reason = [line for line in res_always.stderr.splitlines() if line.strip()]
        assert len(always_reason) == 1, res_always.stderr

        # 4. Fresh process whose sha does not match release exits 0 and reports no
        mismatch_rel = root / "mismatch" / "mimiron.sha256"
        mismatch_rel.parent.mkdir(parents=True, exist_ok=True)
        mismatch_rel.write_text(f"{other_sha}  mimiron\n", encoding="utf-8")

        res_mismatch = run_script(
            "--installed",
            str(installed),
            "--proc-root",
            str(proc_fresh),
            "--release-dir",
            str(mismatch_rel.parent),
        )
        assert res_mismatch.returncode == 0, res_mismatch.stdout + res_mismatch.stderr
        assert "matches_installed: no" in res_mismatch.stdout
        assert "matches_running: no" in res_mismatch.stdout

        # 5. Two-worktree fixture: searches .scratch/release across all git worktrees
        wt1 = (root / "wt1").resolve()
        wt2 = (root / "wt2").resolve()
        subprocess.run(
            ["git", "init", str(wt1)],
            check=True,
            capture_output=True,
            text=True,
        )
        subprocess.run(
            [
                "git",
                "-C",
                str(wt1),
                "-c",
                "user.name=Test",
                "-c",
                "user.email=test@example.com",
                "-c",
                "commit.gpgsign=false",
                "commit",
                "--allow-empty",
                "-m",
                "init",
            ],
            check=True,
            capture_output=True,
            text=True,
        )
        subprocess.run(
            ["git", "-C", str(wt1), "worktree", "add", "-b", "wt-two", str(wt2)],
            check=True,
            capture_output=True,
            text=True,
        )

        wt1_rel = wt1 / ".scratch" / "release" / "mimiron.sha256"
        wt1_rel.parent.mkdir(parents=True, exist_ok=True)
        wt1_rel.write_text(f"{other_sha}  mimiron\n", encoding="utf-8")
        os.utime(wt1_rel, (1_000_000, 1_000_000))

        wt2_rel = wt2 / ".scratch" / "release" / "mimiron.sha256"
        wt2_rel.parent.mkdir(parents=True, exist_ok=True)
        wt2_rel.write_text(f"{expected_sha}  mimiron\n", encoding="utf-8")
        os.utime(wt2_rel, (2_000_000, 2_000_000))

        res_wt = run_script(
            "--installed",
            str(installed),
            "--proc-root",
            str(proc_fresh),
            "--repo",
            str(wt1),
        )
        assert res_wt.returncode == 0, res_wt.stdout + res_wt.stderr
        assert f"release: {wt2_rel}" in res_wt.stdout, res_wt.stdout
        assert f"sha256: {expected_sha}" in res_wt.stdout, res_wt.stdout
        assert "matches_installed: yes" in res_wt.stdout, res_wt.stdout
        assert "matches_running: yes" in res_wt.stdout, res_wt.stdout

        # Flip mtime so wt1 is newer; wt1 release path should now be chosen
        os.utime(wt1_rel, (3_000_000, 3_000_000))
        res_wt_flip = run_script(
            "--installed",
            str(installed),
            "--proc-root",
            str(proc_fresh),
            "--repo",
            str(wt1),
        )
        assert res_wt_flip.returncode == 0, res_wt_flip.stdout + res_wt_flip.stderr
        assert f"release: {wt1_rel}" in res_wt_flip.stdout, res_wt_flip.stdout
        assert "matches_installed: no" in res_wt_flip.stdout, res_wt_flip.stdout

        # --release-dir still overrides worktree discovery
        res_wt_override = run_script(
            "--installed",
            str(installed),
            "--proc-root",
            str(proc_fresh),
            "--repo",
            str(wt1),
            "--release-dir",
            str(wt2_rel.parent),
        )
        assert res_wt_override.returncode == 0, res_wt_override.stdout + res_wt_override.stderr
        assert f"release: {wt2_rel}" in res_wt_override.stdout, res_wt_override.stdout
        assert "matches_installed: yes" in res_wt_override.stdout, res_wt_override.stdout

        # 6. CI-downloaded builds (.scratch/ci-*/mimiron/mimiron) compete by mtime across worktrees
        wt2_ci = wt2 / ".scratch" / "ci-101" / "mimiron" / "mimiron"
        wt2_ci.parent.mkdir(parents=True, exist_ok=True)
        wt2_ci.write_bytes(payload)
        os.utime(wt2_ci, (4_000_000, 4_000_000))

        res_ci = run_script(
            "--installed",
            str(installed),
            "--proc-root",
            str(proc_fresh),
            "--repo",
            str(wt1),
        )
        assert res_ci.returncode == 0, res_ci.stdout + res_ci.stderr
        assert f"release: {wt2_ci}" in res_ci.stdout, res_ci.stdout
        assert f"sha256: {expected_sha}" in res_ci.stdout, res_ci.stdout
        assert "matches_installed: yes" in res_ci.stdout, res_ci.stdout
        assert "matches_running: yes" in res_ci.stdout, res_ci.stdout

        # Newer CI build in another worktree wins over older CI build
        wt1_ci = wt1 / ".scratch" / "ci-102" / "mimiron" / "mimiron"
        wt1_ci.parent.mkdir(parents=True, exist_ok=True)
        wt1_ci.write_bytes(b"different-binary\n")
        os.utime(wt1_ci, (5_000_000, 5_000_000))

        res_ci_newer = run_script(
            "--installed",
            str(installed),
            "--proc-root",
            str(proc_fresh),
            "--repo",
            str(wt1),
        )
        assert res_ci_newer.returncode == 0, res_ci_newer.stdout + res_ci_newer.stderr
        assert f"release: {wt1_ci}" in res_ci_newer.stdout, res_ci_newer.stdout
        assert f"sha256: {other_sha}" in res_ci_newer.stdout, res_ci_newer.stdout
        assert "matches_installed: no" in res_ci_newer.stdout, res_ci_newer.stdout
        assert "matches_running: no" in res_ci_newer.stdout, res_ci_newer.stdout

        # mtime wins even when the lower-numbered CI run ID is newer
        os.utime(wt2_ci, (6_000_000, 6_000_000))
        res_ci_mtime = run_script(
            "--installed",
            str(installed),
            "--proc-root",
            str(proc_fresh),
            "--repo",
            str(wt1),
        )
        assert res_ci_mtime.returncode == 0, res_ci_mtime.stdout + res_ci_mtime.stderr
        assert f"release: {wt2_ci}" in res_ci_mtime.stdout, res_ci_mtime.stdout
        assert "matches_installed: yes" in res_ci_mtime.stdout, res_ci_mtime.stdout

        # Newer .scratch/release/mimiron.sha256 still beats older CI builds
        os.utime(wt1_rel, (7_000_000, 7_000_000))
        res_rel_beats_ci = run_script(
            "--installed",
            str(installed),
            "--proc-root",
            str(proc_fresh),
            "--repo",
            str(wt1),
        )
        assert res_rel_beats_ci.returncode == 0, res_rel_beats_ci.stdout + res_rel_beats_ci.stderr
        assert f"release: {wt1_rel}" in res_rel_beats_ci.stdout, res_rel_beats_ci.stdout
        assert "matches_installed: no" in res_rel_beats_ci.stdout, res_rel_beats_ci.stdout

        # --release-dir still overrides CI builds across worktrees
        os.utime(wt1_ci, (8_000_000, 8_000_000))
        res_ci_override = run_script(
            "--installed",
            str(installed),
            "--proc-root",
            str(proc_fresh),
            "--repo",
            str(wt1),
            "--release-dir",
            str(wt2_rel.parent),
        )
        assert res_ci_override.returncode == 0, res_ci_override.stdout + res_ci_override.stderr
        assert f"release: {wt2_rel}" in res_ci_override.stdout, res_ci_override.stdout
        assert "matches_installed: yes" in res_ci_override.stdout, res_ci_override.stdout

        # Repo with only a CI build (no .scratch/release directory)
        ci_only = (root / "ci-only").resolve()
        ci_only_bin = ci_only / ".scratch" / "ci-200" / "mimiron" / "mimiron"
        ci_only_bin.parent.mkdir(parents=True, exist_ok=True)
        ci_only_bin.write_bytes(payload)
        res_ci_only = run_script(
            "--installed",
            str(installed),
            "--proc-root",
            str(proc_fresh),
            "--repo",
            str(ci_only),
        )
        assert res_ci_only.returncode == 0, res_ci_only.stdout + res_ci_only.stderr
        assert f"release: {ci_only_bin}" in res_ci_only.stdout, res_ci_only.stdout
        assert "matches_installed: yes" in res_ci_only.stdout, res_ci_only.stdout
        assert "matches_running: yes" in res_ci_only.stdout, res_ci_only.stdout

    print("live-version fixture tests passed")
    return 0


if __name__ == "__main__":
    raise SystemExit(main())

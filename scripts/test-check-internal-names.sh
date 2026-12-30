#!/usr/bin/env bash
set -euo pipefail

repo=$(cd -- "$(dirname -- "${BASH_SOURCE[0]}")/.." && pwd)
guard="$repo/scripts/check-internal-names.sh"

pass_case() {
    local name=$1
    local text=$2
    local output
    local status=0
    output=$(printf '%s' "$text" | "$guard") || status=$?
    if [[ $status -ne 0 || -n "$output" ]]; then
        printf 'FAIL (%s): expected exit 0 and empty output, got exit %d:\n%s\n' \
            "$name" "$status" "$output" >&2
        exit 1
    fi
}

fail_case() {
    local name=$1
    local text=$2
    local expected_line=$3
    local output
    local status=0
    output=$(printf '%s' "$text" | "$guard") || status=$?
    if [[ $status -ne 1 ]]; then
        printf 'FAIL (%s): expected exit 1, got exit %d (output: %s)\n' \
            "$name" "$status" "$output" >&2
        exit 1
    fi
    if [[ "$output" != "$expected_line" ]]; then
        printf 'FAIL (%s): expected matching line:\n%s\nGot:\n%s\n' \
            "$name" "$expected_line" "$output" >&2
        exit 1
    fi
}

# Good fixtures (must pass with exit 0 and no output)
pass_case 'empty input' ''
pass_case 'clean commit message' $'Fix chat channel routing on gamepad input\n\nPreserve focus between party and guild channels.\n'
pass_case 'lane ci snapshot message' $'Lane CI code-only snapshot\n\nCo-Authored-By: Codex <noreply@openai.com>\n'
pass_case 'non-job Q tokens' $'Update Q1 and Q4 notes, FAQ12, Q129a, and Q12345\n'
pass_case 'near-miss room phrases' $'World of Warcraft guild room, software room, warm room\n'
pass_case 'non-lane codex branch' $'Merge from codex/integrate\n'
pass_case 'near-miss wr phrases' $'write job queue, review news, wr summary\n'
pass_case 'near-miss names' $'raven mount session momentum\n'

# Bad fixtures (must fail with exit 1 and print the matching line)
fail_case 'war room mixed case' $'Synced status with War Room\n' 'Synced status with War Room'
fail_case 'warroom collapsed' $'check warroom board\n' 'check warroom board'
fail_case 'no trailing newline' 'Mentioned War Room' 'Mentioned War Room'
fail_case 'job id 3 digits' $'Implements Q129 chat guard\n' 'Implements Q129 chat guard'
fail_case 'job id 2 digits lowercase' $'follow-up for q42\n' 'follow-up for q42'
fail_case 'job id 4 digits parenthesized' $'refs (Q1234)\n' 'refs (Q1234)'
fail_case 'lane branch lowercase' $'Merged from codex/lane-1\n' 'Merged from codex/lane-1'
fail_case 'lane branch uppercase' $'Branch CODEX/LANE-2 ready\n' 'Branch CODEX/LANE-2 ready'
fail_case 'wr job' $'Run wr job status before merge\n' 'Run wr job status before merge'
fail_case 'wr retro uppercase' $'Notes from WR RETRO\n' 'Notes from WR RETRO'
fail_case 'wr decide' $'Logged in wr decide\n' 'Logged in wr decide'
fail_case 'wr news' $'Announced via wr news\n' 'Announced via wr news'
fail_case 'chief montu' $'Approved by Montu\n' 'Approved by Montu'
fail_case 'chief seshat' $'Coordinate with seshat on config\n' 'Coordinate with seshat on config'
fail_case 'chief ravn' $'Review requested from ravn\n' 'Review requested from ravn'
fail_case 'multiline isolates matching line' \
    $'Clean subject line\n\nDispatched via War Room\nAnother clean line\n' \
    'Dispatched via War Room'

echo 'PASS: check-internal-names.sh accepted all good fixtures and rejected all bad fixtures'

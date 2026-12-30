#!/usr/bin/env bash
set -euo pipefail

usage() {
    echo "Usage: $0 reset <lane-dir> | test <lane-dir> <N>" >&2
    exit 2
}

[[ $# -ge 2 ]] || usage
command=$1
lane=$(cd -- "$2" && pwd)
case "$command" in
    reset)
        [[ $# -eq 2 ]] || usage
        if [[ -n $(git -C "$lane" status --porcelain --untracked-files=no) ]]; then
            echo 'Refusing reset: lane has tracked changes' >&2
            exit 1
        fi
        branch=$(git -C "$lane" symbolic-ref --quiet --short HEAD)
        git -C "$lane" checkout -q -B "$branch" main
        ;;
    test)
        [[ $# -eq 3 && $3 =~ ^[0-9]+$ ]] || usage
        number=$3
        cd -- "$lane"
        dirty=$(git status --porcelain --untracked-files=no)
        if [[ -n "$dirty" ]]; then
            printf 'Refusing test: lane has tracked changes\n%s\n' "$dirty" >&2
            exit 1
        fi
        scratch=$(mktemp -d)
        trap 'rm -rf -- "$scratch"' EXIT
        export GIT_INDEX_FILE="$scratch/index"
        head=$(git rev-parse HEAD)
        git read-tree "$head"
        git rm -r --cached --ignore-unmatch -- docs AGENTS.md GLOSSARY.md >/dev/null
        if [[ -n $(git ls-files -- docs AGENTS.md GLOSSARY.md) ]]; then
            echo 'Code-only tree still contains documentation' >&2
            exit 1
        fi
        tree=$(git write-tree)
        commit=$(git -c core.hooksPath=/dev/null commit-tree "$tree" <<'MESSAGE'
Lane CI code-only snapshot

Co-Authored-By: Codex <noreply@openai.com>
MESSAGE
        )
        unset GIT_INDEX_FILE
        if [[ $(git rev-list --parents -n1 "$commit") != "$commit" ]]; then
            echo 'Code-only commit unexpectedly has a parent' >&2
            exit 2
        fi
        if ssh -o BatchMode=yes -o ConnectTimeout=5 cachyos true; then
            # The lane number is validated as digits above; expand it locally on purpose.
            # shellcheck disable=SC2029
            git archive "$commit" | ssh cachyos "set -eu; mkdir -p ~/mimiron-lane-$number; cd ~/mimiron-lane-$number; tar -xf -; clojure -M:test"
            ran='cachyos and CI'
        else
            echo 'cachyos unreachable; CI only'
            ran='CI only; cachyos unreachable'
        fi
        git show -s --format='testing %h %s' "$head"
        git push --force origin "$commit:refs/heads/lane-$number-ci"
        deadline=$((SECONDS + 60))
        run=''
        while :; do
            if run=$(gh run list --branch "lane-$number-ci" --commit "$commit" \
                --json databaseId,headSha --jq ".[] | select(.headSha == \"$commit\") | .databaseId" ); then
                run=${run%%$'\n'*}
                [[ -z "$run" ]] || break
            else
                echo 'CI discovery error: gh run list failed' >&2
                exit 2
            fi
            if (( SECONDS >= deadline )); then
                echo "No CI run found for $commit within 60 s" >&2
                exit 1
            fi
            sleep 2
        done
        if gh run watch "$run" --exit-status; then
            echo "GREEN ($ran, run $run)"
        else
            if ! conclusion=$(gh run view "$run" --json conclusion --jq '.conclusion'); then
                echo 'CI watch error: could not read run conclusion' >&2
                exit 2
            fi
            if [[ "$conclusion" != failure ]]; then
                echo "CI watch error: run conclusion is $conclusion" >&2
                exit 2
            fi
            if ! gh run view "$run" --log-failed > "$scratch/failed.log"; then
                echo 'Could not read failed CI logs' >&2
                exit 2
            fi
            # gh prefixes each line with job, step and an ISO timestamp.
            sed -E 's/^.*[0-9]{4}-[0-9]{2}-[0-9]{2}T[^[:space:]]+[[:space:]]*//' \
                "$scratch/failed.log" > "$scratch/untimed.log"
            grep -A4 'FAIL in' "$scratch/untimed.log" > "$lane/.ci-fail.txt" || [[ $? -eq 1 ]]
            echo "RED $lane/.ci-fail.txt"
            exit 1
        fi
        ;;
    *) usage ;;
esac

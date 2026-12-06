#!/usr/bin/env bash
# Brings the open pull requests up to date with the default branch, for update-pull-requests.yml,
# which describes what is done and why.
#
# The environment holds GH_TOKEN, OWNER, REPOSITORY, DEFAULT_BRANCH, SERVER and, to update one
# pull request only, ONLY.  The history must have been checked out, with git 2.38 or later.
set -euo pipefail

if [[ -z "${GH_TOKEN}" ]]; then
  echo "::error::The secret PAT_TOKEN is not set."
  exit 1
fi
if [[ -n "${ONLY}" && ! "${ONLY}" =~ ^[0-9]+$ ]]; then
  echo "::error::'${ONLY}' is not the number of a pull request."
  exit 1
fi

me="$(gh api user --jq '.login')"
marker='<!-- update-pull-requests:conflicts'
failures=0

# Link of a path in a revision: path segments, not slashes, are escaped.
encode() {
  jq -rn --arg path "$1" '$path | split("/") | map(@uri) | join("/")'
}

# Whether the checks of a commit are all there and all passed (as merge.yml reads them).
all_passed() {
  local results statuses failed
  results="$(gh api --paginate "repos/${REPOSITORY}/commits/$1/check-runs?per_page=100" \
      --jq '.check_runs[] | [.name, .status, .conclusion // "none"] | @tsv')"
  statuses="$(gh api --paginate "repos/${REPOSITORY}/commits/$1/status?per_page=100" \
      --jq '.statuses[] | [.context, "completed", .state] | @tsv')"
  results="$(printf '%s\n%s\n' "${results}" "${statuses}" | sed '/^$/d')"
  [[ -n "${results}" ]] || return 1
  failed="$(awk -F '\t' '$2 != "completed" || $3 !~ /^(success|neutral|skipped)$/' <<< "${results}")"
  [[ -z "${failed}" ]]
}

# The comment of the conflicts we left on a pull request, if any: its id and its marker.
conflict_comment() {
  gh api --paginate "repos/${REPOSITORY}/issues/$1/comments?per_page=100" \
      --jq ".[] | select(.user.login == \"${me}\" and (.body | startswith(\"${marker}\")))
          | [.id, (.body | split(\"\n\")[0])] | @tsv" | tail -n 1
}

conflict_table() {
  local number="$1" base_sha="$2" head_sha="$3" shown=0 total=0 file name dir anchor master branch
  local files
  files="$(git merge-tree --write-tree --name-only --no-messages \
      "${base_sha}" "${head_sha}" | tail -n +2 | sort -u || true)"
  total="$(grep -c . <<< "${files}" || true)"
  echo "| File | \`${DEFAULT_BRANCH}\` | Branch | Changes |"
  echo "| :--- | :---: | :---: | :---: |"
  while IFS= read -r file; do
    [[ -n "${file}" ]] || continue
    if (( shown == 50 )); then
      break
    fi
    shown=$((shown + 1))
    name="${file##*/}"
    dir=""
    if [[ "${file}" == */* ]]; then
      dir="${file%/*}"
      if (( ${#dir} > 36 )); then
        dir="…${dir: -35}"
      fi
      dir="<br><sub>${dir}</sub>"
    fi
    anchor="$(printf '%s' "${file}" | sha256sum | cut -d ' ' -f 1)"
    master="deleted"
    if git cat-file -e "${base_sha}:${file}" 2> /dev/null; then
      master="[view](${SERVER}/${REPOSITORY}/blob/${base_sha}/$(encode "${file}"))"
    fi
    branch="deleted"
    if git cat-file -e "${head_sha}:${file}" 2> /dev/null; then
      branch="[view](${SERVER}/${REPOSITORY}/blob/${head_sha}/$(encode "${file}"))"
    fi
    echo "| [\`${name}\`](${SERVER}/${REPOSITORY}/pull/${number}/files#diff-${anchor})${dir} | ${master} | ${branch} | [diff](${SERVER}/${REPOSITORY}/pull/${number}/files#diff-${anchor}) |"
  done <<< "${files}"
  if (( total > shown )); then
    echo
    echo "…and $((total - shown)) more files."
  fi
}

report_conflicts() {
  local number="$1" branch="$2" base_sha="$3" head_sha="$4" files existing id previous body
  files="$(git merge-tree --write-tree --name-only --no-messages "${base_sha}" "${head_sha}" \
      | tail -n +2 | sort -u || true)"
  existing="$(conflict_comment "${number}")"
  id="${existing%%$'\t'*}"
  previous="${existing#*$'\t'}"
  body="${marker} base=${base_sha} head=${head_sha} -->"
  if [[ "${previous}" == "${body}" ]]; then
    echo "Pull request ${number}: the conflicts are already reported."
    return
  fi
  {
    echo "${body}"
    echo "### ⚠️ \`${DEFAULT_BRANCH}\` cannot be merged into this branch"
    echo
    echo "Merging [\`${base_sha:0:7}\`](${SERVER}/${REPOSITORY}/commit/${base_sha}) of \`${DEFAULT_BRANCH}\`" \
        "into [\`${head_sha:0:7}\`](${SERVER}/${REPOSITORY}/commit/${head_sha}) of \`${branch}\` conflicts in" \
        "$(grep -c . <<< "${files}" || true) file(s):"
    echo
    conflict_table "${number}" "${base_sha}" "${head_sha}"
    echo
    echo "<details><summary>Resolve them locally</summary>"
    echo
    echo '```bash'
    echo "git fetch origin"
    echo "git switch ${branch}"
    echo "git merge origin/${DEFAULT_BRANCH}"
    echo "# resolve the conflicts, then commit and push"
    echo '```'
    echo
    echo "</details>"
  } > "${RUNNER_TEMP}/comment.md"
  if [[ -n "${id}" ]]; then
    gh api --method PATCH "repos/${REPOSITORY}/issues/comments/${id}" -F body=@"${RUNNER_TEMP}/comment.md" --silent
  else
    gh api --method POST "repos/${REPOSITORY}/issues/${number}/comments" -F body=@"${RUNNER_TEMP}/comment.md" --silent
  fi
}

report_merge() {
  local number="$1" branch="$2" base_sha="$3" merge_sha="$4" existing id
  printf '✅ Merged `%s` ([`%s`](%s/%s/commit/%s)) into this branch: [`%s`](%s/%s/commit/%s)\n' \
      "${DEFAULT_BRANCH}" "${base_sha:0:7}" "${SERVER}" "${REPOSITORY}" "${base_sha}" \
      "${merge_sha:0:7}" "${SERVER}" "${REPOSITORY}" "${merge_sha}" > "${RUNNER_TEMP}/comment.md"
  gh api --method POST "repos/${REPOSITORY}/issues/${number}/comments" -F body=@"${RUNNER_TEMP}/comment.md" --silent
  # The conflicts it reported are gone.
  existing="$(conflict_comment "${number}")"
  id="${existing%%$'\t'*}"
  if [[ -n "${id}" ]]; then
    gh api --method DELETE "repos/${REPOSITORY}/issues/comments/${id}" --silent || true
  fi
}

git fetch --quiet origin "+refs/heads/*:refs/remotes/origin/*"
base_sha="$(git rev-parse "origin/${DEFAULT_BRANCH}")"

pull_requests="$(gh api --method GET --paginate "repos/${REPOSITORY}/pulls" \
    -f state=open -f base="${DEFAULT_BRANCH}" -f per_page=100 \
    --jq '.[] | select(.head.repo.full_name == env.REPOSITORY and ([.labels[].name] | index("hold") | not))
        | [.number, .head.ref, .user.login, .head.sha] | @tsv')"

while IFS=$'\t' read -r number branch author head_sha; do
  [[ -n "${number}" ]] || continue
  if [[ -n "${ONLY}" && "${number}" != "${ONLY}" ]]; then
    continue
  fi

  behind="$(gh api "repos/${REPOSITORY}/compare/${DEFAULT_BRANCH}...${branch}" --jq '.behind_by')"
  if [[ "${behind}" == "0" ]]; then
    echo "Pull request ${number}: already up to date."
    continue
  fi
  if all_passed "${head_sha}"; then
    echo "Pull request ${number}: every check of ${head_sha} has passed, it is left to be merged."
    continue
  fi

  if [[ "${author}" == "dependabot[bot]" ]]; then
    echo "Pull request ${number}: asking Dependabot to rebase."
    gh api --method POST "repos/${REPOSITORY}/issues/${number}/comments" \
        -f body="@dependabot rebase" --silent || failures=$((failures + 1))
    continue
  fi

  echo "Pull request ${number}: merging ${DEFAULT_BRANCH} into ${branch}."
  if merged="$(gh api --method POST "repos/${REPOSITORY}/merges" -f base="${branch}" -f head="${DEFAULT_BRANCH}" \
      -f commit_message="Merge ${DEFAULT_BRANCH} into ${branch}" 2> "${RUNNER_TEMP}/error")"; then
    merge_sha="$(jq -r '.sha // empty' <<< "${merged:-null}")"
    if [[ -n "${merge_sha}" ]]; then
      report_merge "${number}" "${branch}" "${base_sha}" "${merge_sha}" || failures=$((failures + 1))
    fi
  elif grep -q 'HTTP 409' "${RUNNER_TEMP}/error"; then
    report_conflicts "${number}" "${branch}" "${base_sha}" "${head_sha}" || failures=$((failures + 1))
  else
    echo "::error::Pull request ${number} is not updated: $(cat "${RUNNER_TEMP}/error")"
    failures=$((failures + 1))
  fi
done <<< "${pull_requests}"

(( failures == 0 ))

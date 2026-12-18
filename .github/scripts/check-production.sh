#!/usr/bin/env bash
set -euo pipefail

# Both Vercel projects publish a separate status on the same Git commit.
# Ignore the generic Vercel status, which can succeed when only one app is ready.
frontend=https://angular-spring-boot-jwt-auth.vercel.app
api=https://springauthdemoapi.vercel.app
projects=("Vercel – angular-spring-boot-jwt-auth" "Vercel – spring_auth_demo_api")

for attempt in {1..40}; do
  statuses=$(gh api "repos/$GITHUB_REPOSITORY/commits/$GITHUB_SHA/statuses?per_page=100")
  ready=true
  for project in "${projects[@]}"; do
    state=$(jq -r --arg project "$project" '
      first(.[] | select(.creator.login == "vercel[bot]" and .context == $project) | .state)
      // "waiting"' <<< "$statuses")
    echo "$project: $state"
    case "$state" in
      success) ;;
      failure|error) exit 1 ;;
      *) ready=false ;;
    esac
  done
  if [[ $ready == true ]]; then break; fi
  if (( attempt == 40 )); then
    echo "Timed out waiting for both Vercel statuses on $GITHUB_SHA" >&2
    exit 1
  fi
  sleep 15
done

# Read-only smoke tests. Allow a cold container time to start.
request() {
  curl -fsS --retry 2 --connect-timeout 10 --max-time 75 --retry-max-time 100 "$@"
}

page=$(request "$frontend/login")
grep -q '<app-root' <<< "$page"
request "$api/actuator/health" | jq -e '.status == "UP"' >/dev/null
headers=$(request -X OPTIONS -D - -o /dev/null "$api/api/v1/auth/login" \
  -H "Origin: $frontend" \
  -H 'Access-Control-Request-Method: POST' \
  -H 'Access-Control-Request-Headers: content-type')
origin=$(awk 'tolower($1) == "access-control-allow-origin:" {print $2}' <<< "$headers" | tr -d '\r')
[[ $origin == "$frontend" ]] || { echo "Unexpected CORS origin" >&2; exit 1; }
echo "Frontend, API health and login CORS checks passed."

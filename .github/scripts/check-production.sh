#!/usr/bin/env bash
set -euo pipefail

# Wait only for the affected project. The generic Vercel status may belong to the other app.
frontend=https://angular-spring-boot-jwt-auth.vercel.app
api=https://springauthdemoapi.vercel.app
case "${1:-}" in
  frontend) project="Vercel – angular-spring-boot-jwt-auth" ;;
  backend) project="Vercel – spring_auth_demo_api" ;;
  *) echo "Expected frontend or backend" >&2; exit 2 ;;
esac

for attempt in {1..40}; do
  statuses=$(gh api "repos/$GITHUB_REPOSITORY/commits/$GITHUB_SHA/statuses?per_page=100")
  state=$(jq -r --arg project "$project" '
    first(.[] | select(.creator.login == "vercel[bot]" and .context == $project) | .state)
    // "waiting"' <<< "$statuses")
  echo "$project: $state"
  case "$state" in
    success) break ;;
    failure|error) exit 1 ;;
  esac
  if (( attempt == 40 )); then
    echo "Timed out waiting for $project on $GITHUB_SHA" >&2
    exit 1
  fi
  sleep 15
done

# Read-only smoke tests. Allow a cold container time to start.
request() {
  curl -fsS --retry 2 --connect-timeout 10 --max-time 75 --retry-max-time 100 "$@"
}

if [[ $1 == frontend ]]; then
  page=$(request "$frontend/login")
  grep -q '<app-root' <<< "$page"
  echo "Frontend login page check passed."
  exit 0
fi

request "$api/actuator/health" | jq -e '.status == "UP"' >/dev/null
headers=$(request -X OPTIONS -D - -o /dev/null "$api/api/v1/auth/login" \
  -H "Origin: $frontend" \
  -H 'Access-Control-Request-Method: POST' \
  -H 'Access-Control-Request-Headers: content-type')
origin=$(awk 'tolower($1) == "access-control-allow-origin:" {print $2}' <<< "$headers" | tr -d '\r')
[[ $origin == "$frontend" ]] || { echo "Unexpected CORS origin" >&2; exit 1; }
echo "API health and login CORS checks passed."

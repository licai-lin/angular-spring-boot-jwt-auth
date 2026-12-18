#!/bin/sh
set -eu
if [ -n "${JWT_PRIVATE_KEY_B64:-}" ] || [ -n "${JWT_PUBLIC_KEY_B64:-}" ]; then
    umask 077
    dir=$(mktemp -d)
    export JWT_PRIVATE_KEY_PATH="$dir/private.pem"
    export JWT_PUBLIC_KEY_PATH="$dir/public.pem"
    printf '%s' "${JWT_PRIVATE_KEY_B64:?}" | base64 -d > "$JWT_PRIVATE_KEY_PATH"
    printf '%s' "${JWT_PUBLIC_KEY_B64:?}" | base64 -d > "$JWT_PUBLIC_KEY_PATH"
    unset JWT_PRIVATE_KEY_B64 JWT_PUBLIC_KEY_B64
fi
exec java -jar app.jar

#!/bin/sh
set -eu
cd "$(dirname "$0")"
umask 077
if [ ! -f .env ]; then
    password=$(openssl rand -hex 24)
    printf 'DB_PASSWORD=%s\nJWT_PRIVATE_KEY_PATH=./keys/private.pem\nJWT_PUBLIC_KEY_PATH=./keys/public.pem\n' "$password" > .env
fi
mkdir -p keys
if [ ! -f keys/private.pem ] && [ ! -f keys/public.pem ]; then
    openssl genpkey -algorithm RSA -pkeyopt rsa_keygen_bits:3072 -out keys/private.pem
    openssl pkey -in keys/private.pem -pubout -out keys/public.pem
fi
docker compose up -d --wait

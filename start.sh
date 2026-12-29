#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")"

export DB_HOST="${DB_HOST:-localhost}"
export DB_PORT="${DB_PORT:-3306}"
export DB_USERNAME="${DB_USERNAME:-root}"
export DB_PASSWORD="${DB_PASSWORD:-12345678}"

find_jar() {
    ls -t target/coffee-shop-*.jar 2>/dev/null | head -n 1 || true
}

JAR="$(find_jar)"
if [ -z "$JAR" ]; then
    echo "[coffee-shop] No jar found under target, building..."
    if ! command -v mvn >/dev/null 2>&1; then
        echo "[coffee-shop] Maven not found. Package the project first (mvn clean package) or install Maven." >&2
        exit 1
    fi
    mvn -q -DskipTests package
    JAR="$(find_jar)"
fi

if [ -z "$JAR" ]; then
    echo "[coffee-shop] Build finished but no runnable jar was found." >&2
    exit 1
fi

echo "[coffee-shop] DB: ${DB_USERNAME}@${DB_HOST}:${DB_PORT}/coffee_shop"
echo "[coffee-shop] Starting ${JAR}"
exec java -jar "$JAR" "$@"

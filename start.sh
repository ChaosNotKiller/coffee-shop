#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")"

export DB_HOST="${DB_HOST:-localhost}"
export DB_PORT="${DB_PORT:-3306}"
export DB_USERNAME="${DB_USERNAME:-root}"
export DB_PASSWORD="${DB_PASSWORD:-12345678}"

export OPENAI_BASE_URL="${OPENAI_BASE_URL:-https://dashscope.aliyuncs.com/compatible-mode/v1}"
export OPENAI_API_KEY="${OPENAI_API_KEY:-}"
export OPENAI_MODEL="${OPENAI_MODEL:-deepseek-v4.1-flash-1214}"

APP_VERSION="$(sed -n 's:.*<version>\(v[^<]*\)</version>.*:\1:p' pom.xml 2>/dev/null | head -n 1 || true)"

find_latest_jar() {
    ls -t target/coffee-shop-*.jar 2>/dev/null | head -n 1 || true
}

JAR=""
if [ -n "$APP_VERSION" ] && [ -f "target/coffee-shop-${APP_VERSION}.jar" ]; then
    JAR="target/coffee-shop-${APP_VERSION}.jar"
fi

if [ -z "$JAR" ]; then
    if [ -n "$APP_VERSION" ]; then
        echo "[coffee-shop] target/coffee-shop-${APP_VERSION}.jar not found, building..."
    else
        echo "[coffee-shop] No runnable jar found under target, building..."
    fi
    if ! command -v mvn >/dev/null 2>&1; then
        echo "[coffee-shop] Maven not found. Package the project first (mvn clean package) or install Maven." >&2
        exit 1
    fi
    if ! mvn -q -DskipTests package; then
        echo "[coffee-shop] Build failed. See the Maven output above." >&2
        exit 1
    fi
    if [ -n "$APP_VERSION" ] && [ -f "target/coffee-shop-${APP_VERSION}.jar" ]; then
        JAR="target/coffee-shop-${APP_VERSION}.jar"
    else
        JAR="$(find_latest_jar)"
    fi
fi

if [ -z "$JAR" ]; then
    echo "[coffee-shop] Build finished but no runnable jar was found." >&2
    exit 1
fi

AI_KEY_STATE="not set"
if [ -n "${OPENAI_API_KEY}" ]; then
    AI_KEY_STATE="set"
fi

echo "[coffee-shop] DB: ${DB_USERNAME}@${DB_HOST}:${DB_PORT}/coffee_shop"
echo "[coffee-shop] AI: model=${OPENAI_MODEL}, api-key=${AI_KEY_STATE}"
if [ "$AI_KEY_STATE" != "set" ]; then
    echo "[coffee-shop] AI key is not set: AI chat returns 503, normal ordering still works."
fi
echo "[coffee-shop] Starting ${JAR}"
exec java -jar "$JAR" "$@"

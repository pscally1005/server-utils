#!/usr/bin/env bash
# Deploy the built plugin jar to the server's plugins/ directory over SFTP,
# skipping the upload when the jar already on the server is byte-identical.
#
# Why skip? The deploy workflow runs on both pull requests and pushes to main.
# Merging a PR whose jar was already uploaded for testing triggers a second,
# redundant upload of (thanks to the reproducible build in pom.xml) the exact
# same bytes -- hot-swapping the jar under the running server, which corrupts
# lazy class loading (NoClassDefFoundError for not-yet-loaded classes; see
# ClassPreloader). A PR with changed code produces a different hash and still
# uploads, preserving the open-PR-then-reboot test flow.
#
# Failure policy:
#   - Hash comparison problems (remote jar missing, server unreachable, auth
#     hiccup during download) never block a deploy: we log and upload anyway.
#   - A failed upload DOES fail the script (nonzero exit): silently not
#     deploying would be worse than a red workflow run.
#
# Required environment (same secrets the old sftp-upload-action step used):
#   SFTP_HOST, SFTP_USERNAME, SFTP_PASSWORD, SFTP_ROOT_DIR
# Optional:
#   SFTP_PORT   (default 22)
#   JAR_PATH    (default target/server-utils-1.0-SNAPSHOT.jar; or pass as $1)
#
# Uses curl's SFTP support (present in the ubuntu-latest runner image), so no
# extra packages are needed. The password is passed via a curl config on
# stdin, never on the command line.
set -euo pipefail

JAR_PATH="${1:-${JAR_PATH:-target/server-utils-1.0-SNAPSHOT.jar}}"
SFTP_PORT="${SFTP_PORT:-22}"

for var in SFTP_HOST SFTP_USERNAME SFTP_PASSWORD SFTP_ROOT_DIR; do
    if [ -z "${!var:-}" ]; then
        echo "deploy-jar: required environment variable $var is not set" >&2
        exit 1
    fi
done

if [ ! -f "$JAR_PATH" ]; then
    echo "deploy-jar: jar not found at $JAR_PATH" >&2
    exit 1
fi

if ! curl --version | head -n 1 >/dev/null || ! curl --version | grep -qw sftp; then
    echo "deploy-jar: this curl has no SFTP support; cannot deploy" >&2
    exit 1
fi

JAR_NAME="$(basename "$JAR_PATH")"
REMOTE_URL="sftp://${SFTP_HOST}:${SFTP_PORT}/${SFTP_ROOT_DIR}/plugins/${JAR_NAME}"

# curl config passed on stdin so the password never appears in argv/ps.
# Escape backslashes and double quotes for curl's config syntax.
curl_config() {
    local escaped="${SFTP_PASSWORD//\\/\\\\}"
    escaped="${escaped//\"/\\\"}"
    printf 'user = "%s:%s"\n' "$SFTP_USERNAME" "$escaped"
    printf 'insecure\n'          # SFTP host-key checking off, as with the old action
    printf 'connect-timeout = 20\n'
    printf 'max-time = 300\n'
}

local_hash="$(sha256sum "$JAR_PATH" | awk '{print $1}')"
echo "deploy-jar: local  $JAR_NAME sha256=$local_hash"

tmp_remote="$(mktemp)"
trap 'rm -f "$tmp_remote"' EXIT

if curl_config | curl -K - -sS -o "$tmp_remote" "$REMOTE_URL" 2>/dev/null; then
    remote_hash="$(sha256sum "$tmp_remote" | awk '{print $1}')"
    echo "deploy-jar: remote $JAR_NAME sha256=$remote_hash"
    if [ "$local_hash" = "$remote_hash" ]; then
        echo "deploy-jar: remote jar is identical -- skipping upload (no hot-swap of the running server)"
        exit 0
    fi
    echo "deploy-jar: remote jar differs -- uploading"
else
    echo "deploy-jar: could not download remote jar for comparison (missing or unreachable) -- uploading anyway"
fi

curl_config | curl -K - -sS -T "$JAR_PATH" "$REMOTE_URL"
echo "deploy-jar: uploaded $JAR_NAME -- reboot the server to load it"

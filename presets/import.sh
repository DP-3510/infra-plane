#!/usr/bin/env bash
# Import infra-plane preset documents into MongoDB.
#
# All presets in this repo target infra-plane's OWN four dedicated
# collections (services / configs / service reports / tokens) inside
# INFRASTRUCTURE_DATA_BASE_NAME — there are no app-owned collections here.
# Files are routed by filename prefix:
#   service-*.json        -> SERVICES_COLLECTION_NAME
#   config-*.json         -> CONFIGS_COLLECTION_NAME
#   report-*.json         -> SERVICES_REPORTS_COLLECTION_NAME
#   token-*.json          -> TOKENS_COLLECTION_NAME
#
# Usage:
#   MONGO_URI="mongodb://user:pass@host:27017" \
#   INFRASTRUCTURE_DATA_BASE_NAME=infra_plane_db \
#   SERVICES_COLLECTION_NAME=infra_plane_services \
#   CONFIGS_COLLECTION_NAME=infra_plane_configs \
#   SERVICES_REPORTS_COLLECTION_NAME=infra_plane_service_reports \
#   TOKENS_COLLECTION_NAME=infra_plane_tokens \
#   ./presets/import.sh [--dry-run]
#
# The five namespace variables mirror infra-plane's own env vars
# (docker/development/app-env/collections.env) — set them to the values
# your deployment actually uses.
#
# Notes:
#   - mongoimport expects NDJSON (one document per line); preset files are
#     pretty-printed single documents, so each file is compacted with
#     `tr -d '\n'` (safe: raw newlines cannot appear inside JSON strings).
#   - --mode=insert is always used: existing documents are never
#     overwritten. Re-running fails on duplicate _ids — delete the
#     document first if you need to replace a preset.

set -euo pipefail

SCRIPT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
PRESETS_DIR="$SCRIPT_DIR/infra-plane"

DRY_RUN=0
for arg in "$@"; do
    case "$arg" in
        --dry-run) DRY_RUN=1 ;;
        *) echo "Unknown argument: $arg" >&2; exit 2 ;;
    esac
done

if [[ -z "${MONGO_URI:-}" ]]; then
    echo "ERROR: MONGO_URI is not set. Example: MONGO_URI=\"mongodb://localhost:27017\" $0" >&2
    exit 2
fi

NAMESPACE_VARS=(
    INFRASTRUCTURE_DATA_BASE_NAME
    SERVICES_COLLECTION_NAME
    CONFIGS_COLLECTION_NAME
    SERVICES_REPORTS_COLLECTION_NAME
    TOKENS_COLLECTION_NAME
)

if [[ "$DRY_RUN" -eq 0 ]]; then
    for var in "${NAMESPACE_VARS[@]}"; do
        if [[ -z "${!var:-}" ]]; then
            echo "ERROR: $var is not set (required — infra-plane namespace env vars)." >&2
            exit 2
        fi
    done
fi

# dry-run placeholders keep the printed commands readable without real values
INFRASTRUCTURE_DATA_BASE_NAME="${INFRASTRUCTURE_DATA_BASE_NAME:-<infra-data-base>}"
SERVICES_COLLECTION_NAME="${SERVICES_COLLECTION_NAME:-<services-collection>}"
CONFIGS_COLLECTION_NAME="${CONFIGS_COLLECTION_NAME:-<configs-collection>}"
SERVICES_REPORTS_COLLECTION_NAME="${SERVICES_REPORTS_COLLECTION_NAME:-<service-reports-collection>}"
TOKENS_COLLECTION_NAME="${TOKENS_COLLECTION_NAME:-<tokens-collection>}"

run_import() {
    local collection="$1" file="$2"
    if [[ "$DRY_RUN" -eq 1 ]]; then
        echo "DRY-RUN: mongoimport --uri \"$MONGO_URI\" --db \"$INFRASTRUCTURE_DATA_BASE_NAME\" --collection \"$collection\" --mode=insert --file <(tr -d '\\n' < \"$file\")"
    else
        mongoimport --uri "$MONGO_URI" --db "$INFRASTRUCTURE_DATA_BASE_NAME" \
            --collection "$collection" --mode=insert --file <(tr -d '\n' < "$file")
    fi
}

for file in "$PRESETS_DIR"/*.json; do
    base="$(basename "$file")"
    case "$base" in
        service-*)   collection="$SERVICES_COLLECTION_NAME" ;;
        config-*)    collection="$CONFIGS_COLLECTION_NAME" ;;
        report-*)    collection="$SERVICES_REPORTS_COLLECTION_NAME" ;;
        token-*)     collection="$TOKENS_COLLECTION_NAME" ;;
        *) echo "ERROR: cannot route $base — rename to service-*/config-*/report-*/token-* prefix." >&2; exit 2 ;;
    esac
    echo "==> $base -> $INFRASTRUCTURE_DATA_BASE_NAME.$collection"
    run_import "$collection" "$file"
done

echo "Done."

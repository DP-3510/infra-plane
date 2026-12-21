# infra-plane presets — ready-to-import seed documents

Preset documents for an immediate first run of infra-plane: the
**service identity documents** every DP-3510 app needs to authenticate
against infra-plane, plus copy-and-edit templates for the remaining
three dedicated collections (configs, service reports, tokens).

infra-plane owns no app data of its own — its four dedicated MongoDB
collections (`SERVICES_COLLECTION_NAME`, `CONFIGS_COLLECTION_NAME`,
`SERVICES_REPORTS_COLLECTION_NAME`, `TOKENS_COLLECTION_NAME` inside
`INFRASTRUCTURE_DATA_BASE_NAME`) are the security/registry store that
gates every downstream app. The remote-configuration and
service-report documents that apps fetch through it are seeded by each
app's own `presets/infra-plane/` directory (see
[market-data-collector](../../market-data-collector/presets/README.md),
[feature-engine](../../feature-engine/presets/README.md),
[quant-research-engine](../../quant-research-engine/presets/README.md)) —
this directory holds only infra-plane-owned documents.

## Adjust first

1. **`authHashKey`** — every `service-*.json` ships the SHA-256 of the
   placeholder clear key `REPLACE_ME_CLEAR_KEY`
   (`e6e2e364…85508`). For each service set `APP_AUTH_CLEAR_KEY` (env or
   Vault) to the same value, or — better — issue a distinct clear key per
   app and replace `authHashKey` with
   `printf %s '<clear-key>' | sha256sum` (lowercase hex; infra-plane
   compares `SHA-256(APP_AUTH_CLEAR_KEY)` via `AuthHashSupport`).
   `APP_ACCESS_TOKEN` is presence-checked only and is not sent on the
   wire by the current SDK.
2. **`dataBaseList` grants** — generated from the shared-config preset
   (`supported_assets_map` = six USDT pairs, all `{market}_{series}`
   databases). If your deployment's shared config names different
   databases/collections or assets, extend the grant lists to match —
   infra-plane has **no wildcard**: every `(database, collection)` pair
   an app touches must be listed or universal-endpoint calls fail
   `SECURITY`. COIN-M collections use the `_usd` suffix variant of the
   `supported_assets_map` values (see `DataHandler`'s coinm rename).
   Grant philosophy used here: MDC gets `READ`+`WRITE` on every
   market-data namespace it collects into (no `DELETE` — it never
   removes documents); feature-engine gets `READ` on market-data
   namespaces and `READ`+`WRITE`+`DELETE` on `features_archive_market_data`
   (its reconciler removes stale feature docs); QRE gets `READ`+`WRITE`+`DELETE`
   on every `quant_research_reports` collection and `READ` on market-data.
   All three get `READ` on the infra-plane configs/service-reports
   collections (stats/reload commands) — config/report *content* access
   is governed separately by `ownedConfigs`/`ownedServiceReports`.
3. **`ownedConfigs` / `ownedServiceReports`** — must mirror the
   bidirectional ownership contract: the config/report document's
   `owners` array must list the service id AND the service document must
   list the document id (configs) or map it to permissions (reports).
   Values match the app presets' document ids.
4. **Namespace names** — the grants assume the development preset
   namespace (`infra_plane_db`, `infra_plane_configs`,
   `infra_plane_service_reports`). If `INFRASTRUCTURE_DATA_BASE_NAME` or
   the collection-name env vars differ in your deployment, rename the
   `infra_plane_db`/`infra_plane_*` keys in every `service-*.json`
   accordingly (market-data database names come from the shared config,
   not from env).
5. **Templates are optional** — `config-template-01.json`,
   `report-template-01.json`, and `token-template-01.json` are
   copy-and-edit schema illustrations (see
   [docs/service/data-models.md](../docs/service/data-models.md)). Skip
   them unless you need a worked example; real config/report documents
   come from the app repos' presets.

## Layout

```text
presets/
  import.sh                                  — mongoimport driver (see below)
  infra-plane/                               — infra-plane's own collections
    service-market-data-collector-01.json    — MDC service identity + grants
    service-feature-engine-01.json           — FE service identity + grants
    service-quant-research-engine-01.json    — QRE service identity + grants
    config-template-01.json                  — Config_Model schema example
    report-template-01.json                  — ServiceReport_Model schema example
    token-template-01.json                   — Token_Model schema example
```

Document shapes are defined by infra-plane's own repositories — see
[docs/service/data-models.md](../docs/service/data-models.md) for the
normative BSON schemas (`dataBaseList` → `collectionList` keying,
`ownedServiceReports` → `reportId → [permissions]`, token
`allowedServices` → `allowedEndPoints`).

## Import

Requires [MongoDB Database Tools](https://www.mongodb.com/docs/database-tools/)
(`mongoimport`). Preset files are pretty-printed single documents; the
script compacts each to one line (NDJSON) on the fly — mongoimport's
expected format — routes each file to its collection by filename prefix,
and always uses `--mode=insert` (never overwrites).

```bash
MONGO_URI="mongodb://user:pass@host:27017" \
INFRASTRUCTURE_DATA_BASE_NAME=infra_plane_db \
SERVICES_COLLECTION_NAME=infra_plane_services \
CONFIGS_COLLECTION_NAME=infra_plane_configs \
SERVICES_REPORTS_COLLECTION_NAME=infra_plane_service_reports \
TOKENS_COLLECTION_NAME=infra_plane_tokens \
./presets/import.sh [--dry-run]
```

The namespace variables are infra-plane's own env vars — set them to the
values your deployment uses (defaults in
`docker/development/app-env/collections.env`).

**Ordering:** import these service documents before starting the apps —
`isServiceAuthorized` fails closed when the service document is missing,
so apps cannot bootstrap their remote config/report loads until their
identity exists. Then seed each app's config/report documents from that
app's `presets/`.

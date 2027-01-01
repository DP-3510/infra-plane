# Section 03 — `INFRA_PLANE_*` performance-config module (QRE trio, adapted)

## 1. Pattern source

QRE `SimulationPerformanceConfigurations` trio (catalog §2.3):
`additional_modules/configs/SimulationPerformanceConfigurations.java` (13 `public final`
UPPER_SNAKE knobs + `ARE_SET`, no-arg defaults ctor, full ctor, **static `resolve()`** that
reads `ModuleManager.getAdditionalModules("simulation-performance-config")` with
WARNING+defaults fallback) +
`additional_modules/configs/builders/env/SimulationPerformanceConfigurationsBuilder.java`
(`Environment` ctor injection null→`ModuleManager.getEnvironment()`, `tryToBuild()` with
`environment.parseInt/parseLong(key, default)` per knob into `...Result` vars, single
combined `getSuccess()` check, static `processing()/processingWithResult()`) +
`expl/environment/simulation-performance.env.example` + kebab module key registered in a
setter.

infra-plane adaptation: same trio, `INFRA_PLANE_` env prefix, module key
`"infra-plane-performance-config"`, consumers are **static** `Saved*` classes and repository
impls — so `resolve()` is the resolution path (exactly the QRE loader/command-side
idiom), but consumers MUST cache the resolved instance per §3.5 because infra-plane call
sites are per-request, unlike QRE's per-run setup.

## 2. New files

```text
infra-plane/src/main/java/io/github/dp3510/infra_plane/
├── additional_modules/configs/
│   ├── InfraPlanePerformanceConfigurations.java          (new)
│   └── builders/env/
│       └── InfraPlanePerformanceConfigurationsBuilder.java (new)
expl/environment/infra-plane-performance.env.example       (new)
```

`additional_modules/configs/` currently holds only `EndPointConfigurations` and
`MongoDBConfgurations`; `builders/env/` is a new subpackage mirroring QRE layout (infra-plane
loaders live in `additional_modules/loaders/env/` — the builder goes under `configs/` per
QRE shape; both placements defensible, QRE parity chosen).

## 3. `InfraPlanePerformanceConfigurations` — knobs

All `public final` fields, UPPER_SNAKE, `ARE_SET` flag, two constructors (no-arg defaults +
`ARE_SET=false`; full ctor `ARE_SET=true`), static `resolve()`:

```java
public static InfraPlanePerformanceConfigurations resolve() {
    // cast ModuleManager.getAdditionalModules("infra-plane-performance-config")
    // WARNING + new InfraPlanePerformanceConfigurations() when absent/wrong type
}
```

### 3.5 Consumption contract — cached resolution, never per-request `resolve()`

`ModuleManager.getAdditionalModules(key)` emits **2× INFO log lines per call** (core
`ModuleManager.java:266-278`). QRE's `resolve()` is designed for per-run-setup call sites;
infra-plane's consumers (`Saved*` cache accessors, repository many-ops) run **per REST
request** — calling `resolve()` there would flood logs on the hottest path in the service.

Rule for ALL consumers (this section's future readers, `sections/04` §2.1,
`sections/02` §3.3): resolve **once**, cache in a `volatile` field; `resolve()` itself stays
uncached with its WARNING+defaults fallback — it is the *resolver*, not the hot-path API:

```java
private volatile InfraPlanePerformanceConfigurations performanceConfig;   // static volatile in Saved* classes

private InfraPlanePerformanceConfigurations performanceConfig() {
    if (this.performanceConfig == null)
        this.performanceConfig = InfraPlanePerformanceConfigurations.resolve();
    return this.performanceConfig;
}
```

Benign first-use race is acceptable (`resolve()` is side-effect-free; WARNING logged at
most once per racer).

| Field | Env var | Type | Default | Rationale |
|---|---|---|---|---|
| `SAVED_ENTITIES_IDLE_TTL_MS` | `INFRA_PLANE_SAVED_ENTITIES_IDLE_TTL_MS` | long | `600_000` | preserves `SavedServices.java:24` `60_000 * 10` |
| `SAVED_ENTITIES_MAX_SIZE` | `INFRA_PLANE_SAVED_ENTITIES_MAX_SIZE` | int | `10000` | **bounded by default** (user ruling, former OQ-3): active hardening, not opt-in. `-1` remains the explicit "unlimited" escape hatch; any `>= 0` enables oldest-first eviction at that size (step q05). |
| `UNIVERSAL_BATCH_SIZE` | `INFRA_PLANE_UNIVERSAL_BATCH_SIZE` | int | `1000` | chunk size for the 5 chunked ops in `Universal_RepositoryImpl` (step q04); `<= 0` rejected by builder → falls back to default via failed result |

Getter per field, one-liners with `this.`, `// FIELD` comments — DP-3510 style.

## 4. `InfraPlanePerformanceConfigurationsBuilder`

- Fields: `private final Environment environment;` default ctor
  `this(ModuleManager.getEnvironment())`, injected ctor null→default (same idiom as
  `L2AppStarterImpl.java:25-29`).
- `tryToBuild()`: one `environment.parseLong/parseInt(KEY, default)` per knob into
  `...Result` locals, single combined `if (!a.getSuccess() || ...) return null;`-style
  guard per QRE (`catalog §2.3`), then `new InfraPlanePerformanceConfigurations(...)`.
- Static `processing()`/`processingWithResult()` returning
  `ProcessingResult<InfraPlanePerformanceConfigurations>`.
- Class javadoc-free, section comments `// VARIABLES`/`// CONSTRUCTORS`/`// OTHER`.

## 5. Wiring — non-fatal, inside existing bootstrap

`AdditionalDataLoadController_Impl.loadEnvDataWithResult()` already runs the env-data stage
inside the `l2-bootstrap` `TerminalProgressRunner` (4 steps,
`L2AppStarterImpl.java:45-74`). Add, **after** the existing env loaders succeed:

```java
ProcessingResult<InfraPlanePerformanceConfigurations> perfConfigResult =
    new InfraPlanePerformanceConfigurationsBuilder(environment).processingWithResult();
if (perfConfigResult.getSuccess())
    ModuleManager.addAdditionalModule("infra-plane-performance-config", perfConfigResult.getData());
else
    ModuleManager.addAdditionalModule("infra-plane-performance-config", new InfraPlanePerformanceConfigurations());
```

- **Non-fatal by design** (QRE `NextGenServicesSetter.java:85-92` precedent): a bad env var
  logs the builder's error but startup continues on defaults — performance knobs must never
  block boot. `resolve()` covers the missed-registration case anyway.
- `ModuleManager.addAdditionalModule(key, obj)` returns boolean (core API, catalog §2.1) —
  log WARNING on `false`, do not fail.
- Progress step count stays 4 — the build folds into the env-data stage; do NOT add a 5th
  `advanceStep` (would require touching the runner contract for no operator value).

## 6. `expl/environment/infra-plane-performance.env.example`

New file (dir `expl/environment/` exists but is currently empty). Header comment + one
commented line per env var with its **default value**, e.g.:

```bash
# INFRA_PLANE_SAVED_ENTITIES_IDLE_TTL_MS=600000
# INFRA_PLANE_SAVED_ENTITIES_MAX_SIZE=10000
# INFRA_PLANE_UNIVERSAL_BATCH_SIZE=1000
```

Matching the style of `expl/environment/*.example` files produced by core-alignment
s05-04/s05-05 (placeholder values only, no secrets — these are non-secret numeric knobs).

## 7. Acceptance

- `mvn -B -ntp -f infra-plane/pom.xml clean compile` green.
- Boot with `INFRA_PLANE_UNIVERSAL_BATCH_SIZE=abc` → WARNING logged, app continues, defaults
  in effect (verify via `resolve()` in a unit test, step q08).
- `git grep -n "INFRA_PLANE_" expl/environment/infra-plane-performance.env.example` lists
  all three vars.
- No changes to `Universal_RepositoryInt` or REST surface.

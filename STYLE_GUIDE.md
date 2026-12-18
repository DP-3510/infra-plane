# infra-plane Style Guide

This guide defines the coding style for contributors to infra-plane. It is intentionally
repository-local: following this file does not require access to any private tooling or machine-specific
configuration.

## 1. Scope

These rules apply to production code in `infra-plane/src/main/java`. Tests may use normal JUnit idioms,
assertions, lifecycle annotations, and `throws` declarations when that is the clearest test style, but
test files still keep the same import-section headers and general formatting rules.

The goal is consistency with the existing infra-plane codebase. Do not rewrite unrelated code only to make it
more idiomatic according to a different Java style.

## 2. Error handling and operational results

`ProcessingResult<T>` is the standard operational result type for production code.

1. Almost every operational production method returns `ProcessingResult<T>`, including methods that
   mostly mutate state. Choose a meaningful payload such as the created object, updated object, list,
   count, identifier, or `Boolean` instead of returning `void`, so the caller can tell whether the
   operation succeeded and can stop processing.
2. Do not throw exceptions across operational module boundaries. Wrap operational method bodies in
   `try`/`catch` and convert caught exceptions into `ProcessingResult.error(LogStatus.EXCEPTION, ..., e)`.
3. Constructing a `ProcessingResult` also emits the operational log entry. Returning or constructing one
   is the normal way to report an operational result; do not introduce a separate logging framework for
   this repository's output.
4. Callers must check `getSuccess()` before using `getData()`. On failure, stop the current operation or
   return a higher-level `ProcessingResult.error(...)` that explains why processing cannot continue.
5. Result variables end with `Result`, for example `moduleResult` or `loadResult`.
6. Narrow exceptions to the `ProcessingResult<T>` rule are constructors, simple getters/setters and
   getter-like accessors, validators/checkers, small pure internal helpers that cannot fail, and methods
   whose signature is fixed by an interface or framework. Such methods still handle operational failures
   deliberately instead of leaking implementation exceptions.
7. Terminal command implementations may have a framework-fixed `void processing()` signature, but their
   bodies still use the same validation, `try`/`catch`, and `ProcessingResult` reporting conventions.
   Command setters return `ProcessingResult<Boolean>` and check the result of every
   `placeCommand`/`replaceCommand` call, stopping on the first failure.

Typical caller shape:

```java
ProcessingResult<ExampleModule> moduleResult = buildModule();
if (!moduleResult.getSuccess())
    return ProcessingResult.error(LogStatus.ERROR, "Cannot proceed, failed to build module.");

ExampleModule module = moduleResult.getData();
```

Typical operational method shape:

```java
public ProcessingResult<String> processing(
    String id
) {
    try {
        if (!validateInputArgs(id))
            return ProcessingResult.error(LogStatus.ERROR, "Wrong input args.");

        return ProcessingResult.success(LogStatus.INFO, "Example processed.", id);
    }
    catch (Exception e) {
        return ProcessingResult.error(LogStatus.EXCEPTION, "Exception while processing example.", e);
    }
}
```

### Log statuses

Use the existing `ProcessingResult.LogStatus` values consistently:

- `INFO` — routine successful operation information.
- `MESSAGE` — milestones and progress intended for the operator.
- `WARNING` — expected but unusual states, such as a missing optional value.
- `ERROR` — a failed validation, precondition, or operational step.
- `SECURITY` — authentication, authorization, or permission denial.
- `EXCEPTION` — a caught exception; pass the caught exception object.

Messages are English sentences ending with a period. Put variable values in square brackets, for example
`"Variable [id] is null."` or `"Cannot process asset [" + asset + "]."`. Never include passwords,
tokens, private keys, secret-bearing objects, or secret values in messages.

## 3. Validation

Public operational methods validate input before acting.

1. Use a private validator such as `validateInputArgs(...)`.
2. Check one argument or one cohesive condition at a time.
3. A validator returns `boolean`, but it logs the concrete failure with `ProcessingResult.error(...)`
   immediately before returning `false`.
4. Wrap validator bodies in `try`/`catch`; a caught exception logs `LogStatus.EXCEPTION` and returns
   `false`.
5. After a failed validator, the caller normally returns
   `ProcessingResult.error(LogStatus.ERROR, "Wrong input args.")` or an equivalently specific
   higher-level failure such as `"Cannot proceed, validations are not passed."`.
6. Validators are class members and must be placed immediately after getters/setters and before all
   other functional sections.

## 4. Formatting

1. Use four spaces for indentation. Do not use tabs. Use LF line endings.
2. Put the opening brace of a class, method, or control statement on the same line.
3. Put `catch` and `else` on a new line after the closing brace.
4. In multi-line method or constructor signatures, write one parameter per line and put `) {` on its
   own line. This also applies when there is only one parameter. Very short one-argument utility
   signatures may remain on one line when that matches nearby established code.
5. A single-statement `if` may omit braces with the body on the next line. Use braces when the body is
   compound or when logging and returning together make the control flow clearer.
6. Split combined conditions onto separate lines when that improves auditability.
7. Use blank lines to group related fields and assignments into logical pairs or units.
8. Write paired getters and setters as one-line methods using `this.` where applicable, for example
   `public String getId() { return this.id; }`.
9. Do not use wildcard imports in new code.
10. Do not add trailing whitespace.

## 5. Import sections

Java files keep section comments immediately after the `package` statement, in this order even when a
section is empty:

```java
// java
// mvn
// core
// sdk
// own
```

Use `// spring` instead of `// mvn` in files where the established surrounding code uses the Spring
section label for framework imports.

Section meanings:

- `// java` — Java platform imports.
- `// mvn` or `// spring` — external dependency and framework imports.
- `// core` — imports of the core library (`io.github.dp3510.core.*`), which this repository
  consumes as a Maven dependency.
- `// sdk` — SDK integration imports when a file genuinely uses them. This repository currently has no
  SDK dependency, so this section normally stays empty.
- `// own` — this repository's own `io.github.dp3510.infra_plane.*` imports.

Keep the sections in the fixed order even when empty. Do not collapse or reorder them.

## 6. Class member hierarchy

Use upper-case section comments inside classes. Class member hierarchy is fixed: `// VARIABLES` ->
`// CONSTRUCTORS` -> `// GETTERS & SETTERS` -> `// VALIDATORS` -> the rest of the functions
(`// READ`, `// WRITE`, `// DELETE`, `// IMPL`, `// OTHER`, `// TOOLS`).

Only include sections that are meaningful for the class, but preserve this order when the sections are
present. Validator functions must be placed immediately after getters/setters and before all other
functions. Use short lower-case step comments inside methods when they clarify the operation, for
example `// data load` or `// data parse into models`.

### Exact `// WRITE` and `// IMPL` semantics

Use `// WRITE` only for genuine CRUD write-operation sections in a read/write/delete structure. A
method does not qualify merely because it is named `write`, writes to a stream, writes to a console,
queues bytes, prints output, or performs non-CRUD file or network I/O.

Use `// IMPL` for general implementation or operational sections, including non-CRUD I/O. Examples are
terminal output implementation methods, stream adaptation, operational orchestration, protocol
handling, and other behavior that is not CRUD persistence or a CRUD write endpoint.

Do not perform broad section-comment rewrites. Preserve genuine CRUD `// WRITE` sections and use
`// IMPL` only where the section is implementation/operation behavior rather than CRUD writing.

## 7. Naming

1. Packages use lower-case snake_case segments where words need separation. The repository layout is
   role-based: `main/` for starters, `modules/` for module classes and static holders, `builders/env/modules/`
   for environment module builders, `loaders/` (with `env/` and `remote/` subpackages) for data loaders,
   `setters/` for terminal command and wiring setters, `commands/` for terminal commands (grouped by
   purpose), and `controllers/`, `services/`, `repositories/`, `models/`, `security/`, and `tools/` for the
   Spring-facing and support layers.
2. Classes use PascalCase and normally carry a role suffix such as `Command`, `Setter`, `Builder`,
   `Module`, `Handler`, `Parser`, `Adapter`, `Controller`, or `Validator` when such a role applies.
   Module classes and static configuration holders carry the `Module` suffix.
3. Interface names end with `Int`, including the core contracts this repository implements:
   `LxAppStarterInt`, `LxDataLoadControllerInt`, `LxBuildableInt<T>`, and `LxProgressTaskInt`, plus the
   repository `*RepositoryInt` contracts.
4. The entry method of an operational module is normally `processing()`. Other method names are
   camelCase verbs such as `fetchById`, `place`, `replaceById`, or `tryToBuild`. Builder implementations
   expose `build()` per `LxBuildableInt<T>`.
5. Constants and immutable configuration fields use UPPER_SNAKE_CASE.
6. Module keys and builder-registry keys use kebab-case, for example `infra-plane-performance`. Terminal
   command names use the established `$ kebab-case` form.
7. Shared modules are registered in the typed core module registry through
   `io.github.dp3510.core.core.ModuleManager`: `addModule(Class<T>, T)`, `replaceModule(Class<T>, T)`,
   `existModule(Class<T>)`, `getModule(Class<T>)` for nullable lookups, and `requireModule(Class<T>)` for
   lookups that must fail loudly. Do not reach into untyped maps or string-keyed registries for modules.
8. Environment values are read through `LxEnvironmentInt` (`ModuleManager.getEnvironment()`, implemented
   by core's `EnvironmentModule`) and secrets through `LxSecretStoreInt`
   (`ModuleManager.getSecretManager()`).
9. Existing public identifiers are compatibility surface. Do not rename or correct established public
   spellings, including misspellings, unless a deliberate API-breaking change has been approved and
   documented.

## 8. Restricted production idioms

Do not introduce the following into production code:

- Javadoc comments;
- Lombok;
- records;
- `var`;
- streams;
- lambdas;
- `Optional`, unless a fixed framework or public API signature requires it;
- enhanced `for` loops where the established pattern is indexed access;
- checked `throws` declarations across operational module boundaries.

Use anonymous classes for asynchronous callbacks and listeners, even when the listener is a
single-method interface. Keep operational error handling inside the callback consistent with the
`ProcessingResult` rules above.

The core library uses explicit constructors and wiring rather than adding a dependency-injection
framework. infra-plane is a Spring Boot application and uses the established Spring annotations
(`@RestController`, `@Service`, `@Repository`, constructor injection into `private final` fields,
no `@Autowired`) required by that integration point.

## 9. Tests

1. Add or update tests for behavior changes.
2. Test classes are named `<X>Test` and live under the matching test package.
3. Tests may use normal JUnit assertions, lifecycle annotations, and `throws` declarations when clear.
   The production `ProcessingResult<T>` return-type rule does not apply to test methods.
4. Test files still keep the ordered import-section comments.
5. Use dummy or placeholder values for credential-shaped inputs. Never use real secrets, tokens,
   passwords, private keys, local machine paths, or environment-specific files in tests.
6. Tests must be deterministic and must not require private infrastructure.

Run the canonical verification command from the repository root before submitting changes:

```bash
mvn -B -ntp -f infra-plane/pom.xml clean verify
```

This command compiles production and test code, enforces compiler warnings as errors, runs the test
suite, and produces the JaCoCo report.

## 10. Example skeleton

The following skeleton illustrates the expected shape. It is an example, not a required class.

```java
package io.github.dp3510.infra_plane.tools.example;
// java
// mvn
// core
// sdk
// own
import io.github.dp3510.core.tools.debugging.ProcessingResult;
import io.github.dp3510.core.tools.debugging.ProcessingResult.LogStatus;

public class ExampleHandler {

    // VARIABLES
    private String lastId;

    // CONSTRUCTORS
    public ExampleHandler(

    ) {
        this.lastId = "not-set";
    }

    // GETTERS & SETTERS
    public String getLastId() { return this.lastId; }
    public void setLastId(String lastId) { this.lastId = lastId; }

    // VALIDATORS
    private boolean validateInputArgs(
        String id
    ) {
        try {
            if (id == null) {
                ProcessingResult.error(LogStatus.ERROR, "Variable [id] is null.");
                return false;
            }

            if (id.isBlank()) {
                ProcessingResult.error(LogStatus.ERROR, "Variable [id] is blank.");
                return false;
            }

            return true;
        }
        catch (Exception e) {
            ProcessingResult.error(LogStatus.EXCEPTION, "Exception while validating input args.", e);
            return false;
        }
    }

    // IMPL
    public ProcessingResult<String> processing(
        String id
    ) {
        try {
            if (!validateInputArgs(id))
                return ProcessingResult.error(LogStatus.ERROR, "Wrong input args.");

            this.lastId = id;
            return ProcessingResult.success(LogStatus.INFO, "Example id processed.", id);
        }
        catch (Exception e) {
            return ProcessingResult.error(LogStatus.EXCEPTION, "Exception while processing example id.", e);
        }
    }
}
```

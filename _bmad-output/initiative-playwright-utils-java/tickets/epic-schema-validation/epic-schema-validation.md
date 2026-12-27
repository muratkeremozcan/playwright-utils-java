---
type: epic
title: "Tests validate responses against schemas"
parent: initiative-playwright-utils-java
covers: [CAP-4]
invariants: [INV-1, INV-2, INV-3, INV-4, INV-5, INV-6]
sources: []
companions: [_bmad-output/initiative-playwright-utils-java/contracts.md]
refined: true
risk: high
---

# Tests validate responses against schemas

## Description

The `validateSchema` utility: JSON Schema and OpenAPI validation, shape assertions, and throw or return mode.

## Outcome

A test author proves a response matches its contract in one chained call and reads exactly which field broke it.

## Invariants

- **INV-1 — API only:** The library shall reference no Playwright `Page`, `BrowserContext` or `Browser` type.
- **INV-2 — Hand-written code:** Agents shall write no Java in `sample-app/backend` or `playwright-tests`.
- **INV-3 — Independent lanes:** Library checks shall pass without the sample backend running.
- **INV-4 — One owner per file:** Each story shall edit only the files that contracts.md assigns to it.
- **INV-5 — Parallel safety:** The library shall behave correctly when JUnit runs tests in parallel.
- **INV-6 — Quality gate:** Every story shall end with `make precommit` passing.

## Requirements

- **E04-REQ-01 — Schema sources:** The validator shall accept a schema as an object, a JSON file or a YAML file.
- **E04-REQ-02 — All errors:** IF a body breaks several rules, THEN the validator shall report every violation with its JSON path.
- **E04-REQ-03 — Throw mode:** IF validation fails in the default mode, THEN the validator shall throw `ValidationException` carrying the result.
- **E04-REQ-04 — Return mode:** WHERE return mode is set, the validator shall return the failed result without throwing.
- **E04-REQ-05 — Shape values:** WHEN a shape is given, the validator shall compare each listed field with its expected value.
- **E04-REQ-06 — Shape functions:** WHEN a shape field holds a predicate, the validator shall apply it to the actual value.
- **E04-REQ-07 — Missing file:** IF a schema file does not exist, THEN the validator shall fail with the resolved path in the message.
- **E04-REQ-08 — Missing library:** IF the optional schema library is absent, THEN the validator shall name the dependency to add.
- **E04-REQ-09 — Chained call:** WHEN a caller chains `validateSchema` on a response, the response shall return itself with the validation result attached.
- **E04-REQ-10 — Injected validator:** WHERE a test class registers the extension, JUnit shall inject a standalone validator.
- **E04-REQ-11 — Operation lookup:** WHEN path, method and status are given, the validator shall use that documented response schema.
- **E04-REQ-12 — Lenient fallback:** IF a lenient lookup finds no schema, THEN the validator shall warn and require only a numeric `status`.
- **E04-REQ-13 — Strict inputs:** IF strict mode lacks a path or method, THEN the validator shall fail with the missing input's name.
- **E04-REQ-14 — Strict gaps:** IF strict mode finds no path, method, status or JSON schema, THEN the validator shall fail with a description of the gap.
- **E04-REQ-15 — Templated paths:** The validator shall match a concrete path to its templated path.
- **E04-REQ-16 — Status ranges:** The validator shall try the exact status, then its range, then `default`.
- **E04-REQ-17 — Nested references:** WHILE strict mode is on, the validator shall resolve local references at any depth, including recursive schemas.
- **E04-REQ-18 — Unsupported references:** IF strict mode meets a remote or unresolved reference, THEN the validator shall fail and name it.
- **E04-REQ-19 — Version rules:** The validator shall apply OpenAPI 3.0 `nullable` and OpenAPI 3.1 JSON Schema 2020-12 rules.
- **E04-REQ-20 — Input untouched:** The validator shall leave the caller's spec object unchanged.

## Story Coverage Matrix

| Story | Outcome | Requirements Covered |
| --- | --- | --- |
| **4.1** | Bodies are validated against JSON Schema and shape | E04-REQ-01 to E04-REQ-08 |
| **4.2** | Responses are checked against OpenAPI in one chain | E04-REQ-09 to E04-REQ-20 |

## Done when

- JSON Schema and OpenAPI inputs give the same result type and error format.
- `validateSchema` works chained on a response and standalone on any body.

## Boundaries

- Non-goal: Zod. It is a TypeScript library; typed records plus JSON Schema cover the need.
- Non-goal: validation cards in a browser page.

## References

- parent — _bmad-output/initiative-playwright-utils-java/initiative-playwright-utils-java.md, section Capabilities
- contracts — _bmad-output/initiative-playwright-utils-java/contracts.md
- docs — ../playwright-utils/docs/api-request.md, section Schema Validation
- code — ../playwright-utils/src/api-request/schema-validation

---
id: 2
type: story
title: "Responses are checked against OpenAPI in one chain"
parent: epic-schema-validation
covers: [E04-REQ-09, E04-REQ-10, E04-REQ-11, E04-REQ-12, E04-REQ-13, E04-REQ-14, E04-REQ-15, E04-REQ-16, E04-REQ-17, E04-REQ-18, E04-REQ-19, E04-REQ-20]
invariants: [INV-1, INV-2, INV-3, INV-4, INV-5, INV-6]
context: [_bmad-output/initiative-playwright-utils-java/contracts.md]
after: [1, "3.1"]
refined: true
hitl: false
risk: high
---

# Responses are checked against OpenAPI in one chain

## Description

A test author chains `validateSchema` onto a request with an OpenAPI document, choosing lenient or strict extraction.

## Requirements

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

## Invariants & Boundaries

- Binding invariants: `INV-1` (api only), `INV-2` (hand-written code), `INV-3` (independent lanes), `INV-4` (one owner per file), `INV-5` (parallel safety), `INV-6` (quality gate)

## Verification

| ID | Input / Condition | Expected Output | Check |
| --- | --- | --- | --- |
| E04-REQ-09 | Valid response | Status, body and result | JUnit against a local stub server |
| E04-REQ-10 | Body only | Same result as chained | JUnit |
| E04-REQ-11 | POST `/movies` 200 | Matching schema used | JUnit |
| E04-REQ-12 | Undocumented path | Warning, fallback used | JUnit |
| E04-REQ-13 | No method | Named in message | JUnit |
| E04-REQ-14 | Each gap | Four distinct messages | JUnit |
| E04-REQ-15 | `/movies/42` | `/movies/{id}` used | JUnit |
| E04-REQ-16 | 404 with only `4XX` | `4XX` schema used | JUnit |
| E04-REQ-17 | Recursive schema | Deep violation found | JUnit |
| E04-REQ-18 | `https://` reference | Named in message | JUnit |
| E04-REQ-19 | Null field, both versions | Correct result each | JUnit |
| E04-REQ-20 | Compare before and after | Equal | JUnit |

Verify: A chained call on `/movies/42` validates against `/movies/{id}` in strict mode, and a broken nested field fails with its path.

## References

- parent — _bmad-output/initiative-playwright-utils-java/tickets/epic-schema-validation/epic-schema-validation.md, section Requirements
- contracts — _bmad-output/initiative-playwright-utils-java/contracts.md
- docs — ../playwright-utils/docs/api-request.md, section Schema Validation
- code — ../playwright-utils/src/api-request/schema-validation

## Notes

- Highest-risk parity work. The TypeScript suite `openapi-strict.test.ts` is the behavior reference; port its cases as JUnit tests.
- Extra check beyond the criteria: run both sample specs, JSON and YAML, through strict mode for every documented status.

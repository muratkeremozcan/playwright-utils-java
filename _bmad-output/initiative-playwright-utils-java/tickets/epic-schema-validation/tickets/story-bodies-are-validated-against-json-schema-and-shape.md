---
id: 1
type: story
title: "Bodies are validated against JSON Schema and shape"
parent: epic-schema-validation
covers: [E04-REQ-01, E04-REQ-02, E04-REQ-03, E04-REQ-04, E04-REQ-05, E04-REQ-06, E04-REQ-07, E04-REQ-08]
invariants: [INV-1, INV-2, INV-3, INV-4, INV-5, INV-6]
context: [_bmad-output/initiative-playwright-utils-java/contracts.md]
after: ["1.1"]
refined: true
hitl: false
risk: medium
---

# Bodies are validated against JSON Schema and shape

## Description

A test author validates any body against a JSON Schema plus expected values, and either gets an exception or a result to inspect.

## Requirements

- **E04-REQ-01 — Schema sources:** The validator shall accept a schema as an object, a JSON file or a YAML file.
- **E04-REQ-02 — All errors:** IF a body breaks several rules, THEN the validator shall report every violation with its JSON path.
- **E04-REQ-03 — Throw mode:** IF validation fails in the default mode, THEN the validator shall throw `ValidationException` carrying the result.
- **E04-REQ-04 — Return mode:** WHERE return mode is set, the validator shall return the failed result without throwing.
- **E04-REQ-05 — Shape values:** WHEN a shape is given, the validator shall compare each listed field with its expected value.
- **E04-REQ-06 — Shape functions:** WHEN a shape field holds a predicate, the validator shall apply it to the actual value.
- **E04-REQ-07 — Missing file:** IF a schema file does not exist, THEN the validator shall fail with the resolved path in the message.
- **E04-REQ-08 — Missing library:** IF the optional schema library is absent, THEN the validator shall name the dependency to add.

## Invariants & Boundaries

- Binding invariants: `INV-1` (api only), `INV-2` (hand-written code), `INV-3` (independent lanes), `INV-4` (one owner per file), `INV-5` (parallel safety), `INV-6` (quality gate)

## Verification

| ID | Input / Condition | Expected Output | Check |
| --- | --- | --- | --- |
| E04-REQ-01 | Same schema, three forms | Same result | JUnit |
| E04-REQ-02 | Two wrong fields | Two entries | JUnit |
| E04-REQ-03 | Invalid body | Exception with result | JUnit |
| E04-REQ-04 | Invalid body | `success` is false | JUnit |
| E04-REQ-05 | Nested expected value | Mismatch reported | JUnit |
| E04-REQ-06 | `year >= 1900` | Pass and fail cases | JUnit |
| E04-REQ-07 | Unknown path | Path in message | JUnit |
| E04-REQ-08 | Classpath without it | Coordinate in message | JUnit |

Verify: A body with two wrong fields fails with both JSON paths, expected values and actual values in the message.

## References

- parent — _bmad-output/initiative-playwright-utils-java/tickets/epic-schema-validation/epic-schema-validation.md, section Requirements
- contracts — _bmad-output/initiative-playwright-utils-java/contracts.md
- docs — ../playwright-utils/docs/api-request.md, section Schema Validation
- code — ../playwright-utils/src/api-request/schema-validation

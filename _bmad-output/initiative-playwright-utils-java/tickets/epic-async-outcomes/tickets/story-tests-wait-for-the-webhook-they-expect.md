---
id: 2
type: story
title: "Tests wait for the webhook they expect"
parent: epic-async-outcomes
covers: [E05-REQ-11, E05-REQ-12, E05-REQ-13, E05-REQ-14, E05-REQ-15, E05-REQ-16, E05-REQ-17, E05-REQ-18, E05-REQ-19, E05-REQ-20, E05-REQ-21, E05-REQ-22]
invariants: [INV-1, INV-2, INV-3, INV-4, INV-5, INV-6]
context: [_bmad-output/initiative-playwright-utils-java/contracts.md]
after: [1, "3.1"]
refined: true
hitl: false
risk: medium
---

# Tests wait for the webhook they expect

## Description

A test author describes a webhook with matchers and waits for it from a WireMock-compatible journal, with cleanup handled.

## Requirements

- **E05-REQ-11 — Template matchers:** The template builder shall support field, partial and predicate matchers that must all pass.
- **E05-REQ-12 — Partial arrays:** The partial matcher shall require arrays of equal length.
- **E05-REQ-13 — Independent copies:** WHEN a caller clones a template builder, changes to the copy shall leave the original unchanged.
- **E05-REQ-14 — Wait for one:** WHEN a matching webhook arrives, the registry shall return it with a typed body.
- **E05-REQ-15 — Wait for several:** WHEN the requested number of matches arrives, the registry shall return exactly that many.
- **E05-REQ-16 — Current test only:** The registry shall ignore webhooks received before it was created.
- **E05-REQ-17 — Timeout report:** IF no match arrives in time, THEN the registry shall throw `WebhookTimeoutException` with matchers and the last ten webhooks.
- **E05-REQ-18 — Broken payloads:** IF a received body is not JSON, THEN the timeout report shall include its raw text.
- **E05-REQ-19 — Matched-only cleanup:** WHERE matched-only cleanup is set, the registry shall delete only the webhooks it matched.
- **E05-REQ-20 — Full reset:** The registry shall reset the whole journal by default after each test.
- **E05-REQ-21 — Cleanup failure:** IF cleanup fails, THEN the extension shall log a warning and keep the test result.
- **E05-REQ-22 — Provider injection:** WHERE a test class names a provider factory, JUnit shall inject a registry backed by that provider.

## Invariants & Boundaries

- Binding invariants: `INV-1` (api only), `INV-2` (hand-written code), `INV-3` (independent lanes), `INV-4` (one owner per file), `INV-5` (parallel safety), `INV-6` (quality gate)

## Verification

| ID | Input / Condition | Expected Output | Check |
| --- | --- | --- | --- |
| E05-REQ-11 | Three matchers | Only a full match returned | JUnit |
| E05-REQ-12 | `[1,2]` against `[1,2,3]` | No match | JUnit |
| E05-REQ-13 | Clone, add matcher | Original unchanged | JUnit |
| E05-REQ-14 | Delayed webhook | Typed payload | JUnit against a local stub server |
| E05-REQ-15 | Count 2, three arrive | Two returned | JUnit against a local stub server |
| E05-REQ-16 | Older matching webhook | Not returned | JUnit against a local stub server |
| E05-REQ-17 | Wrong matcher, 12 received | Ten listed, total 12 | JUnit against a local stub server |
| E05-REQ-18 | Plain-text body | Raw text shown | JUnit against a local stub server |
| E05-REQ-19 | Two tests share a journal | Other test's entry remains | JUnit against a local stub server |
| E05-REQ-20 | One test | Empty journal | JUnit against a local stub server |
| E05-REQ-21 | Journal offline at teardown | Test still passes | JUnit against a local stub server |
| E05-REQ-22 | Factory given; none given | Registry; clear error | JUnit |

Verify: A test triggers a webhook to a WireMock-compatible stub and receives the typed payload; a wrong matcher times out and lists the received webhooks.

## References

- parent — _bmad-output/initiative-playwright-utils-java/tickets/epic-async-outcomes/epic-async-outcomes.md, section Requirements
- contracts — _bmad-output/initiative-playwright-utils-java/contracts.md
- docs — ../playwright-utils/docs/recurse.md
- docs — ../playwright-utils/docs/webhook.md
- code — ../playwright-utils/src/recurse/recurse.ts, src/webhook

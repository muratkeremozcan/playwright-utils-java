---
title: "Pull requests and agents follow the same gates"
ticket: 2
status: built
interactive: false
review: "none"
baseline_revision: "d974e65dc7760da180a71f0236eca1e2057c9f79"
---

# Result: pull requests and agents follow the same gates

## Verification & AC Proof

The repo has no GitHub remote. `act` 0.2.89 ran `.github/workflows/pr.yml` in local Linux containers, on scratch clones. Cases that needed Java in `sample-app/backend` or `playwright-tests` used throwaway classes in those clones.

| ID | Implementation | Executed test or command | Observed result |
| --- | --- | --- | --- |
| E01-REQ-15 | `.github/workflows/pr.yml`, job `quality` | `act pull_request` on the clean tree, with a failing `LoggersTest` method, and with that method removed | Exit 0 on JDK 21.0.13 (307 tests passed after merging `main`); exit 1 at `Unit tests`; exit 0 |
| E01-REQ-16 | `pr.yml`, job `e2e` | `act pull_request` with one test and a throwaway Spring Boot class | Backend started, `DemoTest.backendAnswers` passed, exit 0 |
| E01-REQ-16, failures | Same | Test that expects the wrong status; test with no backend class | Exit 1 at `End-to-end tests`; exit 1 at `Start the backend` after 1 second |
| E01-REQ-17 | `pr.yml`, step `Look for end-to-end tests` | `act pull_request` with the empty module; the step alone with a helper class, four test annotation forms, and a missing folder | `found=false`, no `e2e` job, exit 0; `false` for the helper, `true` for all four; exit 2 for the missing folder on Linux |
| E01-REQ-18 | `pr.yml`, steps `Keep the reports` | The failing runs above | The step ran and matched 32 files (library failure), 10 files (E2E failure) and 1 file (backend failure). Upload and download: NOT VERIFIED. The artifact server in `act` rejects the `mime_type` field that upload-artifact v7 sends |
| E01-REQ-19 | `pr.yml`, job `secrets` | `act pull_request -j secrets` with a random `ghp_` token added in one commit and deleted in the next; the clean tree; Gitleaks on each local branch | Exit 1, rule `github-pat`; exit 0; no leaks |
| E01-REQ-20 | `AGENTS.md`, section "Hand-written code" | Read the file | Rule present with both paths |
| E01-REQ-21 | `.github/dependabot.yml` | Read the file; `check-jsonschema --builtin-schema vendor.dependabot` | `gradle` and `github-actions` listed; schema valid. Update pull requests: NOT VERIFIED |
| INV-2 | No Java added | `git ls-files '*.java'` | Java only in `playwright-utils` |
| INV-3 | Job `quality` starts no backend | `act pull_request` with the empty module | Exit 0 |
| INV-4 | `.github/`, `AGENTS.md` | `git diff --stat main` | Only files this story owns, plus this result |
| INV-6 | `Makefile` | `make fix`, `make precommit` | Exit 0 |
| Workflow lint | `pr.yml`, `dependabot.yml` | `actionlint`; `zizmor --offline .github` | No findings |

NOT VERIFIED until a GitHub remote exists:

- The checks on a real pull request, including the red and green states and the skipped `e2e` job in the merge box.
- Upload and download of the report artifacts.
- The Gradle cache between runs, and the run on GitHub's own `ubuntu-latest` x64 image.
- Dependabot update pull requests.

Checks block a merge only when branch protection or a ruleset requires `quality`, `e2e` and `secrets`. That is a repository setting. GitHub documents a skipped job as a passing required check.

## Rulings

- Ruling: actions are pinned to a commit SHA with the version in a comment. A tag can move, and Dependabot updates both. Cost if wrong: less readable references.
- Ruling: the secret scan downloads the Gitleaks CLI at a fixed version and checks its SHA-256. The CLI needs no license or token for any kind of account. Cost if wrong: Dependabot does not update it, so someone must change the version and checksum by hand.
- Ruling: the scan reads the full history of the pull request's merge commit. A secret that already reached `main` keeps every pull request red until it is removed or listed in `.gitleaksignore`. Cost if wrong: one line changes the range.
- Ruling: a test class is a Java file in `playwright-tests/src/test/java` that uses a JUnit test annotation. Helper classes alone keep the job skipped, because Gradle fails a test task that finds no tests. Cost if wrong: a suite that only inherits its tests, or uses only its own composed annotations from another module, is skipped.
- Ruling: `e2e` waits for `quality`, which also looks for the tests. This saves a job and a run against code that does not build. Cost if wrong: E2E results arrive later.
- Ruling: the backend counts as started when it gives any HTTP answer. No particular route is required. Cost if wrong: tests could start before a slow dependency is ready.
- Ruling: the workflow runs for pull requests to any branch, so stacked pull requests are checked too. Cost if wrong: more CI minutes.
- Ruling: there is no `CLAUDE.md`. The practice repo's file does not point to its AGENTS.md. Cost if wrong: add a file with the line `@AGENTS.md`.

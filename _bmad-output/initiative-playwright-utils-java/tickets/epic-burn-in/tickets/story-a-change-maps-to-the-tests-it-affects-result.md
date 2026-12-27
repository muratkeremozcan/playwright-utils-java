---
title: "A change maps to the tests it affects"
ticket: 1
status: built
interactive: false
review: "none"
baseline_revision: "d974e65dc7760da180a71f0236eca1e2057c9f79"
---

# Result: a change maps to the tests it affects

## Verification & AC Proof

Code is in `playwright-utils/src/main/java/io/github/muratkeremozcan/playwrightutils/burnin`. Test names without a class are in `BurnInAnalyzerTest`. Its fixtures are real git repositories, compiled with the JDK's compiler.

| ID | Implementation | Executed test or command | Observed result |
| --- | --- | --- | --- |
| E08-REQ-01 | `GitRepository.java:50` | `collectsCommittedStagedUnstagedAndUntrackedChanges` | Passed, four files |
| E08-REQ-02 | `DependencyGraph.java:62` | `followsHelpersOfHelpersFromMainCode`, `followsClassesAcrossModulesAndGroupsTestsByModule` | Passed |
| E08-REQ-03 | `BurnInAnalyzer.java:85` | `selectsEditedAndNewTests` | Passed |
| E08-REQ-04 | `BurnInAnalyzer.java:103`, `PathPatterns.java` | `selectsNothingForDocumentation`, `leavesOutSkippedHelpersAndSkippedTests`, `PathPatternsTest` | Passed, nothing selected for `docs/log.md` |
| E08-REQ-05 | `BurnInAnalyzer.java:108` | `samplesAffectedTestsAndKeepsChangedOnesFirst` | Passed, two of four at 50% |
| E08-REQ-06 | `BurnInAnalyzer.java:67`, `DependencyGraph.java:147` | `selectsOnlyChangedTestsAndWarnsWithoutCompiledClasses`, `selectsOnlyChangedTestsAndWarnsForDamagedClasses` | Passed, one warning |
| E08-REQ-07 | `GitRepository.java:70` | `namesTheMissingBaseBranch` | Passed, message holds the name |
| Verify line | `BurnInAnalyzer.java` | `selectsExactlyTheTestsThatUseTheChangedHelper` | Passed, exactly two of five |
| INV-1 | No Playwright import in the package | PMD rule `ApiOnly` in `make precommit` | Passed |
| INV-2 | No Java in the two modules | `git diff --name-only main` | Only `burnin`, `docs/burn-in.md` and ticket files |
| INV-3 | Tests need git and a JDK only | `make precommit` with no backend | Exit 0 |
| INV-4 | Same as INV-2 | `git diff --name-only main` | Same as INV-2 |
| INV-5 | The analyzer holds no shared state | `analyzesSeveralProjectsAtOnce` | Passed, four analyses at once |
| INV-6 | All files | `make fix`, `make precommit` | Exit 0, 307 library tests passed after merging main, 65 of them for this package |

Further checks:

- The analyzer ran on this repository with all three modules and selected the three `burnin` test classes of this change.
- The two Java examples in `docs/burn-in.md` compile with `-Xlint:all`.
- Six deliberate faults were put into the code one at a time: merge base, hook variables, staged diff, constants, deleted classes, same-named classes. A test failed for each. The constants test had passed at first and was made stricter.

## Rulings

- Ruling: a small class file reader replaces `jdeps`. It also yields source file names, string constants and constant fields, which `jdeps` does not report. Cost if wrong: about 200 lines to maintain when the class file format gains an entry type.
- Ruling: a source file with all its classes is the unit of the graph, because git reports files. Cost if wrong: an inner class change can select a few extra tests.
- Ruling: `percentage` is a whole number from 1 to 100, rounded up. Changed test classes are sampled first. Cost if wrong: config values differ from TypeScript's `0.5`.
- Ruling: file name patterns decide what a test class is, as in TypeScript, because the fallback has no classes to inspect. Abstract classes are dropped when classes are readable. Cost if wrong: a differently named test needs a custom pattern.
- Ruling: a changed resource reaches the classes that hold its file name in a string. Other non-Java files reach nothing. Cost if wrong: a name built at run time is missed.
- Ruling: constants used in annotations and case labels leave no trace in class files, so the sources are searched for the name of the class that holds them. Cost if wrong: a mention in a comment selects an extra test.
- Ruling: a source folder without any compiled class triggers the fallback. Single uncompiled files give a warning and the rest is still analyzed. Cost if wrong: a stale build misses tests, with a warning.
- Ruling: the default skip patterns are `**/*.md`, `docs/**` and `config/**`. Java constants, interfaces and `config` packages hold behavior. Cost if wrong: more tests repeat.

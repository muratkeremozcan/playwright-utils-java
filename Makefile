SHELL := /bin/bash

BACKEND_URL ?= http://localhost:3001
MODULES := playwright-utils sample-app/backend playwright-tests

# Opens a report in the browser. Run with OPEN=true to skip that.
OPEN ?= $(shell command -v open || command -v xdg-open || echo true)

# --- Backend ---

.PHONY: dev
dev:
	./gradlew :backend:bootRun

.PHONY: start
start:
	./gradlew :backend:startJar

# The bracket keeps pkill from matching the shell that runs it.
.PHONY: stop
stop:
	pkill -f "$(CURDIR)/[s]ample-app/backend/build/" || true

.PHONY: health
health:
	curl -fsS $(BACKEND_URL)/ || true

.PHONY: package
package:
	./gradlew :backend:bootJar

# --- Build and test ---

.PHONY: build
build:
	./gradlew build -x test

.PHONY: test
test:
	./scripts/run-tests.sh

.PHONY: test-lib
test-lib:
	./gradlew :playwright-utils:test

.PHONY: test-e2e
test-e2e:
	BASE_URL="$${BASE_URL:-$(BACKEND_URL)}" ./gradlew :playwright-tests:test

# Repeats the tests that a change affects. Set BASE, SHARD or REPEAT to change what runs, as in
# `make burn-in BASE=main SHARD=1/2 REPEAT=5`. LIST=true only names the tests. Tests that need the
# backend are left out while it is down, and REQUIRE_BACKEND=true makes that a failure.
# The shell reads the variables, so that make does not expand a `$` in a branch name.
.PHONY: burn-in
burn-in:
	./gradlew testClasses :playwright-utils:burnInLauncher
	@BASE_URL="$${BASE_URL:-$(BACKEND_URL)}" playwright-utils/build/burn-in/launcher \
		--base="$${BASE:-main}" \
		$${SHARD:+"--shard=$$SHARD"} \
		$${REPEAT:+"--repeat=$$REPEAT"} \
		$$([ "$$LIST" = true ] && echo --list) \
		$$([ "$$REQUIRE_BACKEND" = true ] && echo --require-server)

.PHONY: clean
clean:
	./gradlew clean

# --- Publish ---

.PHONY: publish-local
publish-local:
	./gradlew :playwright-utils:publishToMavenLocal

.PHONY: test-consumer
test-consumer: publish-local
	cd consumer-test && ../gradlew test --rerun-tasks --refresh-dependencies

# --- Docs ---

.PHONY: docs-dev
docs-dev:
	npm --prefix docs run dev

.PHONY: docs-build
docs-build:
	npm --prefix docs run build

# --- Code quality ---

.PHONY: format
format:
	@./gradlew checkFormat || (echo "Some files need formatting. Run 'make format-fix' to fix them." && exit 1)

.PHONY: format-fix
format-fix:
	./gradlew format

.PHONY: lint
lint:
	./gradlew lint

.PHONY: lint-verbose
lint-verbose:
	./gradlew lint --continue --console=verbose || true
	@for module in $(MODULES); do \
		for report in $$(find $$module/build/reports/{checkstyle,pmd,spotbugs} -name '*.html' 2>/dev/null); do \
			echo "$$report"; $(OPEN) "$$report"; \
		done; \
	done

.PHONY: lint-fix
lint-fix: format-fix
	./gradlew lint

.PHONY: fix
fix: lint-fix

.PHONY: spotbugs
spotbugs:
	./gradlew spotbugsMain spotbugsTest --continue; status=$$?; \
	for report in $$(find $(MODULES:%=%/build/reports/spotbugs) -name '*.html' 2>/dev/null); do $(OPEN) "$$report"; done; \
	exit $$status

.PHONY: pmd
pmd:
	./gradlew pmdMain pmdTest --continue; status=$$?; \
	for report in $$(find $(MODULES:%=%/build/reports/pmd) -name '*.html' 2>/dev/null); do $(OPEN) "$$report"; done; \
	exit $$status

.PHONY: precommit
precommit:
	./gradlew preCommit

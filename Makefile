# Java4Shell explained and solved: checker service, examples, articles, slides and diagrams.
PORT ?= 8080
CHECK := examples/detect/Java4ShellCheck.java
PUML := $(shell find docs -name '*.puml')
MMD  := $(shell find docs -name '*.mmd')
DECK := docs/presentations/slides.md
DECK_NAME := java4shell-explained-and-solved
# Point mermaid-cli at a local Chrome when Puppeteer has none: make diagrams MMDC_CONFIG=puppeteer.json
MMDC_CONFIG ?=

.PHONY: help check-jvm self-test run kill status docker-build docker-up docker-down \
        diagrams lint links slides check clean

help: ## Show targets
	@grep -E '^[a-z-]+:.*## ' $(MAKEFILE_LIST) | awk -F':.*## ' '{printf "  %-13s %s\n", $$1, $$2}'

check-jvm: ## Check this machine's java for Java4Shell exposure (exit 0 safe, 1 exposed, 2 unknown)
	java $(CHECK)

self-test: ## Run the checker's built-in tests
	java $(CHECK) --self-test

run: ## Start the check service in the background (GET /health, GET /check)
	scripts/run.sh $(PORT)

kill: ## Stop the check service
	scripts/kill.sh

status: ## Query the running check service
	@curl -s localhost:$(PORT)/check; echo

docker-build: ## Build the check service image
	docker compose build

docker-up: ## Run the check service in Docker
	docker compose up -d

docker-down: ## Stop the Docker check service
	docker compose down

diagrams: ## Render all PlantUML and Mermaid sources to PNG next to their source
	@for f in $(PUML); do plantuml -tpng "$$f"; done
	@for f in $(MMD); do npx -y @mermaid-js/mermaid-cli -i "$$f" -o "$${f%.mmd}.png" -b white -s 2 $(if $(MMDC_CONFIG),-p $(MMDC_CONFIG)) </dev/null; done

lint: ## Lint Markdown
	npx -y markdownlint-cli2 "**/*.md" "#node_modules" </dev/null

links: ## Check relative links between Markdown files (offline)
	lychee --offline --no-progress "**/*.md"

slides: ## Export the Marp deck to PDF (Speaker Deck) and build the editable PPTX
	npx -y @marp-team/marp-cli $(DECK) --pdf --allow-local-files -o docs/presentations/$(DECK_NAME).pdf </dev/null
	uv run --with python-pptx --with pillow docs/presentations/build_pptx.py

check: self-test lint links ## Run all checks

clean: ## Remove generated slide HTML and run state
	rm -f docs/presentations/*.html .run/check.pid .run/check.log

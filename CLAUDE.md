# CLAUDE.md

This file provides guidance to Claude Code (claude.ai/code) when working with code in this repository.

## What this repo is

An explainer and remediation kit for Java4Shell (CVE-2026-114938), a heap overflow in HotSpot's AVX-512 VBMI
Base64 decode intrinsic. It holds one runnable Java checker, Docker and Kubernetes examples, an article series
for seven platforms and a talk deck. The source of truth for every fact, version and link is
`docs/java4shell-context.md`; keep `README.md`, articles and slides consistent with it.

## Layout

- `docs/java4shell-context.md`: the analysis and references. `docs/glossary.md`: every acronym in any Markdown file.
- `examples/detect/Java4ShellCheck.java`: single-file checker (CLI, `--serve` HTTP service, `--self-test`).
- `examples/detect/check-host.sh`, `examples/docker/`, `examples/kubernetes/`: snippets the articles quote verbatim.
- `scripts/run|kill.{sh,ps1,bat}`: start/stop the check service. `Dockerfile`, `docker-compose.yml`: container build.
- `docs/diagrams/`: canonical Mermaid sources plus PNGs. Article copies in `docs/articles/<platform>/diagrams/` are derived.
- `docs/articles/<platform>/`: `article.md`, banner, diagrams. InfoQ and JavaPro have their own original diagrams.
- `docs/presentations/`: Marp `slides.md`, `build_pptx.py`, exported PDF/PPTX, `GOOGLE_SLIDES.md`.

## Commands

```bash
make self-test   # checker tests
make check-jvm   # check the local java
make run / kill  # start / stop the check service on PORT (default 8080)
make diagrams    # render .mmd/.puml (MMDC_CONFIG=<puppeteer.json> if Puppeteer has no Chrome)
make lint links  # markdownlint, offline lychee
make slides      # PDF via Marp, editable PPTX via build_pptx.py
```

## Conventions

- Code changes flow repo, then articles. Article snippets must stay identical to the files in `examples/` and `scripts/`.
- Java 25 style, max line length 120. The checker must stay dependency-free and runnable with `java File.java`.
- Defensive content only: detection, mitigation, patching. No exploit code or payloads.
- Prose: sentence-case headings, no em dashes, no fabricated stats. Never name the author's employer.
- Vendor patch status changes daily; verify fixed builds against vendor advisories before stating them.
- When an article or the deck introduces an acronym, add it to `docs/glossary.md`.
- Author: Wallace Espindola, Solution Architect, <wallace.espindola@gmail.com>,
  <https://www.linkedin.com/in/wallaceespindola/>, <https://github.com/wallaceespindola/>

# Java4Shell explained and solved

![Java4Shell explained and solved](docs/images/banner.png)

[![Apache 2.0 License](https://img.shields.io/badge/License-Apache_2.0-blue)](LICENSE)
[![Java 25](https://img.shields.io/badge/Java-25-ED8B00?logo=openjdk&logoColor=white)](examples/detect/Java4ShellCheck.java)
[![CVE-2026-114938](https://img.shields.io/badge/CVE--2026--114938-critical-red)](docs/java4shell-context.md)
[![Diagrams](https://img.shields.io/badge/Diagrams-Mermaid_%7C_PlantUML-ff3670?logo=mermaid&logoColor=white)](docs/diagrams)
[![Docker](https://img.shields.io/badge/Docker-ready-2496ED?logo=docker&logoColor=white)](Dockerfile)
[![ci](https://github.com/wallaceespindola/java4shell-explained-and-solved/actions/workflows/ci.yml/badge.svg)](https://github.com/wallaceespindola/java4shell-explained-and-solved/actions/workflows/ci.yml)

Java4Shell (CVE-2026-114938) is a heap overflow in the HotSpot JVM's AVX-512 VBMI Base64 decoder intrinsic,
disclosed on 17 November 2026. It sits in the Java runtime, not in a library, so a project with fully patched
Maven and Gradle dependencies can still be exposed, and dependency scanners will not see it.

This repository explains the vulnerability and gives you what you need to find and fix it: a checker that tells
you whether a given JVM is exposed, Docker and Kubernetes remediation examples, and the reasoning behind each step.

## The short version

A JVM is exposed only when all four conditions hold:

1. x86-64 CPU with AVX-512 VBMI (Intel Ice Lake and newer Xeons, AMD Zen 4 and newer).
2. An affected JDK build: 17.0.6 up to 17.0.21, 21 before 21.0.13.1, 25 before 25.0.5.1, 27 before 27.0.1.1,
   or the Oracle Java 8 Performance Pack.
3. `UseAVX=3` (the default on those CPUs).
4. `UseBASE64Intrinsics=true` (the default).

ARM64 (Graviton, Apple Silicon, Ampere) and standard Java 8 and 11 are not affected. The fix is a patch-level
JDK update; until then, `-XX:-UseBASE64Intrinsics` disables the vulnerable path.

```mermaid
flowchart TD
 A[Java process] --> B{x86-64 CPU with<br/>avx512vbmi?}
 B -- No --> S1[Not exposed]
 B -- Yes --> C{Affected JDK build?}
 C -- No --> S2[Not exposed]
 C -- Yes --> D{UseAVX=3 and<br/>UseBASE64Intrinsics=true?}
 D -- No --> S3[Mitigated, schedule the patch]
 D -- Yes --> P1[Exposed: mitigate now, patch]
```

The full analysis, with sources, version tables, detection commands, enterprise remediation and references, is in
[docs/java4shell-context.md](docs/java4shell-context.md). Acronyms are defined in
[docs/glossary.md](docs/glossary.md).

## Check a JVM

The checker is a single Java file with no dependencies. Run it with the same `java` binary and the same
`JAVA_TOOL_OPTIONS` your application uses:

```bash
java examples/detect/Java4ShellCheck.java              # report, exit 0 safe, 1 exposed, 2 unknown
java examples/detect/Java4ShellCheck.java --self-test  # built-in checks
examples/detect/check-host.sh /path/to/java            # CPU flag, version and JIT flags for one host
```

Or run it as a small HTTP service (`GET /health`, `GET /check`, JSON with a `timestamp`):

| Platform | Start | Stop |
|---|---|---|
| macOS / Linux | `make run` or `scripts/run.sh [port]` | `make kill` or `scripts/kill.sh` |
| Windows PowerShell | `.\scripts\run.ps1 -Port 8080` | `.\scripts\kill.ps1` |
| Windows cmd | `scripts\run.bat 8080` | `scripts\kill.bat` |
| Docker | `make docker-up` | `make docker-down` |

```bash
make run
curl -s localhost:8080/check
make kill
```

The service reports on the JVM it runs in. To check another host or image, run it there (or build the image
from that host's base image).

## Fix it

| Step | Example |
|---|---|
| Patch the JDK | 17.0.21.1, 21.0.13.1, 25.0.5.1, 27.0.1.1 or the vendor equivalent |
| Rebuild images | [Dockerfile.vulnerable](examples/docker/Dockerfile.vulnerable) to [Dockerfile.patched](examples/docker/Dockerfile.patched) |
| Mitigate until patched | [Dockerfile.mitigated](examples/docker/Dockerfile.mitigated), [kubernetes/mitigation.yaml](examples/kubernetes/mitigation.yaml) |
| Contain by hardware | [kubernetes/avoid-vbmi-nodes.yaml](examples/kubernetes/avoid-vbmi-nodes.yaml) |
| Inventory a cluster | [kubernetes/inventory.sh](examples/kubernetes/inventory.sh) |

## Repository layout

| Path | Contents |
|---|---|
| `docs/java4shell-context.md` | Source of truth: the vulnerability, detection, remediation, references |
| `docs/glossary.md` | Every acronym used in the repo |
| `docs/diagrams/` | Mermaid sources and rendered PNGs |
| `examples/detect/` | `Java4ShellCheck.java` (checker and HTTP service), `check-host.sh`, `IntrinsicWatch.java` (watch the JIT pick the intrinsic) |
| `examples/docker/`, `examples/kubernetes/` | Remediation and mitigation examples |
| `scripts/` | `run` and `kill` scripts for sh, PowerShell and cmd |
| `docs/articles/`, `docs/presentations/` | Articles and a talk deck on the topic |

## Development

```bash
make help        # list targets
make check-jvm   # check this machine's java
make self-test   # run the checker's tests
make run / kill  # start / stop the check service
make diagrams    # render .mmd and .puml (MMDC_CONFIG=puppeteer.json to use a local Chrome)
make lint        # markdownlint
make links       # offline link check (brew install lychee)
make slides      # export the deck to PDF and PPTX
```

Requires Java 17 or newer to run the checker (Java 25 recommended). CI runs the self-test, a service smoke test,
the Docker build, Markdown lint and the link check on every push and pull request.

## Support

If you find this project helpful, please consider:

[![Buy Me A Coffee](https://img.shields.io/badge/Buy%20Me%20A%20Coffee-support%20my%20work-FFDD00?style=flat&labelColor=101010&logo=buy-me-a-coffee&logoColor=white)](https://www.buymeacoffee.com/wallace.espindola)
[![Star on GitHub](https://img.shields.io/badge/Star%20on%20GitHub-java4shell--explained--and--solved-181717?style=flat&logo=github)](https://github.com/wallaceespindola/java4shell-explained-and-solved)

[![GitHub stars](https://img.shields.io/github/stars/wallaceespindola/java4shell-explained-and-solved?style=social)](https://github.com/wallaceespindola/java4shell-explained-and-solved/stargazers)
[![GitHub forks](https://img.shields.io/github/forks/wallaceespindola/java4shell-explained-and-solved?style=social)](https://github.com/wallaceespindola/java4shell-explained-and-solved/network/members)
[![GitHub watchers](https://img.shields.io/github/watchers/wallaceespindola/java4shell-explained-and-solved?style=social)](https://github.com/wallaceespindola/java4shell-explained-and-solved/watchers)
[![GitHub issues](https://img.shields.io/github/issues/wallaceespindola/java4shell-explained-and-solved)](https://github.com/wallaceespindola/java4shell-explained-and-solved/issues)
[![GitHub last commit](https://img.shields.io/github/last-commit/wallaceespindola/java4shell-explained-and-solved)](https://github.com/wallaceespindola/java4shell-explained-and-solved/commits/main)

Star the repo on GitHub if it helped you check your fleet. It motivates me a lot.

## Author

Wallace Espindola, Solution Architect

- Email: <wallace.espindola@gmail.com>
- LinkedIn: <https://www.linkedin.com/in/wallaceespindola/>
- GitHub: <https://github.com/wallaceespindola/>

## License

[Apache License 2.0](LICENSE)

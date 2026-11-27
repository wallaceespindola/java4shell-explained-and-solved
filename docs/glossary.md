# Glossary

Every acronym used in this repository's Markdown files (README, docs, articles and slides), sorted alphabetically.

| Acronym | Stands for | In this project |
|---|---|---|
| AI | Artificial intelligence | Calif reported using an AI coding model (OpenAI Codex) to audit HotSpot intrinsics |
| AMD | Advanced Micro Devices | Zen 4 and newer AMD CPUs have AVX-512 VBMI and can run the vulnerable stub |
| API | Application programming interface | API gateways and services that decode Base64 before authentication |
| ARM | Arm architecture (originally Advanced RISC Machines) | ARM hosts are not affected |
| ARM64 | 64-bit Arm architecture (AArch64) | ARM64 hosts (Graviton, Apple Silicon, Ampere) are not affected |
| AVX | Advanced Vector Extensions | x86 SIMD instruction family; `UseAVX` selects the level HotSpot uses |
| AVX2 | Advanced Vector Extensions 2 (256-bit) | `-XX:UseAVX=2` avoids the vulnerable AVX-512 path |
| AVX-512 | Advanced Vector Extensions, 512-bit | The vulnerable intrinsic is the AVX-512 VBMI code path |
| AWS | Amazon Web Services | Cloud where instance type decides the CPU and therefore exposure |
| C2 | HotSpot's optimizing JIT compiler (server compiler) | Compiles hot methods and substitutes intrinsics such as the Base64 decode stub |
| CD | Continuous delivery (or deployment) | Pipelines that rebuild and roll out patched images |
| CI | Continuous integration | Pipelines that run the checker and scans; this repo's `ci.yml` |
| CLI | Command-line interface | Tools such as marp-cli and mermaid-cli used by the Makefile |
| CPU | Central processing unit | Always the processor here; its features (AVX-512 VBMI) decide exposure |
| CTO | Chief technology officer | Audience of the LinkedIn article |
| CVE | Common Vulnerabilities and Exposures | CVE-2026-114938 is Java4Shell |
| CVSS | Common Vulnerability Scoring System | Calif scores 9.2 (CVSS 4.0); Oracle's top Java SE score is 8.1 (CVSS 3.1) |
| DEV | DEV Community (dev.to) | Publishing platform; the "fourth version number" post is on DEV |
| DoS | Denial of service | The easy outcome: crashing the JVM |
| DORA | Digital Operational Resilience Act (EU) | Possible incident reporting obligation for financial firms |
| EDR | Endpoint detection and response | Security monitoring during post-incident investigation |
| GC | Garbage collection / collector | Heap state that makes reliable exploitation hard |
| GCP | Google Cloud Platform | Cloud where instance type decides exposure |
| GDPR | General Data Protection Regulation (EU) | Possible reporting obligation if data is exposed |
| GFM | GitHub Flavored Markdown | Markdown dialect noted in the platform guidelines |
| GIF | Graphics Interchange Format | Image format noted in the platform guidelines |
| JPEG | Joint Photographic Experts Group (image format) | InfoQ and DZone banners and diagrams |
| JPG | Short file extension for JPEG | Same as JPEG |
| PNG | Portable Network Graphics | Banners and rendered diagrams |
| WEBP | WebP image format | Cover format noted in the platform guidelines |
| HTML | HyperText Markup Language | Comments in articles, Marp exports |
| HTTP | Hypertext Transfer Protocol | Basic `Authorization` headers carry Base64; the checker's `--serve` mode |
| JDK | Java Development Kit | The patched component (17.0.21.1, 21.0.13.1, 25.0.5.1, 27.0.1.1) |
| JIT | Just-in-time (compiler) | Generates the native intrinsic stub that contains the bug |
| JNDI | Java Naming and Directory Interface | The lookup abused by Log4Shell, for comparison |
| JRE | Java Runtime Environment | Runtime images (for example `eclipse-temurin:21-jre`) that need rebuilding |
| JSON | JavaScript Object Notation | Response format of `/health` and `/check` |
| JVM | Java Virtual Machine | The process the checker inspects |
| JWT | JSON Web Token | Base64url-encoded tokens decoded on pre-authentication paths |
| KB | Kilobyte | DZone image size guidance |
| MB | Megabyte | Platform upload limits |
| LTS | Long-term support | Java 17, 21 and 25 release lines |
| NET | .NET, Microsoft's application platform | Non-Java stacks still exposed through Java-based infrastructure |
| NIS2 | Network and Information Security Directive 2 (EU) | Possible incident reporting obligation |
| NVD | National Vulnerability Database (NIST) | Reference entries for Log4Shell and Spring4Shell |
| OIDC | OpenID Connect | Identity protocol whose payloads may be Base64-decoded before auth |
| OPA | Open Policy Agent | OPA Gatekeeper admission policies that reject vulnerable runtimes |
| OS | Operating system | Layer between the runtime and the CPU |
| PDF | Portable Document Format | Speaker Deck upload format |
| PID | Process identifier | `jcmd <pid>` and the run scripts' PID file |
| PPTX | PowerPoint Open XML presentation | Editable deck for PowerPoint, Keynote and Google Slides |
| RCE | Remote code execution | Demonstrated by Calif in the lab; contested in practice |
| SAML | Security Assertion Markup Language | Identity payloads that are Base64-encoded |
| SBOM | Software bill of materials | Must include the runtime, not only Maven/Gradle artifacts |
| SCA | Software composition analysis | Dependency scanning, which cannot see Java4Shell |
| SE | Standard Edition (Java SE) | Oracle's Java SE patch set |
| SP | Scalable Processors (Xeon Skylake-SP) | Intel line with AVX-512 but no VBMI, not affected |
| UID | User identifier | The container image runs as non-root UID 10001 |
| US | United States (US$, United States dollar) | Reported model usage cost of the discovery |
| VBMI | Vector Byte Manipulation Instructions | The AVX-512 extension (`avx512vbmi`) that enables the vulnerable stub |
| VM | Virtual machine | Hosts in the inventory; also `jcmd VM.flags` |
| WAF | Web application firewall | Defence in depth that can filter malformed Base64, not a fix |

## Names and identifiers that look like acronyms

| Token | What it is |
|---|---|
| DR | Second half of TL;DR (too long; didn't read), the DZone summary field |
| EPYC | AMD server CPU brand |
| EXPOSED | Checker verdict (`Verdict.EXPOSED`, exit code 1) |
| JAVAPRO | Magazine name as written by the publisher |
| OX | OX Security, a security company |
| PATH | Shell environment variable for executable lookup |
| PRO | Speaker Deck PRO plan |
| TL | First half of TL;DR (too long; didn't read) |
| UNKNOWN | Checker verdict (`Verdict.UNKNOWN`, exit code 2) |

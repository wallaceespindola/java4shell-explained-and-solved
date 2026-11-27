# Java4Shell (CVE-2026-114938) — Technical and Enterprise Context

**Author:** Wallace Espindola, Solution Architect
([LinkedIn](https://www.linkedin.com/in/wallaceespindola/) · [GitHub](https://github.com/wallaceespindola/))
**Last reviewed:** 27 November 2026

> **Status note.** Facts below were cross-checked against the researcher disclosure, Oracle's November 2026
> Critical Security Patch Update, and multiple independent security-vendor analyses (see [References](#references)).
> Where sources disagree (severity score, exploitability, distribution patch status), the disagreement is stated
> explicitly. Vendor advisories remain the authoritative source for the build you actually run.

## Summary

| Question | Short answer |
|---|---|
| What is it? | Heap memory corruption in HotSpot's AVX-512 Base64 decode intrinsic (`java.util.Base64.Decoder`) |
| Who is exposed? | OpenJDK 17.0.6+, 21, 25, 27 (and Oracle Java 8 Performance Pack) **on x86-64 CPUs with AVX-512 VBMI** |
| Who is not? | Standard Java 8 and 11, ARM64 (Graviton, Apple Silicon, Ampere), x86-64 without AVX-512 VBMI |
| Fix | 17.0.21.1, 21.0.13.1, 25.0.5.1, 27.0.1.1, 8u513-perf (upstream/Oracle numbering; vendors differ) |
| Workaround | `-XX:-UseBASE64Intrinsics` (or `-XX:UseAVX=2`) until patched |
| Exploited in the wild? | None reported as of 19 November 2026 |
| Real risk | Crash (DoS) is easy; reliable RCE is contested and environment-dependent |

## Part 1 — What Java4Shell is

Java4Shell (CVE-2026-114938) was disclosed by **Calif** on **17 November 2026**, the same day Oracle shipped its
November 2026 Critical Security Patch Update and the OpenJDK Vulnerability Group published its advisory.
Calif reported that details had leaked before the planned coordinated disclosure.

Unlike Log4Shell, the flaw is in the Java runtime itself, not in a library. Applications with fully updated Maven
and Gradle dependencies can still be vulnerable, and dependency-only (SCA) scanners will not see it.

| Characteristic | Details |
|---|---|
| CVE | CVE-2026-114938 |
| Severity | Calif: 9.2 Critical (CVSS 4.0). Oracle's November CPU lists a top Java SE score of 8.1 (CVSS 3.1) |
| Vulnerability class | Heap buffer overflow (out-of-bounds write) |
| Component | HotSpot JIT intrinsic for `java.util.Base64.Decoder` (AVX-512 VBMI code path) |
| Impact | Denial of service (JVM crash); potential remote code execution |
| Authentication required | Not necessarily — depends on where the application decodes Base64 |
| Disclosure | 17 November 2026, by Calif |
| In-the-wild exploitation | None reported as of 19 November 2026 |

### 1.1 How it works

```java
import java.util.Base64;

byte[] decoded = Base64.getDecoder().decode(untrustedInput);
```

On CPUs that support AVX-512 VBMI, HotSpot replaces the pure-Java `decodeBlock` loop with a hand-written
vectorized stub (an *intrinsic*). For specially malformed input, this stub writes past the end of the output
buffer **before** Java's normal validation rejects the string. Published analyses put the overrun at roughly
62–64 bytes. Java's memory safety guarantees apply to Java bytecode, not to JIT-generated native stubs, so the
overflow corrupts adjacent heap memory.

```mermaid
flowchart TD
 A[Attacker: malformed Base64 string] --> B[Java application: Spring Boot, Jira, Keycloak, Jenkins...]
 B --> C{CPU has AVX-512 VBMI<br/>and intrinsic enabled?}
 C -- No --> D[Pure-Java / AVX2 decoder<br/>input rejected safely]
 C -- Yes --> E[AVX-512 VBMI decode stub]
 E --> F[Out-of-bounds heap write<br/>~62-64 bytes]
 F --> G[JVM crash: denial of service]
 F --> H[Heap grooming: potential RCE]
 style D fill:#dcfce7,stroke:#16a34a,color:#111827
 style F fill:#fee2e2,stroke:#dc2626,color:#111827
 style G fill:#fef3c7,stroke:#d97706,color:#111827
 style H fill:#fee2e2,stroke:#dc2626,color:#111827
```

### 1.2 Why it matters

Base64 decoding sits on many pre-authentication paths: HTTP Basic `Authorization` headers, JWT parsing,
SAML/OIDC payloads, file uploads, webhook signatures, cookies and API gateways. A login page in front of the
application is therefore no protection if the decode happens before the credential check.

**Exploitability is contested.** Calif demonstrated RCE in lab conditions. Independent reproductions confirmed
the heap overflow but described reliable RCE as hard, because it depends on heap layout, GC, JIT state and
the specific code path. OX Security estimated that fewer than 0.12% of JVMs are at realistic risk of RCE.
A crash, however, is easy to trigger — treat every exposed instance as at least DoS-vulnerable.

### 1.3 Affected applications

Pre-authentication reachability was reported for several widely deployed Java products; others were reported
as reachable only after authentication. Exposure always also depends on the JDK build and CPU underneath.

| Application | Reported reachability | Vendor guidance |
|---|---|---|
| Keycloak | Pre-auth | [keycloak/keycloak#55293](https://github.com/keycloak/keycloak/issues/55293) |
| Jira, Confluence | Pre-auth | Atlassian advisory |
| Jenkins | Pre-auth | [Jenkins blog](https://www.jenkins.io/blog/2026/11/18/mitigating-java4shell/) |
| JFrog Artifactory | Pre-auth | [JFrog Security Research](https://research.jfrog.com/post/java4shell-vulnerability/) |
| PingFederate | Pre-auth | Ping Identity advisory |
| Apache Kafka, Elasticsearch, Apache Solr, Gerrit | Post-auth | Vendor advisories |
| Custom Spring Boot / Struts apps | Depends on code paths | Your own code review |

### 1.4 Affected Java versions

| Java line | Status | First fixed (Oracle/OpenJDK numbering) |
|---|---|---|
| Java 8 (standard) | Not affected | — |
| Java 8 Enterprise Performance Pack | Affected (e.g. 8u511b33-perf) | 8u513-perf |
| Java 11 | Not affected | — (11.0.33.1 ships other CPU fixes; patch anyway) |
| Java 17 | Affected from 17.0.6 | 17.0.21.1 |
| Java 21 | Affected | 21.0.13.1 |
| Java 25 | Affected | 25.0.5.1 |
| Java 27 | Affected | 27.0.1.1 |

The fix lives in the **fourth version number** (`x.y.z.1`). A build reporting `21.0.13` is still vulnerable;
`21.0.13.1` is not. Watch for tooling, regexes and dashboards that truncate versions to three components.

All HotSpot-based distributions inherit the bug (Eclipse Temurin, Amazon Corretto, Azul Zulu, Red Hat build of
OpenJDK, Microsoft Build of OpenJDK, distro packages). Each vendor ships its own build numbers and timelines;
in the first days after disclosure several vendors had trackers open without fixed builds. Check the vendor's
advisory for the exact package version.

### 1.5 Hardware conditions

The vulnerable stub is only selected when **all** of the following hold:

1. x86-64 CPU with **AVX-512 VBMI** (`avx512vbmi` CPU flag);
2. HotSpot runs with `UseAVX=3` (the default on such CPUs);
3. `UseBASE64Intrinsics=true` (the default).

`UseBASE64Intrinsics=true` alone does not mean exposure; on non-VBMI CPUs the intrinsic uses a different,
unaffected code path.

| Processor | AVX-512 VBMI | Exposed (with affected JDK) |
|---|---|---|
| Intel Xeon Ice Lake, Sapphire Rapids, Emerald Rapids, Granite Rapids | Yes | Yes |
| Intel Xeon Skylake-SP / Cascade Lake | AVX-512 without VBMI | No |
| AMD Ryzen / EPYC Zen 4 and newer | Yes | Yes |
| AMD Zen 3 and older | No | No |
| Apple Silicon, AWS Graviton, Ampere, any ARM64 | N/A | No |

In the cloud, the *instance type* decides: the same container image can be exposed on one node pool and safe
on another. Many current-generation x86 instances on AWS, Azure and GCP run Ice Lake, Sapphire Rapids or Zen 4.

### 1.6 Comparison with Log4Shell and Spring4Shell

| | Log4Shell | Spring4Shell | Java4Shell |
|---|---|---|---|
| CVE | CVE-2021-44228 | CVE-2022-22965 | CVE-2026-114938 |
| Year | 2021 | 2022 | 2026 |
| Layer | Logging library | Application framework | Java runtime (JIT intrinsic) |
| Root cause | Unsafe JNDI lookup | Unsafe data binding | Native out-of-bounds write |
| Hardware dependent | No | No | Yes |
| Visible to SCA scanners | Yes | Yes | No — needs runtime/image scanning |
| Exploit difficulty | Trivial | Moderate | Crash trivial, RCE hard |
| Primary fix | Update Log4j | Update Spring | Update JDK and rebuild images |

```mermaid
flowchart TD
 A[Business application: controllers, services, repositories] --> B[Spring Framework — Spring4Shell]
 B --> C[Third-party libraries — Log4Shell]
 C --> D[Java runtime — Java4Shell: HotSpot JIT intrinsics]
 D --> E[Operating system]
 E --> F[Physical or virtual CPU: AVX-512 VBMI]
 style B fill:#fef3c7,stroke:#d97706,color:#111827
 style C fill:#fef3c7,stroke:#d97706,color:#111827
 style D fill:#fee2e2,stroke:#dc2626,color:#111827
 style F fill:#fee2e2,stroke:#dc2626,color:#111827
```

### 1.7 AI-assisted discovery

According to Calif and press coverage, the researchers used OpenAI Codex to audit HotSpot intrinsics, reportedly
finding the bug in about one hour, building a working proof of concept in roughly two more, for under US$200
in model usage. Treat these figures as the researchers' own account. The broader lesson stands: AI-assisted
auditing lowers the cost of finding bugs in native runtime code that was previously reviewed by few people.

## Part 2 — Detection

### 2.1 Quick triage

```mermaid
flowchart TD
 A[Java process] --> B{x86-64 CPU with<br/>avx512vbmi?}
 B -- No --> S1[Not exposed<br/>patch on normal cadence]
 B -- Yes --> C{JDK 17.0.6+, 21, 25, 27<br/>or 8 perf pack, unpatched?}
 C -- No --> S2[Not exposed]
 C -- Yes --> D{UseAVX=3 and<br/>UseBASE64Intrinsics=true?}
 D -- No --> S3[Mitigated by flags<br/>still schedule patch]
 D -- Yes --> E{Untrusted Base64<br/>reachable pre-auth?}
 E -- Yes --> P1[Critical: mitigate now,<br/>patch within 24h]
 E -- No --> P2[High: patch within days]
 style S1 fill:#dcfce7,stroke:#16a34a,color:#111827
 style S2 fill:#dcfce7,stroke:#16a34a,color:#111827
 style S3 fill:#fef3c7,stroke:#d97706,color:#111827
 style P1 fill:#fee2e2,stroke:#dc2626,color:#111827
 style P2 fill:#fef3c7,stroke:#d97706,color:#111827
```

### 2.2 Commands

Check the **production** runtime on the **production** host, not a developer laptop.

```bash
# 1. CPU: does the host expose AVX-512 VBMI? (Linux)
grep -o -m1 'avx512vbmi' /proc/cpuinfo || echo "no avx512vbmi: not exposed"

# 2. Runtime version (full four-part version matters)
java -version
docker run --rm --entrypoint java my-app:latest -version

# 3. Effective JIT flags of the exact binary the app uses
java -XX:+PrintFlagsFinal -version | grep -E 'UseAVX|UseBASE64Intrinsics'

# 4. Flags of an already running JVM
jcmd <pid> VM.flags -all | grep -E 'UseAVX|UseBASE64Intrinsics'
```

Kubernetes: the CPU check must run on the node, not inside a build container.

```bash
# Nodes advertising AVX-512 VBMI (requires Node Feature Discovery)
kubectl get nodes -l feature.node.kubernetes.io/cpu-cpuid.AVX512VBMI=true

# Java versions running across pods
kubectl get pods -A -o name | while read -r p; do
  echo "$p: $(kubectl exec -n "${p%%/*}" "$p" -- java -version 2>&1 | head -1)"
done
```

The `kubectl exec` loop is illustrative: it assumes `java` is on the PATH and pods are single-container.
For fleets, prefer an image scanner or runtime inventory (Section 3.5).

## Part 3 — Remediation

### 3.1 Upgrade the JDK (primary fix)

| Java line | Minimum fixed (Oracle/OpenJDK) |
|---|---|
| 8 Performance Pack | 8u513-perf |
| 17 | 17.0.21.1 |
| 21 | 21.0.13.1 |
| 25 | 25.0.5.1 |
| 27 | 27.0.1.1 |

This is a patch-level update: no business-logic change or Java major-version migration is required.

### 3.2 Rebuild container images

Vulnerable:

```dockerfile
FROM eclipse-temurin:21.0.13-jre
WORKDIR /app
COPY target/application.jar app.jar
ENTRYPOINT ["java", "-jar", "app.jar"]
```

Fixed (pin the patched release, then pin its digest once verified):

```dockerfile
FROM eclipse-temurin:21-jre@sha256:<verified-digest-of-patched-image>
WORKDIR /app
COPY target/application.jar app.jar
ENTRYPOINT ["java", "-jar", "app.jar"]
```

```bash
docker build --pull --no-cache -t my-app:patched .
docker run --rm --entrypoint java my-app:patched -version   # expect 21.0.13.1 or the vendor equivalent
```

A floating tag such as `21-jre` only helps if it is re-pulled; `--pull` forces that. Digest pinning makes the
fix reproducible and auditable, with Renovate or Dependabot proposing digest bumps.

### 3.3 Temporary mitigation

```bash
java -XX:-UseBASE64Intrinsics -jar application.jar   # targeted: disables Base64 intrinsics only
java -XX:UseAVX=2 -jar application.jar               # broad: disables all AVX-512 code paths
```

- Prefer `-XX:-UseBASE64Intrinsics`. `-XX:UseAVX=2` affects every vectorized intrinsic and has a larger
  performance cost.
- Do **not** rely on `-XX:DisableIntrinsic=_base64_decodeBlock` alone; analyses warned it does not reliably
  cover the vulnerable path.
- Expect slower Base64 decoding (relevant for JWT-heavy gateways and upload services). Measure it.
- Remove the flag once the patched build is deployed.

Docker:

```dockerfile
ENV JAVA_TOOL_OPTIONS="-XX:-UseBASE64Intrinsics"
```

Kubernetes:

```yaml
env:
  - name: JAVA_TOOL_OPTIONS
    value: "-XX:-UseBASE64Intrinsics"
```

`JAVA_TOOL_OPTIONS` overrides any existing value: merge, don't replace, existing options. Restart the
process and confirm with `jcmd <pid> VM.flags` that the flag took effect. Some products (Jira, Keycloak,
Jenkins) have their own JVM options files; follow the vendor guidance linked in Section 1.3.

### 3.4 Defence in depth

- WAF / gateway rules that reject malformed or oversized Base64 in headers and bodies reduce noise, but are
  bypassable; they are not a fix.
- Alert on unexpected JVM crashes (`hs_err_pid*.log`, `SIGSEGV`, container restarts with exit code 134/139):
  repeated crashes on AVX-512 nodes may indicate probing.
- Scheduling exposed workloads onto ARM64 or non-VBMI node pools is a valid short-term containment option.

## Part 4 — Enterprise impact and strategy

This is primarily an infrastructure, platform and supply-chain problem rather than an application-code problem.
Large organizations may run hundreds of services across different JDK vendors, base images and instance types.

### 4.1 Architecture impact

```mermaid
flowchart TD
 U[Customers and external systems] --> A[API gateway]
 U --> B[Identity: Keycloak, PingFederate]
 U --> C[Spring Boot microservices]
 U --> D[Legacy Java applications]
 U --> E[Messaging: Kafka]
 U --> F[DevOps: Jenkins, Artifactory, Jira]
 A & B & C & D & E & F --> R[Vulnerable JDK build]
 R --> X{AVX-512 VBMI host?}
 X -- Yes --> V[Exposed]
 X -- No --> N[Not exposed]
 style R fill:#fee2e2,stroke:#dc2626,color:#111827
 style V fill:#fee2e2,stroke:#dc2626,color:#111827
 style N fill:#dcfce7,stroke:#16a34a,color:#111827
```

| Business area | Potential consequences |
|---|---|
| Security | Unauthorized code execution, credential theft, lateral movement |
| Availability | JVM crashes and service interruption (the most likely impact) |
| Financial operations | Transaction disruption, fraud exposure |
| Data protection | Exposure of customer and confidential data |
| Compliance | Incident reporting obligations (e.g. NIS2, DORA, GDPR where applicable) |
| Engineering | Emergency rebuild/redeploy cycles across many teams |
| Reputation | Loss of customer confidence |

Organizations that do not write Java are not off the hook: identity providers, CI servers, artifact
repositories, search and messaging platforms are frequently Java-based.

### 4.2 Prioritization

| System | Priority if on affected JDK + VBMI CPU |
|---|---|
| Internet-facing identity (Keycloak, PingFederate) | Critical |
| Internet-facing Spring Boot / API services | Critical |
| CI/CD and artifact systems (Jenkins, Artifactory) | Critical — supply-chain blast radius |
| Payment and banking services | Critical |
| Kafka, Elasticsearch, Solr (post-auth) | High |
| Internal microservices | High |
| Legacy applications | High (often hardest to rebuild) |
| Desktop Java applications | Variable |
| Workloads on ARM64 / non-VBMI hosts | Low — patch on normal cadence |

### 4.3 Enterprise remediation flow

```mermaid
flowchart TD
 A[1. Asset discovery] --> B[2. Exposure classification]
 B --> C[3. Containment]
 C --> D[4. Central remediation]
 D --> E[5. Test and roll out]
 E --> F[6. Verify and investigate]
```

1. **Asset discovery:** inventory JDKs in images, VMs, bare metal, appliances and vendor products. Record the
   full four-part version and the CPU model of each host or node pool.
2. **Exposure classification:** affected version × AVX-512 VBMI × internet exposure × data sensitivity.
3. **Containment:** apply `-XX:-UseBASE64Intrinsics`, restrict network exposure, or reschedule onto unaffected
   hardware. Identity and internet-facing systems first.
4. **Central remediation:** update golden base images and corporate JDK distributions; trigger dependent
   rebuilds automatically.
5. **Test and roll out:** regression, authentication and performance tests; canary or rolling deployments.
6. **Verify and investigate:** confirm running versions (not just image tags), rescan, and review crash
   logs and anomalous activity from before the patch.

### 4.4 Tooling

| Tool | Purpose |
|---|---|
| Trivy, Grype | Scan container images and OS packages for vulnerable JDK builds |
| Syft | Generate SBOMs that include the runtime, not only Maven/Gradle artifacts |
| Qualys, Tenable Nessus | Host-level vulnerability management |
| Node Feature Discovery | Label Kubernetes nodes by CPU features (AVX-512 VBMI) |
| Ansible | Patch VMs and bare-metal JDK installs |
| Renovate, Dependabot | Automate base-image tag and digest updates |
| Argo CD, Flux | GitOps rollout of rebuilt images |
| Prometheus, Grafana | Track crash/restart rates and the performance cost of mitigations |
| Wazuh, EDR | Security monitoring and post-incident investigation |

Scanner coverage must include the runtime. Maven-only SCA scanning cannot detect Java4Shell, and scanners that
compare only three version components may misreport `x.y.z.1` builds.

### 4.5 Preventive architecture

```mermaid
flowchart TD
 A[Vendor JDK security release] --> B[Corporate golden base images: Java 17, 21, 25]
 B --> C[Pipeline: scan, build, test, sign, SBOM]
 C --> D[Banking services]
 C --> E[Payments services]
 C --> F[Identity services]
 D & E & F --> G[Admission policy: reject vulnerable runtimes]
 G --> H[Verified production deployment]
 style H fill:#dcfce7,stroke:#16a34a,color:#111827
```

Centrally owned base images let one update trigger rebuilds of hundreds of services. Add SBOMs that include
runtime components, CI/CD security gates, admission policies (Kyverno, OPA Gatekeeper) that reject known-bad
runtimes, continuous runtime inventory, and patch-compliance reporting.

### 4.6 Incident response timeline

Proposed operational targets, not regulatory deadlines.

| Time after disclosure | Action |
|---|---|
| 0–4 h | Activate incident response; identify exposed systems (version × CPU × exposure) |
| 4–12 h | Apply mitigation flags to critical and internet-facing workloads |
| 12–24 h | Patch internet-facing and identity systems |
| 24–48 h | Patch remaining high-risk infrastructure |
| 48–72 h | Complete rollout and verification; remove temporary flags |
| Following week | Review exceptions, investigate possible compromise, improve platform |

Patching does not evict an attacker who is already in. Investigate unexpected processes, outbound connections,
new accounts, credential access and file changes, along with JVM crash history before the patch.

### 4.7 Modernization lessons

| Traditional | Modernized |
|---|---|
| Manually installed JDKs | Centrally managed runtime and golden images |
| Manually patched servers | Immutable, automated rebuild and redeploy |
| Inconsistent Java versions | Standardized, supported LTS lines |
| Dependency-only scanning | Full-stack scanning: libraries, runtime, OS, hardware context |
| Manual inventory | Automated asset and SBOM inventory |
| Emergency manual deployments | Automated pipelines with canary rollout |
| Unclear patch ownership | Defined platform-team ownership |

Java4Shell is an argument for platform engineering, not for abandoning Java. Memory-safe application code still
runs on native runtime code and hardware-specific paths; the ability to patch and redeploy the whole stack
quickly is itself a security control.

## References

### Primary sources

- [Calif — Java4Shell: Write once, RCE everywhere (original disclosure)](https://calif.io/java4shell)
- [Oracle — Critical Security Patch Update, November 2026](https://www.oracle.com/security-alerts/cspunov2026.html)
- [Keycloak — Mitigate OpenJDK Base64 intrinsic vulnerability (issue #55293)](https://github.com/keycloak/keycloak/issues/55293)
- [Jenkins — Jenkins and Java4Shell](https://www.jenkins.io/blog/2026/11/18/mitigating-java4shell/)
- [JFrog Security Research — What we know about Java4Shell](https://research.jfrog.com/post/java4shell-vulnerability/)

### Technical analysis

- [Datadog Security Labs — Java4Shell: RCE in OpenJDK](https://securitylabs.datadoghq.com/articles/java4shell-remote-code-execution-in-openjdk-cve-2026-114938/)
- [Endor Labs — Pre-auth heap overflow in OpenJDK](https://www.endorlabs.com/learn/java4shell-unauthenticated-rce-reported-in-openjdk-17-cve-2026-114938)
- [OX Security — Easy to crash, hard to exploit](https://www.ox.security/blog/java4shell-cve-2026-114938-rce-risk/)
- [Eclypsium — Patch Java, but check the processor first](https://eclypsium.com/blog/java4shell-patch-java-check-the-processor/)
- [Ostorlab — OpenJDK Base64 RCE](https://blog.ostorlab.co/java4shell-openjdk-base64-rce-cve-2026-114938.html)
- [SentinelOne — Vulnerability in OpenJDK enables RCE on AVX-512 CPUs](https://www.sentinelone.com/blog/java4shell-vulnerability-in-openjdk-enables-rce-on-avx-512-cpus/)

### Mitigation and operations

- [Qualys — How to find, mitigate and patch Java4Shell](https://blog.qualys.com/vulnerabilities-threat-research/2026/11/17/how-to-find-mitigate-and-patch-the-critical-java4shell-flaw-cve-2026-114938-now)
- [Qualys — Technical guide to mitigate Java4Shell](https://blog.qualys.com/qualys-insights/2026/11/20/a-technical-guide-to-mitigate-java4shell-with-trurisk-eliminate)
- [Palo Alto Networks — Java4Shell risks and mitigations](https://www.paloaltonetworks.com/blog/cloud-security/java4shell-cve-2026-114938-risks-mitigations/)
- [Orca Security — Affected versions and mitigation](https://orca.security/resources/research/java4shell-critical-openjdk-base64-decoder-flaw-could-allow-unauthenticated-remote-code-execution/)
- [Cycode — Unauthenticated RCE in Java 17, 21, 25 and 27](https://cycode.com/blog/java4shell-cve-2026-114938/)
- [Sophos — Advisory: OpenJDK Base64 vulnerability](https://www.sophos.com/en-us/security-advisories/sophos-sa-20261118-java4shell)
- [TuxCare — One malformed Base64 string](https://tuxcare.com/blog/java4shell-cve-2026-114938/)
- [Bitsight — Java4Shell puts the OpenJDK Base64 decoder under scrutiny](https://www.bitsight.com/blog/critical-vulnerability-alert-cve-2026-114938-java4shell-openjdk-base64-decoder-flaw)
- [DEV Community — The Java4Shell fix lives in the fourth version number](https://dev.to/ianwieds/the-java4shell-fix-lives-in-the-fourth-version-number-3p26)

### News

- [The Hacker News — Java4Shell enables pre-auth RCE in Jira, Jenkins, Keycloak and more](https://thehackernews.com/2026/11/java4shell-cve-2026-114938-enables-pre.html)
- [The Hacker News — Oracle to patch 11 Java flaws](https://thehackernews.com/2026/11/oracle-to-patch-11-java-flaws-today-as.html)

### Background

- [NVD — CVE-2021-44228 (Log4Shell)](https://nvd.nist.gov/vuln/detail/CVE-2021-44228)
- [NVD — CVE-2022-22965 (Spring4Shell)](https://nvd.nist.gov/vuln/detail/CVE-2022-22965)
- [OpenJDK Vulnerability Group advisories](https://openjdk.org/groups/vulnerability/advisories/)
- [Kubernetes Node Feature Discovery](https://kubernetes-sigs.github.io/node-feature-discovery/)

Links checked for existence via search on 27 November 2026. Distribution patch status changes daily; always
confirm the fixed build in your vendor's advisory before closing a ticket.

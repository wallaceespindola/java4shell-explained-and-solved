# Java4Shell: When the Instance Type Becomes a Security Attribute

<!--
Submission note for the author: this article is submitted to InfoQ with 4-week exclusive publishing rights.
Do not publish it elsewhere until four weeks after the InfoQ publication date; afterwards republish with a link
and an "originally published on InfoQ" note. AI tool disclosure goes in the InfoQ submission form, not in the text.
-->

![Abstract banner for an article on Java4Shell and hardware-conditional exposure in the Java runtime](banner.jpg)

**Wallace Espindola, Solution Architect** ([GitHub](https://github.com/wallaceespindola/) ·
[LinkedIn](https://www.linkedin.com/in/wallaceespindola/))

**TL;DR:** Java4Shell moves the attack surface below the dependency tree. Whether a service is exposed depends on its JDK build and on the CPU it is scheduled on, so the runtime needs the same inventory, gates and ownership that libraries already get.

**Key Takeaways**

- Java4Shell (CVE-2026-114938) sits in a HotSpot JIT intrinsic, which places it one layer below Log4Shell and Spring4Shell and outside the reach of dependency-only scanning.
- The same container image can be exposed on one node pool and safe on another, because the vulnerable code path is selected only on x86-64 CPUs with AVX-512 VBMI.
- An SBOM that lists Maven and Gradle artifacts but not the runtime, with its full four-part version, cannot answer whether a service is affected.
- The researchers' account of finding the bug with AI-assisted auditing suggests that the cost of discovering flaws in native runtime code is falling.
- Treating the Java runtime as a managed platform product, with golden images, runtime-aware inventory, admission policies and hardware-aware scheduling, turns a fleet-wide emergency into a controlled rebuild.

## Where current practice stops

Most enterprise vulnerability programs for Java were shaped by two incidents. Log4Shell in 2021 taught organizations to inventory their libraries, and Spring4Shell in 2022 reinforced the lesson one layer up, in the application framework. In both cases the answer was a dependency bump, and the tooling that grew around them (software composition analysis, dependency bots, build-time gates) was built to find and fix exactly that kind of problem.

Java4Shell does not fit that model. [Calif disclosed it](https://calif.io/java4shell) on 17 November 2026, the same day Oracle shipped its [November 2026 Critical Security Patch Update](https://www.oracle.com/security-alerts/cspunov2026.html) and the [OpenJDK Vulnerability Group](https://openjdk.org/groups/vulnerability/advisories/) published its advisory. The flaw is a heap buffer overflow in the HotSpot JIT intrinsic for `java.util.Base64.Decoder`, specifically in the AVX-512 VBMI code path. An application with every Maven and Gradle dependency up to date can still be vulnerable, and a scanner that only reads the dependency tree will not report it.

This article is not a remediation guide. The series repository linked at the end holds the detection commands and the patch matrix. The focus here is on the patterns the incident exposes: the attack surface moving down the stack, exposure that depends on hardware, the blind spots in current SBOM practice, the changing economics of finding runtime bugs, and the architectural responses that follow from all four.

## The attack surface is moving down the stack

The three incidents form a clear progression when placed side by side. Log4Shell ([CVE-2021-44228](https://nvd.nist.gov/vuln/detail/CVE-2021-44228)) was an unsafe JNDI lookup in a logging library. Spring4Shell ([CVE-2022-22965](https://nvd.nist.gov/vuln/detail/CVE-2022-22965)) was unsafe data binding in an application framework. Java4Shell is a native out-of-bounds write inside the runtime itself, in machine code that HotSpot generates for a specific CPU feature set.

![Diagram showing Log4Shell in 2021 at the library layer, Spring4Shell in 2022 at the framework layer and Java4Shell in 2026 at the runtime JIT intrinsic layer, with Java4Shell conditioned by x86-64 CPU features and not visible to SCA](diagrams/down-the-stack.jpg)

*Figure 1: Three Java incidents, each one layer further from the application code. Blue marks dependency-level flaws that software composition analysis can see, red marks the runtime-level flaw it cannot, and amber marks the hardware condition below it.*

Each step down changes who owns the fix. A library or framework flaw is fixed by the team that owns the build file. A runtime flaw is fixed by whoever owns the base image, the JDK distribution and, in practice, the rebuild of every service that inherits them. The [comparison in the series context document](https://github.com/wallaceespindola/java4shell-explained-and-solved/blob/main/docs/java4shell-context.md) summarizes the shift: the primary fix moved from "update Log4j" and "update Spring" to "update the JDK and rebuild images".

The mechanism, described in technical analyses from [Datadog Security Labs](https://securitylabs.datadoghq.com/articles/java4shell-remote-code-execution-in-openjdk-cve-2026-114938/) and [Ostorlab](https://blog.ostorlab.co/java4shell-openjdk-base64-rce-cve-2026-114938.html), explains why the runtime layer matters. On CPUs with AVX-512 VBMI, HotSpot replaces the pure-Java `decodeBlock` loop with a hand-written vectorized stub. For specially malformed input, that stub writes past the end of the output buffer before Java's normal validation rejects the string. Published analyses put the overrun at roughly 62 to 64 bytes. Java's memory safety guarantees apply to bytecode, not to JIT-generated native stubs, so the overflow corrupts adjacent heap memory.

For architects, the lesson is about scope. "Memory-safe language" was always a statement about the application layer, and the runtime underneath contains native, hardware-specific code paths that few people review. Base64 decoding also sits on many pre-authentication paths (HTTP Basic headers, JWT parsing, SAML and OIDC payloads, webhook signatures, cookies), so a login page offers no protection when the decode runs before the credential check. Pre-authentication reachability was reported for Keycloak, Jira, Confluence, Jenkins, JFrog Artifactory and PingFederate, according to [The Hacker News](https://thehackernews.com/2026/11/java4shell-cve-2026-114938-enables-pre.html) and vendor guidance such as the [Keycloak](https://github.com/keycloak/keycloak/issues/55293) and [Jenkins](https://www.jenkins.io/blog/2026/11/18/mitigating-java4shell/) posts.

## Exposure that depends on the hardware

The second pattern is less familiar. The vulnerable stub is selected only when three conditions hold at the same time: an x86-64 CPU with AVX-512 VBMI, HotSpot running with `UseAVX=3` (the default on such CPUs), and `UseBASE64Intrinsics=true` (also the default). [Eclypsium's analysis](https://eclypsium.com/blog/java4shell-patch-java-check-the-processor/) made the point in its title: patch Java, but check the processor first.

The processor matrix is specific. Intel Xeon Ice Lake, Sapphire Rapids, Emerald Rapids and Granite Rapids have VBMI and are exposed with an affected JDK. AMD Zen 4 and newer are exposed. Intel Skylake-SP and Cascade Lake have AVX-512 without VBMI and are not exposed, and neither are AMD Zen 3 and older. ARM64 platforms (AWS Graviton, Ampere, Apple Silicon) are not exposed at all.

![Flow diagram in which one container image with an unpatched JDK 21.0.13 is scheduled onto three node pools: a Sapphire Rapids or Zen 4 pool where it is exposed unless Base64 intrinsics are disabled, a Cascade Lake pool where it is not exposed, and an ARM64 pool where it is not exposed](diagrams/hardware-conditional-exposure.jpg)

*Figure 2: The same image, three outcomes. Blue nodes are neutral inputs and decisions, red is exposed, amber is mitigated by a JVM flag but still due for patching, and green is not exposed.*

In a cloud environment, this means the instance type decides. Many current-generation x86 instances on AWS, Azure and GCP run Ice Lake, Sapphire Rapids or Zen 4. A Deployment that was safe yesterday can become exposed after a node pool upgrade to a newer instance family, with no change to the image, the code or the dependency tree. The reverse is also true: moving a workload to ARM64 or to a non-VBMI pool removes the exposure without touching the software, which is why the [series context document](https://github.com/wallaceespindola/java4shell-explained-and-solved/blob/main/docs/java4shell-context.md) lists rescheduling as a valid short-term containment option.

I think the practical consequence is that CPU feature flags now belong in the security model. Most asset inventories record the image, the JDK version and perhaps the operating system. Few record the CPU model of the host or node pool, and fewer still join that data to the runtime version. For Java4Shell, the exposure classification is a product of four variables (affected version, AVX-512 VBMI, internet exposure and data sensitivity), and one of them lives in infrastructure metadata that application teams rarely see.

A fair objection is that this is a hardware problem and belongs to the infrastructure team. The defect, however, is in software (the JDK), and the hardware only selects whether the defective path runs. That makes the problem fixable by a patch, but it also means that a quick check on a developer laptop or a build agent can produce a false negative. The CPU check has to run on the production node, not inside a build container.

![Close-up of a computer processor seated in its motherboard socket](images/cpu-socket.jpg)

*Photo by [Olivier Collet](https://unsplash.com/@ocollet) on [Unsplash](https://unsplash.com/photos/JMwCe3w7qKk)*

## What SCA and SBOM practice misses

Software composition analysis was the main tooling answer to Log4Shell, and it remains necessary. It is not sufficient for runtime flaws. A Maven-only scan cannot detect Java4Shell, because the vulnerable code is not in any artifact the build declares.

The gap is partly about scope and partly about precision. On scope, an SBOM generated from the build file describes the application's dependencies but often omits the JDK in the base image. Tools such as Syft can generate SBOMs that include the runtime, and image scanners such as Trivy and Grype can match vulnerable JDK builds in container layers, but only if the organization actually runs them against the images that reach production.

On precision, the fix lives in the fourth version component. A build that reports `21.0.13` is still vulnerable, while `21.0.13.1` is not. The same pattern applies to `17.0.21.1`, `25.0.5.1` and `27.0.1.1`. [A DEV Community analysis](https://dev.to/ianwieds/the-java4shell-fix-lives-in-the-fourth-version-number-3p26) focused on this detail, and it matters for any tooling, regular expression or dashboard that truncates versions to three components. Such tooling will either flag patched builds as vulnerable or, worse, report unpatched ones as current.

Vendor numbering adds another layer. All HotSpot-based distributions inherit the bug (Eclipse Temurin, Amazon Corretto, Azul Zulu, Red Hat build of OpenJDK, Microsoft Build of OpenJDK and distribution packages), and each ships its own build numbers and timelines. In the first days after disclosure several vendors had trackers open without fixed builds. A runtime-aware SBOM therefore needs to record the vendor and the full version string, not a normalized major and minor number.

Finally, the image tag is not the running process. Verification has to confirm the version the JVM reports at runtime, and the effective JIT flags of that exact binary. The repository's detection guide uses the following checks, trimmed here to the two that matter most for this argument (step numbers kept from the guide):

```bash
# 1. CPU: does the host expose AVX-512 VBMI? (Linux)
grep -o -m1 'avx512vbmi' /proc/cpuinfo || echo "no avx512vbmi: not exposed"

# 3. Effective JIT flags of the exact binary the app uses
java -XX:+PrintFlagsFinal -version | grep -E 'UseAVX|UseBASE64Intrinsics'
```

The first command answers a question no SBOM answers today. The second confirms whether the conditions that select the vulnerable stub are actually in effect, which matters once mitigation flags start to appear in some deployments and not in others.

## Cheaper discovery in native runtime code

The third pattern concerns how the bug was found. According to Calif and press coverage, the researchers used OpenAI Codex to audit HotSpot intrinsics, reportedly finding the bug in about one hour and building a working proof of concept in roughly two more, for under US$200 in model usage. These figures are the researchers' own account and should be read as such.

Even with that caveat, the economics are easy to follow. JIT intrinsics are hand-written, CPU-specific code that has historically been reviewed by a small group of specialists. If AI-assisted auditing lowers the cost of reading that code, the number of findings in native runtime components is likely to rise, and there is no reason to assume only defenders will be doing the reading. The disclosure itself illustrates a related risk: Calif reported that details leaked before the planned coordinated disclosure, which compressed the time between public knowledge and the availability of fixed builds.

For architects, the implication is about cadence. A runtime patch is no longer a rare event that justifies a bespoke project each time. It is a recurring input that the platform should absorb on a predictable schedule.

## Severity, exploitability and the risk of overreaction

The severity picture is not settled, and it is worth reading carefully before redesigning a platform around it. Calif scored the vulnerability at 9.2 Critical under CVSS 4.0. Oracle's November patch update lists a top Java SE score of 8.1 under CVSS 3.1.

Exploitability is contested as well. Calif demonstrated remote code execution in lab conditions. Independent reproductions confirmed the heap overflow but described reliable RCE as hard, because it depends on heap layout, garbage collection, JIT state and the specific code path. [OX Security](https://www.ox.security/blog/java4shell-cve-2026-114938-rce-risk/) estimated that fewer than 0.12% of JVMs are at realistic risk of RCE. No in-the-wild exploitation had been reported as of 19 November 2026.

A crash, on the other hand, is easy to trigger. Denial of service is the most likely impact, and for identity providers, CI servers and payment services that alone is a serious outcome. So the reasonable reading is that every exposed instance is at least DoS-vulnerable, with RCE as a lower-probability, higher-impact case.

There are also costs to the response itself. The targeted mitigation, `-XX:-UseBASE64Intrinsics`, slows Base64 decoding, which is relevant for JWT-heavy gateways and upload services. The broader `-XX:UseAVX=2` affects every vectorized intrinsic and has a larger performance cost. Relying on `-XX:DisableIntrinsic=_base64_decodeBlock` alone was flagged in [Ostorlab's analysis](https://blog.ostorlab.co/java4shell-openjdk-base64-rce-cve-2026-114938.html) as not reliably covering the vulnerable path. Rescheduling onto ARM64 or older x86 pools trades exposure for capacity and possibly cost. None of these is free, and each one should be measured.

## Architectural patterns that respond

The patterns below apply well beyond Java4Shell. Together they make a runtime-level flaw a routine rebuild.

- **Runtime as a managed platform product:** the JDK has a named owner, a supported set of LTS lines and a release process, in the same way a database or service mesh does. Without that ownership, a runtime CVE becomes everyone's problem and nobody's backlog item.
- **Golden base images:** centrally owned images for each supported Java line let one update trigger rebuilds of every dependent service. Pinning images by digest makes the fix reproducible and auditable, and Renovate or Dependabot can propose the digest bumps. A floating tag such as `21-jre` only helps if it is actually re-pulled.
- **Runtime-aware SBOM and inventory:** the inventory records the JDK vendor, the full four-part version and the CPU model of each host or node pool, and it is fed by image scanning and runtime inventory rather than build files alone. This is the data that turns "are we affected" from a manual investigation into a query.
- **Admission policies:** Kubernetes admission controllers such as Kyverno or OPA Gatekeeper can reject workloads whose runtime is on a known-bad list. This closes the gap between "the golden image is fixed" and "nothing old is still being deployed".
- **Hardware-aware scheduling:** [Node Feature Discovery](https://kubernetes-sigs.github.io/node-feature-discovery/) can label nodes by CPU features, including AVX-512 VBMI. Those labels make exposure queryable and give operators a containment lever (steering exposed workloads to unaffected pools) while patched images roll out.

In practice, golden images and inventory reduce the time to fix, admission policies keep the fix in place, and hardware-aware scheduling buys time when the fix is not yet available. Crash monitoring sits alongside all of them: unexpected JVM crashes, `hs_err_pid*.log` files and container restarts with exit codes 134 or 139 on AVX-512 nodes may indicate probing, and patching does not evict an attacker who is already inside.

## Limits of the platform answer

The platform approach has real limits. It works well for services the organization builds and deploys through its own pipeline. It works less well for vendor products and appliances, which often ship their own JDK and their own JVM options files. Jira, Keycloak and Jenkins, for example, each have their own configuration mechanisms, and the [Keycloak issue](https://github.com/keycloak/keycloak/issues/55293) and the [Jenkins blog](https://www.jenkins.io/blog/2026/11/18/mitigating-java4shell/) give product-specific guidance that a golden image cannot replace.

Legacy applications are another gap. They are often the hardest to rebuild, and they are also the ones most likely to run on manually installed JDKs. Organizations that do not write Java at all are not excluded either, because identity providers, CI servers, artifact repositories, search and messaging platforms are frequently Java-based.

Hardware-aware scheduling also carries operational overhead. Labelling nodes by CPU feature and maintaining separate pools adds complexity to capacity planning, and it can tempt teams to treat rescheduling as the fix. Rescheduling only contains the exposure until the patched JDK build is deployed, and that build is a patch-level update that requires no business-logic change or major-version migration.

Finally, a centrally managed runtime concentrates risk as well as control. A faulty golden image propagates as quickly as a good one, so the pipeline needs the same regression, authentication and performance testing, canary rollout and verification of running versions that any other platform release receives.

## Conclusions

Java4Shell is a useful reference point for three trends that will outlast it. Vulnerabilities in the Java ecosystem have moved from libraries to frameworks to the runtime's native code. Exposure can now depend on the CPU family of the node, so the instance type has become a security attribute. And the researchers' account suggests that finding such flaws is getting cheaper.

None of this argues for abandoning Java. Memory-safe application code still runs on native runtime code and hardware-specific paths, and the ability to patch and redeploy the whole stack quickly is itself a security control. The organizations best placed for the next runtime-level flaw will be the ones that already treat the JDK as a platform product, record the CPU alongside the version and can rebuild every service from one base image change.

Does your current inventory let you answer, with one query, which running JVMs are on an affected build and scheduled on AVX-512 VBMI hardware?

## References

- [Calif: Java4Shell: Write once, RCE everywhere (original disclosure)](https://calif.io/java4shell)
- [Oracle: Critical Security Patch Update, November 2026](https://www.oracle.com/security-alerts/cspunov2026.html)
- [OpenJDK Vulnerability Group advisories](https://openjdk.org/groups/vulnerability/advisories/)
- [NVD: CVE-2021-44228 (Log4Shell)](https://nvd.nist.gov/vuln/detail/CVE-2021-44228)
- [NVD: CVE-2022-22965 (Spring4Shell)](https://nvd.nist.gov/vuln/detail/CVE-2022-22965)
- [Datadog Security Labs: Java4Shell: RCE in OpenJDK](https://securitylabs.datadoghq.com/articles/java4shell-remote-code-execution-in-openjdk-cve-2026-114938/)
- [Ostorlab: OpenJDK Base64 RCE](https://blog.ostorlab.co/java4shell-openjdk-base64-rce-cve-2026-114938.html)
- [OX Security: Easy to crash, hard to exploit](https://www.ox.security/blog/java4shell-cve-2026-114938-rce-risk/)
- [Eclypsium: Patch Java, but check the processor first](https://eclypsium.com/blog/java4shell-patch-java-check-the-processor/)
- [DEV Community: The Java4Shell fix lives in the fourth version number](https://dev.to/ianwieds/the-java4shell-fix-lives-in-the-fourth-version-number-3p26)
- [The Hacker News: Java4Shell enables pre-auth RCE in Jira, Jenkins, Keycloak and more](https://thehackernews.com/2026/11/java4shell-cve-2026-114938-enables-pre.html)
- [Keycloak: Mitigate OpenJDK Base64 intrinsic vulnerability (issue #55293)](https://github.com/keycloak/keycloak/issues/55293)
- [Jenkins: Jenkins and Java4Shell](https://www.jenkins.io/blog/2026/11/18/mitigating-java4shell/)
- [Kubernetes Node Feature Discovery](https://kubernetes-sigs.github.io/node-feature-discovery/)

## About the author

Wallace Espindola is a Solution Architect working on Java and Python backends, cloud-native microservices on Kubernetes and OpenShift, and the platform practices that keep large service fleets patchable. He writes and speaks about software architecture, runtime security and engineering process. You can find his work on [GitHub](https://github.com/wallaceespindola/) and connect with him on [LinkedIn](https://www.linkedin.com/in/wallaceespindola/).

**Examples repository:** every example in this article (the Java4Shell checker, the run scripts, the Docker and Kubernetes examples and the diagrams) is in <https://github.com/wallaceespindola/java4shell-explained-and-solved>.

Need more tech insights?
Check out my GitHub, LinkedIn, and Speaker Deck.
Happy coding!

Wallace Espindola, Solution Architect

- GitHub: <https://github.com/wallaceespindola/>
- LinkedIn: <https://www.linkedin.com/in/wallaceespindola/>
- Speaker Deck: <https://speakerdeck.com/wallacese>

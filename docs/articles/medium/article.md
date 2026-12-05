<!--
Medium metadata
Topics: Java, Cybersecurity, Software Engineering, JVM, DevSecOps
Meta description: Java4Shell (CVE-2026-114938) lives in the JDK's JIT-compiled native code and depends on the CPU. Why clean dependencies no longer answer "are we exposed?"
-->

# Java4Shell: your dependencies were clean, your runtime wasn't

*Log4Shell taught us to scan the pom. Java4Shell sits below it, in JIT-generated native code, and depends on which CPU your container lands on*

![Abstract banner for an essay on Java4Shell, showing layered shapes that suggest an application stack resting on a runtime and a processor](banner.png)

*By [Wallace Espindola](https://www.linkedin.com/in/wallaceespindola/), Solution Architect | [GitHub](https://github.com/wallaceespindola/)*

---

**TL;DR:** Clean dependencies don't prove you're safe from Java4Shell. The bug lives in JIT-compiled native code inside the JDK and only fires on certain CPUs, so "are we exposed?" now needs the runtime version and the hardware, not just the pom.

Every big Java vulnerability of the last five years has started the same conversation. Someone posts the CVE in a team channel, someone else asks whether we are affected, and within an hour the answer comes back from a dependency scanner: we are on the bad version in these services, here are the pull requests. It's a good conversation to be able to have, and it took real work across the industry to get there.

Java4Shell (CVE-2026-114938) breaks that conversation. It was disclosed by Calif on 17 November 2026, the same day Oracle shipped its [November 2026 Critical Security Patch Update](https://www.oracle.com/security-alerts/cspunov2026.html) and the [OpenJDK Vulnerability Group](https://openjdk.org/groups/vulnerability/advisories/) published its advisory. The flaw is in the Java runtime itself. An application with every Maven and Gradle dependency fully up to date can still be exposed, and a dependency-only scanner will report it as clean.

This article is not a patching guide. The hands-on material (detection scripts, Dockerfiles, Kubernetes manifests and a context document with every version number) is in the companion repository, [java4shell-explained-and-solved](https://github.com/wallaceespindola/java4shell-explained-and-solved). What I want to do here is think through what this bug changes about a few assumptions I held as a Java person: that memory safety is something the language gives me, that a clean scan means a clean service, that the runtime is someone else's problem, and that obscure native code is safe because few people look at it.

## The answer we trained ourselves to give

[Log4Shell (CVE-2021-44228)](https://nvd.nist.gov/vuln/detail/CVE-2021-44228) was a logging library problem, an unsafe JNDI lookup inside Log4j. [Spring4Shell (CVE-2022-22965)](https://nvd.nist.gov/vuln/detail/CVE-2022-22965) was a framework problem, unsafe data binding in Spring. Very different bugs, but they had one thing in common that shaped how we responded: both lived in artifacts declared in a build file. A software composition analysis (SCA) scanner could find them, a version bump in the pom or the Gradle file fixed them, and the CI pipeline proved the fix by rebuilding.

That's the playbook most Java shops carry now. Inventory your dependencies, compare them against advisories, bump, rebuild, redeploy. It is a good playbook. It also taught us a mental model in which "our code plus our dependencies" is the whole attack surface, and everything below the build file is a platform that just works.

I think that model was always incomplete. Java4Shell is the first time in a while that the gap shows up with a catchy name and pre-authentication reachability in products many companies run.

## What actually sits below the pom

Here is the bug in plain terms, as described in the [Calif disclosure](https://calif.io/java4shell) and the analyses that followed. Application code calls `java.util.Base64.Decoder`, which looks like the most harmless line in the codebase:

```java
import java.util.Base64;

byte[] decoded = Base64.getDecoder().decode(untrustedInput);
```

On x86-64 CPUs that support AVX-512 VBMI, HotSpot doesn't run the pure-Java decode loop. It swaps in a hand-written vectorized stub, an intrinsic, that the JIT compiler wires in place of the bytecode. For specially malformed input, that stub writes past the end of the output buffer before Java's normal validation rejects the string. Published analyses put the overrun at roughly 62 to 64 bytes. That is a heap buffer overflow, an out-of-bounds write, in a process whose developers chose Java partly so they would never have to think about heap buffer overflows.

The picture I keep coming back to is the stack itself. The last two famous Java bugs sat in layers we declare and scan. This one sits in a layer we mostly inherit, and it only exists on certain hardware:

![Layered stack diagram from top to bottom: business application, Spring Framework (Spring4Shell, 2022), third-party libraries (Log4Shell, 2021), Java runtime with HotSpot JIT intrinsics (Java4Shell, 2026), operating system, and the physical or virtual CPU with AVX-512 VBMI. The Java runtime and CPU layers are highlighted as the new risk area](diagrams/stack-layers.png)

Base64 is not an exotic code path either. It sits in HTTP Basic `Authorization` headers, JWT parsing, SAML and OIDC payloads, file uploads, webhook signatures, cookies and API gateways. Many of those decode before any credential check runs, which is why a login page in front of the application offers no protection if the decode happens first. Pre-authentication reachability was reported for Keycloak, Jira and Confluence, Jenkins, JFrog Artifactory and PingFederate. Apache Kafka, Elasticsearch, Apache Solr and Gerrit were reported as reachable only after authentication.

## Memory safety has a floor, and it's lower than I assumed

"Java is memory safe" is a sentence most of us have used in design reviews, usually as a shorthand for "this class of bug isn't our concern". It's true at the level it was always meant to be true: the bytecode you write cannot index past an array without an exception. What I glossed over is that the JVM is not made only of bytecode. It is a large native program, and its JIT compiler emits machine code at run time, some of it from hand-tuned assembly-level stubs written to squeeze performance out of specific instruction sets.

The safety guarantee covers my code and stops at the native code that runs on my behalf. Java4Shell is a clean demonstration of that boundary, because the vulnerable code isn't even something the application asked for. The application asked for `decode`. The runtime decided, based on the CPU it found at startup, to use a faster path, and the faster path had a bug.

I don't take this as an argument against managed languages. Java code still rules out a whole class of memory-corruption bugs that C and C++ code has to defend against by hand, and that is still worth a lot. What changes for me is the sentence. "Java is memory safe" becomes "Java code is memory safe, on top of a native runtime that is as safe as its least-reviewed intrinsic". It's a longer sentence and a less comforting one, but it's closer to the truth.

## The CPU became part of the answer

The part of this bug that changes day-to-day operations the most, in my view, is the hardware condition. The vulnerable stub is selected only when all three of these hold: an x86-64 CPU with the `avx512vbmi` flag, HotSpot running with `UseAVX=3` (the default on such CPUs) and `UseBASE64Intrinsics=true` (also the default). On Intel Xeon Ice Lake, Sapphire Rapids, Emerald Rapids and Granite Rapids, and on AMD Zen 4 and newer, that's what you get. On Skylake-SP and Cascade Lake (AVX-512 without VBMI), on AMD Zen 3 and older, and on any ARM64 host (Graviton, Apple Silicon, Ampere), you don't.

Think about what that means for a container platform. The same image, same digest, same JDK, can be exposed on one node pool and safe on another. In the cloud, the instance type decides. Many current-generation x86 instances on AWS, Azure and GCP run Ice Lake, Sapphire Rapids or Zen 4, so the act of moving to newer hardware, usually something we do for cost or performance, can widen the exposure without a single line of code or configuration changing.

That breaks a habit I didn't know I had: answering "are we affected?" from a developer laptop. Most of the commands people run first (`java -version`, a quick flag dump) tell you about the machine you're sitting at. For this bug you need the answer from the production host. The repo's host check is short and is the kind of thing I'd run on each node pool rather than on my own machine:

```bash
#!/usr/bin/env bash
# Quick Java4Shell (CVE-2026-114938) triage for one Linux host and one java binary.
# Usage: examples/detect/check-host.sh [/path/to/java]
set -uo pipefail
JAVA="${1:-java}"

if grep -qw avx512vbmi /proc/cpuinfo 2>/dev/null; then
  echo "CPU: avx512vbmi present"
else
  echo "CPU: no avx512vbmi (or not Linux x86-64): not exposed on this host"
fi

echo "Runtime: $("$JAVA" -version 2>&1 | head -1)"
"$JAVA" -XX:+PrintFlagsFinal -version 2>/dev/null | grep -E '\b(UseAVX|UseBASE64Intrinsics)\b'
```

Three questions, three checks: does the CPU have the instruction set, which runtime is this exactly, and are the two flags that select the stub switched on. The same three questions, asked of a fleet, are what an exposure inventory for this bug looks like. (Note that `UseBASE64Intrinsics=true` alone doesn't mean exposure. On CPUs without VBMI the intrinsic uses a different, unaffected code path.)

There's a version-number trap here too, and it's the kind of detail that tells you which tools were built for this world. The fixed releases are 17.0.21.1, 21.0.13.1, 25.0.5.1 and 27.0.1.1 (Oracle and OpenJDK numbering, and each vendor ships its own build numbers). The fix lives in the fourth component. A build reporting `21.0.13` is still vulnerable, and `21.0.13.1` is not. As the [DEV Community write-up on the fourth version number](https://dev.to/ianwieds/the-java4shell-fix-lives-in-the-fourth-version-number-3p26) points out, any regex, dashboard or scanner that truncates versions to three components will get this wrong in one direction or the other.

![Close-up of a dark blue circuit board with its traces and components](images/circuit-board.jpg)

*Photo by [Vishnu Mohanan](https://unsplash.com/@vishnumaiea) on [Unsplash](https://unsplash.com/photos/pfR18JNEMv8)*

## Scanners answered the question we asked them

I don't blame SCA tools for missing Java4Shell. They do exactly what they were built for: read declared dependencies and match them against advisories. The JDK isn't a declared dependency in a pom. It arrives through a base image, an OS package, a golden VM template or a vendor appliance, and none of those show up in `mvn dependency:tree`.

The gap is in how many of us treated "SCA is green" as a synonym for "the service is clean". That shortcut worked for Log4Shell and Spring4Shell because those bugs happened to live in the layer SCA sees. Here the coverage has to include the runtime: image scanners such as Trivy and Grype that look at the JDK inside the container, SBOMs generated with something like Syft that list the runtime alongside the Maven artifacts, and host-level tools (Qualys, Tenable Nessus) for the VMs and bare-metal installs that never went near a container.

Even then, the scanner can only report the version. It can't tell you which CPU the pod will be scheduled on tomorrow. For that you need the hardware context, for example [Node Feature Discovery](https://kubernetes-sigs.github.io/node-feature-discovery/) labelling Kubernetes nodes by CPU features. I find that a useful reframing: the vulnerability record for a service is now partly a property of its scheduling, not only of its build.

## Who owns the runtime?

This is the question I think most organizations will find awkward. Ask a typical product team who owns their JDK and you'll often get a shrug. The Dockerfile says `FROM eclipse-temurin:21.0.13-jre` because someone copied it from another service two years ago. The VM image came from an infrastructure team. The Jira and Keycloak instances are run by yet another group, and their JVM options live in product-specific configuration files.

Java4Shell makes that diffusion expensive. The fix is a patch-level JDK update, no business-logic change and no major-version migration, but it has to reach every image, every VM and every vendor product, and every container has to be rebuilt and redeployed. A floating tag such as `21-jre` only helps if it is re-pulled. If ten teams each own their own base image, you get ten timelines. If a platform team owns a small set of golden base images and dependent rebuilds trigger automatically, one update fans out to hundreds of services.

That's the reason I read this bug as an argument for platform engineering rather than as an argument against Java. The ability to patch and redeploy the whole stack quickly is itself a security control. It also means someone has to be named as the owner of the runtime layer, the same way someone owns the database or the network.

It isn't only Java teams either. Organizations that write no Java at all still run identity providers, CI servers, artifact repositories, search and messaging platforms, and those are frequently Java-based. In the first days after disclosure several distribution vendors had trackers open without fixed builds, so for some of these systems the owner's first job was containment.

Containment is where the hardware dependency, for once, works in your favour. If a workload can't be patched yet, the targeted mitigation is `-XX:-UseBASE64Intrinsics` (with a performance cost on Base64-heavy paths that you should measure), or you can keep the workload off VBMI nodes. The repo has a strategic-merge patch that does the second:

```yaml
# Strategic-merge patch: keep a workload off nodes that advertise AVX-512 VBMI (needs Node Feature Discovery).
# kubectl patch deployment my-app --patch-file examples/kubernetes/avoid-vbmi-nodes.yaml
spec:
  template:
    spec:
      affinity:
        nodeAffinity:
          requiredDuringSchedulingIgnoredDuringExecution:
            nodeSelectorTerms:
              - matchExpressions:
                  - key: feature.node.kubernetes.io/cpu-cpuid.AVX512VBMI
                    operator: DoesNotExist
```

I find this snippet a little unsettling, in a useful way. A scheduling rule is acting as a security fix. I wouldn't have expected node affinity to show up in an incident response runbook for a Java bug. It's a short-term measure, and the real fix is still the patched JDK, but it says a lot about where the boundary of "the application" sits now.

## The audit got cheap

How the bug was found matters too. According to Calif and press coverage, the researchers used OpenAI Codex to audit HotSpot intrinsics, reportedly finding the bug in about one hour and building a working proof of concept in roughly two more, for under US$200 in model usage. Those are the researchers' own figures, and I'd treat them as such rather than as a benchmark.

Even with that caveat, the direction seems clear to me. Intrinsics are native runtime code that few people have reviewed. They are hand-written, architecture-specific and performance-critical, and the number of people who can read them fluently has always been small. For years, part of their safety came from obscurity, meaning attention rather than secrecy (OpenJDK is open source): few people had the time and skill to look.

If AI-assisted auditing makes that look cheap, the pool of people looking grows on both sides. Researchers and attackers get the same tools. I'd read that as a reason to assume that low-traffic native code across our stacks (runtimes, crypto providers, compression libraries, codecs) will get much more scrutiny than it used to, and that the disclosure rate in those layers may follow. The same tools are available to the teams that maintain them, which is the more hopeful reading.

There's a process footnote too. Calif reported that details leaked before the planned coordinated disclosure. When finding and weaponizing a bug gets cheaper, the window between "someone knows" and "everyone knows" probably gets shorter, and patch pipelines have to be built for that.

## Where my argument has limits

I've argued that Java4Shell changes how we should think about runtime risk. It's worth being clear about what it doesn't show.

- **Remote code execution is contested:** Calif demonstrated RCE in lab conditions. Independent reproductions confirmed the heap overflow but described reliable RCE as hard, because it depends on heap layout, garbage collection, JIT state and the specific code path. [OX Security's analysis](https://www.ox.security/blog/java4shell-cve-2026-114938-rce-risk/) estimated that fewer than 0.12% of JVMs are at realistic risk of RCE.
- **Severity scores disagree:** Calif rates it 9.2 Critical (CVSS 4.0). Oracle's November patch update lists a top Java SE score of 8.1 (CVSS 3.1). Neither number tells you the risk for your service. Reachability and hardware do.
- **Most JVMs aren't exposed:** standard Java 8 and Java 11 are not affected (the Java 8 Enterprise Performance Pack is). ARM64 hosts are not affected. x86-64 hosts without AVX-512 VBMI are not affected. As [Eclypsium put it](https://eclypsium.com/blog/java4shell-patch-java-check-the-processor/), patch Java, but check the processor first.
- **No exploitation in the wild was reported** as of 19 November 2026.

None of that makes the bug harmless. A crash is easy to trigger, so every exposed instance should be treated as at least vulnerable to denial of service, and a crash loop on an identity provider or a CI server is a real outage. But I'd be overstating my case if I said every Java shop is one header away from remote code execution. The summary is narrower: a small, hardware-defined slice of the fleet is at realistic risk, a larger slice can be crashed, and almost nobody's standard tooling would have told them which slice they were in.

## What I would change, not just patch

Patching this one bug is a matter of days. The repo's context document has the order of work, from asset discovery through containment to verification. What I'd want to keep after the tickets are closed is smaller and more structural:

1. Record the full four-part JDK version and the CPU model for every host or node pool, and keep that inventory current.
2. Make the runtime a first-class line in every SBOM, not something implied by the base image.
3. Give the JDK and base images a named owner, and make a JDK security release trigger dependent rebuilds automatically.
4. Add an admission policy (Kyverno or OPA Gatekeeper) that can reject known-bad runtimes, so the next one is a policy update.
5. Alert on unexpected JVM crashes (`hs_err_pid*.log`, `SIGSEGV`, container exit codes 134 and 139), because repeated crashes on AVX-512 nodes may indicate probing.

None of those is specific to Java4Shell. They're the controls I'd want for the next runtime bug, whichever layer and instruction set it turns up in.

## Wrapping up

Here is where I've landed after spending time with this one:

- "My dependencies are clean" is still a necessary answer. It stopped being a sufficient one.
- Java's memory safety is real for the code we write. It stops at the native runtime underneath, and that runtime includes hand-written, CPU-specific code paths.
- Exposure is now partly a property of scheduling. The same image can be vulnerable on one node pool and safe on the next.
- Scanners have to see the runtime and the hardware context, and version tooling has to respect the fourth number.
- The runtime needs an owner. Golden images and automatic rebuilds turn an emergency into a routine update.
- The reported AI-assisted discovery suggests the quiet corners of our stacks will get more attention from now on, from both sides.
- The real-world risk is narrower than the headlines: RCE is contested, most JVMs aren't exposed, and ARM hosts are out of scope. A crash is still easy.

I'm curious how this landed in your organization. Did your scanners flag Java4Shell at all, or did you find out from the news? Do you know which CPUs your Java workloads run on today, and who on your team owns the JDK? Let me know in the comments.

---

**Examples repository:** every example in this article (the Java4Shell checker, the run scripts, the Docker and Kubernetes examples and the diagrams) is in <https://github.com/wallaceespindola/java4shell-explained-and-solved>.

Need more tech insights?
Check out my GitHub, LinkedIn, and Speaker Deck.
Happy coding!

Wallace Espindola, Solution Architect

- GitHub: <https://github.com/wallaceespindola/>
- LinkedIn: <https://www.linkedin.com/in/wallaceespindola/>
- Speaker Deck: <https://speakerdeck.com/wallacese>

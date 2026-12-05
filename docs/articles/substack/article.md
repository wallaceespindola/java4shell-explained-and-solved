---
title: "Java4Shell: check the JVM that production actually runs"
platform: Substack
newsletter: Code & Coffee
author: Wallace Espindola
description: "Java4Shell exposure depends on the four-part JDK version, the CPU the pod landed on and the JIT flags. One habit covers all three."
tags: [java, java4shell, jvm, security, kubernetes]
---

**Suggested subject line:** Java4Shell: the JDK on your laptop is not the one that matters

*Preview text: One habit and three commands to run on the production host.*

---

![Banner for the Code and Coffee issue on checking the production JVM for Java4Shell](banner.png)

# Java4Shell: check the JVM that production actually runs

**TL;DR:** Don't trust `java -version` on your laptop. Java4Shell exposure depends on the four-part JDK version, the CPU the pod landed on and the JIT flags, so check the JVM that production actually runs.

Hey folks,

Some runtime archaeology first. On 17 November 2026, [Calif disclosed Java4Shell](https://calif.io/java4shell) (CVE-2026-114938), the same day Oracle shipped its [November 2026 Critical Security Patch Update](https://www.oracle.com/security-alerts/cspunov2026.html). It's a heap overflow in the HotSpot intrinsic that decodes Base64 on CPUs with AVX-512 VBMI. Unlike Log4Shell, the bug sits in the Java runtime, not in a library. Your Maven and Gradle dependencies can be fully up to date and the service can still be exposed, and a dependency-only (SCA) scanner won't see it.

So the first question everyone asked was "are we affected?", and the first answer most of us reached for was `java -version` on our own machine. That answer is close to useless here. Whether a given service is exposed depends on three things that only exist in production: the exact JDK build inside the image, the CPU of the node the pod landed on and the JIT flags the JVM ended up with.

I put together a repo with a checker, scripts and Kubernetes examples for this. This issue is the coffee-length version: one habit, what it looks like in practice, where it doesn't pay off and what to try on Monday.

## The habit

Check the runtime in production, not the version on your laptop.

That sounds obvious. In practice, the version people quote in a ticket is usually the one in the Dockerfile, the one in the build pipeline or the one on their own machine. For an ordinary library CVE that's close enough, because the version you build with is the version you ship. Java4Shell breaks that shortcut in three places at once.

First, the four-part version. The fix lives in the fourth version number. Per the upstream and Oracle numbering, a build reporting `21.0.13` is still vulnerable, and `21.0.13.1` is not. The other fixed lines are 17.0.21.1, 25.0.5.1, 27.0.1.1 and 8u513-perf for the Java 8 Performance Pack (vendors such as Temurin, Corretto, Zulu and Red Hat number their builds differently, so check your vendor's advisory). The trap is tooling: regexes, dashboards and scanners that keep three components will happily report `21.0.13` for both. [The DEV Community write-up on the fourth version number](https://dev.to/ianwieds/the-java4shell-fix-lives-in-the-fourth-version-number-3p26) covers exactly this.

Second, the CPU the pod landed on. The vulnerable stub only runs on x86-64 CPUs with AVX-512 VBMI: Intel Xeon Ice Lake, Sapphire Rapids, Emerald Rapids and Granite Rapids, plus AMD Zen 4 and newer. Skylake-SP and Cascade Lake have AVX-512 without VBMI, and Zen 3 and older don't have it. ARM64 (Graviton, Apple Silicon, Ampere) isn't exposed at all. That's why your Apple Silicon laptop tells you nothing. In the cloud the instance type decides, so the same container image can be exposed on one node pool and safe on another. [Eclypsium's title says it well](https://eclypsium.com/blog/java4shell-patch-java-check-the-processor/): patch Java, but check the processor first.

Third, the effective JIT flags. HotSpot only picks the vulnerable path when `UseAVX=3` (the default on those CPUs) and `UseBASE64Intrinsics=true` (also the default). `UseBASE64Intrinsics=true` on its own doesn't mean exposure, because on non-VBMI CPUs the intrinsic uses a different, unaffected code path. And the flags you think you set aren't always the flags the JVM runs with. `JAVA_TOOL_OPTIONS` overrides any existing value, so a mitigation added in one place can silently replace options set somewhere else. Merge the values, don't replace them.

Here's how the three checks combine, plus the one question that sets the urgency:

![Java4Shell triage flowchart: a Java process on an x86-64 CPU without avx512vbmi is not exposed; with avx512vbmi and an unpatched JDK 17.0.6+, 21, 25, 27 or 8 Performance Pack, it is mitigated if UseAVX=3 and UseBASE64Intrinsics=true do not both hold; otherwise it is critical when untrusted Base64 is reachable before authentication and high when it is not](diagrams/triage.png)

Only the last box needs knowledge of the application. The first three are facts about the runtime, and you can only read them where the runtime lives.

## What it looks like

Three checks, all from the repo. None of them needs a scanner licence or a ticket to another team.

The first is a small shell script for one Linux host and one `java` binary. It's short enough to show in full:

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

Two details matter. It takes the path to the `java` binary as an argument, because the binary on your `PATH` is often not the one the application starts with. And it prints the final flags (`PrintFlagsFinal`), not the ones you passed, so you see what HotSpot decided after ergonomics and defaults.

The second check is for a JVM that's already running. `PrintFlagsFinal` starts a fresh JVM, which won't pick up flags from the application's own start script. For the live process, ask it directly. This is the line from the repo's context doc:

```bash
jcmd <pid> VM.flags -all | grep -E 'UseAVX|UseBASE64Intrinsics'
```

It's also how you confirm a mitigation took effect. If you rolled out `-XX:-UseBASE64Intrinsics` through `JAVA_TOOL_OPTIONS`, restart the process and check with `jcmd` that the flag is really there. Don't trust the deployment manifest alone.

The third check answers the CPU question for a whole cluster. The CPU check has to run on the node, not inside a build container. With [Node Feature Discovery](https://kubernetes-sigs.github.io/node-feature-discovery/) installed, the nodes advertise their CPU features as labels:

```bash
# Nodes advertising AVX-512 VBMI (requires Node Feature Discovery)
kubectl get nodes -l feature.node.kubernetes.io/cpu-cpuid.AVX512VBMI=true
```

If that list is empty, the rest of the triage can wait for your normal patch cadence. If it isn't, you know which node pools to look at first.

If you'd rather have one verdict than three outputs, the repo also has `Java4ShellCheck.java`, a single-file checker that reads the version, the CPU flags and the live VM options from inside the JVM it runs in. Run it with the same `java` binary and the same `JAVA_TOOL_OPTIONS` as the application. From the Makefile:

<!-- markdownlint-disable MD010 -->
```makefile
check-jvm: ## Check this machine's java for Java4Shell exposure (exit 0 safe, 1 exposed, 2 unknown)
	java $(CHECK)
```
<!-- markdownlint-enable MD010 -->

The exit code is the verdict: 0 not exposed, 1 exposed, 2 unknown (CPU flags unreadable). That makes it easy to drop into a pipeline step or a one-off `kubectl exec`. It compares all four version components, which is the point of the whole exercise.

![Laptop on a desk next to a mug of coffee](images/laptop-coffee.jpg)

*Photo by [Alex Knight](https://unsplash.com/@agk42) on [Unsplash](https://unsplash.com/photos/j4uuKnN43_M)*

## Why this is a habit and not a one-off

You could read all of the above as a Java4Shell checklist and file it away once you're patched. I'd rather keep the habit, for a plain reason: the gap between "what we build" and "what runs" didn't start with this CVE and won't end with it.

Base images drift. A floating tag only helps if it's re-pulled, and the image that's running was built from whatever the tag pointed at on build day. Node pools change instance types when someone resizes or rebuilds a cluster. JVM options pile up in Helm values, start scripts and vendor-specific options files (Jira, Keycloak and Jenkins each have their own). None of that is visible from a developer laptop or from a scan of `pom.xml`.

Java4Shell just makes the gap expensive. The [OX Security analysis](https://www.ox.security/blog/java4shell-cve-2026-114938-rce-risk/) describes it as easy to crash and hard to exploit, and estimates that fewer than 0.12% of JVMs are at realistic risk of remote code execution. Independent reproductions, such as [Datadog Security Labs' analysis](https://securitylabs.datadoghq.com/articles/java4shell-remote-code-execution-in-openjdk-cve-2026-114938/), confirmed the overflow but called reliable RCE hard. A crash, though, is easy, and Base64 decoding sits on plenty of paths that run before authentication: Basic auth headers, JWT parsing, SAML and OIDC payloads, webhook signatures. So I'd treat every exposed instance as at least DoS-vulnerable, and the only way to know which instances are exposed is to look at them.

## Where it doesn't pay off

This habit has a cost, and it isn't the right tool everywhere.

- **A single host you own end to end:** if one VM runs one JDK you installed yourself, the laptop shortcut is mostly harmless. Run the script once and move on.
- **Large fleets:** the `kubectl exec` approach doesn't scale. The context doc says the loop over pods is illustrative (it assumes `java` is on the `PATH` and single-container pods). For hundreds of services, an image scanner such as Trivy or Grype, a runtime inventory or SBOMs that include the JDK are the better tools. The habit still applies. You just automate the looking.
- **Vendor appliances and products:** for Jira, Keycloak, Jenkins and friends, the JVM options live in the product's own files, and the vendor's guidance wins. The [Jenkins blog post on Java4Shell](https://www.jenkins.io/blog/2026/11/18/mitigating-java4shell/) and [Keycloak issue #55293](https://github.com/keycloak/keycloak/issues/55293) are the places to start there.
- **ARM64-only clusters:** if every node is Graviton or Ampere, the CPU check settles it. Patch on your normal cadence.

There's also a trap in the habit itself. Checking production tells you what's running now. It doesn't tell you what the next autoscaling event will schedule, which is why the node label check matters as much as the version check. And the mitigation flag is temporary: it costs Base64 decoding performance (measure it on JWT-heavy gateways), and it should come out once the patched build is deployed.

## Try this on Monday

1. Pick one service that is internet-facing or handles identity, since those sit at the top of the priority list.
2. Run `kubectl get nodes -l feature.node.kubernetes.io/cpu-cpuid.AVX512VBMI=true` and note which node pools carry VBMI.
3. Exec into one running pod of that service and run `check-host.sh` against the exact `java` binary the application starts with.
4. Run `jcmd <pid> VM.flags -all` against the live process and compare the flags with what your manifests claim.
5. Write down the full four-part version, the CPU model and the effective flags in the ticket, instead of the version from the Dockerfile.

If step 5 shows a different version or different flags from the ones you expected, that's the habit paying for itself.

In the sources I checked, no in-the-wild exploitation had been reported as of 19 November 2026. That gives you time to build the habit before you need it. Vendor advisories remain the authoritative source for the build you actually run, and distribution patch status changes daily.

## Wrapping up

Java4Shell lives in the runtime, depends on the hardware and hides its fix in the fourth version number. Each of those on its own makes the laptop check misleading. Check the runtime where it runs: the full version, the CPU it landed on and the flags the JVM really has.

My question for you: when a runtime CVE lands, how does your team find out which JDK build is actually running in production? Hit reply or drop a comment. I read every one.

**Examples repository:** every example in this article (the Java4Shell checker, the run scripts, the Docker and Kubernetes examples and the diagrams) is in <https://github.com/wallaceespindola/java4shell-explained-and-solved>.

Need more tech insights?
Check out my GitHub, LinkedIn, and Speaker Deck.
Happy coding!

Wallace Espindola, Solution Architect

- GitHub: <https://github.com/wallaceespindola/>
- LinkedIn: <https://www.linkedin.com/in/wallaceespindola/>
- Speaker Deck: <https://speakerdeck.com/wallacese>

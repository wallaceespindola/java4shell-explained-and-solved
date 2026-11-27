---
marp: true
theme: default
paginate: true
size: 16:9
footer: 'Java4Shell, Explained and Solved'
style: |
  @import url('https://fonts.googleapis.com/css2?family=Inter:wght@400;500;600;700;800&family=JetBrains+Mono:wght@400;500&display=swap');
  :root {
    --ink: #0b1530; --text: #1e293b; --muted: #64748b; --line: #e2e8f0;
    --teal: #14b8a6; --teal-dark: #0f766e; --teal-soft: #ecfdf9; --indigo: #6366f1;
  }
  section {
    font-family: 'Inter', 'Helvetica Neue', Arial, sans-serif;
    font-size: 26px; line-height: 1.5; color: var(--text);
    padding: 64px 80px 70px;
    background:
      radial-gradient(circle at 100% 0%, rgba(20, 184, 166, 0.10), transparent 32%),
      radial-gradient(circle at 0% 100%, rgba(99, 102, 241, 0.08), transparent 30%),
      #f8fafc;
    justify-content: flex-start;
  }
  h1 {
    position: relative; font-size: 44px; font-weight: 800; letter-spacing: -0.02em;
    color: var(--ink); margin: 0 0 26px; padding-top: 22px;
  }
  h1::before {
    content: ''; position: absolute; top: 0; left: 0; width: 72px; height: 6px; border-radius: 3px;
    background: linear-gradient(90deg, var(--teal), var(--indigo));
  }
  h2 { color: var(--ink); }
  strong { color: var(--teal-dark); font-weight: 700; }
  a { color: var(--teal-dark); text-decoration: none; }
  ul { list-style: none; padding-left: 0; margin: 0 0 18px; }
  ul > li { position: relative; padding-left: 34px; margin: 10px 0; }
  ul > li::before {
    content: ''; position: absolute; left: 4px; top: 0.55em; width: 12px; height: 12px; border-radius: 3px;
    background: linear-gradient(135deg, var(--teal), var(--indigo));
  }
  ol { list-style: none; counter-reset: step; padding-left: 0; margin: 0; }
  ol > li { counter-increment: step; position: relative; padding-left: 52px; margin: 9px 0; font-size: 24px; }
  ol > li::before {
    content: counter(step); position: absolute; left: 0; top: 2px; width: 34px; height: 34px; border-radius: 50%;
    background: var(--ink); color: #fff; font-size: 17px; font-weight: 700; text-align: center; line-height: 34px;
  }
  ul + p, ol + p, table + p {
    margin-top: 18px; padding: 16px 24px; border-left: 6px solid var(--teal); border-radius: 0 14px 14px 0;
    background: var(--teal-soft); color: var(--ink); font-weight: 500;
  }
  code {
    font-family: 'JetBrains Mono', Menlo, Consolas, monospace; font-size: 0.86em; font-variant-ligatures: none;
    background: #e6f7f4; color: var(--teal-dark); padding: 2px 8px; border-radius: 6px;
  }
  pre {
    background: #0f172a; border-radius: 16px; padding: 18px 26px; margin: 0;
    box-shadow: 0 18px 40px -18px rgba(15, 23, 42, 0.55); font-size: 0.52em; line-height: 1.45;
  }
  pre code { background: none; color: #e2e8f0; padding: 0; font-size: 1em; }
  pre + p { margin-top: 10px; font-size: 18px; color: var(--muted); }
  pre + p code { background: none; color: var(--muted); padding: 0; }
  .hljs-keyword, .hljs-built_in { color: #c4b5fd; }
  .hljs-title, .hljs-title.function_ { color: #5eead4; }
  .hljs-string { color: #fcd34d; }
  .hljs-comment { color: #94a3b8; font-style: italic; }
  .hljs-type, .hljs-class { color: #7dd3fc; }
  .hljs-literal, .hljs-number { color: #fda4af; }
  .hljs-variable, .hljs-params { color: #bae6fd; }
  table {
    display: table; border-collapse: separate; border-spacing: 0; width: 100%; font-size: 19px;
    border-radius: 14px; overflow: hidden; box-shadow: 0 10px 30px -18px rgba(15, 23, 42, 0.45);
  }
  th { background: var(--ink); color: #fff; font-weight: 600; text-align: left; padding: 7px 20px; border: none; }
  td { background: #fff; padding: 5px 20px; border: none; border-bottom: 1px solid var(--line); }
  tr:nth-child(even) td { background: #f1f5f9; }
  td:first-child { font-weight: 600; color: var(--ink); }
  footer { left: 80px; bottom: 26px; font-size: 15px; color: var(--muted); letter-spacing: 0.04em; }
  section::after {
    right: 64px; bottom: 22px; font-size: 15px; font-weight: 600; color: #fff;
    background: var(--ink); border-radius: 999px; padding: 4px 14px;
  }
  section.diagram p { text-align: center; }
  section.diagram img {
    background: #fff; border-radius: 18px; padding: 18px;
    box-shadow: 0 18px 40px -20px rgba(15, 23, 42, 0.45);
  }
  section.diagram p:last-child:not(:has(img)) {
    margin-top: 22px; font-size: 24px; color: var(--ink);
  }
  section.lead {
    justify-content: center; padding: 80px 110px;
    color: #e2e8f0;
    background:
      radial-gradient(circle at 85% 15%, rgba(45, 212, 191, 0.35), transparent 40%),
      radial-gradient(circle at 5% 95%, rgba(99, 102, 241, 0.45), transparent 45%),
      linear-gradient(135deg, #0b1530 0%, #111c44 60%, #1e1b4b 100%);
  }
  section.lead h1 {
    font-size: 76px; line-height: 1.08; margin-bottom: 18px; padding-top: 30px;
    color: #ffffff;
  }
  section.lead h1::before { width: 96px; height: 8px; border-radius: 4px; }
  section.lead h2 { color: #cbd5e1; font-size: 34px; font-weight: 500; margin: 0 0 46px; }
  section.lead p { color: #cbd5e1; font-size: 23px; margin: 4px 0; }
  section.lead strong { color: #fff; }
  section.lead a { color: #5eead4; }
  section.code pre { font-size: 0.72em; }
---

<!-- _class: lead -->
<!-- _footer: '' -->
<!-- _paginate: false -->

# Java4Shell, Explained and Solved

## Finding and Fixing a Runtime Vulnerability Your Dependency Scanner Can't See

**Wallace Espindola**
Solution Architect

<wallace.espindola@gmail.com>
linkedin.com/in/wallaceespindola | github.com/wallaceespindola

<!--
Hi, I'm Wallace. This talk is about Java4Shell, CVE-2026-114938, disclosed on 17 November 2026.
It's a defensive talk: what the bug is, how to tell whether a given JVM is exposed, and how to fix it across a fleet. No exploit details.
Everything I show, including a checker you can run, is in a public repo. Link at the end.
-->

---

# What happened

- **17 November 2026:** Calif discloses Java4Shell, CVE-2026-114938
- Same day: Oracle's November **Critical Security Patch Update** and the OpenJDK advisory
- A **heap overflow** in HotSpot's AVX-512 VBMI Base64 decode intrinsic
- Calif scores it **9.2 (CVSS 4.0)**; Oracle's top Java SE score that month is **8.1 (CVSS 3.1)**
- No exploitation in the wild reported as of 19 November

The bug is in the Java runtime, not in a library.

<!--
Calif disclosed it on 17 November, the same day Oracle shipped its quarterly patch update and OpenJDK published its advisory. Calif said details had leaked before the planned date.
The severity numbers differ: Calif's 9.2 is CVSS 4.0, Oracle's November update tops out at 8.1 on CVSS 3.1. I show both because you will see both quoted.
-->

---

<!-- _class: diagram -->

# How the bug works

![w:1100](diagrams/attack-flow-lr.png)

On capable CPUs, HotSpot swaps `Base64.Decoder` for a native stub that can write past its buffer.

<!--
On x86-64 CPUs with AVX-512 VBMI, the JIT replaces the pure-Java decode loop with a hand-written vectorized stub, an intrinsic.
For specially malformed input, that stub writes about 62 to 64 bytes past the output buffer before validation rejects the string.
Java's memory safety covers bytecode. It doesn't cover JIT-generated native code.
-->

---

# Why it's reachable

- Base64 sits on **pre-authentication** paths: HTTP Basic, JWT, SAML/OIDC, uploads, cookies
- A login page in front is **no protection** if decoding happens before the credential check
- Reported pre-auth: **Keycloak, Jira, Confluence, Jenkins, Artifactory, PingFederate**
- Post-auth: Kafka, Elasticsearch, Solr, Gerrit

Exposure always also depends on the JDK build and the CPU underneath.

<!--
The reason this got a "shell" name is reachability. Base64 decoding happens very early in many request paths.
The product list comes from public reporting and vendor posts; check each vendor's own guidance.
-->

---

# Crash is easy, RCE is contested

- Calif demonstrated **remote code execution** in lab conditions
- Independent reproductions confirmed the **overflow**, called reliable RCE **hard**
- OX Security estimated **fewer than 0.12%** of JVMs at realistic RCE risk
- A **JVM crash** is easy to trigger: treat every exposed instance as DoS-vulnerable

<!--
I want to be careful here. The RCE claim is real in the lab but contested in practice, because it depends on heap layout, GC and JIT state.
The crash is not contested. Denial of service is the impact to plan for.
-->

---

# Four conditions, all required

1. x86-64 CPU with **AVX-512 VBMI**
2. Affected JDK: **17.0.6+, 21, 25, 27** before the fix, or Java 8 Performance Pack
3. **UseAVX=3** (default on those CPUs)
4. **UseBASE64Intrinsics=true** (default)

ARM64, standard Java 8 and 11, and CPUs without VBMI are not affected.

<!--
This is the slide to remember. Drop any one condition and the JVM is not exposed.
Intel Ice Lake, Sapphire Rapids, Emerald Rapids, Granite Rapids and AMD Zen 4 or newer have VBMI. Skylake and Cascade Lake have AVX-512 but no VBMI.
-->

---

# The fix is in the fourth number

| Java line | First fixed (Oracle/OpenJDK) |
|---|---|
| 8 Performance Pack | 8u513-perf |
| 17 | 17.0.21.1 |
| 21 | 21.0.13.1 |
| 25 | 25.0.5.1 |
| 27 | 27.0.1.1 |

`21.0.13` is vulnerable, `21.0.13.1` is not. Vendors number their builds differently.

<!--
Watch out for dashboards, regexes and scanners that keep only three version components.
Temurin, Corretto, Zulu, Red Hat and Microsoft all inherit the bug and ship their own build numbers. Check each vendor's advisory.
-->

---

<!-- _class: diagram -->

# Below the pom

![w:1100](diagrams/stack-layers.png)

Log4Shell and Spring4Shell were in the pom. Java4Shell isn't, so SCA scanners won't see it.

<!--
2021 was a library, 2022 a framework, 2026 the runtime itself, and it depends on the CPU.
If your scanning stops at Maven and Gradle, you need image and host scanning that includes the JDK.
-->

---

<!-- _class: diagram -->

# Triage in four questions

![w:1100](diagrams/triage-lr.png)

Ask them on the production host, with the production `java` binary.

<!--
In the cloud, the instance type decides the first question. The same image can be exposed on one node pool and safe on another.
-->

---

<!-- _class: code -->

# Check a host

```bash
grep -qw avx512vbmi /proc/cpuinfo && echo "CPU: avx512vbmi present"
java -version
java -XX:+PrintFlagsFinal -version | grep -E 'UseAVX|UseBASE64Intrinsics'
jcmd <pid> VM.flags -all | grep -E 'UseAVX|UseBASE64Intrinsics'
```

Trimmed from `examples/detect/check-host.sh` and the context doc in the repo.

<!--
Three things per JVM: the CPU flag, the full four-part version, and the effective JIT flags of the exact binary the app uses. jcmd gives you the flags of a process that's already running.
-->

---

<!-- _class: code -->

# Check from inside the JVM

```bash
java examples/detect/Java4ShellCheck.java              # exit 0 safe, 1 exposed, 2 unknown
java examples/detect/Java4ShellCheck.java --self-test  # built-in checks
make run && curl -s localhost:8080/check && make kill  # as an HTTP service
```

One dependency-free Java file: `HotSpotDiagnosticMXBean` for flags, `Runtime.Version` for the build.

<!--
The checker reads the VM flags through HotSpotDiagnosticMXBean, compares Runtime.version including the patch component, and reads /proc/cpuinfo on Linux.
The exit code lets you gate a pipeline. The --serve mode exposes /health and /check with a JSON report and a timestamp. Run scripts exist for sh, PowerShell and cmd.
-->

---

# Patch, then rebuild

```dockerfile
# Patched: pin the fixed release by digest once you have verified it reports 21.0.13.1 or the vendor equivalent.
FROM eclipse-temurin:21-jre@sha256:<verified-digest-of-patched-image>
WORKDIR /app
COPY target/application.jar app.jar
ENTRYPOINT ["java", "-jar", "app.jar"]
```

`docker build --pull --no-cache`, then check `java -version` inside the image.

<!--
The fix is a patch-level JDK update, no code change. The work is in rebuilding every image that carries a vulnerable JRE.
A floating tag only helps if you re-pull it. Pin the digest once verified.
-->

---

# Mitigate until patched

- **`-XX:-UseBASE64Intrinsics`:** targeted, disables the Base64 intrinsics only
- **`-XX:UseAVX=2`:** broad, disables all AVX-512 paths, bigger cost
- Not **`DisableIntrinsic=_base64_decodeBlock`** alone
- `JAVA_TOOL_OPTIONS` **replaces** existing values: merge them
- Or schedule exposed workloads on **ARM64 / non-VBMI** nodes

Measure the slowdown on JWT-heavy services, and remove the flag after patching.

<!--
The repo has Dockerfile.mitigated, a Kubernetes patch that sets the flag, and a node-affinity patch that keeps workloads off VBMI nodes.
-->

---

<!-- _class: diagram -->

# Fleet remediation in six steps

![w:1150](diagrams/remediation-flow.png)

Inventory the JDK version **and** the CPU. Verify running versions, not image tags.

<!--
Asset discovery, exposure classification, containment, central remediation through golden base images, test and roll out, then verify and investigate.
Patching doesn't evict an attacker who's already in, so look at crash history and anomalies from before the patch.
-->

---

# What to change for next time

- Treat the **runtime as a platform product** with one owner
- **Golden base images**: one update rebuilds every service
- **SBOMs that include the JDK**, not only Maven artifacts
- **Admission policies** that reject known-bad runtimes
- **Hardware-aware inventory**: instance type is now a security attribute

Being able to patch and redeploy the whole stack fast is itself a security control.

<!--
Java4Shell is an argument for platform engineering, not for leaving Java. Memory-safe application code still runs on native runtime code.
-->

---

<!-- _class: lead -->
<!-- _footer: '' -->
<!-- _paginate: false -->

# Thank You

## Checker, examples, diagrams, articles and slides

[github.com/wallaceespindola/java4shell-explained-and-solved](https://github.com/wallaceespindola/java4shell-explained-and-solved)

**Wallace Espindola**, Solution Architect
linkedin.com/in/wallaceespindola | speakerdeck.com/wallacese

<!--
Thanks. The repo has the checker, the Docker and Kubernetes examples, the full context document with sources, and this deck. Questions?
-->

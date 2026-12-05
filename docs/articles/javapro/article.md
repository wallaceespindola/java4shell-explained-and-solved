# Inside Java4Shell: proving from Java code that a JVM is not exposed

![Banner for the JavaPro article on reading HotSpot flags from Java to check a JVM for Java4Shell](banner.png)

Wallace Espindola, Solution Architect ([GitHub](https://github.com/wallaceespindola/), [LinkedIn](https://www.linkedin.com/in/wallaceespindola/))

**TL;DR:** You can prove from inside the JVM whether it is exposed to Java4Shell: read the full runtime version, the architecture, the `UseAVX` and `UseBASE64Intrinsics` flags and the CPU flags, then map them to a verdict. The dependency-free, single-file checker in the companion repo does exactly that.

## Abstract

Java4Shell (CVE-2026-114938) is a heap buffer overflow in a HotSpot JIT intrinsic: the AVX-512 VBMI stub that replaces `java.util.Base64.Decoder.decodeBlock` on capable x86-64 CPUs. Exposure depends on the JDK build, the CPU and two HotSpot flags, none of which shows up in a dependency tree, and the fix lives in a fourth version number that many tools drop. This walkthrough is for the senior Java developers who will read the diff. It explains how an intrinsic replaces a pure-Java method at JIT time and why memory safety stops there, then walks through a single-file checker, from VM flags and version comparison to CI exit codes, and closes with the flag mitigation and the checker's limits.

## The situation

Most Java security fixes live in a library: bump a version, rebuild, redeploy. Java4Shell doesn't work that way. [Calif](https://calif.io/java4shell) disclosed it on 17 November 2026, the day Oracle shipped its [November 2026 Critical Security Patch Update](https://www.oracle.com/security-alerts/cspunov2026.html). The flaw is in the runtime, so fully updated dependencies don't help, and dependency-only (SCA) scanners won't see it.

Calif scores it 9.2 Critical (CVSS 4.0), and Oracle's November update lists a top Java SE score of 8.1 (CVSS 3.1). Crashing the JVM is easy. Reliable remote code execution (RCE) is contested: [OX Security](https://www.ox.security/blog/java4shell-cve-2026-114938-rce-risk/) estimated that fewer than 0.12% of JVMs are at realistic risk of RCE. No in-the-wild exploitation was reported as of 19 November 2026.

So the first question is plain: is this JVM, on this host, running the vulnerable code path? This article answers it from inside the JVM, with code from the companion repository, [java4shell-explained-and-solved](https://github.com/wallaceespindola/java4shell-explained-and-solved).

## What an intrinsic is, and why memory safety stops there

`java.util.Base64.Decoder.decode` delegates the hot inner loop to a private method called `decodeBlock`. Here it is from the JDK 25 sources (`java.base/java/util/Base64.java` in the JDK's `src.zip`), trimmed to the loop:

```java
        @IntrinsicCandidate
        private int decodeBlock(byte[] src, int sp, int sl, byte[] dst, int dp, boolean isURL, boolean isMIME) {
            // ...
            while (sp < sl0) {
                // ... b1..b4 looked up from src
                if ((b1 | b2 | b3 | b4) < 0) {    // non base64 byte
                    return new_dp - dp;
                }
                int bits0 = b1 << 18 | b2 << 12 | b3 << 6 | b4;
                dst[new_dp++] = (byte)(bits0 >> 16);
                dst[new_dp++] = (byte)(bits0 >>  8);
                dst[new_dp++] = (byte)(bits0);
            }
            return new_dp - dp;
        }
```

As bytecode, this is safe Java: every `dst[new_dp++]` store is bounds-checked, and an index past the end throws `ArrayIndexOutOfBoundsException` instead of writing into the next heap object. The annotation changes that. `@IntrinsicCandidate` tells HotSpot the JIT compiler may replace the body with a hand-written, CPU-specific stub. The Javadoc above the method states the stub's contract, and one sentence matters here: "Given the parameters, no length check is possible on dst, so dst is assumed to be large enough to store the decoded bytes."

Java's memory safety covers bytecode. A JIT-generated native stub sits outside it, so if the stub miscalculates, nothing catches it. Per the published analyses, on AVX-512 VBMI CPUs the stub writes past the end of the output buffer for specially malformed input, before Java's validation rejects the string, by roughly 62 to 64 bytes.

Once the caller gets hot, the C2 compiler sees the intrinsic candidate and, with `UseBASE64Intrinsics` on, binds the call to the stub matching the CPU:

![Sequence diagram: decodeBlock runs as bounds-checked bytecode until JIT compilation binds it to a CPU-specific stub; only x86-64 with UseAVX=3 and avx512vbmi gets the vulnerable stub](diagrams/intrinsic-selection.png)

You can watch the substitution yourself. [`IntrinsicWatch.java`](https://github.com/wallaceespindola/java4shell-explained-and-solved/blob/main/examples/detect/IntrinsicWatch.java) decodes a valid 3,000-character payload 200,000 times. Run it with the diagnostic flag that prints intrinsic decisions, first with defaults, then with the intrinsic off:

```bash
java -XX:+UnlockDiagnosticVMOptions -XX:+PrintIntrinsics examples/detect/IntrinsicWatch.java | grep decodeBlock
java -XX:-UseBASE64Intrinsics -XX:+UnlockDiagnosticVMOptions -XX:+PrintIntrinsics \
     examples/detect/IntrinsicWatch.java | grep decodeBlock
```

On my JDK 25 machine (Apple Silicon, so ARM64) the first run reports the intrinsic and the second reports an ordinary inline:

```text
@ 63   java.util.Base64$Decoder::decodeBlock (186 bytes)   (intrinsic)
@ 63   java.util.Base64$Decoder::decodeBlock (186 bytes)   inline (hot)
```

So `UseBASE64Intrinsics=true` alone doesn't mean exposure: ARM64 has its own, unaffected stub. The vulnerable one needs x86-64 with the `avx512vbmi` CPU flag, `UseAVX=3` (the default there) and `UseBASE64Intrinsics=true` (the default). Intel Ice Lake, Sapphire Rapids, Emerald Rapids and Granite Rapids qualify, as do AMD Zen 4 and newer. Skylake-SP and Cascade Lake lack VBMI. With the flag negated, the Java body is compiled like any hot method and keeps its safety checks.

## The four-part version number

The fix ships as a patch-level release with a fourth component: 17.0.21.1 (Java 17 is affected from 17.0.6), 21.0.13.1, 25.0.5.1 and 27.0.1.1, plus 8u513-perf for the Java 8 Performance Pack. Standard Java 8 and 11 aren't affected. A build reporting `21.0.13` is vulnerable and `21.0.13.1` is not, so any regex, dashboard or scanner that keeps three components sees one version. `Runtime.Version` handles this if you ask for the right field: `update()` returns the third component and `patch()` the fourth, which is 0 when absent. On JDK 25, `Runtime.Version.parse("21.0.13").patch()` returns 0 and `parse("21.0.13.1+1-LTS").patch()` returns 1. `Runtime.Version.compareTo` also weighs pre-release and build data (`21.0.13.1+7` sorts above `21.0.13.1`, `21.0.13.1-ea` below), so for "below the fix?" the checker compares the four numbers itself. These are upstream and Oracle numbers. Temurin, Corretto, Zulu, Red Hat and other distributions ship their own build numbers and timelines, so the vendor's advisory is the authority for your build.

## The checker, top to bottom

`examples/detect/Java4ShellCheck.java` is one file with no dependencies outside the JDK. Run it with the application's `java` binary and `JAVA_TOOL_OPTIONS`, because it reports the JVM it runs in. Here is how its parts fit together:

![Activity diagram of Java4ShellCheck: report() collects version, architecture, VM flags and CPU flags; verdict() maps them to NOT_EXPOSED (exit 0), EXPOSED (exit 1) or UNKNOWN (exit 2)](diagrams/checker-verdict.png)

### Entry point and modes

The class starts with the verdict enum and a `main` that dispatches on the first argument (imports and the class Javadoc trimmed):

```java
public class Java4ShellCheck {

    enum Verdict { NOT_EXPOSED, EXPOSED, UNKNOWN }

    public static void main(String[] args) throws Exception {
        if (args.length > 0 && args[0].equals("--self-test")) {
            selfTest();
            return;
        }
        if (args.length > 0 && args[0].equals("--serve")) {
            serve(args.length > 1 ? Integer.parseInt(args[1]) : 8080);
            return;
        }
        Map<String, String> report = report();
        report.forEach((k, val) -> System.out.printf("%-20s %s%n", k, val));
        System.exit(Verdict.valueOf(report.get("verdict")).ordinal());
    }
```

The exit code is the enum's ordinal: 0 `NOT_EXPOSED`, 1 `EXPOSED`, 2 `UNKNOWN`. It's the line I'd flag in review: reorder the constants and the CI contract changes silently, untested. An explicit field on the enum would be safer.

### Collecting the facts

`report()` gathers every input once into an ordered map that the CLI and the HTTP mode both reuse (trimmed):

```java
    static Map<String, String> report() {
        Runtime.Version v = Runtime.version();
        String arch = System.getProperty("os.arch");
        Optional<Boolean> vbmi = cpuHasAvx512Vbmi();
        int useAvx = Integer.parseInt(vmOption("UseAVX").orElse("0"));
        boolean b64 = Boolean.parseBoolean(vmOption("UseBASE64Intrinsics").orElse("false"));
        boolean affected = isAffected(v);

        Map<String, String> r = new LinkedHashMap<>();
        r.put("javaVersion", v.toString());
        // ... javaVendor, osArch, avx512vbmi, useAvx, useBase64Intrinsics, affectedBuild
        r.put("verdict", verdict(arch, vbmi, affected, useAvx, b64).name());
        return r;
    }
```

`LinkedHashMap` keeps the output order stable. Missing flags fall back to 0 and `false`, both pointing to "not exposed", which is safe only because those flags always exist on a JVM where the vulnerable stub exists.

### Reading HotSpot flags from Java

The flags come from the platform MXBean that HotSpot exposes:

```java
    static Optional<String> vmOption(String name) {
        try {
            var bean = ManagementFactory.getPlatformMXBean(HotSpotDiagnosticMXBean.class);
            return Optional.of(bean.getVMOption(name).getValue());
        } catch (IllegalArgumentException e) {
            return Optional.empty(); // flag does not exist on this platform (for example UseAVX on arm64)
        }
    }
```

`getVMOption` returns the effective value after defaults, ergonomics, the command line and `JAVA_TOOL_OPTIONS`, the same answer as `java -XX:+PrintFlagsFinal`, read from inside the process. `UseAVX` is x86-only, so on ARM64 the call throws `IllegalArgumentException` and the method returns empty. A quick probe on JDK 25 shows both cases and each value's origin:

```text
VM option: UseBASE64Intrinsics value: true  origin: DEFAULT (read-only)
UseAVX: VM option "UseAVX" does not exist
VM option: UseBASE64Intrinsics value: false  origin: VM_CREATION (read-only)
```

The third line is the probe run with `-XX:-UseBASE64Intrinsics`. To prove in an audit where a mitigation came from, log `getOrigin()`.

### Comparing versions on four components

`isAffected` encodes those versions, with the first fixed version per feature release:

```java
    /** Upstream numbering: 17.0.6 up to 17.0.21.1, and 21, 25, 27 before their .1 fix releases. */
    static boolean isAffected(Runtime.Version v) {
        int[] fixed = switch (v.feature()) {
            case 17 -> new int[] {17, 0, 21, 1};
            case 21 -> new int[] {21, 0, 13, 1};
            case 25 -> new int[] {25, 0, 5, 1};
            case 27 -> new int[] {27, 0, 1, 1};
            default -> null;
        };
        if (fixed == null) {
            // ponytail: 11 and older are unaffected; non-LTS 18-24 and 26 are EOL, treat as affected
            return v.feature() > 17;
        }
        int[] current = {v.feature(), v.interim(), v.update(), v.patch()};
        boolean belowFix = compare(current, fixed) < 0;
        boolean fromFirstAffected = v.feature() != 17 || compare(current, new int[] {17, 0, 6, 0}) >= 0;
        return belowFix && fromFirstAffected;
    }

    static int compare(int[] a, int[] b) {
        for (int i = 0; i < a.length; i++) {
            if (a[i] != b[i]) {
                return Integer.compare(a[i], b[i]);
            }
        }
        return 0;
    }
```

The version becomes four ints compared lexicographically, ignoring pre-release and build metadata on purpose (side effect: `21.0.13.1-ea` counts as fixed). Java 17 also needs a lower bound, since builds before 17.0.6 predate the bug. Other releases: 11 and older are unaffected, and end-of-life non-LTS releases count as affected. The Java 8 Performance Pack can't be covered: the file uses switch expressions, so it needs JDK 14 or newer.

### Reading the CPU flags

The CPU check reads the kernel's view of the processor:

```java
    static Optional<Boolean> cpuHasAvx512Vbmi() {
        Path cpuinfo = Path.of("/proc/cpuinfo");
        if (!Files.isReadable(cpuinfo)) {
            return Optional.empty();
        }
        try (var lines = Files.lines(cpuinfo)) {
            return Optional.of(lines.filter(l -> l.startsWith("flags"))
                    .anyMatch(l -> l.matches(".*\\bavx512vbmi\\b.*")));
        } catch (Exception e) {
            return Optional.empty();
        }
    }
```

`Optional<Boolean>` carries three states: present, absent and "couldn't tell". `/proc/cpuinfo` exists only on Linux, so elsewhere the verdict can be `UNKNOWN` rather than a false "safe". The `\b` boundaries stop `avx512vbmi2` alone from matching. In a Linux container the file shows the host's CPU, which is right: one image can be exposed on one node pool and safe on another.

### The verdict

All of that feeds one small, pure function:

```java
    static Verdict verdict(String arch, Optional<Boolean> vbmi, boolean affected, int useAvx, boolean b64) {
        boolean x86 = arch.equals("amd64") || arch.equals("x86_64");
        if (!x86 || !affected || useAvx < 3 || !b64) {
            return Verdict.NOT_EXPOSED;
        }
        return vbmi.map(has -> has ? Verdict.EXPOSED : Verdict.NOT_EXPOSED).orElse(Verdict.UNKNOWN);
    }
```

The software conditions come first because they are always readable. If any rules the stub out (not x86-64, a fixed or unaffected build, `UseAVX` below 3, the intrinsic disabled), the answer is `NOT_EXPOSED`. Only then does the CPU decide, and an unreadable CPU gives `UNKNOWN`.

### The self-test

There's no test framework in the repository, so the class tests itself (trimmed):

```java
    static void selfTest() {
        check(!isAffected(Runtime.Version.parse("17.0.5")), "17.0.5 predates the bug");
        check(isAffected(Runtime.Version.parse("17.0.6")), "17.0.6 affected");
        check(!isAffected(Runtime.Version.parse("17.0.21.1")), "17.0.21.1 fixed");
        // ... same boundary pairs for 21.0.13 / 21.0.13.1
        check(isAffected(Runtime.Version.parse("25.0.5")), "25.0.5 affected");
        check(!isAffected(Runtime.Version.parse("25.0.6")), "25.0.6 fixed");
        check(!isAffected(Runtime.Version.parse("11.0.30")), "11 unaffected");
        var yes = Optional.of(true);
        check(verdict("amd64", yes, true, 3, true) == Verdict.EXPOSED, "all conditions met");
        check(verdict("aarch64", yes, true, 3, true) == Verdict.NOT_EXPOSED, "arm64 safe");
        check(verdict("amd64", yes, true, 3, false) == Verdict.NOT_EXPOSED, "intrinsic disabled");
        check(verdict("amd64", yes, true, 2, true) == Verdict.NOT_EXPOSED, "UseAVX=2");
        check(verdict("amd64", Optional.empty(), true, 3, true) == Verdict.UNKNOWN, "no cpuinfo");
        System.out.println("self-test passed");
    }
```

The version cases sit on the boundaries, and the verdict cases switch off one condition at a time. The `check` helper throws `AssertionError` rather than using `assert`, which is disabled unless the JVM runs with `-ea`. An uncaught error ends the JVM with a non-zero exit, which the Docker build relies on.

### Running it

Output of `java examples/detect/Java4ShellCheck.java`, then `--self-test`, on my machine:

```text
javaVersion          25.0.5+9-LTS
javaVendor           Amazon.com Inc.
osArch               aarch64
avx512vbmi           unknown
useAvx               0
useBase64Intrinsics  true
affectedBuild        true
verdict              NOT_EXPOSED
self-test passed
```

Both exit with 0, and the result shows why the verdict is a combination rather than a version check. By upstream numbering this build is below 25.0.5.1, so `affectedBuild` is `true` (Corretto may number its fix differently). The intrinsic is on and the CPU flags are unknown, since macOS has no `/proc/cpuinfo`. The verdict is still `NOT_EXPOSED`, because the architecture rules the stub out first.

![Monitor showing Java source code in an editor](images/java-code-monitor.jpg)

*Photo by [Ilya Pavlov](https://unsplash.com/@ilyapavlov) on [Unsplash](https://unsplash.com/photos/OqtafYT5kTw)*

## Serving the result over HTTP

To ask a running container, `--serve` starts the JDK's built-in HTTP server (the startup log line trimmed):

```java
    static void serve(int port) throws IOException {
        HttpServer server = HttpServer.create(new InetSocketAddress(port), 0);
        server.createContext("/health", ex -> reply(ex, Map.of("status", "UP")));
        server.createContext("/check", ex -> reply(ex, report()));
        server.start();
    }

    static void reply(HttpExchange ex, Map<String, String> body) throws IOException {
        Map<String, String> payload = new LinkedHashMap<>(body);
        payload.put("timestamp", Instant.now().toString());
        String json = payload.entrySet().stream()
                .map(e -> "\"" + e.getKey() + "\":\"" + e.getValue().replace("\"", "\\\"") + "\"")
                .collect(Collectors.joining(",", "{", "}"));
        byte[] bytes = json.getBytes(StandardCharsets.UTF_8);
        ex.getResponseHeaders().set("Content-Type", "application/json");
        ex.sendResponseHeaders(200, bytes.length);
        try (var out = ex.getResponseBody()) {
            out.write(bytes);
        }
    }
```

`com.sun.net.httpserver` lives in the `jdk.httpserver` module, so there's no framework or extra jar. `/check` calls `report()` per request, and every response carries a `timestamp`, so you know how old a collected result is. For the reviewer: the JSON is hand-built and escapes only double quotes, enough for these values but no general serializer. The server binds to all interfaces and answers any HTTP method with 200. Version and CPU data helps attackers too, so keep the port internal.

## Wiring it into builds and scripts

### The Dockerfile build stage

The repository's `Dockerfile` compiles the checker and runs the self-test as part of the build:

```dockerfile
# Java4Shell check service: GET /health, GET /check. Runs the check against the JRE inside this image.
FROM eclipse-temurin:25-jdk AS build
WORKDIR /src
COPY examples/detect/Java4ShellCheck.java .
RUN javac -d /out Java4ShellCheck.java && java -cp /out Java4ShellCheck --self-test

FROM eclipse-temurin:25-jre
WORKDIR /app
COPY --from=build /out/ .
USER 10001
EXPOSE 8080
ENTRYPOINT ["java", "-cp", "/app", "Java4ShellCheck", "--serve", "8080"]
```

A failing self-test makes `RUN` exit non-zero, so no image is built. The runtime stage ships only the classes on a JRE, as a non-root UID. It reports the JRE in this image, not your application's. For that, run the file with your image's `java`. There is no `HEALTHCHECK`, so the image doesn't depend on `curl` or `wget` being present. Probe `/health` from the orchestrator instead. `docker-compose.yml` builds the same image.

### Run and kill scripts

For local use, `scripts/run.sh` starts the service in the background and records its PID (trimmed, the setup lines omitted):

```bash
if [[ -f "$PID_FILE" ]] && kill -0 "$(cat "$PID_FILE")" 2>/dev/null; then
  echo "Already running (PID $(cat "$PID_FILE")). Stop it with scripts/kill.sh"
  exit 0
fi
nohup java examples/detect/Java4ShellCheck.java --serve "$PORT" > .run/check.log 2>&1 &
echo $! > "$PID_FILE"
```

`kill -0` tests whether the recorded process is alive without signalling it, so the script is idempotent. `scripts/kill.sh` stops that PID if it's alive and removes the file either way. The folder also has `.bat` and `.ps1` versions for Windows.

### Makefile targets and CI gating

`make run` and `make kill` call the two scripts. The checker targets, trimmed:

<!-- markdownlint-disable MD010 -->
```makefile
check-jvm: ## Check this machine's java for Java4Shell exposure (exit 0 safe, 1 exposed, 2 unknown)
	java $(CHECK)

self-test: ## Run the checker's built-in tests
	java $(CHECK) --self-test

status: ## Query the running check service
	@curl -s localhost:$(PORT)/check; echo
```
<!-- markdownlint-enable MD010 -->

`make check-jvm` fails on `EXPOSED` and on `UNKNOWN`, since both are non-zero. Whether `UNKNOWN` should block is a policy choice. I'd let it block on Linux runners, where it means `/proc/cpuinfo` was unreadable. Remember that a CI runner's CPU says nothing about the production node, so gate the image's JDK version in CI and run the full check on the production host or as a pod on each node pool.

## The flag mitigation and its cost

Until the patched build is out, the targeted workaround is to disable the Base64 intrinsics:

```bash
java -XX:-UseBASE64Intrinsics -jar application.jar   # targeted: disables Base64 intrinsics only
java -XX:UseAVX=2 -jar application.jar               # broad: disables all AVX-512 code paths
```

Prefer the first. `-XX:UseAVX=2` switches off every AVX-512 path and costs more. Analyses warned that `-XX:DisableIntrinsic=_base64_decodeBlock` alone doesn't reliably cover the vulnerable path. In containers, set `JAVA_TOOL_OPTIONS="-XX:-UseBASE64Intrinsics"`, merged with any existing value. Jira, Keycloak and Jenkins have their own JVM options files, so follow the vendor guidance there.

The cost is slower Base64 decoding, felt most by JWT-heavy gateways and upload services. I have no benchmark numbers for an AVX-512 VBMI host and won't invent any, so compare your latency and CPU metrics (Prometheus and Grafana, for example) before and after. The checker confirms the flag took effect: `useBase64Intrinsics` turns `false` and the verdict becomes `NOT_EXPOSED`. Remove the flag once the patched build is deployed.

## Where the checker stops

The checker has clear limits:

- **One JVM only:** another `java` binary, other `JAVA_TOOL_OPTIONS` or a product with its own launcher can give a different answer.
- **Linux CPU detection only:** elsewhere on x86-64 the verdict is `UNKNOWN` unless a software condition rules the stub out.
- **Upstream numbering:** vendor builds may number differently, and the vendor advisory wins.
- **Not an exploit test:** it sends no input and can't tell whether Base64 decoding sits on a pre-authentication path (HTTP Basic headers, JWT, SAML or OIDC payloads, uploads). That's for your own code review.
- **No Java 8 Performance Pack:** it needs JDK 14 or newer.

For a fleet, pair it with image scanners (Trivy, Grype), runtime-aware SBOMs and [Node Feature Discovery](https://kubernetes-sigs.github.io/node-feature-discovery/) labels for VBMI nodes.

## Summary

Java4Shell shows that "memory-safe Java" describes bytecode, not the machine code HotSpot substitutes for it. Exposure needs four conditions, and the JDK lets you check all of them from inside the process: `Runtime.Version` with `patch()`, `HotSpotDiagnosticMXBean` for the effective flags and, on Linux, `/proc/cpuinfo`. The real fix is a patched vendor JDK and rebuilt images. The flag buys time, at a cost you should measure.

How are you verifying the fourth version component across your fleet? I'd like to hear which tools got it right and which truncated it.

## References

- [Calif: Java4Shell, Write once, RCE everywhere (original disclosure)](https://calif.io/java4shell)
- [Oracle: Critical Security Patch Update, November 2026](https://www.oracle.com/security-alerts/cspunov2026.html)
- [OpenJDK Vulnerability Group advisories](https://openjdk.org/groups/vulnerability/advisories/)
- [Datadog Security Labs: Java4Shell, RCE in OpenJDK](https://securitylabs.datadoghq.com/articles/java4shell-remote-code-execution-in-openjdk-cve-2026-114938/)
- [OX Security: Easy to crash, hard to exploit](https://www.ox.security/blog/java4shell-cve-2026-114938-rce-risk/)
- [Eclypsium: Patch Java, but check the processor first](https://eclypsium.com/blog/java4shell-patch-java-check-the-processor/)
- [Kubernetes Node Feature Discovery](https://kubernetes-sigs.github.io/node-feature-discovery/)

## About the author

Wallace Espindola is a Solution Architect working on Java and Spring Boot, Python and FastAPI, and cloud-native microservices on Kubernetes and OpenShift. He writes about software architecture and practical security, and publishes the code behind his articles on GitHub.

**Examples repository:** every example in this article (the Java4Shell checker, the run scripts, the Docker and Kubernetes examples and the diagrams) is in <https://github.com/wallaceespindola/java4shell-explained-and-solved>.

Need more tech insights?
Check out my GitHub, LinkedIn, and Speaker Deck.
Happy coding!

Wallace Espindola, Solution Architect

- GitHub: <https://github.com/wallaceespindola/>
- LinkedIn: <https://www.linkedin.com/in/wallaceespindola/>
- Speaker Deck: <https://speakerdeck.com/wallacese>

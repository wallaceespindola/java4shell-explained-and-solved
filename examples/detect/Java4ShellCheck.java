import com.sun.management.HotSpotDiagnosticMXBean;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;

import java.io.IOException;
import java.lang.management.ManagementFactory;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Optional;
import java.util.stream.Collectors;

/**
 * Java4Shell (CVE-2026-114938) exposure check for the JVM it runs in.
 *
 * <p>Exposed only when all four hold: x86-64 CPU with AVX-512 VBMI, an affected JDK build,
 * UseAVX >= 3 and UseBASE64Intrinsics enabled. Run it with the same java binary and the same
 * JAVA_TOOL_OPTIONS as the application:
 *
 * <pre>java Java4ShellCheck.java                 # print report, exit with the verdict
 * java Java4ShellCheck.java --serve 8080    # HTTP: GET /health, GET /check (JSON)
 * java Java4ShellCheck.java --self-test     # run the built-in checks</pre>
 *
 * <p>Exit codes: 0 not exposed, 1 exposed, 2 unknown (CPU flags unreadable). Fixed versions use
 * Oracle/OpenJDK numbering; vendor builds (Temurin, Corretto, Zulu, Red Hat) may number differently.
 *
 * @author Wallace Espindola, Solution Architect
 */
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

    static Map<String, String> report() {
        Runtime.Version v = Runtime.version();
        String arch = System.getProperty("os.arch");
        Optional<Boolean> vbmi = cpuHasAvx512Vbmi();
        int useAvx = Integer.parseInt(vmOption("UseAVX").orElse("0"));
        boolean b64 = Boolean.parseBoolean(vmOption("UseBASE64Intrinsics").orElse("false"));
        boolean affected = isAffected(v);

        Map<String, String> r = new LinkedHashMap<>();
        r.put("javaVersion", v.toString());
        r.put("javaVendor", System.getProperty("java.vendor"));
        r.put("osArch", arch);
        r.put("avx512vbmi", vbmi.map(String::valueOf).orElse("unknown"));
        r.put("useAvx", String.valueOf(useAvx));
        r.put("useBase64Intrinsics", String.valueOf(b64));
        r.put("affectedBuild", String.valueOf(affected));
        r.put("verdict", verdict(arch, vbmi, affected, useAvx, b64).name());
        return r;
    }

    static void serve(int port) throws IOException {
        HttpServer server = HttpServer.create(new InetSocketAddress(port), 0);
        server.createContext("/health", ex -> reply(ex, Map.of("status", "UP")));
        server.createContext("/check", ex -> reply(ex, report()));
        server.start();
        System.out.println("Java4Shell check listening on http://localhost:" + port + " (GET /health, GET /check)");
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

    static Verdict verdict(String arch, Optional<Boolean> vbmi, boolean affected, int useAvx, boolean b64) {
        boolean x86 = arch.equals("amd64") || arch.equals("x86_64");
        if (!x86 || !affected || useAvx < 3 || !b64) {
            return Verdict.NOT_EXPOSED;
        }
        return vbmi.map(has -> has ? Verdict.EXPOSED : Verdict.NOT_EXPOSED).orElse(Verdict.UNKNOWN);
    }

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

    static Optional<String> vmOption(String name) {
        try {
            var bean = ManagementFactory.getPlatformMXBean(HotSpotDiagnosticMXBean.class);
            return Optional.of(bean.getVMOption(name).getValue());
        } catch (IllegalArgumentException e) {
            return Optional.empty(); // flag does not exist on this platform (for example UseAVX on arm64)
        }
    }

    static void selfTest() {
        check(!isAffected(Runtime.Version.parse("17.0.5")), "17.0.5 predates the bug");
        check(isAffected(Runtime.Version.parse("17.0.6")), "17.0.6 affected");
        check(isAffected(Runtime.Version.parse("17.0.21")), "17.0.21 affected");
        check(!isAffected(Runtime.Version.parse("17.0.21.1")), "17.0.21.1 fixed");
        check(isAffected(Runtime.Version.parse("21.0.13")), "21.0.13 affected");
        check(!isAffected(Runtime.Version.parse("21.0.13.1")), "21.0.13.1 fixed");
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

    static void check(boolean ok, String what) {
        if (!ok) {
            throw new AssertionError(what);
        }
    }
}

import java.util.Base64;
import java.util.Random;

/**
 * Makes Base64 decoding hot so the JIT compiles it, letting you watch HotSpot pick (or skip) the intrinsic.
 * Decodes a valid payload only; it does not trigger the bug.
 *
 * <pre>
 * java -XX:+UnlockDiagnosticVMOptions -XX:+PrintIntrinsics examples/detect/IntrinsicWatch.java | grep decodeBlock
 * java -XX:-UseBASE64Intrinsics -XX:+UnlockDiagnosticVMOptions -XX:+PrintIntrinsics \
 *      examples/detect/IntrinsicWatch.java | grep decodeBlock
 * </pre>
 *
 * @author Wallace Espindola, Solution Architect
 */
public class IntrinsicWatch {

    public static void main(String[] args) {
        byte[] raw = new byte[2_250];
        new Random(42).nextBytes(raw);
        String payload = Base64.getEncoder().encodeToString(raw); // 3,000 characters
        long sum = 0;
        for (int i = 0; i < 200_000; i++) {
            sum += Base64.getDecoder().decode(payload).length;
        }
        System.out.println("decoded bytes: " + sum);
    }
}

package lab2;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.List;
import java.util.Objects;

/**
 * Мінімальний тестовий фреймворк без зовнішніх залежностей: запускає методи,
 * позначені анотацією {@link Test}, у переліку тестових класів і виводить звіт.
 */
public final class TestRunner {

    @Retention(RetentionPolicy.RUNTIME)
    @Target(ElementType.METHOD)
    public @interface Test {
        /** Опис тесту для звіту. */
        String value();
    }

    private static final Class<?>[] TEST_CLASSES = {
            CryptoTest.class,
            SignatureTest.class,
            TransactionTest.class,
            MerkleTreeTest.class,
            BlockTest.class,
            BlockchainTest.class,
            RawTransactionTest.class,
    };

    private TestRunner() {
    }

    public static void main(String[] args) throws Exception {
        int passed = 0;
        List<String> failures = new ArrayList<>();
        long start = System.nanoTime();
        for (Class<?> cls : TEST_CLASSES) {
            System.out.println("\n" + cls.getSimpleName());
            Method[] methods = cls.getDeclaredMethods();
            Arrays.sort(methods, Comparator.comparing(Method::getName));
            Object instance = cls.getDeclaredConstructor().newInstance();
            for (Method m : methods) {
                Test t = m.getAnnotation(Test.class);
                if (t == null) {
                    continue;
                }
                try {
                    m.invoke(instance);
                    passed++;
                    System.out.println("  [OK]   " + t.value());
                } catch (InvocationTargetException e) {
                    Throwable cause = e.getCause();
                    failures.add(cls.getSimpleName() + "." + m.getName() + ": " + cause);
                    System.out.println("  [FAIL] " + t.value() + "\n         " + cause);
                }
            }
        }
        double secs = (System.nanoTime() - start) / 1e9;
        System.out.printf("%nПройдено: %d, не пройдено: %d (%.1f с)%n", passed, failures.size(), secs);
        if (!failures.isEmpty()) {
            failures.forEach(f -> System.out.println("  " + f));
            System.exit(1);
        }
    }

    // ------------------------------------------------------------- перевірки

    public static void assertTrue(boolean condition, String message) {
        if (!condition) {
            throw new AssertionError(message);
        }
    }

    public static void assertFalse(boolean condition, String message) {
        assertTrue(!condition, message);
    }

    public static void assertEquals(Object expected, Object actual) {
        if (!Objects.equals(expected, actual)) {
            throw new AssertionError("очікувалось <" + expected + ">, отримано <" + actual + ">");
        }
    }

    public interface ThrowingRunnable {
        void run() throws Exception;
    }

    public static <T extends Throwable> T assertThrows(Class<T> type, ThrowingRunnable action) {
        try {
            action.run();
        } catch (Throwable t) {
            if (type.isInstance(t)) {
                return type.cast(t);
            }
            throw new AssertionError("очікувався виняток " + type.getSimpleName() + ", отримано " + t);
        }
        throw new AssertionError("очікувався виняток " + type.getSimpleName());
    }
}

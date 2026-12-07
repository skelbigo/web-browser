package ua.kpi.comsys.browser.testing;

import static org.junit.jupiter.api.Assertions.fail;

import java.awt.Component;
import java.awt.Container;
import java.time.Duration;
import java.util.concurrent.Callable;
import java.util.concurrent.FutureTask;
import java.util.function.Predicate;
import javax.swing.SwingUtilities;

public final class SwingTest {
    private SwingTest() {
    }

    public static <T> T onEdt(Callable<T> action) throws Exception {
        var task = new FutureTask<>(action);
        SwingUtilities.invokeAndWait(task);
        return task.get();
    }

    public static void runOnEdt(Runnable action) throws Exception {
        onEdt(() -> {
            action.run();
            return null;
        });
    }

    public static void awaitOnEdt(String description, Callable<Boolean> condition) throws Exception {
        long deadline = System.nanoTime() + Duration.ofSeconds(5).toNanos();
        while (System.nanoTime() < deadline) {
            if (onEdt(condition)) {
                return;
            }
            Thread.sleep(10);
        }
        fail("Swing did not " + description + " within five seconds");
    }

    public static <T extends Component> T find(Container root, Class<T> type) {
        return find(root, type, ignored -> true);
    }

    public static <T extends Component> T find(Container root, Class<T> type, Predicate<T> matches) {
        T result = findChild(root, type, matches);
        if (result == null) {
            throw new AssertionError("Component not found: " + type.getSimpleName());
        }
        return result;
    }

    private static <T extends Component> T findChild(Component root, Class<T> type, Predicate<T> matches) {
        if (type.isInstance(root) && matches.test(type.cast(root))) {
            return type.cast(root);
        }
        if (root instanceof Container container) {
            for (Component child : container.getComponents()) {
                T result = findChild(child, type, matches);
                if (result != null) {
                    return result;
                }
            }
        }
        return null;
    }
}

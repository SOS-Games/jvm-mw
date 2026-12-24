package io.github.jvmmw.debug;

import com.badlogic.gdx.ApplicationLogger;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class LogRingBufferTest {

    @Test
    void boundDropsOldestKeepsOrder() {
        LogRingBuffer buffer = new LogRingBuffer(3);
        buffer.add("one");
        buffer.add("two");
        buffer.add("three");
        buffer.add("four");
        assertEquals(List.of("two", "three", "four"), buffer.lines());
        assertEquals(3, buffer.size());
    }

    @Test
    void snapshotIsCopyAndNullReadsBlank() {
        LogRingBuffer buffer = new LogRingBuffer(4);
        buffer.add(null);
        List<String> snapshot = buffer.lines();
        snapshot.add("mutated");
        assertEquals(List.of(""), buffer.lines());
    }

    @Test
    void nonPositiveCapacityThrows() {
        assertThrows(IllegalArgumentException.class, () -> new LogRingBuffer(0));
    }

    @Test
    void loggerStoresAndForwards() {
        LogRingBuffer buffer = new LogRingBuffer(8);
        List<String> forwarded = new ArrayList<>();
        ApplicationLogger delegate = new ApplicationLogger() {
            @Override public void log(String tag, String message) { forwarded.add("log " + tag + " " + message); }
            @Override public void log(String tag, String message, Throwable exception) { forwarded.add("logx"); }
            @Override public void error(String tag, String message) { forwarded.add("error " + tag + " " + message); }
            @Override public void error(String tag, String message, Throwable exception) { forwarded.add("errorx"); }
            @Override public void debug(String tag, String message) { forwarded.add("debug " + tag + " " + message); }
            @Override public void debug(String tag, String message, Throwable exception) { forwarded.add("debugx"); }
        };
        RingBufferLogger logger = new RingBufferLogger(delegate, buffer);
        logger.log("JVM-MW", "hello");
        logger.error("JVM-MW", "bad");
        logger.debug("JVM-MW", "trace");
        assertEquals(List.of("JVM-MW: hello", "E JVM-MW: bad", "D JVM-MW: trace"), buffer.lines());
        assertEquals(List.of("log JVM-MW hello", "error JVM-MW bad", "debug JVM-MW trace"), forwarded);
        assertTrue(buffer.lines().size() == 3);
    }
}

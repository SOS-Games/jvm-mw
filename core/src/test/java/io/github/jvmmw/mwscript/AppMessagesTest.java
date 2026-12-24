package io.github.jvmmw.mwscript;

import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.github.sosgames.engine.ui.MessageQueue;

/** AppMessages adapter checks (interpretercontext.cpp:193-201 @ f4bec41) over the real headless queue. */
class AppMessagesTest {

    @Test
    void emptyButtonsCreateOneTimedBox() {
        MessageQueue queue = new MessageQueue();
        AppMessages messages = new AppMessages(() -> queue, message -> { });

        messages.messageBox("hello", List.of());

        assertEquals(1, queue.getMessagesCount());
        assertEquals("hello", queue.getActiveMessageBoxes().get(0).getMessage());
        assertFalse(queue.isInteractiveMessageBox());
    }

    @Test
    void nullButtonsAlsoCreateTimedBox() {
        MessageQueue queue = new MessageQueue();
        AppMessages messages = new AppMessages(() -> queue, message -> { });

        messages.messageBox("hello", null);

        assertEquals(1, queue.getMessagesCount());
        assertFalse(queue.isInteractiveMessageBox());
    }

    @Test
    void buttonsCreateInteractiveBox() {
        MessageQueue queue = new MessageQueue();
        AppMessages messages = new AppMessages(() -> queue, message -> { });

        messages.messageBox("pick one", List.of("Yes", "No"));

        assertEquals(0, queue.getMessagesCount());
        assertTrue(queue.isInteractiveMessageBox());
        assertEquals("pick one", queue.getInteractiveMessageBox().getMessage());
        assertEquals(List.of("Yes", "No"), queue.getInteractiveMessageBox().getButtons());
    }

    @Test
    void reportReachesSink() {
        List<String> reports = new ArrayList<>();
        AppMessages messages = new AppMessages(() -> new MessageQueue(), reports::add);

        messages.report("script said hi");

        assertEquals(List.of("script said hi"), reports);
    }

    @Test
    void nullQueueAndNullSinkAreSilent() {
        AppMessages noQueue = new AppMessages(() -> null, message -> { });
        assertDoesNotThrow(() -> noQueue.messageBox("hello", List.of()));
        assertDoesNotThrow(() -> noQueue.messageBox("pick", List.of("Yes")));

        AppMessages noSink = new AppMessages(() -> new MessageQueue(), null);
        assertDoesNotThrow(() -> noSink.report("hello"));
    }
}

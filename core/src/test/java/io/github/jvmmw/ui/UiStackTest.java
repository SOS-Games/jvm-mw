package io.github.jvmmw.ui;

import com.badlogic.gdx.scenes.scene2d.Group;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class UiStackTest {
    @Test
    void pushPopAndEscapeOrder() {
        Group container = new Group();
        Group base = new Group();
        UiStack stack = new UiStack(container, base);
        assertEquals("-", stack.currentName());
        assertFalse(stack.modalOpen());
        assertNull(stack.pop());
        assertFalse(stack.handleEscape());

        UiScreen first = new UiScreen("first", new Group());
        UiScreen second = new UiScreen("second", new Group());
        stack.push(first);
        stack.push(second);
        assertTrue(stack.modalOpen());
        assertEquals(2, stack.depth());
        assertEquals("second", stack.currentName());
        assertEquals(first.root().getParent(), container);
        assertEquals(second.root().getParent(), container);

        assertTrue(stack.handleEscape());
        assertEquals("first", stack.currentName());
        assertNull(second.root().getParent());
        assertEquals("first", stack.pop());
        assertFalse(stack.modalOpen());
        assertEquals(container, base.getParent());
    }

    @Test
    void enterAndExitFireOncePerPushPop() {
        boolean[] flags = {false, false};
        UiScreen screen = new UiScreen("x", new Group()) {
            @Override
            public void onEnter() {
                flags[0] = true;
            }

            @Override
            public void onExit() {
                flags[1] = true;
            }
        };
        UiStack stack = new UiStack(new Group(), new Group());
        stack.push(screen);
        assertTrue(flags[0]);
        assertFalse(flags[1]);
        stack.pop();
        assertTrue(flags[1]);
    }
}

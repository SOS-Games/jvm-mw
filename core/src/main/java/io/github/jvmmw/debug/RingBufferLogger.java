package io.github.jvmmw.debug;

import com.badlogic.gdx.ApplicationLogger;
import com.badlogic.gdx.Gdx;

/**
 * Application logger tee: forwards every line to the previous
 * logger (stdout by default) and keeps a copy in a
 * {@link LogRingBuffer} for the debug window. Install once at
 * startup, before other logging begins.
 */
public final class RingBufferLogger implements ApplicationLogger {
    private final ApplicationLogger delegate;
    private final LogRingBuffer buffer;

    public RingBufferLogger(ApplicationLogger delegate, LogRingBuffer buffer) {
        this.delegate = delegate;
        this.buffer = buffer;
    }

    /** Wrap the current Gdx.app logger so the debug window sees app logs. */
    public static void install(LogRingBuffer buffer) {
        if (Gdx.app != null) {
            Gdx.app.setApplicationLogger(new RingBufferLogger(Gdx.app.getApplicationLogger(), buffer));
        }
    }

    @Override
    public void log(String tag, String message) {
        buffer.add(tag + ": " + message);
        if (delegate != null) {
            delegate.log(tag, message);
        }
    }

    @Override
    public void log(String tag, String message, Throwable exception) {
        buffer.add(tag + ": " + message);
        if (delegate != null) {
            delegate.log(tag, message, exception);
        }
    }

    @Override
    public void error(String tag, String message) {
        buffer.add("E " + tag + ": " + message);
        if (delegate != null) {
            delegate.error(tag, message);
        }
    }

    @Override
    public void error(String tag, String message, Throwable exception) {
        buffer.add("E " + tag + ": " + message);
        if (delegate != null) {
            delegate.error(tag, message, exception);
        }
    }

    @Override
    public void debug(String tag, String message) {
        buffer.add("D " + tag + ": " + message);
        if (delegate != null) {
            delegate.debug(tag, message);
        }
    }

    @Override
    public void debug(String tag, String message, Throwable exception) {
        buffer.add("D " + tag + ": " + message);
        if (delegate != null) {
            delegate.debug(tag, message, exception);
        }
    }
}

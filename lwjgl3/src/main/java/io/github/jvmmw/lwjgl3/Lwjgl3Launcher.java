package io.github.jvmmw.lwjgl3;

import com.badlogic.gdx.backends.lwjgl3.Lwjgl3Application;
import com.badlogic.gdx.backends.lwjgl3.Lwjgl3ApplicationConfiguration;
import com.badlogic.gdx.backends.lwjgl3.Lwjgl3WindowAdapter;
import io.github.jvmmw.JvmMwApp;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.OutputStream;
import java.io.PrintStream;

/**
 * Desktop entry: open a GL 3.3 window, then the viewer.
 * gradlew.bat lwjgl3:run
 */
public final class Lwjgl3Launcher {
    public static void main(String[] args) {
        if (StartupHelper.startNewJvmIfRequired()) {
            return;
        }
        teeLogFile();
        Lwjgl3ApplicationConfiguration config = new Lwjgl3ApplicationConfiguration();
        config.setTitle("JVM-MW");
        config.useVsync(true);
        config.setWindowedMode(1280, 720);
        if (args.length > 0 && ("ui".equalsIgnoreCase(args[0]) || "avatar".equalsIgnoreCase(args[0]))) {
            // UI preview mode: exact design size so captures are pixel-stable.
            config.setWindowedMode(800, 600);
        }
        // Window depth is 24-bit and unused by the scene. The world draws into a
        // float depth target. The HUD leaves the depth test off.
        config.setBackBufferConfig(8, 8, 8, 8, 24, 0, 0);
        config.setOpenGLEmulation(Lwjgl3ApplicationConfiguration.GLEmulation.GL30, 3, 3);
        JvmMwApp app = new JvmMwApp();
        app.setStartupArgs(args);
        app.setGamepadPoller(new GlfwGamepadPoller(app));
        config.setWindowListener(new Lwjgl3WindowAdapter() {
            @Override
            public void focusLost() {
                app.setWindowFocused(false);
            }

            @Override
            public void focusGained() {
                app.setWindowFocused(true);
            }
        });
        new Lwjgl3Application(app, config);
    }

    /**
     * Mirrors stdout and stderr into jvm-mw.log in the working directory
     * (append mode, one header per launch) so boot and spawn lines can
     * be read after the run. Console output is unchanged.
     */
    private static void teeLogFile() {
        try {
            File logFile = new File("jvm-mw.log");
            PrintStream fileOut = new PrintStream(new FileOutputStream(logFile, true), true);
            Object lock = new Object();
            System.setOut(newTee(System.out, fileOut, lock));
            System.setErr(newTee(System.err, fileOut, lock));
            // Fatal startup errors on any thread land in the log with a
            // greppable marker instead of only the IDE console.
            Thread.setDefaultUncaughtExceptionHandler((thread, error) -> {
                System.err.println("UNCAUGHT in thread \""
                        + thread.getName() + "\" ("
                        + thread.getState() + "): " + error);
                error.printStackTrace(System.err);
            });
            fileOut.println("===== JVM-MW launch " + new java.util.Date()
                    + " java=" + System.getProperty("java.version")
                    + " cwd=" + new File("").getAbsolutePath() + " =====");
            System.out.println("JVM-MW log file: " + logFile.getAbsolutePath());
        } catch (IOException e) {
            System.err.println("JVM-MW: log file unavailable: " + e.getMessage());
        }
    }

    private static PrintStream newTee(PrintStream console, PrintStream file, Object lock) {
        OutputStream tee = new OutputStream() {
            @Override
            public void write(int b) {
                synchronized (lock) {
                    console.write(b);
                    file.write(b);
                }
            }

            @Override
            public void write(byte[] b, int off, int len) {
                synchronized (lock) {
                    console.write(b, off, len);
                    file.write(b, off, len);
                }
            }

            @Override
            public void flush() {
                synchronized (lock) {
                    console.flush();
                    file.flush();
                }
            }
        };
        return new PrintStream(tee, true);
    }
}

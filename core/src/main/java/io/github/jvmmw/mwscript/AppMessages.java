/*
 * Ported to Java from OpenMW (https://openmw.org)
 * Original work Copyright (C) OpenMW Contributors
 * Java translation Copyright (C) 2026 JVM-MW contributors
 */
package io.github.jvmmw.mwscript;

import java.util.List;
import java.util.function.Consumer;
import java.util.function.Supplier;

import io.github.sosgames.engine.ui.MessageQueue;

/**
 * App-backed {@link InterpreterContextImpl.Messages} (apps/openmw/mwscript/interpretercontext.cpp:193-201
 * @ f4bec41): routes script message boxes to the live {@link MessageQueue} and
 * reports to an injected sink.
 *
 * <p>DIFFERS-by-design: upstream reaches the WindowManager through the
 * Environment singleton; Java injects a queue supplier (the queue is built
 * later than the script host) and a report sink. Upstream {@code report} is
 * an empty body (:201); Java forwards to the sink so failures stay visible
 * (parent passes a log consumer) instead of faking a console.
 */
public final class AppMessages implements InterpreterContextImpl.Messages {

    private final Supplier<MessageQueue> mQueueNow;
    private final Consumer<String> mReportSink;

    public AppMessages(Supplier<MessageQueue> queueNow, Consumer<String> reportSink) {
        mQueueNow = queueNow;
        mReportSink = reportSink;
    }

    // OpenMW apps/openmw/mwscript/interpretercontext.cpp:193-199 @ f4bec41
    @Override
    public void messageBox(String message, List<String> buttons) {
        MessageQueue queue = mQueueNow == null ? null : mQueueNow.get();
        if (queue == null) {
            return;
        }
        if (buttons == null || buttons.isEmpty()) {
            queue.messageBox(message);
        } else {
            queue.createInteractiveMessageBox(message, buttons);
        }
    }

    // OpenMW apps/openmw/mwscript/interpretercontext.cpp:201 @ f4bec41 (empty body there)
    @Override
    public void report(String message) {
        if (mReportSink != null) {
            mReportSink.accept(message);
        }
    }
}

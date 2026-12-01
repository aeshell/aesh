package org.aesh.tamboui;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertSame;
import static org.junit.Assert.assertTrue;

import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Consumer;

import org.aesh.command.Command;
import org.aesh.command.CommandResult;
import org.aesh.command.invocation.CommandInvocation;
import org.aesh.command.invocation.CommandInvocationConfiguration;
import org.aesh.command.shell.Shell;
import org.aesh.readline.prompt.Prompt;
import org.aesh.terminal.Attributes;
import org.aesh.terminal.Connection;
import org.aesh.terminal.Device;
import org.aesh.terminal.KeyAction;
import org.aesh.terminal.tty.Capability;
import org.aesh.terminal.tty.Signal;
import org.aesh.terminal.tty.Size;
import org.junit.Test;

import dev.tamboui.tui.TuiRunner;
import dev.tamboui.tui.event.KeyEvent;
import dev.tamboui.tui.event.TickEvent;

/**
 * Headless integration tests for the TamboUI integration (#806): they run
 * the real production path — {@code execute()} → {@link NonClosingConnection}
 * → TamboUI's {@code AeshBackend} → {@code TuiRunner}/{@code ToolkitRunner}
 * — against a recording stub {@link Connection}, feeding {@code 'q'} (bound
 * to the QUIT action in TamboUI's standard bindings) through the stdin
 * handler the backend installs. This is the only place a break between
 * tamboui and aesh-readline would be caught before a release.
 */
public class TuiIntegrationTest {

    private static final long TIMEOUT_MS = 15_000;

    // ------------------------------------------------------------------
    // Tests
    // ------------------------------------------------------------------

    @Test(timeout = 30_000)
    public void testTuiCommandRunsRendersAndQuits() throws Exception {
        final HeadlessConnection conn = new HeadlessConnection();
        final AtomicInteger frames = new AtomicInteger();
        final AtomicInteger quitEvents = new AtomicInteger();

        TuiCommand command = new TuiCommand() {
            @Override
            protected void runTui(TuiRunner runner, CommandInvocation invocation) throws Exception {
                runner.run(
                        (event, r) -> {
                            if (event instanceof KeyEvent && ((KeyEvent) event).isQuit()) {
                                quitEvents.incrementAndGet();
                                r.quit();
                                return true;
                            }
                            return false;
                        },
                        frame -> frames.incrementAndGet());
            }
        };

        CommandResult result = runUntilQuit(command, conn);

        assertEquals(CommandResult.SUCCESS, result);
        assertTrue("the TUI must have rendered at least one frame, got "
                + frames.get(), frames.get() >= 1);
        assertTrue("the quit key must have been delivered", quitEvents.get() >= 1);
        assertFalse("NonClosingConnection must keep the aesh connection open",
                conn.closed.get());
        assertTrue("the backend must have written output (alt screen / frames)",
                conn.output.length() > 0);
        // Handlers restored to the exact instances aesh had installed (#806)
        assertSame(SENTINEL_STDIN, conn.stdinHandler());
        assertSame(SENTINEL_SIZE, conn.sizeHandler());
        assertSame(SENTINEL_CLOSE, conn.closeHandler());
    }

    @Test(timeout = 30_000)
    public void testTuiAppCommandRunsRendersAndQuits() throws Exception {
        final HeadlessConnection conn = new HeadlessConnection();
        final AtomicInteger renders = new AtomicInteger();

        TuiAppCommand command = new TuiAppCommand() {
            @Override
            protected dev.tamboui.toolkit.element.Element render() {
                renders.incrementAndGet();
                return dev.tamboui.toolkit.Toolkit.text("headless tui");
            }
        };

        CommandResult result = runUntilQuit(command, conn);

        assertEquals(CommandResult.SUCCESS, result);
        assertTrue("the toolkit must have rendered at least one frame, got "
                + renders.get(), renders.get() >= 1);
        assertFalse(conn.closed.get());
        assertTrue(conn.output.length() > 0);
        assertSame(SENTINEL_STDIN, conn.stdinHandler());
        assertSame(SENTINEL_SIZE, conn.sizeHandler());
        assertSame(SENTINEL_CLOSE, conn.closeHandler());
    }

    @Test(timeout = 30_000)
    public void testRepeatedInvocationsRestoreHandlers() throws Exception {
        // Without the handler restore, every invocation wraps the close
        // handler again, chaining wrappers that retain dead backends (#806)
        final HeadlessConnection conn = new HeadlessConnection();

        for (int i = 0; i < 3; i++) {
            TuiCommand command = new TuiCommand() {
                @Override
                protected void runTui(TuiRunner runner, CommandInvocation invocation) throws Exception {
                    runner.run((event, r) -> {
                        if (event instanceof KeyEvent && ((KeyEvent) event).isQuit()) {
                            r.quit();
                            return true;
                        }
                        if (event instanceof TickEvent) {
                            return true;
                        }
                        return false;
                    }, frame -> {
                    });
                }
            };
            assertEquals(CommandResult.SUCCESS, runUntilQuit(command, conn));
            assertSame("stdin handler must be restored after invocation " + i,
                    SENTINEL_STDIN, conn.stdinHandler());
            assertSame("size handler must be restored after invocation " + i,
                    SENTINEL_SIZE, conn.sizeHandler());
            assertSame("close handler must not chain wrappers after invocation " + i,
                    SENTINEL_CLOSE, conn.closeHandler());
        }
        assertFalse(conn.closed.get());
    }

    @Test(timeout = 60_000)
    public void testTuiSupportRunnersStartAndQuit() throws Exception {
        final HeadlessConnection conn = new HeadlessConnection();
        conn.setStdinHandler(SENTINEL_STDIN);
        Shell shell = new StubShell(conn);

        // Feed 'q' from a driver thread for the whole test: these runners
        // run on the calling thread, so the keys must come from elsewhere
        Thread feeder = new Thread(() -> {
            while (!Thread.currentThread().isInterrupted()) {
                Consumer<int[]> stdin = conn.stdinHandlerRef.get();
                if (stdin != null && stdin != SENTINEL_STDIN) {
                    stdin.accept(new int[] { 'q' });
                }
                try {
                    Thread.sleep(150);
                } catch (InterruptedException e) {
                    return;
                }
            }
        }, "quit-feeder");
        feeder.setDaemon(true);
        feeder.start();
        try {
            // Event-loop runner via the default factory
            try (TuiRunner runner = TuiSupport.createRunner(shell)) {
                final AtomicInteger frames = new AtomicInteger();
                runner.run((event, r) -> {
                    if (event instanceof KeyEvent && ((KeyEvent) event).isQuit()) {
                        r.quit();
                        return true;
                    }
                    return false;
                }, frame -> frames.incrementAndGet());
                assertTrue(frames.get() >= 1);
            }

            // Event-loop runner via the custom-builder factory (the one that
            // used to leak a JVM shutdown hook per call, #806)
            try (TuiRunner runner = TuiSupport.createRunner(shell,
                    dev.tamboui.tui.TuiConfig.builder().pollTimeout(java.time.Duration.ofMillis(50)))) {
                runner.run((event, r) -> {
                    if (event instanceof KeyEvent && ((KeyEvent) event).isQuit()) {
                        r.quit();
                        return true;
                    }
                    return false;
                }, frame -> {
                });
            }

            // Declarative runner
            try (dev.tamboui.toolkit.app.ToolkitRunner runner = TuiSupport.createToolkitRunner(shell)) {
                runner.run(() -> dev.tamboui.toolkit.Toolkit.text("via TuiSupport"));
            }
        } finally {
            feeder.interrupt();
        }

        assertFalse("TuiSupport runners must not close the aesh connection",
                conn.closed.get());
        assertTrue(conn.output.length() > 0);
    }

    // ------------------------------------------------------------------
    // Harness
    // ------------------------------------------------------------------

    /** Distinct handler instances installed before the TUI runs. */
    private static final Consumer<int[]> SENTINEL_STDIN = ints -> {
    };
    private static final Consumer<Size> SENTINEL_SIZE = size -> {
    };
    private static final Consumer<Void> SENTINEL_CLOSE = v -> {
    };

    /**
     * Run a TUI command on a worker thread and feed {@code 'q'} through the
     * stdin handler the backend installs (repeatedly: a startup capability
     * probe may consume the first keys) until the command returns.
     */
    private static CommandResult runUntilQuit(Command<CommandInvocation> command, final HeadlessConnection conn)
            throws Exception {
        conn.setStdinHandler(SENTINEL_STDIN);
        conn.setSizeHandler(SENTINEL_SIZE);
        conn.setCloseHandler(SENTINEL_CLOSE);

        final AtomicReference<CommandResult> result = new AtomicReference<>();
        final AtomicReference<Throwable> failure = new AtomicReference<>();
        Thread worker = new Thread(() -> {
            try {
                result.set(command.execute(new StubInvocation(new StubShell(conn))));
            } catch (Throwable t) {
                failure.set(t);
            }
        }, "tui-worker");
        worker.setDaemon(true);
        worker.start();

        long deadline = System.currentTimeMillis() + TIMEOUT_MS;
        while (worker.isAlive() && System.currentTimeMillis() < deadline) {
            Consumer<int[]> stdin = conn.stdinHandlerRef.get();
            if (stdin != null && stdin != SENTINEL_STDIN) {
                stdin.accept(new int[] { 'q' });
            }
            worker.join(150);
        }
        if (worker.isAlive()) {
            worker.interrupt();
            throw new AssertionError("TUI command did not quit within " + TIMEOUT_MS + "ms");
        }
        if (failure.get() != null) {
            throw new AssertionError("TUI command threw", failure.get());
        }
        assertNotNull("command did not return a result", result.get());
        return result.get();
    }

    /**
     * A recording {@link Connection} standing in for the aesh terminal:
     * 80x24, output captured, handlers captured (never driven on its own —
     * the test feeds keys through the installed stdin handler, mirroring
     * how the real aesh connection delivers input).
     */
    private static final class HeadlessConnection implements Connection {
        final StringBuilder output = new StringBuilder();
        final AtomicBoolean closed = new AtomicBoolean(false);
        final List<String> capabilities = new CopyOnWriteArrayList<>();
        final AtomicReference<Consumer<int[]>> stdinHandlerRef = new AtomicReference<>();

        @Override
        public Connection write(String s) {
            synchronized (output) {
                output.append(s);
            }
            return this;
        }

        @Override
        public Appendable append(CharSequence csq) {
            write(csq.toString());
            return this;
        }

        @Override
        public Appendable append(char c) {
            write(String.valueOf(c));
            return this;
        }

        @Override
        public Appendable append(CharSequence csq, int start, int end) {
            write(csq.subSequence(start, end).toString());
            return this;
        }

        @Override
        public boolean put(Capability capability, Object... params) {
            capabilities.add(capability.name());
            return true;
        }

        @Override
        public Device device() {
            return null;
        }

        @Override
        public Size size() {
            return new Size(80, 24);
        }

        @Override
        public Consumer<int[]> stdinHandler() {
            return stdinHandlerRef.get();
        }

        @Override
        public void setStdinHandler(Consumer<int[]> handler) {
            stdinHandlerRef.set(handler);
        }

        @Override
        public Consumer<int[]> stdoutHandler() {
            return ints -> write(new String(ints, 0, ints.length));
        }

        @Override
        public Consumer<Signal> signalHandler() {
            return null;
        }

        @Override
        public void setSignalHandler(Consumer<Signal> handler) {
        }

        @Override
        public Consumer<Size> sizeHandler() {
            return sizeHandlerRef.get();
        }

        private final AtomicReference<Consumer<Size>> sizeHandlerRef = new AtomicReference<>();

        @Override
        public void setSizeHandler(Consumer<Size> handler) {
            sizeHandlerRef.set(handler);
        }

        private final AtomicReference<Consumer<Void>> closeHandlerRef = new AtomicReference<>();

        @Override
        public Consumer<Void> closeHandler() {
            return closeHandlerRef.get();
        }

        @Override
        public void setCloseHandler(Consumer<Void> handler) {
            closeHandlerRef.set(handler);
        }

        @Override
        public void openBlocking() {
            // no-op: the test drives input through the stdin handler
        }

        @Override
        public void openNonBlocking() {
            // no-op: mirrors NonClosingConnection, aesh owns the mode
        }

        @Override
        public boolean reading() {
            return true;
        }

        @Override
        public void close() {
            closed.set(true);
        }

        @Override
        public Attributes attributes() {
            return new Attributes();
        }

        @Override
        public void setAttributes(Attributes attr) {
        }

        @Override
        public java.nio.charset.Charset inputEncoding() {
            return StandardCharsets.UTF_8;
        }

        @Override
        public java.nio.charset.Charset outputEncoding() {
            return StandardCharsets.UTF_8;
        }

        @Override
        public boolean supportsAnsi() {
            return true;
        }
    }

    /** Minimal Shell exposing the headless connection. */
    private static final class StubShell implements Shell {
        private final Connection connection;

        StubShell(Connection connection) {
            this.connection = connection;
        }

        @Override
        public Connection connection() {
            return connection;
        }

        @Override
        public void write(String out, boolean ansi) {
        }

        @Override
        public void writeln(String out, boolean ansi) {
        }

        @Override
        public void write(int[] out) {
        }

        @Override
        public void write(char c) {
        }

        @Override
        public String readLine() {
            throw new UnsupportedOperationException();
        }

        @Override
        public String readLine(org.aesh.readline.prompt.Prompt prompt) {
            throw new UnsupportedOperationException();
        }

        @Override
        public org.aesh.terminal.Key read() {
            throw new UnsupportedOperationException();
        }

        @Override
        public org.aesh.terminal.Key read(long timeout, java.util.concurrent.TimeUnit unit) {
            throw new UnsupportedOperationException();
        }

        @Override
        public org.aesh.terminal.Key read(org.aesh.readline.prompt.Prompt prompt) {
            throw new UnsupportedOperationException();
        }

        @Override
        public boolean enableAlternateBuffer() {
            return true;
        }

        @Override
        public boolean enableMainBuffer() {
            return true;
        }

        @Override
        public Size size() {
            return new Size(80, 24);
        }

        @Override
        public void clear() {
        }
    }

    /** Minimal CommandInvocation: the TUI base classes use getShell() only. */
    private static final class StubInvocation implements CommandInvocation {
        private final Shell shell;
        private final List<String> messages = new CopyOnWriteArrayList<>();

        StubInvocation(Shell shell) {
            this.shell = shell;
        }

        @Override
        public Shell getShell() {
            return shell;
        }

        @Override
        public void print(String out, boolean ansi) {
            messages.add(out);
        }

        @Override
        public void println(String out, boolean ansi) {
            messages.add(out);
        }

        @Override
        public void setPrompt(Prompt prompt) {
        }

        @Override
        public Prompt getPrompt() {
            return new Prompt("");
        }

        @Override
        public String getHelpInfo(String commandName) {
            return "";
        }

        @Override
        public String getHelpInfo() {
            return "";
        }

        @Override
        public void stop() {
        }

        @Override
        public CommandInvocationConfiguration getConfiguration() {
            return null;
        }

        @Override
        public KeyAction input() {
            throw new UnsupportedOperationException();
        }

        @Override
        public KeyAction input(long timeout, java.util.concurrent.TimeUnit unit) {
            throw new UnsupportedOperationException();
        }

        @Override
        public String inputLine() {
            throw new UnsupportedOperationException();
        }

        @Override
        public String inputLine(Prompt prompt) {
            throw new UnsupportedOperationException();
        }

        @Override
        public void executeCommand(String line) {
            throw new UnsupportedOperationException();
        }

        @Override
        public org.aesh.command.Executor<CommandInvocation> buildExecutor(String line) {
            throw new UnsupportedOperationException();
        }
    }
}

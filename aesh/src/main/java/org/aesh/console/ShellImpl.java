/*
 * JBoss, Home of Professional Open Source
 * Copyright 2014 Red Hat Inc. and/or its affiliates and other contributors
 * as indicated by the @authors tag
 * See the copyright.txt in the distribution for a
 * full listing of individual contributors.
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *     http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */
package org.aesh.console;

import java.util.Queue;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.function.Consumer;

import org.aesh.command.settings.Settings;
import org.aesh.command.shell.Shell;
import org.aesh.readline.Readline;
import org.aesh.readline.action.ActionDecoder;
import org.aesh.readline.prompt.Prompt;
import org.aesh.terminal.Attributes;
import org.aesh.terminal.Connection;
import org.aesh.terminal.Key;
import org.aesh.terminal.tty.Capability;
import org.aesh.terminal.tty.Size;
import org.aesh.terminal.utils.Config;

/**
 * @author Aesh team
 */
public class ShellImpl implements Shell {

    private Connection connection;
    private final PagingSupport pagingSupport;
    private final Settings<?> settings;

    public ShellImpl(Connection connection) {
        this(connection, false, null);
    }

    public ShellImpl(Connection connection, boolean search) {
        this(connection, search, null);
    }

    public ShellImpl(Connection connection, boolean search, Settings<?> settings) {
        this.connection = connection;
        this.settings = settings;
        pagingSupport = new PagingSupport(connection, search);
    }

    void startCollectOutput() {
        pagingSupport.reset();
    }

    // handle "a la" 'more' scrolling
    // Doesn't take into account wrapped lines (lines that are longer than the
    // terminal width. This could make a page to skip some lines.
    void printCollectedOutput() {
        pagingSupport.printCollectedOutput();
    }

    @Override
    public void write(String msg, boolean page) {
        if (connection.supportsAnsi() && page) {
            pagingSupport.addContent(msg);
        } else {
            connection.write(msg);
        }
    }

    @Override
    public void writeln(String msg, boolean page) {
        if (connection.supportsAnsi() && page) {
            pagingSupport.addContent(msg + Config.getLineSeparator());
        } else {
            connection.write(msg + Config.getLineSeparator());
        }
    }

    @Override
    public void write(int[] out) {
        connection.stdoutHandler().accept(out);
    }

    @Override
    public void write(char out) {
        connection.write(String.valueOf(out));
    }

    @Override
    public String readLine() throws InterruptedException {
        return readLine(new Prompt(""));
    }

    @Override
    public String readLine(Prompt prompt) throws InterruptedException {
        // Check for pre-canned responses first (#607)
        Queue<String> queue = settings != null ? settings.inputLineResponses() : null;
        if (queue != null && !queue.isEmpty()) {
            String response = queue.poll();
            // Still write the prompt so test frameworks can assert on it
            int[] promptChars = prompt != null ? prompt.getPromptCharacters() : null;
            if (promptChars != null && promptChars.length > 0)
                connection.stdoutHandler().accept(promptChars);
            return response;
        }
        // In non-interactive mode with no pre-canned responses, inputLine()
        // would deadlock (the command blocks the only thread that could
        // deliver input). Throw a clear error instead (#609).
        if (!connection.isInteractive() && (queue == null || queue.isEmpty())) {
            throw new IllegalStateException(
                    "inputLine() called in non-interactive mode with no pre-canned responses. "
                            + "Use inputLineResponses() to provide them.");
        }
        printCollectedOutput();
        pagingSupport.reset();
        final String[] out = { null };
        CountDownLatch latch = new CountDownLatch(1);
        Readline readline = new Readline();
        // Do not restore the captured handler on close: readline installs
        // its between-cycle buffering handler when the cycle finishes, and
        // restoring the older handler would discard that handoff.
        try (HandlerScope scope = HandlerScope.stdinLeaveCurrentOnClose(connection, connection.stdinHandler())) {
            readline.readline(connection, prompt, event -> {
                out[0] = event;
                latch.countDown();
            });
            // Wait until interrupted
            latch.await();
        }
        return out[0];
    }

    @Override
    public Key read(long timeout, TimeUnit unit) throws InterruptedException {
        return doRead(timeout, unit);
    }

    @Override
    public Key read() throws InterruptedException {
        return doRead(0, null);
    }

    private Key doRead(long timeout, TimeUnit unit) throws InterruptedException {
        printCollectedOutput();
        pagingSupport.reset();
        ActionDecoder decoder = new ActionDecoder();
        final Key[] key = { null };
        CountDownLatch latch = new CountDownLatch(1);
        Attributes attributes = connection.enterRawMode();
        // Lease the key handler itself: leasing the previous handler and
        // then installing this one makes the lease close out of order,
        // logging a warning on every key read (#807)
        Consumer<int[]> keyHandler = keys -> {
            decoder.add(keys);
            if (decoder.hasNext()) {
                key[0] = Key.findStartKey(decoder.next().buffer().array());
                latch.countDown();
            }
        };
        try (HandlerScope scope = HandlerScope.stdin(connection, keyHandler)) {
            // Wait until interrupted
            if (unit == null)
                latch.await();
            else
                latch.await(timeout, unit);
        } finally {
            connection.setAttributes(attributes);
        }
        return key[0];
    }

    @Override
    public Key read(Prompt prompt) throws InterruptedException {
        if (prompt != null) {
            connection.stdoutHandler().accept(prompt.getANSI());
        }
        return doRead(0, null);
    }

    @Override
    public boolean enableAlternateBuffer() {
        return connection.put(Capability.enter_ca_mode);
    }

    @Override
    public boolean enableMainBuffer() {
        return connection.put(Capability.exit_ca_mode);
    }

    @Override
    public Size size() {
        return connection.size();
    }

    @Override
    public void clear() {
        connection.put(Capability.clear_screen);
    }

    @Override
    public Connection connection() {
        return connection;
    }
}

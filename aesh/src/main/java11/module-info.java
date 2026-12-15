/**
 * Æsh (Another Extendable SHell) command framework.
 * <p>
 * The library itself targets Java 8. This descriptor is compiled with
 * {@code --release 11} into {@code META-INF/versions/11} of a Multi-Release JAR,
 * so Java 8 / classpath users are unaffected while Java 11+ users get a named module.
 * <p>
 * All packages are exported to keep this change non-breaking: it matches what the
 * previous {@code Automatic-Module-Name} (automatic module) exposed.
 * <p>
 * Applications whose commands are populated by Æsh via reflection must
 * {@code opens} their command packages to {@code org.aesh.aesh}.
 */
@SuppressWarnings({"requires-transitive-automatic", "requires-automatic"})
module org.aesh.aesh {
    requires transitive java.logging;

    // aesh-readline is not modularized yet; these resolve as automatic modules
    // via their Automatic-Module-Name manifest entries.
    requires transitive org.aesh.terminal.api;
    requires transitive org.aesh.readline.api;
    requires transitive org.aesh.readline;
    requires transitive org.aesh.terminal.tty;
    requires transitive org.aesh.terminal.detect;

    uses org.aesh.command.metadata.MetadataRegistry;

    exports org.aesh;
    exports org.aesh.command;
    exports org.aesh.command.activator;
    exports org.aesh.command.alias;
    exports org.aesh.command.builder;
    exports org.aesh.command.completer;
    exports org.aesh.command.container;
    exports org.aesh.command.converter;
    exports org.aesh.command.export;
    exports org.aesh.command.impl;
    exports org.aesh.command.impl.activator;
    exports org.aesh.command.impl.completer;
    exports org.aesh.command.impl.container;
    exports org.aesh.command.impl.context;
    exports org.aesh.command.impl.converter;
    exports org.aesh.command.impl.internal;
    exports org.aesh.command.impl.invocation;
    exports org.aesh.command.impl.operator;
    exports org.aesh.command.impl.parser;
    exports org.aesh.command.impl.populator;
    exports org.aesh.command.impl.provider;
    exports org.aesh.command.impl.registry;
    exports org.aesh.command.impl.renderer;
    exports org.aesh.command.impl.result;
    exports org.aesh.command.impl.shell;
    exports org.aesh.command.impl.validator;
    exports org.aesh.command.internal;
    exports org.aesh.command.invocation;
    exports org.aesh.command.man;
    exports org.aesh.command.man.parser;
    exports org.aesh.command.map;
    exports org.aesh.command.metadata;
    exports org.aesh.command.operator;
    exports org.aesh.command.option;
    exports org.aesh.command.parser;
    exports org.aesh.command.populator;
    exports org.aesh.command.registry;
    exports org.aesh.command.renderer;
    exports org.aesh.command.result;
    exports org.aesh.command.settings;
    exports org.aesh.command.shell;
    exports org.aesh.command.status;
    exports org.aesh.command.validator;
    exports org.aesh.comparators;
    exports org.aesh.complete;
    exports org.aesh.console;
    exports org.aesh.constants;
    exports org.aesh.converter;
    exports org.aesh.impl.util;
    exports org.aesh.io;
    exports org.aesh.io.filter;
    exports org.aesh.io.scanner;
    exports org.aesh.parser;
    exports org.aesh.selector;
    exports org.aesh.util;
    exports org.aesh.util.completer;
    exports org.aesh.util.doc;
    exports org.aesh.util.graph;
    exports org.aesh.util.progress;
    exports org.aesh.util.table;
    exports org.aesh.util.text;
    exports org.aesh.util.tree;
}

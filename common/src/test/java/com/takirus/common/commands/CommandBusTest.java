package com.takirus.common.commands;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/**
 * Commands are typed by hand in a chat, so "/info", "info" and "  /INFO " must
 * all reach the modules in the same canonical form.
 */
public class CommandBusTest {

    private CommandBus.Handler recording(final List<String> seen) {
        return new CommandBus.Handler() {
            @Override
            public boolean onCommand(String command, CommandBus.Responder responder) {
                seen.add(command);
                return "info".equals(command);
            }
        };
    }

    @Test
    public void slashAndCaseDoNotMatter() {
        final List<String> seen = new ArrayList<>();
        CommandBus.register("test", recording(seen));
        try {
            assertTrue(CommandBus.dispatch("/info", null));
            assertTrue(CommandBus.dispatch("info", null));
            assertTrue(CommandBus.dispatch("  /INFO ", null));
            assertTrue(CommandBus.dispatch("/Info", null));
            assertEquals(Arrays.asList("info", "info", "info", "info"), seen);
        } finally {
            CommandBus.unregister("test");
        }
    }

    @Test
    public void argumentsKeepSingleSpaces() {
        final List<String> seen = new ArrayList<>();
        CommandBus.register("test", recording(seen));
        try {
            CommandBus.dispatch("/set   threshold    8", null);
            assertEquals(Arrays.asList("set threshold 8"), seen);
        } finally {
            CommandBus.unregister("test");
        }
    }

    @Test
    public void emptyAndBlankCommandsAreIgnored() {
        final List<String> seen = new ArrayList<>();
        CommandBus.register("test", recording(seen));
        try {
            assertFalse(CommandBus.dispatch("/", null));
            assertFalse(CommandBus.dispatch("   ", null));
            assertFalse(CommandBus.dispatch(null, null));
            assertTrue(seen.isEmpty());
        } finally {
            CommandBus.unregister("test");
        }
    }
}

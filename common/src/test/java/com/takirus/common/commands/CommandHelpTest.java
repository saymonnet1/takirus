package com.takirus.common.commands;

import org.junit.Test;

import java.util.Arrays;
import java.util.List;

import static org.junit.Assert.assertTrue;

/**
 * The help text is the only place a user learns about the commands, so a command
 * that exists in the code but not in the help is a bug. This test keeps the two
 * from drifting apart.
 */
public class CommandHelpTest {

    private static final List<String> EXPECTED = Arrays.asList(
            "/help",
            "/info",
            "/start",
            "/stop",
            "/turn",
            "/photo",
            "/photoflash",
            "/mask",
            "/exclude add",
            "/exclude remove",
            "/exclude list",
            "/exclude clear",
            "/get log",
            "/get delta",
            "/set delta",
            "/get frame",
            "/set frame",
            "/get save",
            "/set save",
            "/get camera",
            "/set camera",
            "/get size",
            "/set size",
            "/get angle",
            "/set angle",
            "/set flash",
            "/add at",
            "/get at",
            "/del at",
            "/restart"
    );

    @Test
    public void everyCommandIsListedInTheHelp() {
        for (String command : EXPECTED) {
            assertTrue("missing in /help: " + command, CommandHelp.TEXT.contains(command));
        }
    }

    @Test
    public void theBotMenuUsesSingleWordCommands() {
        for (String[] entry : CommandHelp.BOT_COMMANDS) {
            String command = entry[0];
            assertTrue("menu command must be one word: " + command,
                    command.matches("[a-z0-9_]{1,32}"));
            assertTrue("menu command without a description: " + command,
                    entry[1] != null && !entry[1].isEmpty());
        }
    }
}

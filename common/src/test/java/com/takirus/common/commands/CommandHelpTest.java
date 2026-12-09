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
            "/restart",
            "/set start notice",
            "/economy",
            "/photoboth",
            "/camerafix",
            "/autofocus",
            "/settle",
            "/proxy",
            "/add proxy",
            "/del proxy"
    );

    @Test
    public void everyCommandIsListedInTheHelp() {
        for (String command : EXPECTED) {
            assertTrue("missing in /help: " + command, CommandHelp.TEXT.contains(command));
        }
    }
}

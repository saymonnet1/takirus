package com.takirus.app;

import static org.junit.Assert.assertEquals;

import org.junit.Test;

public class FastResponseCommandsTest {

    @Test
    public void statusIsRecognised() {
        assertEquals(FastResponseCommands.Action.GET, FastResponseCommands.parse("fast"));
        assertEquals(FastResponseCommands.Action.GET, FastResponseCommands.parse("/get fast"));
        assertEquals(FastResponseCommands.Action.GET, FastResponseCommands.parse("  get   FAST "));
    }

    @Test
    public void settingIsRecognised() {
        assertEquals(FastResponseCommands.Action.ON, FastResponseCommands.parse("/fast on"));
        assertEquals(FastResponseCommands.Action.OFF, FastResponseCommands.parse("set fast off"));
        assertEquals(FastResponseCommands.Action.ON, FastResponseCommands.parse("fast 1"));
        assertEquals(FastResponseCommands.Action.OFF, FastResponseCommands.parse("fast 0"));
    }

    @Test
    public void unrelatedCommandsAreIgnored() {
        assertEquals(FastResponseCommands.Action.NONE, FastResponseCommands.parse(null));
        assertEquals(FastResponseCommands.Action.NONE, FastResponseCommands.parse("restart"));
        assertEquals(FastResponseCommands.Action.NONE, FastResponseCommands.parse("fast maybe"));
    }
}

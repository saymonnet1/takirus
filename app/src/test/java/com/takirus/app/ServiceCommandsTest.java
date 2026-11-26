package com.takirus.app;

import static org.junit.Assert.assertEquals;

import org.junit.Test;

public class ServiceCommandsTest {

    @Test
    public void queriesAreRecognised() {
        assertEquals(ServiceCommands.Action.GET, ServiceCommands.parse("start notice"));
        assertEquals(ServiceCommands.Action.GET, ServiceCommands.parse("/get start notice"));
        assertEquals(ServiceCommands.Action.GET, ServiceCommands.parse("startnotice"));
        assertEquals(ServiceCommands.Action.GET, ServiceCommands.parse("  get   START NOTICE "));
    }

    @Test
    public void settingOnAndOffIsRecognised() {
        assertEquals(ServiceCommands.Action.ON, ServiceCommands.parse("/set start notice on"));
        assertEquals(ServiceCommands.Action.OFF, ServiceCommands.parse("set startnotice off"));
        assertEquals(ServiceCommands.Action.ON, ServiceCommands.parse("start notice 1"));
        assertEquals(ServiceCommands.Action.OFF, ServiceCommands.parse("startnotice 0"));
    }

    @Test
    public void unrelatedCommandsAreIgnored() {
        assertEquals(ServiceCommands.Action.NONE, ServiceCommands.parse(null));
        assertEquals(ServiceCommands.Action.NONE, ServiceCommands.parse("restart"));
        assertEquals(ServiceCommands.Action.NONE, ServiceCommands.parse("set start notice maybe"));
        assertEquals(ServiceCommands.Action.NONE, ServiceCommands.parse(""));
    }
}

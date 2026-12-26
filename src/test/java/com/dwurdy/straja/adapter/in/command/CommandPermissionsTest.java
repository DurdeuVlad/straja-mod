package com.dwurdy.straja.adapter.in.command;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

class CommandPermissionsTest {
    @Test
    void subcommandsGoWithTheNameThatIsOnTheList() {
        assertEquals("station validate", CommandPermissions.listed("station validate"));
        assertEquals("station", CommandPermissions.listed("station status"));
        assertEquals("prison", CommandPermissions.listed("prison cell create"));
        assertEquals("recruit", CommandPermissions.listed("recrute"));
        assertEquals(CommandPermissions.SETUP, CommandPermissions.permissionLevel("config set"));
        assertEquals(CommandPermissions.SETUP, CommandPermissions.permissionLevel("station create x"));
    }
}

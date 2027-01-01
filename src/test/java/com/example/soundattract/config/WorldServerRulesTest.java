package com.example.soundattract.config;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class WorldServerRulesTest {
    @TempDir
    Path root;

    @Test
    void sharedRulesAreCopiedToTheWorld() throws IOException {
        Path template = Files.writeString(root.resolve("shared.toml"), "a = 1");
        Path target = root.resolve("world/serverconfig").resolve(WorldServerRules.FILE_NAME);
        assertTrue(WorldServerRules.copyIfMissing(template, target));
        assertEquals("a = 1", Files.readString(target));
    }

    @Test
    void existingWorldRulesAreKept() throws IOException {
        Path template = Files.writeString(root.resolve("shared.toml"), "a = 1");
        Path target = Files.writeString(root.resolve("world.toml"), "a = 2");
        assertFalse(WorldServerRules.copyIfMissing(template, target));
        assertEquals("a = 2", Files.readString(target));
    }

    @Test
    void missingSharedRulesLeaveCreationToTheLoader() throws IOException {
        Path target = root.resolve("world/serverconfig").resolve(WorldServerRules.FILE_NAME);
        assertFalse(WorldServerRules.copyIfMissing(root.resolve("missing.toml"), target));
        assertFalse(Files.exists(target));
        assertTrue(Files.isDirectory(target.getParent()));
    }

    @Test
    void leavesTheServersOfReplayViewersAlone() {
        assertTrue(WorldServerRules.isMinecraftsOwn(net.minecraft.server.MinecraftServer.class));
        assertFalse(WorldServerRules.isMinecraftsOwn(WorldServerRulesTest.class));
    }
}

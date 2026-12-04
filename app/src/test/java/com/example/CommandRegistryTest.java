package com.example;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import com.example.commands.CommandRegistry;
import com.example.commands.impl.BatteryStatusCommand;
import com.example.commands.impl.CancelCommand;
import com.example.commands.impl.NavigateBackCommand;
import com.example.commands.impl.NavigateHomeCommand;
import com.example.commands.impl.OpenAppCommand;
import com.example.commands.impl.OpenNotificationsCommand;
import com.example.commands.impl.TapTextCommand;
import com.example.commands.impl.TellTimeCommand;
import com.example.commands.impl.VolumeDownCommand;
import com.example.commands.impl.VolumeUpCommand;

import org.junit.Before;
import org.junit.Test;

public class CommandRegistryTest {

    private CommandRegistry registry;

    @Before
    public void setUp() {
        registry = new CommandRegistry(null);
    }

    @Test
    public void resolvesOpenNotificationsBeforeOpenApp() {
        CommandRegistry.MatchResult match = registry.resolve("abre notificaciones");
        assertNotNull(match);
        assertTrue(match.command instanceof OpenNotificationsCommand);
        assertEquals("", match.argument);
    }

    @Test
    public void resolvesOpenAppWithArgumentAndSynonyms() {
        CommandRegistry.MatchResult match1 = registry.resolve("abre WhatsApp");
        assertNotNull(match1);
        assertTrue(match1.command instanceof OpenAppCommand);
        assertEquals("whatsapp", match1.argument);

        CommandRegistry.MatchResult match2 = registry.resolve("Por favor inicia la calculadora");
        assertNotNull(match2);
        assertTrue(match2.command instanceof OpenAppCommand);
        assertEquals("la calculadora", match2.argument);
    }

    @Test
    public void resolvesVolumeCommandsWithSynonyms() {
        CommandRegistry.MatchResult up = registry.resolve("sube el volumen");
        assertNotNull(up);
        assertTrue(up.command instanceof VolumeUpCommand);

        CommandRegistry.MatchResult down = registry.resolve("menos volumen");
        assertNotNull(down);
        assertTrue(down.command instanceof VolumeDownCommand);
    }

    @Test
    public void resolvesAccessibilityNavigationAndTapText() {
        assertTrue(registry.resolve("ve atrás").command instanceof NavigateBackCommand);
        assertTrue(registry.resolve("pantalla de inicio").command instanceof NavigateHomeCommand);

        CommandRegistry.MatchResult tap = registry.resolve("toca el enviar");
        assertNotNull(tap);
        assertTrue(tap.command instanceof TapTextCommand);
        assertEquals("enviar", tap.argument);
    }

    @Test
    public void resolvesUtilityAndUnknownCommands() {
        assertTrue(registry.resolve("Qué hora es").command instanceof TellTimeCommand);
        assertTrue(registry.resolve("Nivel de batería").command instanceof BatteryStatusCommand);
        assertTrue(registry.resolve("cancela").command instanceof CancelCommand);
        assertNull(registry.resolve(""));
    }
}

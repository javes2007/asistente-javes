package com.example;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import android.content.Context;

import androidx.test.core.app.ApplicationProvider;

import com.example.accessibility.BlackAccessibilityService;
import com.example.commands.CommandExecutor;
import com.example.config.AssistantConfig;

import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;

@RunWith(RobolectricTestRunner.class)
@Config(sdk = 33)
public class AssistantRobolectricTest {

    @Test
    public void readsAppNameAndPersistsPicovoiceKey() {
        Context context = ApplicationProvider.getApplicationContext();
        assertEquals("Black Voice", context.getString(R.string.app_name));

        assertFalse(AssistantConfig.hasValidPicovoiceKey(context));
        AssistantConfig.savePicovoiceAccessKey(context, "test-free-key-123");
        assertTrue(AssistantConfig.hasValidPicovoiceKey(context));
        assertEquals("test-free-key-123", AssistantConfig.getPicovoiceAccessKey(context));
    }

    @Test
    public void accessibilityCommandsPromptSafelyWhenServiceInactive() {
        Context context = ApplicationProvider.getApplicationContext();
        assertFalse(BlackAccessibilityService.isServiceActive(context));

        CommandExecutor executor = new CommandExecutor(context, null);
        assertEquals("Activa el servicio de accesibilidad", executor.executeTranscript("ve atrás"));
        assertEquals("Activa el servicio de accesibilidad", executor.executeTranscript("ve a inicio"));
        assertEquals("Activa el servicio de accesibilidad", executor.executeTranscript("abre notificaciones"));
        assertEquals("Activa el servicio de accesibilidad", executor.executeTranscript("toca enviar"));
        executor.release();
    }
}

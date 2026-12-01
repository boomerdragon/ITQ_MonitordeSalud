package com.itq.monitordesalud;

import android.content.Context;

import androidx.test.platform.app.InstrumentationRegistry;
import androidx.test.ext.junit.runners.AndroidJUnit4;

import org.junit.Test;
import org.junit.runner.RunWith;

import static org.junit.Assert.*;

/**
 * Prueba instrumentada ejecutada directamente en un dispositivo o emulador Android real.
 *
 * @see <a href="http://d.android.com/tools/testing">Documentacion de testing en Android</a>
 */
@RunWith(AndroidJUnit4.class)
public class ExampleInstrumentedTest {
    @Test
    public void useAppContext() {
        // Contexto de la aplicacion bajo prueba.
        Context appContext = InstrumentationRegistry.getInstrumentation().getTargetContext();
        assertEquals("com.itq.monitordesalud", appContext.getPackageName());
    }
}

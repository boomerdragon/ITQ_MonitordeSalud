package com.itq.monitordesalud;

import static org.junit.Assert.assertEquals;

import com.itq.monitordesalud.data.repository.SaludRepository;

import org.junit.Test;

/**
 * Pruebas unitarias para la contabilidad de pasos y calculos biometricos en {@link SaludRepository}.
 * <p>
 * Verifica la logica pura de deltas de sensores, recuperacion tras reinicio del dispositivo (boot)
 * y conversion de pasos a distancia (km) y calorias (kcal).
 * </p>
 *
 * @author ITQ - Monitor de Salud
 */
public class StepAccountingTest {

    /**
     * Verifica que la primera lectura absoluta del sensor (-1f en preferencias) establezca la linea base sin contar deltas falsos.
     */
    @Test
    public void firstSensorReadingSetsBaselineWithZeroDelta() {
        assertEquals(0, SaludRepository.computeStepCounterDelta(-1f, 4500f));
    }

    /**
     * Verifica que lecturas subsecuentes del sensor retornen la diferencia neta incremental.
     */
    @Test
    public void subsequentSensorReadingsReturnIncrementalDelta() {
        assertEquals(25, SaludRepository.computeStepCounterDelta(4500f, 4525f));
    }

    /**
     * Verifica que si el telefono se reinicia y el contador de hardware vuelve a 0, se reconozca el nuevo acumulado desde 0.
     */
    @Test
    public void rebootResetsSensorAndCountsFromZero() {
        assertEquals(12, SaludRepository.computeStepCounterDelta(4525f, 12f));
    }

    /**
     * Verifica la precision matematica de las formulas de distancia (0.75m por paso) y calorias (0.04 kcal por paso).
     */
    @Test
    public void distanceAndCaloriesAreComputedFromSteps() {
        assertEquals(7.5, SaludRepository.computeDistanceKm(10000), 0.001);
        assertEquals(400.0, SaludRepository.computeCaloriesKcal(10000), 0.001);
    }
}


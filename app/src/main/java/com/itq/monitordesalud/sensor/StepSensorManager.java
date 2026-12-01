package com.itq.monitordesalud.sensor;

import android.content.Context;
import android.hardware.Sensor;
import android.hardware.SensorEvent;
import android.hardware.SensorEventListener;
import android.hardware.SensorManager;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import com.itq.monitordesalud.data.repository.SaludRepository;

/**
 * Gestor de sensores de movimiento que abstrae la captura de pasos del dispositivo.
 * <p>
 * Implementa la interfaz {@link SensorEventListener} para escuchar eventos del sistema Android.
 * </p>
 * <h3>Estrategia de Sensores (RF-01 y RF-02):</h3>
 * <ol>
 *   <li><b>Modo Primario ({@code Sensor.TYPE_STEP_COUNTER}):</b> Si el dispositivo cuenta con sensor de hardware
 *       dedicado, se utiliza directamente. Este sensor es sumamente eficiente en consumo de bateria y cuenta pasos acumulados.</li>
 *   <li><b>Modo Respaldo ({@code Sensor.TYPE_ACCELEROMETER}):</b> Si el hardware dedicado no esta disponible (por ejemplo en emuladores
 *       antiguos o ciertos telefonos gama baja), se activa un algoritmo propio basado en procesamiento digital de senales.</li>
 * </ol>
 * <h3>Algoritmo de Respaldo con Acelerometro:</h3>
 * <ul>
 *   <li><b>Filtro Pasa-Bajas (Low-pass filter):</b> Aisla el vector de gravedad constante {@code g} usando $\alpha = 0.8$.</li>
 *   <li><b>Aceleracion Lineal Dinamica:</b> Substrae la gravedad de la lectura cruda ($A_{lin} = A_{raw} - g$).</li>
 *   <li><b>Norma Euclidiana:</b> Calcula la magnitud escalar de la aceleracion $\|A\| = \sqrt{X^2 + Y^2 + Z^2}$.</li>
 *   <li><b>Deteccion de Picos y Anti-Rebote (Debounce):</b> Registra un paso cuando la magnitud supera el umbral alto
 *       ({@code 2.6 m/s^2}), requiere regresar por debajo del umbral bajo ({@code 1.0 m/s^2}) y exige un intervalo
 *       minimo entre pasos de 260 ms (~3.8 pasos/seg maximo).</li>
 * </ul>
 *
 * @author ITQ - Monitor de Salud
 */
public class StepSensorManager implements SensorEventListener {

    /** Enumeracion que representa el modo de funcionamiento actual del sensor. */
    public enum SensorMode {
        /** Sensor fisico dedicado a conteo de pasos disponible. */
        STEP_COUNTER,
        /** Algoritmo de respaldo mediante acelerometro de 3 ejes. */
        ACCELEROMETER_FALLBACK,
        /** Ningun sensor compatible encontrado en el dispositivo. */
        UNAVAILABLE
    }

    /** Factor alpha para el filtro pasa-bajas de gravedad (IIR filter). */
    private static final float GRAVITY_ALPHA = 0.8f;

    /** Umbral superior de aceleracion dinamica para detectar el impacto de una zancada (m/s^2). */
    private static final float STEP_HIGH_THRESHOLD = 2.6f;

    /** Umbral inferior de aceleracion dinamica para restablecer el estado del detector. */
    private static final float STEP_LOW_THRESHOLD = 1.0f;

    /** Tiempo minimo de anti-rebote (debounce) en nanosegundos (260 ms). */
    private static final long MIN_STEP_INTERVAL_NS = 260_000_000L;

    private final SensorManager sensorManager;
    private final SaludRepository repository;

    @Nullable
    private final Sensor stepCounterSensor;
    @Nullable
    private final Sensor accelerometerSensor;
    private final SensorMode activeMode;

    private boolean isRegistered = false;
    private int currentSamplingPeriodUs = -1;

    // Estado interno del filtro de acelerometro (RF-02)
    private boolean gravityInitialized = false;
    private final float[] gravity = new float[3];
    private boolean aboveStepThreshold = false;
    private long lastStepTimestampNs = 0L;

    /**
     * Inicializa el gestor de sensores identificando las capacidades del hardware del telefono.
     *
     * @param context Contexto de Android.
     */
    public StepSensorManager(@NonNull Context context) {
        Context appContext = context.getApplicationContext();
        this.sensorManager = (SensorManager) appContext.getSystemService(Context.SENSOR_SERVICE);
        this.repository = SaludRepository.getInstance(appContext);

        if (sensorManager != null) {
            this.stepCounterSensor = sensorManager.getDefaultSensor(Sensor.TYPE_STEP_COUNTER);
            this.accelerometerSensor = sensorManager.getDefaultSensor(Sensor.TYPE_ACCELEROMETER);
        } else {
            this.stepCounterSensor = null;
            this.accelerometerSensor = null;
        }

        if (stepCounterSensor != null) {
            this.activeMode = SensorMode.STEP_COUNTER;
        } else if (accelerometerSensor != null) {
            this.activeMode = SensorMode.ACCELEROMETER_FALLBACK;
        } else {
            this.activeMode = SensorMode.UNAVAILABLE;
        }
    }

    /**
     * Retorna el modo activo del sensor (STEP_COUNTER, ACCELEROMETER_FALLBACK o UNAVAILABLE).
     *
     * @return {@link SensorMode} en uso.
     */
    @NonNull
    public SensorMode getActiveMode() {
        return activeMode;
    }

    /**
     * Registra el oyente de sensores en el sistema Android con la tasa de muestreo especificada.
     *
     * @param samplingPeriodUs Tasa de muestreo (Ej. {@link SensorManager#SENSOR_DELAY_NORMAL} o {@link SensorManager#SENSOR_DELAY_UI}).
     * @return {@code true} si se registro con exito; {@code false} si los sensores no estan disponibles.
     */
    public boolean start(int samplingPeriodUs) {
        if (sensorManager == null || activeMode == SensorMode.UNAVAILABLE) {
            return false;
        }
        if (isRegistered && currentSamplingPeriodUs == samplingPeriodUs) {
            return true;
        }
        if (isRegistered) {
            stop();
        }

        Sensor targetSensor = activeMode == SensorMode.STEP_COUNTER
                ? stepCounterSensor
                : accelerometerSensor;
        if (targetSensor == null) {
            return false;
        }

        boolean registered = sensorManager.registerListener(this, targetSensor, samplingPeriodUs);
        if (registered) {
            isRegistered = true;
            currentSamplingPeriodUs = samplingPeriodUs;
        }
        return registered;
    }

    /**
     * Desregistra el oyente de sensores del sistema para ahorrar bateria cuando la app pasa a segundo plano
     * o cuando el servicio continuo asume el control.
     */
    public void stop() {
        if (sensorManager != null && isRegistered) {
            sensorManager.unregisterListener(this);
        }
        isRegistered = false;
        currentSamplingPeriodUs = -1;
        gravityInitialized = false;
        aboveStepThreshold = false;
    }

    /**
     * Callback invocado por Android cuando hay nuevas lecturas del sensor.
     *
     * @param event Evento con valores y tipo de sensor.
     */
    @Override
    public void onSensorChanged(SensorEvent event) {
        if (event == null || event.values == null || event.values.length == 0) {
            return;
        }
        int type = event.sensor.getType();
        if (type == Sensor.TYPE_STEP_COUNTER) {
            repository.onHardwareStepCounterReading(event.values[0]);
        } else if (type == Sensor.TYPE_ACCELEROMETER && event.values.length >= 3) {
            processAccelerometerSample(event.values[0], event.values[1], event.values[2], event.timestamp);
        }
    }

    @Override
    public void onAccuracyChanged(Sensor sensor, int accuracy) {
        // No se requiere ninguna accion ante cambio de precision
    }

    /**
     * Procesa una muestra del acelerometro utilizando un filtro de gravedad y un detector de picos por norma euclidiana.
     *
     * @param x Lectura cruda en eje X.
     * @param y Lectura cruda en eje Y.
     * @param z Lectura cruda en eje Z.
     * @param timestampNs Estampa de tiempo del evento en nanosegundos.
     */
    private void processAccelerometerSample(float x, float y, float z, long timestampNs) {
        if (!gravityInitialized) {
            gravity[0] = x;
            gravity[1] = y;
            gravity[2] = z;
            gravityInitialized = true;
            return;
        }

        // Filtro pasa-bajas para aislar gravedad y medir aceleracion dinamica lineal
        gravity[0] = GRAVITY_ALPHA * gravity[0] + (1f - GRAVITY_ALPHA) * x;
        gravity[1] = GRAVITY_ALPHA * gravity[1] + (1f - GRAVITY_ALPHA) * y;
        gravity[2] = GRAVITY_ALPHA * gravity[2] + (1f - GRAVITY_ALPHA) * z;

        float linX = x - gravity[0];
        float linY = y - gravity[1];
        float linZ = z - gravity[2];

        // Norma euclidiana del vector dinamico ||A|| = sqrt(X^2 + Y^2 + Z^2)
        double magnitude = Math.sqrt(linX * linX + linY * linY + linZ * linZ);

        if (!aboveStepThreshold && magnitude > STEP_HIGH_THRESHOLD) {
            if (timestampNs - lastStepTimestampNs >= MIN_STEP_INTERVAL_NS) {
                aboveStepThreshold = true;
                lastStepTimestampNs = timestampNs;
                repository.onAccelerometerStepDetected(1);
            }
        } else if (aboveStepThreshold && magnitude < STEP_LOW_THRESHOLD) {
            aboveStepThreshold = false;
        }
    }
}


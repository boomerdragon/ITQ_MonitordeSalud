package com.itq.monitordesalud.data.prefs;

import android.content.Context;
import android.content.SharedPreferences;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

/**
 * Gestor de almacenamiento liviano de preferencias mediante {@link SharedPreferences}.
 * <p>
 * Se encarga de guardar configuraciones del usuario y estados del sensor que no requieren una tabla SQL:
 * <ul>
 *   <li>Meta diaria de pasos personalizable (por defecto 10,000 pasos).</li>
 *   <li>Ultima lectura acumulada del sensor de hardware {@code TYPE_STEP_COUNTER} para calcular deltas.</li>
 *   <li>Ultima fecha en la que se emitio una notificacion de meta cumplida (evita notificaciones duplicadas por dia).</li>
 *   <li>Estado del switch de monitoreo en segundo plano (Foreground Service).</li>
 * </ul>
 * </p>
 *
 * @author ITQ - Monitor de Salud
 */
public class StepPreferences {

    private static final String PREFS_NAME = "salud_step_prefs";
    private static final String KEY_DAILY_GOAL = "daily_goal";
    private static final String KEY_LAST_SENSOR_TOTAL = "last_sensor_total";
    private static final String KEY_LAST_NOTIFIED_DATE = "last_notified_date";
    private static final String KEY_BACKGROUND_ENABLED = "background_tracking_enabled";

    /** Valor por defecto para la meta diaria de pasos si el usuario no la ha modificado. */
    public static final int DEFAULT_DAILY_GOAL = 10000;

    private final SharedPreferences prefs;

    /**
     * Constructor que obtiene SharedPreferences del contexto de la aplicacion.
     *
     * @param context Contexto de Android.
     */
    public StepPreferences(@NonNull Context context) {
        this.prefs = context.getApplicationContext().getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
    }

    /**
     * Obtiene la meta diaria de pasos guardada.
     *
     * @return Meta de pasos (o {@value #DEFAULT_DAILY_GOAL} por defecto).
     */
    public int getDailyGoal() {
        return prefs.getInt(KEY_DAILY_GOAL, DEFAULT_DAILY_GOAL);
    }

    /**
     * Guarda una nueva meta diaria de pasos validando que sea al menos 1 paso.
     *
     * @param goal Nueva meta deseada por el usuario.
     */
    public void setDailyGoal(int goal) {
        prefs.edit().putInt(KEY_DAILY_GOAL, Math.max(1, goal)).apply();
    }

    /**
     * Obtiene la ultima lectura del sensor hardware desde el inicio del dispositivo.
     *
     * @return Lectura guardada o {@code -1f} si es la primera lectura registrada.
     */
    public float getLastSensorTotal() {
        return prefs.getFloat(KEY_LAST_SENSOR_TOTAL, -1f);
    }

    /**
     * Guarda la lectura actual del sensor hardware {@code TYPE_STEP_COUNTER}.
     *
     * @param total Valor total acumulado del sensor desde el boot.
     */
    public void setLastSensorTotal(float total) {
        prefs.edit().putFloat(KEY_LAST_SENSOR_TOTAL, total).apply();
    }

    /**
     * Obtiene la ultima fecha (YYYY-MM-DD) en la que se le notifico al usuario la meta alcanzada.
     *
     * @return Cadena de fecha o {@code null} si nunca ha sido notificado.
     */
    @Nullable
    public String getLastNotifiedDate() {
        return prefs.getString(KEY_LAST_NOTIFIED_DATE, null);
    }

    /**
     * Guarda la fecha del dia en que se mostro la notificacion de exito de meta.
     *
     * @param dateId Identificador de fecha (YYYY-MM-DD).
     */
    public void setLastNotifiedDate(@NonNull String dateId) {
        prefs.edit().putString(KEY_LAST_NOTIFIED_DATE, dateId).apply();
    }

    /**
     * Indica si el rastreo continuo en segundo plano esta activado por el usuario.
     *
     * @return {@code true} si esta activo; {@code false} en caso contrario.
     */
    public boolean isBackgroundTrackingEnabled() {
        return prefs.getBoolean(KEY_BACKGROUND_ENABLED, true);
    }

    /**
     * Actualiza la preferencia del servicio en segundo plano.
     *
     * @param enabled {@code true} para habilitar, {@code false} para deshabilitar.
     */
    public void setBackgroundTrackingEnabled(boolean enabled) {
        prefs.edit().putBoolean(KEY_BACKGROUND_ENABLED, enabled).apply();
    }
}


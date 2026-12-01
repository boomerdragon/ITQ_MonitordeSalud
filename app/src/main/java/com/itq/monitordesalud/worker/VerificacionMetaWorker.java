package com.itq.monitordesalud.worker;

import android.content.Context;

import androidx.annotation.NonNull;
import androidx.work.Constraints;
import androidx.work.ExistingPeriodicWorkPolicy;
import androidx.work.PeriodicWorkRequest;
import androidx.work.WorkManager;
import androidx.work.Worker;
import androidx.work.WorkerParameters;

import com.itq.monitordesalud.data.local.PasoEntity;
import com.itq.monitordesalud.data.repository.SaludRepository;
import com.itq.monitordesalud.notification.NotificationHelper;

import java.util.concurrent.TimeUnit;

/**
 * Worker periodico de {@link WorkManager} encargado de la verificacion de metas y volcado seguro de datos.
 * <p>
 * Se ejecuta de manera diferible en segundo plano (cada 12 horas) respetando restricciones del sistema
 * como estado de bateria ({@code setRequiresBatteryNotLow(true)}).
 * </p>
 * <h3>Tareas realizadas:</h3>
 * <ul>
 *   <li>Persiste sincronicamente cualquier paso pendiente acumulado en memoria hacia la base de datos Room.</li>
 *   <li>Verifica si el conteo de pasos del dia actual supero la meta configurada.</li>
 *   <li>Si la meta fue alcanzada y no se ha notificado previamente en el dia, emite la notificacion de felicitacion.</li>
 * </ul>
 *
 * @author ITQ - Monitor de Salud
 */
public class VerificacionMetaWorker extends Worker {

    /** Nombre unico del trabajo periodico registrado en {@link WorkManager}. */
    public static final String UNIQUE_WORK_NAME = "VerificacionMetaDiaria";

    /**
     * Constructor requerido por la arquitectura de WorkManager.
     *
     * @param context Contexto de la aplicacion.
     * @param workerParams Parametros de ejecucion del trabajo.
     */
    public VerificacionMetaWorker(@NonNull Context context, @NonNull WorkerParameters workerParams) {
        super(context, workerParams);
    }

    @NonNull
    @Override
    public Result doWork() {
        Context appContext = getApplicationContext();
        SaludRepository repository = SaludRepository.getInstance(appContext);

        PasoEntity todayPaso = repository.flushAndGetTodaySync();
        int dailyGoal = repository.getDailyGoalValue();

        if (todayPaso != null && todayPaso.getPasosAcumulados() >= dailyGoal) {
            String fechaId = todayPaso.getFechaId();
            if (!repository.hasAlreadyNotifiedToday(fechaId)) {
                NotificationHelper.showGoalReachedNotification(
                        appContext,
                        todayPaso.getPasosAcumulados(),
                        dailyGoal
                );
                repository.markGoalNotifiedToday(fechaId);
            }
        }

        return Result.success();
    }

    /**
     * Programa el trabajo periodico de 12 horas con WorkManager si no ha sido programado con anterioridad.
     *
     * @param context Contexto de Android.
     */
    public static void schedule(@NonNull Context context) {
        Constraints restricciones = new Constraints.Builder()
                .setRequiresBatteryNotLow(true)
                .build();

        PeriodicWorkRequest metaCheckRequest =
                new PeriodicWorkRequest.Builder(VerificacionMetaWorker.class, 12, TimeUnit.HOURS)
                        .setConstraints(restricciones)
                        .build();

        WorkManager.getInstance(context.getApplicationContext()).enqueueUniquePeriodicWork(
                UNIQUE_WORK_NAME,
                ExistingPeriodicWorkPolicy.KEEP,
                metaCheckRequest
        );
    }
}


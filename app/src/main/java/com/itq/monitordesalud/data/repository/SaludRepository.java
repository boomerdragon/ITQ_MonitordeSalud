package com.itq.monitordesalud.data.repository;

import android.content.Context;

import androidx.annotation.NonNull;
import androidx.annotation.WorkerThread;
import androidx.lifecycle.LiveData;
import androidx.lifecycle.MutableLiveData;

import com.google.firebase.firestore.DocumentSnapshot;
import com.google.firebase.firestore.FirebaseFirestore;
import com.google.firebase.firestore.SetOptions;
import com.itq.monitordesalud.data.auth.FirebaseAuthManager;
import com.itq.monitordesalud.data.local.AppDatabase;
import com.itq.monitordesalud.data.local.PasoDao;
import com.itq.monitordesalud.data.local.PasoEntity;
import com.itq.monitordesalud.data.prefs.StepPreferences;

import java.time.LocalDate;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

/**
 * Repositorio central de datos que implementa el patron <b>Single Source of Truth (SSOT)</b>.
 * <p>
 * Coordina la lectura de sensores de hardware, calculos biometricos (distancia y calorias),
 * la persistencia en base de datos Room, preferencias del usuario y sincronizacion
 * bidireccional en la nube mediante Cloud Firestore.
 * </p>
 * <h3>Responsabilidades clave:</h3>
 * <ul>
 *   <li><b>Calculo de deltas de pasos:</b> Procesa lecturas acumulativas de {@code TYPE_STEP_COUNTER}
 *       gestionando reinicios del dispositivo (cuando el contador vuelve a 0).</li>
 *   <li><b>Optimizacion de escrituras (RF-03):</b> Mantiene un bufer en memoria y realiza escrituras por lotes
 *       (cada 1,000 pasos, al alcanzar la meta diaria o en cambios de medianoche).</li>
 *   <li><b>Sincronizacion en la nube (Firestore):</b> Envia copias respaldadas a {@code users/{uid}/registro_pasos/{fechaId}}
 *       y descarga el historial del usuario cuando este inicia sesion.</li>
 *   <li><b>Cambio de medianoche:</b> Detecta el paso a un nuevo dia (00:00 h YYYY-MM-DD), persiste el registro
 *       anterior y reinicia el conteo diario a 0.</li>
 *   <li><b>Hilos de ejecucion (Threading):</b> Ejecuta todas las operaciones I/O en un {@link ExecutorService}
 *       de un solo hilo para evitar condiciones de carrera (Race Conditions).</li>
 * </ul>
 *
 * @author ITQ - Monitor de Salud
 */
public class SaludRepository {

    /** Umbral de pasos pendientes para volcar (flush) escrituras en lote a Room. */
    public static final int BATCH_PERSIST_THRESHOLD = 100;

    /** Factor de conversion biometrico: 0.75 metros promedio por paso. */
    private static final double METERS_PER_STEP = 0.75;

    /** Factor de conversion energetico: 0.04 kilocalorias promedio por paso. */
    private static final double KCAL_PER_STEP = 0.04;

    /** Instancia Singleton del repositorio. */
    private static volatile SaludRepository instance;

    private final PasoDao pasoDao;
    private final StepPreferences preferences;
    private final ExecutorService ioExecutor;
    private final FirebaseAuthManager authManager;
    private final FirebaseFirestore firestore;

    private final MutableLiveData<PasoEntity> todayPasoLiveData = new MutableLiveData<>();
    private final MutableLiveData<Integer> dailyGoalLiveData = new MutableLiveData<>();
    private final MutableLiveData<Boolean> serviceRunningLiveData = new MutableLiveData<>(false);

    /** Registro de pasos del dia actual guardado en memoria cache. */
    private PasoEntity cachedTodayPaso;

    /** Contador de pasos acumulados pendientes por guardar en disco (Room). */
    private int pendingStepsSinceLastSave = 0;

    /** Ultimo ID de usuario autenticado conocido para detectar cambios de cuenta. */
    private String lastKnownUserId = null;

    /**
     * Constructor privado del Repositorio (Patron Singleton).
     *
     * @param context Contexto de la aplicacion.
     */
    private SaludRepository(@NonNull Context context) {
        Context appContext = context.getApplicationContext();
        this.pasoDao = AppDatabase.getInstance(appContext).pasoDao();
        this.preferences = new StepPreferences(appContext);
        this.ioExecutor = Executors.newSingleThreadExecutor();
        this.authManager = FirebaseAuthManager.getInstance();
        this.firestore = FirebaseFirestore.getInstance();
        this.dailyGoalLiveData.setValue(preferences.getDailyGoal());

        authManager.getCurrentUserLiveData().observeForever(user -> {
            String newUid = user != null ? user.getUid() : null;
            if (newUid == null) {
                lastKnownUserId = null;
                ioExecutor.execute(() -> {
                    pasoDao.deleteAll();
                    cachedTodayPaso = null;
                    pendingStepsSinceLastSave = 0;
                    preferences.setDailyGoal(StepPreferences.DEFAULT_DAILY_GOAL);
                    dailyGoalLiveData.postValue(StepPreferences.DEFAULT_DAILY_GOAL);
                    ensureTodayLoadedLocked();
                });
            } else if (!newUid.equals(lastKnownUserId)) {
                lastKnownUserId = newUid;
                ioExecutor.execute(() -> {
                    pasoDao.deleteAll();
                    cachedTodayPaso = null;
                    pendingStepsSinceLastSave = 0;
                    downloadCloudHistory(newUid);
                });
            }
        });

        ioExecutor.execute(this::ensureTodayLoadedLocked);
    }

    /**
     * Obtiene la instancia Singleton global de {@link SaludRepository}.
     *
     * @param context Contexto de Android.
     * @return Instancia unica de {@link SaludRepository}.
     */
    @NonNull
    public static SaludRepository getInstance(@NonNull Context context) {
        if (instance == null) {
            synchronized (SaludRepository.class) {
                if (instance == null) {
                    instance = new SaludRepository(context);
                }
            }
        }
        return instance;
    }

    /**
     * Retorna el flujo observable {@link LiveData} con la entidad del dia actual.
     *
     * @return Observable {@link LiveData} con {@link PasoEntity}.
     */
    @NonNull
    public LiveData<PasoEntity> getTodayPaso() {
        return todayPasoLiveData;
    }

    /**
     * Retorna el flujo observable de Room con el historial de los ultimos 7 dias.
     *
     * @return Observable {@link LiveData} con la lista de entidades.
     */
    @NonNull
    public LiveData<List<PasoEntity>> getUltimosSieteDias() {
        return pasoDao.getUltimosSieteDias();
    }

    /**
     * Retorna el flujo observable con la meta diaria actual.
     *
     * @return Observable {@link LiveData} con el entero de la meta.
     */
    @NonNull
    public LiveData<Integer> getDailyGoal() {
        return dailyGoalLiveData;
    }

    /**
     * Observa si el {@code StepTrackingService} (Foreground Service) esta corriendo.
     *
     * @return Observable {@link LiveData} booleano.
     */
    @NonNull
    public LiveData<Boolean> isServiceRunning() {
        return serviceRunningLiveData;
    }

    /**
     * Consulta sincrona sobre si el servicio en segundo plano esta corriendo actualmente.
     *
     * @return {@code true} si esta en ejecucion; {@code false} de lo contrario.
     */
    public boolean isServiceRunningNow() {
        Boolean value = serviceRunningLiveData.getValue();
        return Boolean.TRUE.equals(value);
    }

    /**
     * Actualiza el estado del servicio en segundo plano en la interfaz y observadores.
     *
     * @param running Estado actual del servicio.
     */
    public void setServiceRunning(boolean running) {
        serviceRunningLiveData.postValue(running);
    }

    /**
     * Verifica si el monitoreo continuo en segundo plano esta activado en SharedPreferences.
     */
    public boolean isBackgroundTrackingEnabled() {
        return preferences.isBackgroundTrackingEnabled();
    }

    /**
     * Guarda la preferencia del usuario respecto al monitoreo continuo.
     */
    public void setBackgroundTrackingEnabled(boolean enabled) {
        preferences.setBackgroundTrackingEnabled(enabled);
    }

    /**
     * Obtiene el valor entero de la meta diaria directamente desde SharedPreferences.
     */
    public int getDailyGoalValue() {
        return preferences.getDailyGoal();
    }

    /**
     * Actualiza la meta diaria de pasos, reevalua si el dia actual cumplio la meta y persiste el cambio.
     *
     * @param newGoal Nueva meta establecida por el usuario.
     */
    public void setDailyGoal(int newGoal) {
        int sanitized = Math.max(1, newGoal);
        preferences.setDailyGoal(sanitized);
        dailyGoalLiveData.postValue(sanitized);
        syncGoalToCloud(sanitized);
        ioExecutor.execute(() -> {
            ensureTodayLoadedLocked();
            if (cachedTodayPaso != null) {
                cachedTodayPaso.setMetaAlcanzada(cachedTodayPaso.getPasosAcumulados() >= sanitized);
                cachedTodayPaso.setLastUpdatedAt(System.currentTimeMillis());
                pasoDao.insertOrUpdate(cachedTodayPaso);
                pendingStepsSinceLastSave = 0;
                todayPasoLiveData.postValue(cachedTodayPaso.copy());
            }
        });
    }

    /**
     * Procesa la lectura acumulada del sensor hardware {@code Sensor.TYPE_STEP_COUNTER} (pasos desde el ultimo boot).
     * <p>
     * Aplica el calculo de deltas considerando reajustes por reinicios del telefono celular.
     * </p>
     *
     * @param rawStepsSinceBoot Lectura directa del evento del sensor en punto flotante.
     */
    public void onHardwareStepCounterReading(float rawStepsSinceBoot) {
        if (rawStepsSinceBoot < 0f) {
            return;
        }
        ioExecutor.execute(() -> {
            float lastTotal = preferences.getLastSensorTotal();
            int delta = computeStepCounterDelta(lastTotal, rawStepsSinceBoot);
            if (lastTotal < 0f || rawStepsSinceBoot < lastTotal || delta > 0) {
                preferences.setLastSensorTotal(rawStepsSinceBoot);
            }

            if (delta > 0) {
                applyStepDeltaLocked(delta);
            } else {
                ensureTodayLoadedLocked();
            }
        });
    }

    /**
     * Procesa incrementos de pasos detectados por el algoritmo alternativo con {@code Sensor.TYPE_ACCELEROMETER}.
     *
     * @param steps Numero de pasos detectados (tipicamente 1 paso).
     */
    public void onAccelerometerStepDetected(int steps) {
        if (steps <= 0) {
            return;
        }
        ioExecutor.execute(() -> applyStepDeltaLocked(steps));
    }

    /**
     * Revisa si ha cambiado la fecha del sistema (00:00 h) y reinicia el contexto del dia actual si aplica.
     */
    public void refreshTodayIfDateChanged() {
        ioExecutor.execute(this::ensureTodayLoadedLocked);
    }

    /**
     * Fuerza la escritura asincrona de los pasos acumulados pendientes hacia la base de datos Room.
     */
    public void flushPendingStepsAsync() {
        ioExecutor.execute(this::flushPendingStepsLocked);
    }

    /**
     * Guarda sincrónicamente los datos en memoria hacia Room y retorna la entidad actualizada.
     * Utilizado principalmente por {@link com.itq.monitordesalud.worker.VerificacionMetaWorker}.
     *
     * @return Instancia de {@link PasoEntity} sincronizada.
     */
    @WorkerThread
    public PasoEntity flushAndGetTodaySync() {
        Callable<PasoEntity> task = () -> {
            ensureTodayLoadedLocked();
            flushPendingStepsLocked();
            String todayId = currentDateId();
            PasoEntity fromDb = pasoDao.getRegistroHoySync(todayId);
            return fromDb != null ? fromDb : (cachedTodayPaso != null ? cachedTodayPaso.copy() : new PasoEntity(todayId));
        };
        Future<PasoEntity> future = ioExecutor.submit(task);
        try {
            return future.get();
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return new PasoEntity(currentDateId());
        } catch (ExecutionException e) {
            return new PasoEntity(currentDateId());
        }
    }

    /**
     * Verifica si ya se emitio la notificacion de meta cumplida para la fecha dada.
     *
     * @param dateId Identificador de fecha (YYYY-MM-DD).
     * @return {@code true} si ya se notifico hoy; {@code false} de lo contrario.
     */
    public boolean hasAlreadyNotifiedToday(@NonNull String dateId) {
        return dateId.equals(preferences.getLastNotifiedDate());
    }

    /**
     * Marca la fecha del dia como notificada para no duplicar alertas de felicitacion.
     *
     * @param dateId Identificador de fecha (YYYY-MM-DD).
     */
    public void markGoalNotifiedToday(@NonNull String dateId) {
        preferences.setLastNotifiedDate(dateId);
    }

    /**
     * Asegura que la cache interna {@code cachedTodayPaso} corresponda a la fecha actual del sistema.
     * Si detecta un cambio de dia, vuelca el dia anterior en Room y crea/carga la entidad de hoy.
     */
    private void ensureTodayLoadedLocked() {
        String todayId = currentDateId();
        if (cachedTodayPaso != null && todayId.equals(cachedTodayPaso.getFechaId())) {
            if (todayPasoLiveData.getValue() == null) {
                todayPasoLiveData.postValue(cachedTodayPaso.copy());
            }
            return;
        }

        // Si hubo cambio de dia (00:00 h), persistir el dia anterior antes de cambiar
        if (cachedTodayPaso != null && !todayId.equals(cachedTodayPaso.getFechaId())) {
            pasoDao.insertOrUpdate(cachedTodayPaso);
            pendingStepsSinceLastSave = 0;
        }

        PasoEntity existing = pasoDao.getRegistroHoySync(todayId);
        if (existing == null) {
            existing = new PasoEntity(todayId);
            pasoDao.insertOrUpdate(existing);
        }
        cachedTodayPaso = existing;
        pendingStepsSinceLastSave = 0;
        todayPasoLiveData.postValue(cachedTodayPaso.copy());
    }

    /**
     * Aplica un incremento de pasos al dia actual, recalcula distancia/calorias, emite a la UI
     * y determina si debe volcar a Room segun las reglas de batching.
     *
     * @param delta Cantidad de nuevos pasos a sumar.
     */
    private void applyStepDeltaLocked(int delta) {
        ensureTodayLoadedLocked();
        int dailyGoal = preferences.getDailyGoal();
        boolean wasGoalReached = cachedTodayPaso.isMetaAlcanzada();

        int updatedSteps = cachedTodayPaso.getPasosAcumulados() + delta;
        double updatedDistanceKm = computeDistanceKm(updatedSteps);
        double updatedCalories = computeCaloriesKcal(updatedSteps);
        boolean goalReachedNow = updatedSteps >= dailyGoal;

        cachedTodayPaso.setPasosAcumulados(updatedSteps);
        cachedTodayPaso.setDistanciaKm(updatedDistanceKm);
        cachedTodayPaso.setCaloriasKcal(updatedCalories);
        cachedTodayPaso.setMetaAlcanzada(goalReachedNow);
        cachedTodayPaso.setLastUpdatedAt(System.currentTimeMillis());

        pendingStepsSinceLastSave += delta;
        todayPasoLiveData.postValue(cachedTodayPaso.copy());

        // RF-03: persistir en Room cada 1,000 pasos acumulados, al superar la meta o al cambiar de dia
        if (pendingStepsSinceLastSave >= BATCH_PERSIST_THRESHOLD || (!wasGoalReached && goalReachedNow)) {
            flushPendingStepsLocked();
        }
    }

    /**
     * Escribe en Room los pasos acumulados pendientes si es mayor a 0 y sincroniza con Cloud Firestore.
     */
    private void flushPendingStepsLocked() {
        if (cachedTodayPaso != null) {
            if (pendingStepsSinceLastSave > 0) {
                pasoDao.insertOrUpdate(cachedTodayPaso);
                pendingStepsSinceLastSave = 0;
            }
            syncPasoToCloudLocked(cachedTodayPaso);
        }
    }

    /**
     * Sincroniza la entidad de pasos en la nube (Cloud Firestore) bajo la colección del usuario autenticado.
     */
    private void syncPasoToCloudLocked(@NonNull PasoEntity paso) {
        String uid = authManager.getUserId();
        if (uid == null) {
            return;
        }
        Map<String, Object> map = new HashMap<>();
        map.put("fechaId", paso.getFechaId());
        map.put("pasosAcumulados", paso.getPasosAcumulados());
        map.put("distanciaKm", paso.getDistanciaKm());
        map.put("caloriasKcal", paso.getCaloriasKcal());
        map.put("metaAlcanzada", paso.isMetaAlcanzada());
        map.put("lastUpdatedAt", paso.getLastUpdatedAt());

        firestore.collection("users")
                .document(uid)
                .collection("registro_pasos")
                .document(paso.getFechaId())
                .set(map, SetOptions.merge());
    }

    private void syncGoalToCloud(int goal) {
        String uid = authManager.getUserId();
        if (uid == null) {
            return;
        }
        Map<String, Object> map = new HashMap<>();
        map.put("dailyGoal", goal);
        firestore.collection("users")
                .document(uid)
                .set(map, SetOptions.merge());
    }

    /**
     * Descarga el historial guardado en Cloud Firestore e inserta o actualiza la base de datos local SQLite (Room).
     */
    private void downloadCloudHistory(@NonNull String uid) {
        firestore.collection("users")
                .document(uid)
                .get()
                .addOnSuccessListener(documentSnapshot -> {
                    if (documentSnapshot != null && documentSnapshot.exists()) {
                        Number cloudGoalNum = (Number) documentSnapshot.get("dailyGoal");
                        if (cloudGoalNum != null) {
                            int goalInt = cloudGoalNum.intValue();
                            preferences.setDailyGoal(goalInt);
                            dailyGoalLiveData.postValue(goalInt);
                        }
                    }
                });

        firestore.collection("users")
                .document(uid)
                .collection("registro_pasos")
                .get()
                .addOnSuccessListener(querySnapshot -> {
                    ioExecutor.execute(() -> {
                        if (querySnapshot != null && !querySnapshot.isEmpty()) {
                            for (DocumentSnapshot doc : querySnapshot.getDocuments()) {
                                String fechaId = doc.getString("fechaId");
                                Number pasosNum = (Number) doc.get("pasosAcumulados");
                                int pasos = pasosNum != null ? pasosNum.intValue() : 0;

                                Number distNum = (Number) doc.get("distanciaKm");
                                double dist = distNum != null ? distNum.doubleValue() : (pasos * 0.75 / 1000);

                                Number calNum = (Number) doc.get("caloriasKcal");
                                double cal = calNum != null ? calNum.doubleValue() : (pasos * 0.04);

                                Boolean meta = doc.getBoolean("metaAlcanzada");
                                boolean metaAlcanzada = meta != null ? meta : (pasos >= 10000);

                                Number lastUpdatedNum = (Number) doc.get("lastUpdatedAt");
                                long lastUpdated = lastUpdatedNum != null ? lastUpdatedNum.longValue() : System.currentTimeMillis();

                                if (fechaId != null) {
                                    PasoEntity entity = new PasoEntity(
                                            fechaId,
                                            pasos,
                                            dist,
                                            cal,
                                            metaAlcanzada,
                                            lastUpdated
                                    );
                                    pasoDao.insertOrUpdate(entity);
                                }
                            }
                        }
                        cachedTodayPaso = null;
                        ensureTodayLoadedLocked();
                    });
                });
    }

    /**
     * Algoritmo puro de calculo de delta para el sensor hardware {@code TYPE_STEP_COUNTER}.
     * <p>
     * Maneja casos especiales:
     * <ul>
     *   <li>Si {@code lastTotal < 0}, es el primer arranque: retorna 0.</li>
     *   <li>Si {@code rawStepsSinceBoot < lastTotal}, el dispositivo se reinicio (boot): retorna {@code rawStepsSinceBoot}.</li>
     *   <li>De lo contrario: retorna la diferencia {@code rawStepsSinceBoot - lastTotal}.</li>
     * </ul>
     * </p>
     *
     * @param lastTotal Ultimo valor absoluto guardado del sensor.
     * @param rawStepsSinceBoot Nuevo valor absoluto entregado por el evento del sensor.
     * @return Incremento neto de pasos (delta).
     */
    public static int computeStepCounterDelta(float lastTotal, float rawStepsSinceBoot) {
        if (rawStepsSinceBoot < 0f || lastTotal < 0f) {
            return 0;
        }
        if (rawStepsSinceBoot < lastTotal) {
            return Math.round(rawStepsSinceBoot);
        }
        return Math.round(rawStepsSinceBoot - lastTotal);
    }

    /**
     * Calcula la distancia estimada en kilometros a partir del numero de pasos.
     * Formula: {@code (pasos * 0.75 m) / 1000.0}
     *
     * @param steps Numero de pasos.
     * @return Distancia equivalente en km.
     */
    public static double computeDistanceKm(int steps) {
        return (Math.max(0, steps) * METERS_PER_STEP) / 1000.0;
    }

    /**
     * Calcula las calorias estimadas quemadas a partir del numero de pasos.
     * Formula: {@code pasos * 0.04 kcal}
     *
     * @param steps Numero de pasos.
     * @return Calorias quemadas en kcal.
     */
    public static double computeCaloriesKcal(int steps) {
        return Math.max(0, steps) * KCAL_PER_STEP;
    }

    /**
     * Retorna la cadena de fecha actual en formato ISO {@code YYYY-MM-DD}.
     *
     * @return Fecha del sistema como {@link String}.
     */
    @NonNull
    public static String currentDateId() {
        return LocalDate.now().toString();
    }
}


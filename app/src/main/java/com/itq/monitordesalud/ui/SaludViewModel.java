package com.itq.monitordesalud.ui;

import android.app.Application;

import androidx.annotation.NonNull;
import androidx.lifecycle.AndroidViewModel;
import androidx.lifecycle.LiveData;
import androidx.lifecycle.Transformations;

import com.google.firebase.auth.FirebaseUser;
import com.itq.monitordesalud.data.auth.FirebaseAuthManager;
import com.itq.monitordesalud.data.local.PasoEntity;
import com.itq.monitordesalud.data.repository.SaludRepository;

import java.util.List;

/**
 * ViewModel del patron MVVM para la pantalla principal de monitoreo de salud.
 * <p>
 * Hereda de {@link AndroidViewModel} para disponer de forma segura del contexto global de la aplicacion
 * sin provocar fugas de memoria (Memory Leaks) del ciclo de vida de la Activity.
 * </p>
 * <h3>Funcionalidad en la Arquitectura:</h3>
 * <ul>
 *   <li>Retiene el estado de la UI durante cambios de configuracion (como la rotacion de la pantalla).</li>
 *   <li>Expone datos inmutables hacia la Vista mediante flujos {@link LiveData}.</li>
 *   <li>Aplica transformaciones reactivas como {@link Transformations#map} para extraer el total de pasos de hoy.</li>
 * </ul>
 *
 * @author ITQ - Monitor de Salud
 */
public class SaludViewModel extends AndroidViewModel {

    private final SaludRepository repository;
    private final FirebaseAuthManager authManager;
    private final LiveData<PasoEntity> todayPaso;
    private final LiveData<Integer> todaySteps;
    private final LiveData<List<PasoEntity>> ultimosSieteDias;
    private final LiveData<Integer> dailyGoal;
    private final LiveData<Boolean> serviceRunning;

    /**
     * Constructor del ViewModel instanciado dinamicamente por la fabrica del ViewModelProvider.
     *
     * @param application Contexto global de la aplicacion.
     */
    public SaludViewModel(@NonNull Application application) {
        super(application);
        this.repository = SaludRepository.getInstance(application);
        this.authManager = FirebaseAuthManager.getInstance();
        this.todayPaso = repository.getTodayPaso();
        this.todaySteps = Transformations.map(todayPaso, paso -> paso != null ? paso.getPasosAcumulados() : 0);
        this.ultimosSieteDias = repository.getUltimosSieteDias();
        this.dailyGoal = repository.getDailyGoal();
        this.serviceRunning = repository.isServiceRunning();
    }

    @NonNull
    public LiveData<FirebaseUser> getCurrentUserLiveData() {
        return authManager.getCurrentUserLiveData();
    }

    public void signIn(@NonNull String email, @NonNull String password, @NonNull FirebaseAuthManager.OnAuthResultListener listener) {
        authManager.signIn(email, password, listener);
    }

    public void signUp(@NonNull String email, @NonNull String password, @NonNull FirebaseAuthManager.OnAuthResultListener listener) {
        authManager.signUp(email, password, listener);
    }

    public void signOut() {
        authManager.signOut();
    }

    /**
     * Retorna el flujo observable con el registro completo del dia de hoy.
     */
    @NonNull
    public LiveData<PasoEntity> getTodayPaso() {
        return todayPaso;
    }

    /**
     * Retorna el flujo observable transformado con la cantidad entera de pasos acumulados hoy.
     */
    @NonNull
    public LiveData<Integer> getTodaySteps() {
        return todaySteps;
    }

    /**
     * Retorna el flujo observable con los registros de los ultimos 7 dias para el RecyclerView e Historial.
     */
    @NonNull
    public LiveData<List<PasoEntity>> getUltimosSieteDias() {
        return ultimosSieteDias;
    }

    /**
     * Retorna el flujo observable con la meta diaria actual.
     */
    @NonNull
    public LiveData<Integer> getDailyGoal() {
        return dailyGoal;
    }

    /**
     * Retorna el flujo observable que indica si el Foreground Service se encuentra activo.
     */
    @NonNull
    public LiveData<Boolean> isServiceRunning() {
        return serviceRunning;
    }

    /**
     * Consulta sincrona sobre la ejecucion actual del servicio.
     */
    public boolean isServiceRunningNow() {
        return repository.isServiceRunningNow();
    }

    /**
     * Verifica si el monitoreo en segundo plano esta habilitado por el usuario.
     */
    public boolean isBackgroundTrackingEnabled() {
        return repository.isBackgroundTrackingEnabled();
    }

    /**
     * Modifica la preferencia de monitoreo en segundo plano.
     */
    public void setBackgroundTrackingEnabled(boolean enabled) {
        repository.setBackgroundTrackingEnabled(enabled);
    }

    /**
     * Establece una nueva meta diaria de pasos.
     */
    public void setDailyGoal(int goal) {
        repository.setDailyGoal(goal);
    }

    /**
     * Solicita al repositorio verificar si la fecha del sistema cambio (medianoche).
     */
    public void refreshDateIfNeeded() {
        repository.refreshTodayIfDateChanged();
    }

    /**
     * Solicita al repositorio guardar asincronicamente cualquier paso pendiente en Room.
     */
    public void flushPendingSteps() {
        repository.flushPendingStepsAsync();
    }
}


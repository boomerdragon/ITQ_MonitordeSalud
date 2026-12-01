# PRD — Documento de Requisitos de Producto: Monitor de Salud y Podómetro en Segundo Plano

## 1. Visión General del Producto y Propósito Técnico

### 1.1 Propósito
El **Monitor de Salud y Podómetro en Segundo Plano** es una aplicación móvil nativa para Android diseñada para capturar telemetría inercial de actividad física (conteo de pasos y distancia estimada) de manera continua, garantizando una alta eficiencia energética sin drenar la batería del dispositivo. La aplicación combina la lectura de sensores de hardware nativos (`SensorManager` con `TYPE_STEP_COUNTER` y `TYPE_ACCELEROMETER`), la ejecución de tareas periódicas garantizadas en segundo plano (`WorkManager`), la persistencia local reactiva con Room ORM y la visualización analítica de métricas semanales mediante gráficos interactivos (`MPAndroidChart`).

### 1.2 Justificación Técnica
A diferencia de las aplicaciones móviles convencionales que suspenden su operación al perder el foco en pantalla, las herramientas de salud y telemetría requieren operar con resiliencia en segundo plano. Este proyecto aborda los tres desafíos principales del desarrollo móvil avanzado:
1. **Eficiencia Energética en Hardware:** Monitoreo continuo de sensores sin mantener la CPU despierta de forma ininterrumpida (*WakeLocks* excesivos).
2. **Garantía de Procesamiento en Segundo Plano:** Uso de `WorkManager` y `Foreground Services` para realizar verificaciones periódicas de metas y consolidación de datos cada 12 horas, resistiendo al *Doze Mode* de Android.
3. **Visualización de Datos Compleja:** Integración de la librería `MPAndroidChart` para renderizar progresos diarios y semanales de forma fluida.

---

## 2. Arquitectura del Sistema y Patrones de Diseño

La arquitectura sigue el patrón oficial **MVVM (Model-View-ViewModel)** complementado con la estrategia **Single Source of Truth (SSOT)** y el procesamiento asíncrono en segundo plano.

* **Capa de Presentación (UI):** `MainActivity` con `RecyclerView` para registros históricos y un marco gráfico interconectado con `MPAndroidChart` (`BarChart` / `LineChart`).
* **Capa de Negocio (ViewModel & Repository):** `SaludViewModel` expone `LiveData<List<PasoEntity>>` y `LiveData<Integer>` (pasos del día actual). `SaludRepository` actúa como orquestador único entre la base de datos Room y los eventos de hardware.
* **Capa de Captura de Hardware (`SensorManager`):** Registra el listener del sensor `TYPE_STEP_COUNTER` (o en su defecto `TYPE_ACCELEROMETER` con cálculo vectorial) con retrasos adaptativos (`SENSOR_DELAY_UI` en primer plano y `SENSOR_DELAY_NORMAL` en segundo plano).
* **Capa de Procesamiento en Segundo Plano (`WorkManager`):** Programa un `PeriodicWorkRequest` ejecutado cada 12 horas con restricciones de conectividad y nivel de batería para verificar si el usuario ha alcanzado su meta diaria (p. ej. 10,000 pasos) y enviar una notificación local.

---

## 3. Requisitos Funcionales y Casos de Uso

| ID | Módulo | Requisito Funcional | Criterio de Aceptación |
| :--- | :--- | :--- | :--- |
| **RF-01** | Captura de Pasos | Lectura en tiempo real del sensor físico `TYPE_STEP_COUNTER`. | El contador se incrementa automáticamente con cada paso detectado por el chip de hardware del teléfono. |
| **RF-02** | Resiliencia Fallback | Detección de caída a `TYPE_ACCELEROMETER`. | Si el dispositivo no cuenta con sensor de pasos nativo, se activa un algoritmo de detección por acelerómetro basado en la norma euclidiana ($\|A\| = \sqrt{X^2 + Y^2 + Z^2}$). |
| **RF-03** | Persistencia Local | Guardado automático en base de datos Room. | Cada 1,000 pasos o al cambiar el día (00:00 h), las lecturas acumuladas se persisten localmente en SQLite mediante Room. |
| **RF-04** | Tareas en Background | Verificación periódica cada 12 horas con `WorkManager`. | Un `PeriodicWorkWorker` evalúa el avance del día y emite una notificación nativa si la meta diaria ha sido alcanzada. |
| **RF-05** | Gráficas Interactivas | Visualización de progreso semanal con `MPAndroidChart`. | Muestra una gráfica de barras con el histórico de los últimos 7 días, resaltando los días donde se superó el objetivo. |
| **RF-06** | Batería Defensiva | Desregistro de sensores al pausar la app si no hay Foreground Service. | Se desregistran los eventos pesados en `onPause()` o se delega la lectura al subsistema de bajo consumo del kernel de Android. |

---

## 4. Requisitos No Funcionales y Calidad de Software

* **Eficiencia Energética:** El impacto en la batería no debe superar el 3% de consumo diario.
* **Rendimiento de Interfaz (60 FPS):** El renderizado de las gráficas `MPAndroidChart` y las actualizaciones de texto no deben bloquear el hilo principal (*UI Thread*), precaviendo eventos ANR (*Application Not Responding*).
* **Compatibilidad de API:** Compatibilidad garantizada desde Android 8.0 (API Nivel 26) hasta Android 14+ (API Nivel 34).
* **Permisos Dinámicos:** Gestión de permisos en tiempo de ejecución para `ACTIVITY_RECOGNITION` (Android 10+) y `POST_NOTIFICATIONS` (Android 13+).

---

## 5. Esquema de Base de Datos Local (Room ORM)

### 5.1 Entidad `PasoEntity`
```java
@Entity(tableName = "registro_pasos")
public class PasoEntity {

    @PrimaryKey
    @NonNull
    private String fechaId; // Formato YYYY-MM-DD

    private int pasosAcumulados;
    private double distanciaKm;
    private double caloriasKcal;
    private boolean metaAlcanzada;
    private long lastUpdatedAt;

    // Constructores, Getters y Setters
}
```

### 5.2 DAO `PasoDao`
```java
@Dao
public interface PasoDao {

    @Query("SELECT * FROM registro_pasos ORDER BY fechaId DESC LIMIT 7")
    LiveData<List<PasoEntity>> getUltimosSieteDias();

    @Query("SELECT * FROM registro_pasos WHERE fechaId = :fechaHoy LIMIT 1")
    PasoEntity getRegistroHoySync(String fechaHoy);

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    void insertOrUpdate(PasoEntity paso);
}
```

---

## 6. Programación en Segundo Plano con WorkManager

### 6.1 Configuración de Restricciones y Tarea Periódica
El monitoreo en segundo plano se asegura mediante la API `WorkManager`, configurando restricciones operativas para proteger los recursos del dispositivo:

```java
Constraints restricciones = new Constraints.Builder()
        .setRequiresBatteryNotLow(true)
        .build();

PeriodicWorkRequest metaCheckRequest =
        new PeriodicWorkRequest.Builder(VerificacionMetaWorker.class, 12, TimeUnit.HOURS)
                .setConstraints(restricciones)
                .build();

WorkManager.getInstance(context).enqueueUniquePeriodicWork(
        "VerificacionMetaDiaria",
        ExistingPeriodicWorkPolicy.KEEP,
        metaCheckRequest
);
```

---

## 7. Protocolo de Pruebas y Verificación

1. **Simulación de Sensores en Emulador AVD:**
   * Abrir el panel de *Extended Controls* en el emulador AVD.
   * Navegar a la pestaña **Virtual Sensors** ➔ **Accelerometer** o **Pedometer**.
   * Modificar dinámicamente los valores para simular caminata y verificar que la UI actualice el contador de pasos reactivamente.
2. **Verificación de Tareas `WorkManager` vía CLI:**
   * Forzar la ejecución inmediata del *Worker* mediante comandos ADB en la terminal:
     ```bash
     adb shell dumpsys jobscheduler | grep -A 20 "com.itq.monitorsaludapp"
     ```
3. **Prueba de Resistencia de Batería y Suspensión:**
   * Minimizar la aplicación y apagar la pantalla.
   * Ejecutar caminata simulada y reabrir la app para constatar la persistencia de datos en Room sin pérdidas de información.

---

## 8. Glosario de Acrónimos Técnicos

* **ANR (*Application Not Responding*):** Estado de bloqueo de la interfaz cuando el hilo principal tarda más de 5 segundos en responder.
* **AVD (*Android Virtual Device*):** Emulador oficial del sistema operativo Android en Android Studio.
* **DAO (*Data Access Object*):** Interfaz que define las operaciones de lectura y escritura en la base de datos Room/SQLite.
* **IMU (*Inertial Measurement Unit*):** Unidad de Medición Inercial integrada por acelerómetros y giroscopios en el hardware móvil.
* **MVVM (*Model-View-ViewModel*):** Patrón arquitectónico que separa la lógica de presentación, la lógica de negocio y los datos.
* **ORM (*Object-Relational Mapping*):** Técnica de programación para convertir datos entre sistemas de tipos incompatibles utilizando bases de datos relacionales orientadas a objetos (Room).
* **SSOT (*Single Source of Truth*):** Patrón donde la base de datos local es la única fuente oficial de información para la interfaz.

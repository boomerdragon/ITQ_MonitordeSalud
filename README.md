# ITQ - Monitor de Salud

Aplicación nativa de Android (Java) para el monitoreo de salud y podómetro continuo en segundo plano. Diseñada bajo el patrón **MVVM** (Model-View-ViewModel), el principio de **Fuente Única de Verdad (SSOT)**, sensores de movimiento de hardware, persistencia local con **Room ORM**, tareas diferibles con **WorkManager**, un **Foreground Service** de tipo `health`, integración con **`androidx.core:core-splashscreen`** y visualizaciones interactivas con **MPAndroidChart**.

> Especificación del producto (PRD): [`app/docs/PRD - Monitor de Salud.md`](app/docs/PRD%20-%20Monitor%20de%20Salud.md)

---

## Características Principales

- **Pantalla de Inicio Nativa (Splash Screen):** Integración con la librería oficial `androidx.core:core-splashscreen`. Sostiene la pantalla de bienvenida durante 2.5 segundos antes de ingresar al Dashboard, mostrando el ícono principal centrado y la imagen de marca `@drawable/poweredby` en la parte inferior en dispositivos Android 12+ (API 31+).
- **Dashboard e Encabezado Adaptable:** Interfaz basada en Material 3 con el ícono de la app posicionado a un costado del título principal en un diseño horizontal centrado, barra de progreso en vivo, estimación de distancia (`km`) y calorías (`kcal`), meta diaria personalizable, gráfico de barras de 7 días cronológicos mediante `MPAndroidChart` con línea de límite de meta, y lista de historial mediante `RecyclerView`.
- **Conteo de Pasos por Hardware + Respaldo con Acelerómetro:** Utiliza el sensor nativo `Sensor.TYPE_STEP_COUNTER` cuando está disponible en el dispositivo. De forma automática, conmuta a `Sensor.TYPE_ACCELEROMETER` aplicando un filtro pasa-bajas para aislar la gravedad, la norma euclidiana de la aceleración dinámica ($\|A\| = \sqrt{X^2 + Y^2 + Z^2}$), umbrales de pico dinámicos y un intervalo de anti-rebote (debounce) de 260 ms.
- **Contabilidad Diaria Resistente a Reinicios (Reboot-Safe):** Calcula deltas incrementales a partir del total absoluto del sensor hardware, gestionando de forma transparente los reinicios del sistema operativo (cuando el contador hardware vuelve a 0) y realizando el cambio de registro a medianoche (`YYYY-MM-DD`).
- **Monitoreo Continuo y Eficiencia Energética:**
  - `ForegroundService` opcional (`foregroundServiceType="health"`) con tasa de muestreo `SENSOR_DELAY_NORMAL`, notificaciones persistentes silenciosas y acción rápida de *Detener*.
  - Cuando el rastreo en segundo plano se desactiva, los sensores operan con `SENSOR_DELAY_UI` exclusivamente mientras la aplicación está en primer plano y se desregistran automáticamente en `onPause()`.
- **Persistencia Local Optimizada (Room ORM):** Realiza escrituras por lotes (batching) cada 1,000 pasos acumulados, al alcanzar la meta diaria configurada, en la transición de medianoche o al cerrar la aplicación.
- **Verificación Periódica de Metas (WorkManager):** Programa un `PeriodicWorkRequest` de 12 horas con restricción de batería no baja (`requiresBatteryNotLow = true`) para volcar pasos pendientes y emitir notificaciones de felicitación (máximo una vez por día).
- **Código Documentado para Estudiantes:** Todas las clases, interfaces y algoritmos cuentan con comentarios Javadoc detallados en español para el análisis académico de patrones de diseño de software en Android.

---

## Stack Tecnológico y Librerías

| Categoría | Librería / Artefacto | Versión | Propósito |
| :--- | :--- | :--- | :--- |
| **Splash Screen** | `androidx.core:core-splashscreen` | `1.0.1` | Pantalla de inicio oficial de Android con ícono y branding de marca |
| **Interfaz y Material** | `androidx.appcompat:appcompat` | `1.8.0` | Compatibilidad de actividades y vistas legadas |
| | `com.google.android.material:material` | `1.14.0` | Componentes Material 3 (tarjetas, chips, switches, barras de progreso, diálogos) |
| | `androidx.constraintlayout:constraintlayout` | `2.2.2` | Diseños de pantalla adaptables y responsivos |
| | `androidx.recyclerview:recyclerview` | `1.4.0` | Lista eficiente de historial de pasos diarios |
| | `androidx.activity:activity-ktx` | `1.13.0` | Manejo moderno de contratos de permisos (`ActivityResultContracts`) |
| **Arquitectura** | `androidx.lifecycle:lifecycle-viewmodel` | `2.11.1` | `AndroidViewModel` consciente del ciclo de vida |
| | `androidx.lifecycle:lifecycle-livedata` | `2.11.1` | Flujos de datos reactivos (`LiveData` y `Transformations`) |
| **Persistencia** | `androidx.room:room-runtime` / `room-compiler` | `2.8.5` | Mapeo objeto-relacional SQLite (`PasoEntity`, `PasoDao`, `AppDatabase`) |
| **Segundo Plano** | `androidx.work:work-runtime` | `2.12.0` | Verificación periódica diferible de metas (`VerificacionMetaWorker`) |
| **Gráficos** | `com.github.PhilJay:MPAndroidChart` *(JitPack)* | `v3.1.0` | Gráfico de barras semanal (`BarChart`) con línea de meta (`LimitLine`) |
| **Pruebas** | `junit:junit` | `4.13.2` | Pruebas unitarias en JVM local |
| | `androidx.test.ext:junit` / `espresso-core` | `1.3.0` / `3.7.0` | Pruebas instrumentadas para Android |

---

## Requisitos y Configuración del Entorno

- **Android Studio:** Versión estable con soporte para Android Gradle Plugin (AGP) `9.5.3` y Gradle `9.9.2`.
- **JDK:** Java 11 (`sourceCompatibility` / `targetCompatibility = JavaVersion.VERSION_11`).
- **Android SDK:** `minSdk = 26` (Android 8.0 Oreo), `compileSdk = 37`, `targetSdk = 37`.
- **Repositorios:** Configurados en `settings.gradle.kts` (`google()`, `mavenCentral()` y `https://jitpack.io` para `MPAndroidChart`).

### Compilación y Ejecución

1. Clona el repositorio y abre la carpeta raíz en Android Studio.
2. Espera a que la sincronización de Gradle descargue las dependencias (incluyendo JitPack).
3. Ejecuta la app en un dispositivo físico o emulador (API 26+), o compila desde la terminal:

```bash
# En Windows (PowerShell / CMD)
.\gradlew.bat assembleDebug
.\gradlew.bat testDebugUnitTest

# En macOS / Linux
./gradlew assembleDebug
./gradlew testDebugUnitTest
```

### Uso y Permisos en Tiempo de Ejecución

1. Al iniciar la aplicación (`com.itq.monitordesalud`), se desplegará la pantalla de bienvenida (Splash Screen) durante 2.5 segundos con el logo de marca.
2. Otorga los permisos requeridos cuando la interfaz los solicite:
   - **`ACTIVITY_RECOGNITION`** (Android 10+) — Requerido para leer sensores físicos de pasos y ejecutar el servicio continuo de salud.
   - **`POST_NOTIFICATIONS`** (Android 13+) — Requerido para mostrar la notificación persistente de rastreo y alertas de meta cumplida.
3. Utiliza el conmutador **Monitoreo continuo en segundo plano** para activar o desactivar el rastreo permanente mediante `StepTrackingService`.
4. Toca el botón **Editar meta** para modificar el objetivo diario de pasos (valor por defecto: `10,000` pasos).

### Pruebas en el Emulador de Android (AVD)

- **Simulación de pasos:** Abre los controles extendidos del emulador (**Extended Controls** `...`) → **Virtual Sensors** → **Additional Sensors / Pedometer** (o **Accelerometer**) e incrementa los pasos o mueve el dispositivo virtual para observar las actualizaciones en vivo en la UI, gráfica e historial.
- **Inspección de tareas de WorkManager:**
  ```bash
  adb shell dumpsys jobscheduler | grep -A 20 "com.itq.monitordesalud"
  ```

---

## Estructura del Proyecto y Código Fuente

El proyecto consiste en un módulo principal de aplicación Android (`:app`) organizado por capas bajo el paquete `com.itq.monitordesalud`:

```text
ITQMonitordesalud/
├── gradle/
│   ├── libs.versions.toml          # Catálogo centralizado de versiones (con core-splashscreen)
│   └── wrapper/                    # Gradle Wrapper 9.9.2
├── settings.gradle.kts             # Nombre del proyecto y repositorios (Google, Maven Central, JitPack)
└── app/
    ├── build.gradle.kts            # Configuración del módulo app (minSdk 26, targetSdk 37, Java 11)
    ├── docs/
    │   └── PRD - Monitor de Salud.md
    └── src/
        ├── main/
        │   ├── AndroidManifest.xml # Permisos, sensores opcionales, tema de Splash y StepTrackingService
        │   ├── keepRules/rules.keep# Reglas R8 / ProGuard para MPAndroidChart
        │   ├── res/                # Layouts, iconos vectoriales, poweredby.xml, temas v31 y strings
        │   └── java/com/itq/monitordesalud/
        │       ├── MainActivity.java
        │       ├── data/
        │       │   ├── local/
        │       │   │   ├── AppDatabase.java
        │       │   │   ├── PasoDao.java
        │       │   │   └── PasoEntity.java
        │       │   ├── prefs/
        │       │   │   └── StepPreferences.java
        │       │   └── repository/
        │       │       └── SaludRepository.java
        │       ├── notification/
        │       │   └── NotificationHelper.java
        │       ├── sensor/
        │       │   └── StepSensorManager.java
        │       ├── service/
        │       │   └── StepTrackingService.java
        │       ├── ui/
        │       │   ├── HistorialAdapter.java
        │       │   └── SaludViewModel.java
        │       └── worker/
        │           └── VerificacionMetaWorker.java
        ├── test/java/com/itq/monitordesalud/
        │   ├── ExampleUnitTest.java
        │   └── StepAccountingTest.java
        └── androidTest/java/com/itq/monitordesalud/
            └── ExampleInstrumentedTest.java
```

### Resumen Arquitectónico de Clases e Interfases

#### Capa de Datos (`com.itq.monitordesalud.data`)
- **`PasoEntity`** *(Entidad Room `@Entity`, tabla `registro_pasos`)*: Representa la telemetría de un día específico identificado por `fechaId` (`YYYY-MM-DD`), almacenando `pasosAcumulados`, `distanciaKm`, `caloriasKcal`, `metaAlcanzada` y `lastUpdatedAt`.
- **`PasoDao`** *(Interfaz `@Dao` de Room)*: Define las consultas SQL para observar los últimos 7 días (`getUltimosSieteDias()`), observar o consultar de forma síncrona el registro de hoy (`observeRegistroHoy`, `getRegistroHoySync`), e insertar/actualizar registros (`insertOrUpdate`).
- **`AppDatabase`** *(Clase abstracta `@Database` de Room)*: Mantiene la instancia Singleton de la base de datos SQLite `salud_database` y provee acceso al DAO `pasoDao()`.
- **`StepPreferences`**: Encapsula la gestión de `SharedPreferences` (`salud_step_prefs`) para guardar la meta diaria, la última lectura del sensor de hardware (`lastSensorTotal`), la fecha de última notificación enviada (`lastNotifiedDate`) y la preferencia del servicio en segundo plano.
- **`SaludRepository`**: Orquestador principal **SSOT (Single Source of Truth)** con soporte multihilo basado en un `ExecutorService` de un solo hilo. Calcula deltas seguros del sensor `TYPE_STEP_COUNTER` (soportando reinicios del teléfono), calcula distancia (`0.75 m/paso`) y calorías (`0.04 kcal/paso`), administra el cambio de día a medianoche, expone flujos `LiveData` y realiza persistencia por lotes en Room.

#### Capa de Sensores, Servicios y Segundo Plano
- **`StepSensorManager`** *(Implementa `SensorEventListener`)*: Selecciona dinámicamente el sensor nativo `Sensor.TYPE_STEP_COUNTER` o conmuta a `Sensor.TYPE_ACCELEROMETER` como respaldo mediante un filtro pasa-bajas para la gravedad, la magnitud de aceleración dinámica euclidiana y un filtro anti-rebote de 260 ms. Soporta modos `SENSOR_DELAY_UI` y `SENSOR_DELAY_NORMAL`.
- **`StepTrackingService`** *(Hereda de `Service`, `foregroundServiceType="health"`)*: Mantiene el monitoreo continuo en segundo plano a tasa `SENSOR_DELAY_NORMAL`, actualiza la notificación persistente con la cuenta de pasos en tiempo real, atiende el botón de *Detener* y realiza el volcado final de pasos en `onDestroy()`.
- **`VerificacionMetaWorker`** *(Hereda de `Worker`)*: Tarea programada en `WorkManager` con periodicidad de 12 horas (`VerificacionMetaDiaria`) con restricción de batería no baja. Realiza el guardado síncrono de pasos pendientes en Room y emite una notificación de felicitación si el usuario alcanzó la meta diaria.
- **`NotificationHelper`**: Administra los canales de notificación `step_tracking_channel` (`IMPORTANCE_LOW`) y `goal_reached_channel` (`IMPORTANCE_DEFAULT`) y construye notificaciones seguras verificando permisos en Android 13+.

#### Capa de Presentación (`com.itq.monitordesalud` y `.ui`)
- **`SaludViewModel`** *(Hereda de `AndroidViewModel`)*: Expone hacia la UI flujos observables `LiveData<PasoEntity>`, `LiveData<Integer>` (`todaySteps`), `LiveData<List<PasoEntity>>` (`ultimosSieteDias`), `LiveData<Integer>` (`dailyGoal`) y `LiveData<Boolean>` (`serviceRunning`).
- **`HistorialAdapter`** *(Hereda de `RecyclerView.Adapter<HistorialAdapter.ViewHolder>`)*: Renderiza los días registrados en `item_paso_dia.xml` con etiquetas formateadas en español (*Hoy*, *Ayer* o fechas en español de México), métricas de distancia y calorías, y chips dinámicos de estado (*Meta alcanzada* / *En progreso*).
- **`MainActivity`**: Pantalla principal Edge-to-Edge configurada con la librería oficial `androidx.core:core-splashscreen` (`SplashScreen.installSplashScreen(this)` y `setKeepOnScreenCondition(...)` sosteniendo la pantalla durante 2.5s con el ícono y branding `@drawable/poweredby`). Incluye el encabezado adaptable con el ícono posicionado a un costado del título, gestión de permisos, coordinación del switch de segundo plano, diálogo de edición de metas, gráfica de barras de 7 días con `MPAndroidChart` y el `RecyclerView` del historial.

#### Pruebas
- **`StepAccountingTest`**: Pruebas unitarias en JVM local que verifican la inicialización de línea base, deltas incrementales de pasos, recuperación ante reinicio del dispositivo (boot) y fórmulas de distancia y calorías.

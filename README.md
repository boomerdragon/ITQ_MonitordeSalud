# ITQ - Monitor de Salud

Aplicación nativa de Android (Java) para el monitoreo de salud y podómetro continuo en segundo plano con sincronización en la nube mediante **Firebase Authentication** y **Cloud Firestore**, más un **Dashboard Web** responsivo en tiempo real. Diseñada bajo el patrón **MVVM** (Model-View-ViewModel), el principio de **Fuente Única de Verdad (SSOT)**, sensores de movimiento de hardware, persistencia local con **Room ORM**, tareas diferibles con **WorkManager**, un **Foreground Service** de tipo `health`, integración con **`androidx.core:core-splashscreen`** y visualizaciones interactivas con **MPAndroidChart** y **Chart.js**.

> Especificación del producto (PRD): [`app/docs/PRD - Monitor de Salud.md`](app/docs/PRD%20-%20Monitor%20de%20Salud.md)

---

## Características Principales

- **Autenticación con Firebase y Sincronización en la Nube:** Permite inicio de sesión y registro de usuarios con correo y contraseña. Los registros de actividad física se sincronizan automáticamente con **Cloud Firestore** bajo la ruta `users/{uid}/registro_pasos/{fechaId}`, permitiendo respaldar y restaurar el historial local.
- **Sitio Web Dashboard (`web/`):** Aplicación web responsiva desarrollada con HTML5, CSS Material 3 y JavaScript (Firebase Web SDK v10+ modular y Chart.js). Permite a los usuarios autenticarse desde cualquier navegador y consultar en tiempo real el conteo de pasos de hoy, meta diaria, distancia (`km`), calorías (`kcal`), gráfica de barras semanal y la tabla con el historial de días anteriores.
- **Reglas de Seguridad Firestore (`firestore.rules`):** Garantizan privacidad estricta en la nube (`request.auth.uid == userId`), asegurando que cada usuario solo pueda leer y modificar sus propios datos de salud.
- **Pantalla de Inicio Nativa (Splash Screen):** Integración con la librería oficial `androidx.core:core-splashscreen`. Sostiene la pantalla de bienvenida durante 2.5 segundos con el ícono centrado y el logo `@drawable/poweredby` en la parte inferior en Android 12+ (API 31+).
- **Dashboard e Encabezado Adaptable:** Interfaz móvil basada en Material 3 con el ícono de la app posicionado a un costado del título principal en un diseño horizontal centrado, tarjeta de perfil de usuario y sincronización, barra de progreso en vivo, estimación de distancia y calorías, meta diaria personalizable, gráfico de barras de 7 días cronológicos mediante `MPAndroidChart` con línea de límite de meta, y lista de historial mediante `RecyclerView`.
- **Conteo de Pasos por Hardware + Respaldo con Acelerómetro:** Utiliza el sensor nativo `Sensor.TYPE_STEP_COUNTER` cuando está disponible en el dispositivo. De forma automática, conmuta a `Sensor.TYPE_ACCELEROMETER` aplicando un filtro pasa-bajas para aislar la gravedad, la norma euclidiana de la aceleración dinámica ($\|A\| = \sqrt{X^2 + Y^2 + Z^2}$), umbrales de pico dinámicos y un intervalo de anti-rebote (debounce) de 260 ms.
- **Contabilidad Diaria Resistente a Reinicios (Reboot-Safe):** Calcula deltas incrementales a partir del total absoluto del sensor hardware, gestionando de forma transparente los reinicios del sistema operativo (cuando el contador hardware vuelve a 0) y realizando el cambio de registro a medianoche (`YYYY-MM-DD`).
- **Monitoreo Continuo y Eficiencia Energética:** `ForegroundService` opcional (`foregroundServiceType="health"`) con tasa de muestreo `SENSOR_DELAY_NORMAL`, notificaciones persistentes silenciosas y acción rápida de *Detener*.
- **Persistencia Local Optimizada (Room ORM):** Realiza escrituras por lotes (batching) cada 1,000 pasos acumulados, al alcanzar la meta diaria configurada, en la transición de medianoche o al cerrar la aplicación.
- **Código Documentado para Estudiantes:** Todas las clases, interfaces y algoritmos cuentan con comentarios Javadoc detallados en español para el análisis académico de patrones de diseño de software en Android.

---

## Stack Tecnológico y Librerías

| Categoría | Librería / Artefacto | Versión | Propósito |
| :--- | :--- | :--- | :--- |
| **Nube y Auth** | `com.google.firebase:firebase-bom` | `33.10.0` | BoM de Firebase para gestión centralizada de versiones |
| | `com.google.firebase:firebase-auth` | — | Autenticación de usuarios por correo/contraseña |
| | `com.google.firebase:firebase-firestore` | — | Base de datos NoSQL en tiempo real para sincronización en la nube |
| **Web Dashboard** | Firebase Web SDK v10+ (Modular) | `10.9.0` | Cliente web para autenticación y escuchadores de Firestore |
| | Chart.js *(CDN)* | `v4.x` | Gráfico de barras interactivo en la aplicación web |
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
- **Firebase:** Proyecto habilitado con **Firebase Authentication** (Email/Password) y **Cloud Firestore**. Colocar el archivo `google-services.json` en la carpeta `app/`.

### Compilación y Ejecución (Android)

```bash
# En Windows (PowerShell / CMD)
.\gradlew.bat assembleDebug
.\gradlew.bat testDebugUnitTest

# En macOS / Linux
./gradlew assembleDebug
./gradlew testDebugUnitTest
```

### Ejecución del Dashboard Web (`web/`)

Abre el archivo [`web/index.html`](file:///J:/Android/AndroidStudioProjects/ITQMonitordesalud/web/index.html) directamente en cualquier navegador o mediante un servidor HTTP local (como Live Server de VS Code, Python `python -m http.server`, o Node `npx serve`).

---

## Estructura del Proyecto

```text
ITQMonitordesalud/
├── firestore.rules                 # Reglas de seguridad de Cloud Firestore
├── web/                            # Aplicación Web Dashboard
│   ├── index.html                  # Interfaz principal de la aplicación web
│   ├── styles.css                  # Estilos responsivos estilo Material 3
│   └── app.js                      # Lógica de autenticación, Chart.js y listeners de Firestore
├── gradle/
│   └── libs.versions.toml          # Catálogo centralizado de versiones (con Firebase)
└── app/
    ├── build.gradle.kts            # Configuración del módulo app (Firebase Auth y Firestore)
    └── src/main/
        ├── AndroidManifest.xml     # Permisos, Splash theme y StepTrackingService
        ├── res/                    # Layouts (dialog_auth.xml, activity_main.xml), vectores y temas
        └── java/com/itq/monitordesalud/
            ├── MainActivity.java   # UI principal, integración con FirebaseAuthManager y dialogs
            ├── data/
            │   ├── auth/
            │   │   └── FirebaseAuthManager.java  # Gestor de autenticación con Firebase Auth
            │   ├── local/
            │   │   ├── AppDatabase.java
            │   │   ├── PasoDao.java
            │   │   └── PasoEntity.java
            │   ├── prefs/
            │   │   └── StepPreferences.java
            │   └── repository/
            │       └── SaludRepository.java   # SSOT con sincronización bidireccional Firestore
            ├── notification/
            │   └── NotificationHelper.java
            ├── sensor/
            │   └── StepSensorManager.java
            ├── service/
            │   └── StepTrackingService.java
            ├── ui/
            │   ├── HistorialAdapter.java
            │   └── SaludViewModel.java
            └── worker/
                └── VerificacionMetaWorker.java
```

### Resumen Arquitectónico de Clases e Interfases

#### Capa de Autenticación y Datos (`com.itq.monitordesalud.data`)
- **`FirebaseAuthManager`**: Singleton encargado de la autenticación de usuarios mediante Firebase Auth (inicio de sesión, registro con correo/contraseña, cierre de sesión y observación del `FirebaseUser` mediante `LiveData`).
- **`SaludRepository`**: Orquestador principal **SSOT (Single Source of Truth)** con soporte multihilo. Además del cálculo de deltas, manejo de reinicios y persistencia por lotes en Room, realiza sincronización automática en la nube hacia `users/{uid}/registro_pasos/{fechaId}` en Firestore y descarga el historial cuando el usuario inicia sesión.
- **`PasoEntity`**, **`PasoDao`**, **`AppDatabase`**, **`StepPreferences`**: Persistencia local estructurada con Room ORM y SharedPreferences.

#### Capa de Presentación Móvil
- **`SaludViewModel`**: Expone `LiveData` del usuario autenticado, métodos para inicio de sesión, registro y cierre de sesión, junto con la telemetría diaria y el historial semanal.
- **`MainActivity`**: Dashboard Android con diálogo de autenticación Material 3 (`dialog_auth.xml`), tarjeta de usuario con indicador de sincronización en la nube, gráfica de 7 días `MPAndroidChart` y lista de historial `RecyclerView`.

#### Aplicación Web y Reglas
- **`web/index.html`**, **`web/styles.css`**, **`web/app.js`**: Dashboard Web en tiempo real que permite iniciar sesión con las mismas credenciales de Firebase, visualizar las métricas del día (pasos, meta, distancia, calorías), gráfica interactiva con Chart.js e historial guardado en Firestore.
- **`firestore.rules`**: Reglas de seguridad que aíslan el acceso a los datos por usuario (`request.auth.uid == userId`).

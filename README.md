# MiEstanque

Prototipo de Aplicaciones Móviles para IoT, INACAP. La aplicación Android usa Kotlin, Jetpack Compose y Firebase. Permite observar un estanque simulado compartido por cuenta o conectarse por Wi‑Fi al prototipo Arduino UNO y ESP32.

## Abrir y compilar desde un clon

1. Cuando esté disponible el repositorio privado, clónalo con una cuenta autorizada.

   ```powershell
   git clone https://github.com/PROPIETARIO/MiEstanque.git
   cd MiEstanque
   ```

2. Abre la carpeta raíz en Android Studio. Usa una versión del IDE compatible con **AGP 9.2.1**. En SDK Manager instala **Android SDK Platform 37** y **Android SDK Platform-Tools**. Para probar sin un teléfono, crea también un dispositivo virtual API 37. El proyecto usa **compileSdk 37**, **targetSdk 37** y **minSdk 26**.
3. Selecciona **JDK 25** como Gradle JDK en Android Studio. Si compilas desde una terminal, apunta `JAVA_HOME` a ese JDK. El repositorio incluye el Wrapper de **Gradle 9.4.1** y la configuración del daemon para Java 25. El catálogo fija **Kotlin 2.2.10**, **Firebase BoM 34.19.0** y el complemento Google Services **4.6.0**.
4. Desde Firebase Console, descarga la configuración cliente del proyecto **MiEstanque** para el paquete `com.example.miestanque` y guárdala como `app/google-services.json`. Consigue acceso al proyecto con su administrador. Android Studio configura el SDK local al abrir el proyecto. En compilación por terminal, indica la ubicación del SDK mediante `ANDROID_HOME` o un `local.properties` propio con `sdk.dir`. Ambos archivos de configuración local se excluyen de Git.
5. Sincroniza el proyecto con **Sync Project with Gradle Files**. La primera sincronización necesita acceso a las distribuciones y repositorios configurados por Gradle. Selecciona la variante `debug`, un emulador o un dispositivo, y pulsa **Run**.

En Windows, desde la raíz del clon:

```powershell
.\gradlew.bat assembleDebug testDebugUnitTest
```

En macOS y Linux:

```sh
./gradlew assembleDebug testDebugUnitTest
```

El APK se genera en `app/build/outputs/apk/debug/app-debug.apk`. El informe de pruebas unitarias queda en `app/build/reports/tests/testDebugUnitTest/index.html`. Para ejecutar solo las pruebas unitarias, usa `testDebugUnitTest`. Las pruebas instrumentadas requieren un dispositivo o emulador y se ejecutan por separado con `connectedDebugAndroidTest`.

### Resolver un error de debug.keystore.lock

- Cierra las compilaciones que estén usando la misma clave. Comprueba que tu usuario pueda crear archivos en la carpeta de Android y que tenga acceso al `debug.keystore` existente.
- Si esa carpeta es de solo lectura, selecciona una carpeta escribible mediante `ANDROID_USER_HOME`. Coloca allí una copia de la misma clave de depuración si esa carpeta aún no contiene una. Si ya existe una clave allí, compara la firma antes de usarla o elige otra carpeta. Conservar la firma permite actualizar un APK ya instalado con esa clave.
- Si falla el bloqueo del Wrapper antes de iniciar Gradle, elige también un `GRADLE_USER_HOME` escribible. Repite el comando completo, incluida la validación de firma.

  ```powershell
  $env:ANDROID_USER_HOME = 'RUTA_ESCRIBIBLE_CON_LA_CLAVE_DEBUG_EXISTENTE'
  $env:GRADLE_USER_HOME = 'RUTA_ESCRIBIBLE_PARA_GRADLE'
  .\gradlew.bat assembleDebug testDebugUnitTest
  ```

En el entorno restringido de la entrega, el comando con las rutas por defecto falló al crear el bloqueo del Wrapper en `C:\.gradle`. Con rutas escribibles y la caché existente, Gradle completó la ejecución incremental en la copia de trabajo. En un clon limpio, el comando completo siguió fallando en `:app:validateSigningDebug` por acceso denegado a `debug.keystore.lock`, incluso usando una copia de la clave existente en una carpeta nueva.

En ese clon, `testDebugUnitTest` ejecutó **27 pruebas unitarias** con cero fallos y cero omisiones. Para comprobar por separado el empaquetado en este entorno se ejecutó `assembleDebug -x validateSigningDebug` con la clave existente y se verificó la firma v2 del APK con `apksigner verify`. Esa comprobación omitió la tarea de validación que fallaba. Para verificar la compilación normal en otro computador, ejecuta el comando completo sin exclusiones.

## Configurar Firebase

1. En Firebase Console habilita **Authentication → Método de acceso → Correo electrónico/contraseña**. Usa una cuenta de pruebas autorizada y mantén sus credenciales fuera de Git.
2. Abre **Realtime Database**. El código actual apunta a `https://miestanque-default-rtdb.firebaseio.com`, tanto para el SDK como para las escrituras REST. Si se usa otro proyecto Firebase, descarga su configuración cliente y ajusta `URL_BASE` en `EstanqueFirebaseRepository.kt` a la URL de su instancia. Cambiar solo el JSON deja la URL de Realtime Database intacta.
3. Conserva una copia de las reglas vigentes. **Antes de usar esta versión, publica manualmente** todo el contenido de [database.rules.json](database.rules.json) desde **Realtime Database → Reglas**. Esta versión añade los plazos compartidos del llenado a `simulacion/estado`.
4. Como comprobación pendiente, usa el simulador de reglas con dos UID de prueba. Verifica que cada cuenta pueda acceder a su rama y que se rechacen el acceso a otro UID, un nivel mayor a 100 y un origen que no corresponda a la rama.

Las reglas aplican aislamiento por UID y validaciones de esquema y rangos. El estado, historial y alertas están en `usuarios/{uid}/estanques/{fisico|simulacion}`. Firebase asigna `sincronizadaMs` en el servidor. La app presenta las fechas como `dd/MM/yyyy HH:mm:ss`.

## Probar la simulación

1. Inicia sesión con Internet, selecciona **Simulación** y espera el estado compartido.
2. Confirma **Detener bomba**, mueve el deslizador al 0 %, pulsa **Aplicar nivel compartido** y confirma. A continuación, confirma **Automático**.
3. Comprueba que el nivel suba aproximadamente 20 puntos porcentuales cada dos segundos y se detenga al 90 %. La velocidad de demostración es de 10 puntos porcentuales por segundo. Verifica también el volumen, la distancia virtual y las alertas al cambiar el nivel.
4. Repite la prueba y confirma **Detener bomba** durante el llenado. La pausa dura 30 segundos. **Llenar ahora** inicia el modo manual de hasta 15 segundos. El modo automático arranca al 20 % o menos y bloquea el relé durante 30 segundos cuando vence su máximo de 20 segundos.
5. Para la prueba pendiente entre dos emuladores, deja ambos en Simulación con la misma cuenta y compara la cadencia con la de un solo dispositivo. Al confirmar OFF desde cualquiera, los dos deben reflejar la pausa. Desconecta ambos durante otro llenado y comprueba al reconectarlos que se respete el plazo compartido y que no se acumulen incrementos atrasados.

Para verificar la persistencia offline, carga el historial con Internet, desconecta un dispositivo, guarda una **muestra local en historial** y vuelve a abrir la app sin borrar sus datos. Restablece la conexión y comprueba que la muestra llegue al historial del mismo UID con fecha de sincronización. Una muestra offline no cambia el estado compartido.

## Probar el prototipo físico

1. Prepara el [Arduino UNO del prototipo](estanque_uno/estanque_uno.ino) y el ESP32 con el firmware activo recibido por un canal autorizado. Conserva conectados el sensor y el circuito de señal del relé y deja desconectados sus terminales de potencia durante la demostración.
2. Instala la variante `debug` en un teléfono Android, inicia sesión con Internet y abre **Vinculación**. Conéctate al punto de acceso del prototipo y concede el permiso de red local si Android lo solicita.
3. Regresa a la app, selecciona **Físico** y verifica que la lectura corresponda a las mediciones del UNO. Si pruebas un comando, usa el token del ESP32 únicamente en el diálogo de la app. La comunicación HTTP local de la variante debug se limita al ESP32 en `192.168.4.1`.
4. El [montaje y los sketches de referencia](hardware/README.md) se incluyen para la entrega académica. El sketch de referencia del ESP32 documenta una integración anterior. Para reproducir la vinculación física de esta versión desde otro equipo se necesita el firmware activo por separado. Su copia local se excluye porque contiene credenciales operativas. Antes de compartir o incorporar ese firmware, su responsable debe rotar esas credenciales y preparar una variante con configuración local y plantilla de ejemplo.

## Estado de la entrega académica

El código Android, los recursos, las pruebas, el Wrapper y las reglas de Firebase forman parte de la entrega. La ejecución coordinada en dos emuladores, la persistencia offline en dispositivo, las pruebas de seguridad en Firebase y la comunicación física desde Android quedan pendientes de verificación manual.

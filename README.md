# MiEstanque

Proyecto de Aplicaciones Móviles para IoT de INACAP. La aplicación Kotlin usa Jetpack Compose, Firebase Authentication y Firebase Realtime Database. Tiene dos orígenes de medición independientes. **Simulación** comparte el estado virtual entre los dispositivos de la misma cuenta. **Físico** consulta por Wi-Fi al prototipo formado por Arduino UNO R3 y ESP32.

## Abrir y compilar en otro computador

1. Abre en Android Studio la carpeta que contiene `settings.gradle.kts`, o clona el [repositorio de MiEstanque](https://github.com/CaesarHV/MiEstanque) con una cuenta autorizada si GitHub solicita acceso.

   ```powershell
   git clone https://github.com/CaesarHV/MiEstanque.git
   cd MiEstanque
   ```

2. Usa Android Studio compatible con **AGP 9.2.1**. Instala **Android SDK Platform 37** y **Platform-Tools** desde SDK Manager. El proyecto tiene `compileSdk` y `targetSdk` 37, con `minSdk` 26. Para ejecutar la app, conecta un dispositivo compatible o crea un emulador. La sincronización se verificó con API 35 y API 37.
3. Configura **JDK 25** como Gradle JDK en el IDE. Para la terminal, configura `JAVA_HOME` con ese JDK y `ANDROID_HOME` con el SDK Android. Android Studio puede generar su propio `local.properties`. Usa el Wrapper incluido de **Gradle 9.4.1** y sincroniza con Gradle. La primera compilación puede requerir Internet para bajar la distribución y las dependencias.
4. La carpeta de entrega privada contiene la configuración cliente de Firebase en `app/google-services.json`. Para un clon de GitHub, solicita al administrador el archivo del proyecto Firebase **MiEstanque** para el paquete `com.example.miestanque` y colócalo en esa ruta. El archivo cliente se mantiene excluido de Git. Las contraseñas de usuario y las claves administrativas se manejan por separado. [Configuración cliente de Firebase para Android](https://firebase.google.com/docs/android/setup)
5. Ejecuta la compilación y las pruebas desde la raíz.

   ```powershell
   .\gradlew.bat clean assembleDebug testDebugUnitTest
   ```

   En macOS o Linux usa `./gradlew clean assembleDebug testDebugUnitTest`. El APK queda en `app/build/outputs/apk/debug/app-debug.apk` y el informe unitario en `app/build/reports/tests/testDebugUnitTest/index.html`. Las pruebas instrumentadas se incluyen en `app/src/androidTest` y se ejecutan con `connectedDebugAndroidTest` en un dispositivo o emulador.

Si falla el bloqueo de firma de depuración o del Wrapper, verifica los permisos del directorio del usuario y cierra compilaciones concurrentes. Se pueden configurar `ANDROID_USER_HOME` y `GRADLE_USER_HOME` con rutas escribibles del equipo. Ejecuta el comando completo. Para actualizar una instalación existente se requiere una firma compatible con la del APK instalado.

## Usar el proyecto Firebase de la entrega

- Inicia sesión por correo y contraseña con una cuenta de prueba autorizada. El código apunta al backend MiEstanque configurado en `EstanqueFirebaseRepository.URL_BASE`. Migrar a otro proyecto requiere ajustar esa dirección además de obtener su JSON cliente.
- [database.rules.json](database.rules.json) documenta las reglas del proyecto. Abrir o compilar la entrega no requiere publicarlas. Las rutas se aíslan por UID y por origen en `usuarios/{uid}/estanques/{fisico|simulacion}`. Las reglas validan estructura y rangos. Firebase asigna la hora de sincronización.
- El modo físico usa HTTP sin TLS solo en la variante `debug` y solo para `192.168.4.1`. La autenticación de Firebase y el token del relé son controles distintos. El token de comando se ingresa en la app y permanece en memoria de la sesión.

## Verificar la simulación

1. Abre **Simulación** con la misma cuenta en los dos dispositivos. En Ajustes cambia la capacidad en uno y verifica que el otro actualice el volumen y la capacidad en Dashboard. Intercambia los roles.
2. Aplica un nivel cercano al 0 % y selecciona **Automático** si el relé está en pausa. El nivel avanza aproximadamente 20 puntos cada 2 s y se detiene al 90 %. Verifica el mismo estado en ambos dispositivos.
3. Inicia otro llenado y confirma **Detener bomba** desde el otro dispositivo. Ambos deben mostrar la pausa. El modo manual dura como máximo 15 s, el automático 20 s, y la pausa y el bloqueo 30 s.
4. Con el historial previamente cargado, desconecta un dispositivo y guarda una **muestra local en historial**. Fuerza el cierre, vuelve a abrir sin borrar datos y restablece Internet. Comprueba que la muestra pendiente llegue al historial del UID y que el estado compartido se conserve.
5. Para revisar solicitudes, usa `adb -s SERIAL logcat -s MiEstanqueFirebase:D`. Filtra por `op=avance`, `op=CAP`, `op=NIVEL` u `op=OFF`.

## Hardware y documentación técnica

- [Montaje, protocolo UART y API HTTP del prototipo](hardware/README.md).
- [Documentación de los sketches históricos](hardware/REFERENCIA_HISTORICA.md).
- [Consultas, escrituras y evaluación energética](EFICIENCIA.md).
- [Enlace del repositorio en texto plano](GITHUB.txt).

Para reproducir el montaje físico, usa [el sketch del UNO](estanque_uno/estanque_uno.ino) y [el ESP32 definitivo](hardware/prototipo/estanque_esp32/estanque_esp32.ino). El ESP32 recuperado crea la red local `MiEstanque` y sirve el panel web en `http://192.168.4.1/`. Antes de compilarlo, copia [la plantilla de credenciales](hardware/prototipo/estanque_esp32/wifi_secrets.example.h) a `wifi_secrets.h` en la misma carpeta y completa sus dos valores localmente. El [montaje histórico](hardware/REFERENCIA_HISTORICA.md) conserva sus propios sketches para consulta.

## Alcance de verificación

La versión de referencia es `eb9671a`. Las verificaciones funcionales previas incluyen autenticación, Realtime Database, historial, alertas, llenado, sincronización en API 35 y API 37, persistencia tras cierre, reconexión y vaciado de pendientes. También se comprobaron cuatro casos de control de acceso con el simulador de reglas y el rechazo de una estructura inválida. Para esta preparación se conserva el código Android de esa versión y se compila con sus 34 pruebas unitarias. La compilación no ejecuta las pruebas instrumentadas ni repite las pruebas físicas del hardware.

# MiEstanque · Referencia histórica de solo lectura

Este documento describe el montaje anterior, con UART por consultas y ESP32 en modo estación. Para la combinación de sketches y el panel y la API HTTP del firmware recuperado, consulta [Hardware y comunicación](README.md). La plantilla de esta referencia configura una red Wi-Fi local para esa integración.

El **Arduino UNO R3** mide el nivel, filtra las lecturas y controla los LED y el relé con las protecciones del sketch original. El **ESP-WROOM-32** consulta al UNO por UART y publica el resultado por HTTP en la red local. La pérdida de Wi-Fi o del ESP32 no requiere intervención del UNO para seguir ejecutando su control automático.

- Sketch de referencia del circuito: [estanque_demo.ino](estanque_demo/estanque_demo.ino).
- Sketch para el UNO con UART: [estanque_uart.ino](estanque_uart/estanque_uart.ino).
- Sketch para el ESP32: [estanque_esp32.ino](estanque_esp32/estanque_esp32.ino).

```text
Grove (SIG) ──> Arduino UNO ──> LED rojo / amarillo / verde
                      └─────> módulo relé (sin bomba)
                         ⇅ UART 9600 8N1, a través de adaptador de nivel
                    ESP-WROOM-32
                         ⇅ Wi-Fi local, HTTP GET
                    Navegador o PowerShell
```

## Pines y alimentación

Confirma los pines rotulados en las placas y el montaje antes de conectar.

| Señal | Arduino UNO | ESP32 u otro destino |
|---|---|---|
| Grove Ultrasonic Ranger v2.0, SIG único | D9 | SIG del Grove. El UNO conmuta el pin entre salida y entrada. |
| LED rojo, amarillo y verde | D7, D6 y D5 | Cada LED conserva su resistencia en serie. |
| Control del relé | D8 | IN del módulo. El sketch conserva la lógica activa en bajo. |
| UART del UNO al ESP32 | D3 (TX) | GPIO16 (RX), mediante adaptación de 5 V a 3,3 V. |
| UART del ESP32 al UNO | D2 (RX) | GPIO17 (TX), mediante el canal inverso del adaptador. |
| Referencia eléctrica | GND | GND del ESP32, el adaptador y el circuito de baja tensión. |

Usa un adaptador de nivel lógico apto para UART de 5 V y 3,3 V. El TX del UNO nunca debe entrar directamente al ESP32. Para la primera prueba, alimenta cada placa de desarrollo por su USB y une las tierras. Si se trata del módulo ESP-WROOM-32 sin placa de desarrollo, requiere una fuente regulada de 3,3 V adecuada para los picos de Wi-Fi y un adaptador USB–UART de 3,3 V para programarlo según su montaje. Verifica la alimentación del Grove y del relé según sus módulos. Deja la bomba y cualquier carga de potencia desconectadas durante todas estas pruebas. [Referencia del ESP32-DevKitC](https://docs.espressif.com/projects/esp-dev-kits/en/latest/esp32/esp32-devkitc/user_guide.html)

## Protocolo UART

ASCII y CSV a **9600 baudios, 8N1**. Cada línea termina con LF (`\n`). El receptor también acepta CRLF (`\r\n`). El ESP32 mantiene una sola consulta pendiente y exige una respuesta del mismo tipo y con el mismo ID antes de **700 ms**. El ID es decimal entre **1 y 65535**, con hasta cinco dígitos. Los receptores usan buffers acotados y descartan líneas malformadas, demasiado largas o con campos inválidos. No hay comandos de escritura.

| Consulta | Respuesta |
|---|---|
| `S,<id>\n` | `S,<id>,<sensor>,<dist_mm>,<pct_x100>,<vol_ml>,<nivel>,<rele>,<bloqueo>\n` |
| `C,<id>\n` | `C,<id>,<ok>,<cap_ml>,<fondo_mm>,<lleno_mm>,<enciende_x100>,<apaga_x100>,<max_ms>,<bloq_ms>,<led_bajo_x100>,<led_normal_x100>,<hist_x100>\n` |

- `sensor` vale `A` durante la ventana de arranque, `V` cuando la mediana es válida, `F` cuando faltan lecturas válidas y `C` si falla la validación de configuración.
- `nivel` refleja la clasificación con histéresis y vale `B` (bajo), `M` (medio) o `N` (normal). Cuando el sensor no está en `V`, los cuatro campos de distancia, porcentaje, volumen y nivel llevan `-`.
- `rele`, `bloqueo` y `ok` son `0` o `1`. El relé indica el estado lógico de salida del UNO, sin confirmar que haya una bomba conectada o funcionando. Durante el arranque la lógica original puede activar el relé una vez que hay suficientes muestras para la mediana, aunque todavía no haya terminado la ventana de cinco lecturas.
- Para obtener centímetros, divide los milímetros por 10. Para obtener litros, divide los mililitros por 1000. Para obtener porcentaje, divide los campos `x100` por 100. Los valores se redondean para transmitirlos, sin cambiar los cálculos ni los umbrales internos.

Ejemplos (cada línea termina en LF):

```text
S,12
S,12,V,145,6200,620,N,0,0
S,13
S,13,F,-,-,-,-,0,0
C,14
C,14,1,1000,300,50,2000,9000,20000,30000,2000,6000,300
```

El ESP32 pide estado cada segundo y configuración cada cinco segundos cuando el enlace está libre. El estado se considera antiguo después de 2,5 s sin actualización y la configuración después de 12 s. Tras más de 3,5 s sin una respuesta aceptada, el enlace aparece desconectado. Los plazos de antigüedad se miden desde la recepción de la respuesta en el ESP32. Durante ese margen se puede mostrar la última respuesta todavía fresca con su edad.

## HTTP de solo lectura

Los ejemplos ilustran el formato. En el equipo se usan únicamente datos recibidos desde el UNO. Todas las respuestas JSON incluyen `Cache-Control: no-store`.

| Ruta GET | Resultado |
|---|---|
| `/api/estado` | HTTP 200 con medición fresca y válida. HTTP 503 si está ausente, antigua o inválida, o si se perdió el enlace. |
| `/api/configuracion` | HTTP 200 con configuración fresca y válida. HTTP 503 si falta, está vencida o el UNO informa que es inválida. |
| `/api/conexion` | HTTP 200 mientras el servidor Wi-Fi esté disponible. Indica por separado la comunicación UART, la edad de la última respuesta y la disponibilidad de los datos. Si el ESP32 pierde Wi-Fi, el cliente deja de poder entrar al servidor. |

Las rutas desconocidas devuelven 404. Otros métodos para las tres rutas devuelven 405 y `Allow: GET`. Las solicitudes de otras subredes reciben 403. La capacidad del estado puede aparecer como `null` hasta obtener una configuración válida y reciente.

**Estado, HTTP 200**

```json
{"valido":true,"sensor":"valido","edad_ms":124,"rele_activo":false,"bloqueado":false,"capacidad_l":1.000,"medicion":{"distancia_cm":14.5,"porcentaje":62.00,"litros":0.620,"nivel":"normal"}}
```

**Sensor con falla, HTTP 503**

```json
{"valido":false,"sensor":"falla_sensor","edad_ms":124,"rele_activo":false,"bloqueado":false,"medicion":null}
```

**Enlace interrumpido, HTTP 503**

```json
{"valido":false,"motivo":"sin_respuesta_arduino","medicion":null}
```

**Configuración, HTTP 200**

```json
{"valida":true,"edad_ms":182,"configuracion":{"capacidad_l":1.000,"distancia_fondo_cm":30.0,"distancia_lleno_cm":5.0,"encendido_pct":20.00,"apagado_pct":90.00,"max_llenado_ms":20000,"bloqueo_ms":30000,"led_bajo_pct":20.00,"led_normal_pct":60.00,"histeresis_pct":3.00}}
```

**Conexión, HTTP 200**

```json
{"wifi_conectado":true,"arduino_conectado":true,"ultima_respuesta_ms":124,"estado_actual":true,"medicion_valida":true,"configuracion_actual":true}
```

## Configuración, verificación y carga manual en Arduino IDE

1. En el **Gestor de placas**, comprueba que estén disponibles **Arduino AVR Boards** y **esp32 by Espressif Systems**. Si falta algún paquete, instálalo manualmente desde el IDE antes de verificar. Para agregar el índice de Espressif, abre Preferencias y añade `https://espressif.github.io/arduino-esp32/package_esp32_index.json` en las URLs adicionales del Gestor de placas. [Instalación de Arduino ESP32](https://docs.espressif.com/projects/arduino-esp32/en/latest/installing.html)
2. Abre `estanque_uart/estanque_uart.ino`. Selecciona **Arduino Uno** y pulsa **Verificar**. En el menú de puertos elige el COM correspondiente al UNO. Con el relé sin carga, pulsa **Subir** solo cuando el montaje esté confirmado. Abre su Monitor Serie a **9600**.
3. Copia la plantilla dentro de la carpeta del ESP32 y completa el SSID y la clave de una red local de 2,4 GHz. Para verificar sin credenciales puedes omitir la copia. Con la plantilla vacía, el ESP32 consulta por UART y deja apagado el Wi-Fi.

   ```powershell
   Copy-Item .\hardware\estanque_esp32\wifi_secrets.example.h .\hardware\estanque_esp32\wifi_secrets.h
   git check-ignore hardware/estanque_esp32/wifi_secrets.h
   ```

4. Abre `estanque_esp32/estanque_esp32.ino`. Selecciona el modelo exacto de la placa si figura en el IDE. Para una placa genérica basada en ESP-WROOM-32, usa **ESP32 Dev Module** si corresponde a su montaje. Pulsa **Verificar**, elige el COM del ESP32 y pulsa **Subir** manualmente. Abre su Monitor Serie a **115200**. Si el ESP32 no entra automáticamente en modo de carga, sigue la secuencia BOOT/EN de su placa.
5. Con las placas apagadas, cruza TX/RX mediante el adaptador, une GND y vuelve a alimentarlas. Conserva los terminales de potencia del relé sin conectar.

## Primeras pruebas

1. En el UNO, confirma la secuencia de LED inicial y el reporte de distancia, porcentaje y volumen. Mueve una tapa plana entre el sensor y el supuesto fondo, fuera de la zona ciega. En el ESP32 deberían aparecer `UART Arduino disponible.` e `IP local ESP32: …`.
2. Desde un equipo en la misma subred, abre `http://IP_DEL_ESP32/api/estado` en el navegador. Sustituye la IP en PowerShell y consulta las tres rutas. Se usa `curl.exe` para ver también el código HTTP cuando hay un error.

   ```powershell
   $espIp = '192.168.1.50' # Reemplaza por la IP que mostró el ESP32.
   curl.exe -i "http://$espIp/api/estado"
   curl.exe -i "http://$espIp/api/configuracion"
   curl.exe -i "http://$espIp/api/conexion"
   curl.exe -i -X POST "http://$espIp/api/estado"
   ```

3. Comprueba que el POST devuelve **405**. En Configuración deben aparecer **1 L**, **30 cm**, **5 cm**, **20 %**, **90 %**, **20.000 ms** y **30.000 ms**. Cambia la posición de la tapa y compara el Monitor Serie del UNO con el JSON.
4. Solo con el relé **sin carga**, prueba un nivel inferior al 20 % (por ejemplo, una distancia de 28 cm). Reduce la distancia hacia 6 cm para superar el 90 % y observar la desactivación. Después repite con nivel bajo durante más de 20 s para verificar el apagado y el bloqueo temporal. El UNO puede liberar el bloqueo antes de 30 s si el nivel alcanza el umbral alto, conforme a la lógica original.
5. Provoca falta de eco y espera a que se agote la ventana del filtro. `/api/estado` debe responder 503 con `sensor: falla_sensor`, mientras `/api/conexion` indica que el enlace UART sigue activo. Apaga luego el UNO mientras el ESP32 sigue encendido. Después de unos cuatro segundos, el estado y la configuración deben responder 503 por ausencia de comunicación, sin publicar mediciones anteriores. Vuelve a encender el UNO y comprueba la recuperación.
6. Para probar la reconexión Wi-Fi, interrumpe temporalmente el acceso a la red de pruebas y restáuralo. El ESP32 reintenta aproximadamente cada 15 s mientras permanezca desconectado y vuelve a imprimir su IP. Si se necesita inspeccionar las tramas, puede usarse un adaptador USB–UART compatible con los niveles del lado observado, conectado solo como receptor y con tierra común. El puerto USB del UNO muestra diagnósticos, no las tramas de D2/D3.

## Riesgos y límites

- **Temporización.** `SoftwareSerial` no puede transmitir y recibir a la vez. Su temporización e interrupciones pueden afectar el eco ultrasónico o alterar el intervalo efectivo de lectura. El UNO transmite hasta tres bytes por pasada (aproximadamente 3,1 ms a 9600 8N1), deja margen antes de la siguiente medición y ejecuta el control original antes de atender UART. El `pulseIn` original todavía puede esperar hasta 30 ms y el monitor USB también puede añadir latencia. Comprueba con el relé sin carga que el apagado y el bloqueo se observen de forma consistente con el enlace activo. [Limitaciones de SoftwareSerial](https://docs.arduino.cc/learn/built-in-libraries/software-serial)
- **Calidad del dato.** La validez se basa en la mediana original y sus límites físicos. El protocolo valida ID, formato y rangos, y carece de CRC o autenticación. La edad HTTP mide la última respuesta del UNO, no el instante de cada eco del filtro. Una solicitud HTTP lenta puede retrasar el sondeo del ESP32. El control del relé sigue en el UNO.
- **Red.** HTTP sin TLS ni autenticación se usa para las primeras pruebas de lectura en una red controlada. Mantén el ESP32 en esa red, sin redirección de puertos, DMZ, túneles ni publicación en Internet. El filtro de subred no reemplaza el control de acceso. Antes de exponer el sistema a un entorno real quedan pendientes autenticación, cifrado, gestión de credenciales y validación de seguridad. Este montaje de demostración no constituye una implementación segura definitiva según [ISO/IEC 27400:2022](https://www.iso.org/standard/44373.html).

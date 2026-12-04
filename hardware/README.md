# MiEstanque · Hardware y comunicación

El prototipo físico usa un **Arduino UNO R3**, un **ESP-WROOM-32**, un **Grove Ultrasonic Ranger v2.0**, tres LED y un módulo de relé. El UNO mide y decide el estado del relé. El ESP32 actúa como puente entre UART y la red Wi-Fi local. En la demostración la salida de potencia del relé se deja sin carga. La simulación de Android usa datos virtuales compartidos por cuenta en Firebase y no acciona el hardware.

El par de firmware del prototipo corresponde a [Arduino UNO](../estanque_uno/estanque_uno.ino) y [ESP32 recuperado](prototipo/estanque_esp32/estanque_esp32.ino). La interfaz se contrastó estáticamente con [EstanqueWifiClient.kt](../app/src/main/java/com/example/miestanque/repository/EstanqueWifiClient.kt). En [la referencia histórica](REFERENCIA_HISTORICA.md) se conserva el ESP32 en modo estación, con UART de consulta y HTTP de lectura.

## Conexiones y alimentación

| Señal | Arduino UNO R3 | Destino |
|---|---|---|
| Disparo y eco en un solo pin | D9 | SIG del Grove. El sketch alterna salida y entrada. |
| Indicadores | D7, D6, D5 | LED rojo, amarillo y verde respectivamente, cada uno con resistencia en serie. |
| Control de relé activo en bajo | D8 | Entrada del módulo de relé. Los contactos de potencia quedan desconectados en la demostración. |
| Telemetría y ACK | D3 TX | GPIO16 RX del ESP32 mediante divisor de 1 kΩ y 2 kΩ, o adaptación UART equivalente de 5 V a 3,3 V. |
| Comandos | D2 RX | GPIO17 TX del ESP32. El sketch del UNO indica conexión directa desde la salida de 3,3 V. También se puede usar el canal inverso de un adaptador adecuado. |
| Referencia | GND | Tierra común con ESP32, sensor, adaptador y circuito de señal del relé. |

El UNO trabaja a 5 V. El Grove v2.0 admite la alimentación de 5 V del montaje. Verifica la alimentación del módulo de relé según su placa. Si el ESP-WROOM-32 está sobre una placa de desarrollo con regulador, se puede alimentar por su USB. Si se usa el módulo sin placa, requiere alimentación regulada de 3,3 V y un programador compatible con ese nivel. El TX de 5 V del UNO debe pasar por la adaptación indicada antes del RX del ESP32. Las conexiones se hacen con las placas apagadas. [Arduino UNO R3](https://docs.arduino.cc/hardware/uno-rev3/) · [Grove v2.0](https://wiki.seeedstudio.com/Grove-Ultrasonic_Ranger/) · [Espressif DevKitC](https://docs.espressif.com/projects/esp-dev-kits/en/latest/esp32/esp32-devkitc/user_guide.html)

## Protocolo serial del UNO

El UNO usa `SoftwareSerial` y el ESP32 usa `Serial2`, ambos a **9600 baudios, 8N1**. Las tramas son ASCII, con campos separados por punto y coma y terminación LF. Ambos receptores ignoran CR. El UNO descarta comandos con caracteres inválidos o fuera de su búfer de 32 bytes, que incluye el terminador nulo. El monitor USB del UNO funciona a **9600** y el del ESP32 a **115200**. El ESP32 muestra las líneas recibidas con el prefijo `UNO>` y las órdenes reenviadas con `APP>`.

| Dirección | Trama |
|---|---|
| UNO → ESP32, cada 1000 ms | `D;<dist_cm>;<porcentaje>;<litros>;<estado>;<bomba>;<modo>;<capacidad_L>` |
| ESP32 → UNO | `C;ON`, `C;OFF`, `C;AUTO` o `C;CAP;<litros>` |
| UNO → ESP32, respuesta al comando | `R;OK;<orden>` o `R;ERR;<motivo>` |

La distancia y el porcentaje se envían con un decimal. El volumen y la capacidad usan dos. Sin medición fiable se envía `-1;-1;-1` para distancia, porcentaje y volumen. Estados válidos del sensor o nivel: `INICIO`, `BAJO`, `MEDIO`, `NORMAL`, `ERROR`. Estados del relé: `ON`, `OFF`, `BLOQ`. Modos: `AUTO`, `MANUAL`, `PAUSA`. El UNO puede rechazar una orden con `FORMATO`, `SENSOR`, `BLOQUEADA`, `NIVEL_ALTO`, `RANGO` o `COMANDO`.

El ESP32 marca la telemetría como vigente durante **3000 ms** desde la última trama válida. Para un comando espera **700 ms** por intento y reintenta una vez si falta el ACK. Las tramas de comando y respuesta carecen de ID de correlación. Si se extravía el ACK, el segundo intento puede reenviar una orden ya aplicada.

## API HTTP y panel web

El ESP32 crea el punto de acceso `MiEstanque` con `WiFi.softAP` y sirve HTTP en el puerto 80. En el montaje, la app abre las solicitudes por Wi-Fi local hacia `192.168.4.1`. El monitor USB muestra la IP efectiva. En `debug`, la excepción HTTP en claro se limita a esa IP. `release` bloquea el tráfico HTTP en claro. En API 37 la app pide el permiso de red local cuando corresponde. [Referencia de Wi-Fi AP de Espressif](https://docs.espressif.com/projects/arduino-esp32/en/latest/libraries/wifi.html)

| Método y ruta | Contrato del cliente |
|---|---|
| `GET /` | HTTP 200 con el panel web. Consulta el estado cada segundo y permite enviar los mismos comandos con el token ingresado en el navegador. |
| `GET /api/estado` | HTTP 200 con un JSON que incluye `conectado` booleano, `edad_ms` entero no negativo, `distancia_cm`, `porcentaje`, `litros`, `capacidad_l`, `estado`, `bomba` y `modo`. Las magnitudes pueden llevar `-1` como dato ausente. Si se pierde UART, el firmware sigue respondiendo HTTP 200 con `conectado: false` y conserva la última telemetría recibida. |
| `POST /api/comando` | Formulario `application/x-www-form-urlencoded` con `token`, `cmd` y `valor` solo para `CAP`. Los comandos válidos son `ON`, `OFF`, `AUTO` y `CAP`. El ACK aceptado es HTTP 200 con `ok: true` y `respuesta: "R;OK;<orden>"`. |

El ESP32 aplica un mínimo de **500 ms** entre comandos reenviados. Devuelve HTTP 401 para `TOKEN`, 400 para `RANGO` o `COMANDO` que detecta antes de enviar por UART, 429 para `LIMITE`, 504 para `SIN_RESPUESTA` y 409 para un rechazo recibido del UNO. Las rutas sin manejador devuelven 404. Las respuestas JSON incluyen `Cache-Control: no-store`.

La revisión estática confirma coincidencia para las rutas, los campos JSON, las cuatro órdenes y sus ACK normales. Un caso límite conservado es `R;ERR;RANGO` devuelto por el UNO: el puente lo envía con HTTP 409, mientras Android espera HTTP 400 para ese motivo. El puente valida la capacidad antes del reenvío.

El punto de acceso usa una contraseña propia. El panel y la consulta de estado están disponibles para los clientes de la red. El token se exige en `POST /api/comando` y viaja en el cuerpo del formulario por HTTP sin TLS. Android lo conserva en memoria durante la sesión y lo limpia al cerrar sesión o ante rechazo del token. Usa credenciales separadas para el Wi-Fi y el control y mantén el montaje en la red local de demostración.

## Calibración y protecciones

- Fondo a **30 cm**, máximo de medición a **5 cm** y capacidad inicial de **1 L**. El porcentaje se calcula linealmente entre esas distancias, se acota a 0–100 % y se multiplica por la capacidad para obtener el volumen. `CAP` acepta **0,1 a 100.000 L**. El valor se conserva en RAM y vuelve a 1 L al reiniciar el UNO.
- El UNO acepta ecos de **3 a 350 cm**, usa un timeout de **30.000 µs** y programa lecturas cada **60 ms**. La mediana usa hasta cinco muestras con un mínimo de tres válidas. El umbral nominal para LED rojo es 20 % y para verde es sobre 60 %, con histéresis de 3 puntos. El amarillo indica nivel medio o parpadea ante fallo del sensor. Con bloqueo, parpadea el LED correspondiente al nivel.
- En automático, el relé se activa a **20 % o menos** y se apaga al **90 % o más**. Después de **20 s** de llenado automático se apaga y entra en bloqueo de **30 s**, que también puede terminar al alcanzar el nivel alto. `ON` inicia el modo manual con máximo de **15 s**, sujeto al sensor, bloqueo y nivel alto. `OFF` apaga de inmediato y pausa por **30 s**. `AUTO` vuelve al control automático.
- Ante falta de eco suficiente para la mediana, el UNO apaga el relé. Si se pierde Wi-Fi, Android pierde el acceso al puente. Si se pierde UART, el puente marca el dato como antiguo al vencer su plazo y una orden sin ACK termina con HTTP 504. El UNO sigue ejecutando su control autónomo y los plazos locales. Android considera vigente la lectura física cuando hay conexión UART y la edad es inferior a 3000 ms. Tras enviar un comando espera 1,05 s para pedir telemetría, ya que el ACK puede precederla.

## Configurar y compilar

Para el UNO, abre `estanque_uno/estanque_uno.ino` en Arduino IDE, instala **Arduino AVR Boards**, selecciona **Arduino Uno** y ejecuta **Verificar**. Con Arduino CLI y el core instalado se puede usar `arduino-cli compile --fqbn arduino:avr:uno estanque_uno`.

Para el ESP32, copia la plantilla en un archivo local y edita solo esa copia. `AP_PASS` requiere una contraseña nueva de 8 a 63 caracteres ASCII y `API_TOKEN` un token nuevo, distinto de esa contraseña. La plantilla deja ambos campos vacíos y valida que se completen antes de compilar. `wifi_secrets.h` queda excluido de Git y de la entrega.

```powershell
Copy-Item .\hardware\prototipo\estanque_esp32\wifi_secrets.example.h .\hardware\prototipo\estanque_esp32\wifi_secrets.h
```

Instala **esp32 by Espressif Systems** en el Gestor de placas. Abre `hardware/prototipo/estanque_esp32/estanque_esp32.ino`, selecciona el modelo de la placa y pulsa **Verificar**. Para una placa compatible con **ESP32 Dev Module** y el core instalado en Arduino CLI, usa `arduino-cli compile --fqbn esp32:esp32:esp32 hardware/prototipo/estanque_esp32`. [Arduino CLI](https://arduino.github.io/arduino-cli/latest/commands/arduino-cli_compile/)

Para una prueba posterior con las placas, conecta UART con tierra común y el relé sin carga, abre el monitor USB del ESP32 a 115200 y verifica las líneas `UNO>`. Conecta el teléfono a la red `MiEstanque`, comprueba el panel y `GET /api/estado`, y usa la variante Android `debug` para el modo **Físico**. La incorporación del sketch se revisó en código fuente; no se realizó una nueva prueba física.

# Consultas, escrituras y evaluación energética

## Comportamiento observado

Logcat registró aproximadamente 33 solicitudes `op=avance metodo=GET http=200` en 22 s, unas 1,5 consultas por segundo en la muestra. Si la captura combina dispositivos, esa tasa es agregada. Cada GET lee el estado confirmado y solicita el ETag; un HTTP 200 en un GET solo confirma la lectura.

El Dashboard simulado en estado `RESUMED` espera a recibir el estado y el reloj de Firebase. Si hay trabajo pendiente, puede consultar y después esperar 400 ms antes de la siguiente iteración. La duración de la solicitud se suma a ese intervalo. En condiciones ideales, el límite de la cadencia del bucle es 2,5 iteraciones por segundo por dispositivo. Dos Dashboard activos pueden consultar en paralelo. La pausa, el bloqueo o un temporizador todavía por vencer también pueden generar GET sin PUT. Por estas razones, 33 GET en 22 s son compatibles con el diseño durante una ventana activa. Para atribuirlos a cada cliente hace falta conservar el serial de ADB y las marcas de tiempo del inicio y fin de la prueba.

El llenado normal avanza como máximo 20 puntos por paso de 2 s, a partir del último estado confirmado en Firebase. El paso final puede ser más corto para llegar al 90 %. Al completar el llenado en modo automático y con el relé apagado, el Dashboard conserva el listener y omite los GET y PUT de avance mientras el estado siga estable. Una serie de GET de avance durante una ventana completamente estable merece revisión con el filtro indicado abajo.

## Optimizaciones implementadas

| Mecanismo | Efecto sobre la actividad |
|---|---|
| Consultas físicas vinculadas al ciclo de vida | Se ejecutan con la pantalla en `STARTED`, la variante compatible, permiso de red local cuando se requiere y sin un comando local en curso. Se cancelan al salir del ciclo de vida. |
| Reconexión al ESP32 | Consulta tras 1 s cuando hay respuesta. Tras fallos consecutivos, el intervalo crece a 2, 4 y 8 s; vuelve a 1 s al recuperarse. El cliente HTTP usa 2,5 s de timeout para conexión y lectura. |
| Firebase y persistencia | Los listeners de Firebase reciben los cambios remotos. La app observa `.info/connected`; un fallo de vaciado de la cola se vuelve a intentar tras 15 s mientras siga en línea. El historial local se guarda en SQLite y el reenvío de registros pendientes se limita a su destino de historial o alertas. |
| Simulación en primer plano | Solo el Dashboard en `RESUMED` intenta avanzar. Configuración e Historial observan el estado. Sin conexión o reloj de Firebase se suspende el avance; al reconectar se vuelve a leer el estado y no se acumulan incrementos pendientes. |
| Selección de registros | Para el origen físico se conserva una muestra inicial y luego por 30 s, variación de al menos 5 puntos o cambio de nivel, relé, modo o capacidad. En simulación se registra un comando que cambia el estado, una transición de relé, modo o nivel, o un avance significativo tras 6 s desde la última muestra. Las alertas se generan por transición. Un estado estable no se reescribe para renovar fechas. |
| Concurrencia | Un mutex serializa escrituras locales de simulación. Cada PUT usa `If-Match` con el ETag de un GET. Un avance que recibe HTTP 412 cede ese intento. Una orden explícita relee y recalcula con un máximo de cuatro intentos y pausas progresivas. Una escritura de resultado incierto se comprueba mediante lectura. |
| Límites temporales del relé | El límite automático es 20 s, el manual 15 s y la pausa y el bloqueo duran 30 s. Al alcanzar el 90 % se detiene el llenado. En físico se aplican en el UNO; en simulación se usan plazos compartidos y el reloj de Firebase. |

## Oportunidades de mejora

- Programar la siguiente consulta alrededor del próximo avance o vencimiento visible, en lugar de comprobar cada 400 ms durante una pausa o bloqueo. Mantener un GET con ETag al momento de escribir.
- Introducir un pequeño desfase entre clientes observados para reducir consultas simultáneas. Comparar el resultado con una sesión de un dispositivo y otra de dos, incluyendo un comando manual durante el avance.
- Medir por separado GET, PUT aceptados, conflictos, latencia y tiempo de pantalla activa. Separar los intervalos de llenado, pausa, estado completado y reconexión antes de comparar resultados.
- Si se evalúa el consumo, medirlo por separado en Android y en el montaje físico con un procedimiento reproducible. Los contadores de Logcat describen actividad de comunicación y no representan una medición de corriente, energía o ahorro de batería.

En cada emulador, usar `adb -s SERIAL logcat -s MiEstanqueFirebase:D` y filtrar por `op=avance`, `metodo=GET` o `metodo=PUT`. Registrar también `op=CAP` y `op=OFF` cuando se prueban órdenes concurrentes.

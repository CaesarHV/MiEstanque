#include <WiFi.h>
#include <WebServer.h>
#include <HardwareSerial.h>
#include <stdio.h>
#include <string.h>

#if __has_include("wifi_secrets.h")
#include "wifi_secrets.h"
#else
#include "wifi_secrets.example.h"
#endif

constexpr int RX_ARDUINO = 16;
constexpr int TX_ARDUINO = 17;
constexpr uint32_t INTERVALO_ESTADO_MS = 1000;
constexpr uint32_t INTERVALO_CONFIG_MS = 5000;
constexpr uint32_t TIMEOUT_UART_MS = 700;
constexpr uint32_t MAX_EDAD_ESTADO_MS = 2500;
constexpr uint32_t MAX_EDAD_CONFIG_MS = 12000;
constexpr uint32_t MAX_SILENCIO_MS = 3500;
constexpr uint32_t REINTENTO_WIFI_MS = 15000;

HardwareSerial arduino(2);
WebServer servidor(80);

struct EstadoArduino {
  char sensor;
  uint32_t distanciaMm;
  uint32_t porcentaje100;
  uint32_t volumenMl;
  char nivel;
  bool rele;
  bool bloqueo;
};

struct ConfigArduino {
  bool valida;
  uint32_t capacidadMl;
  uint32_t fondoMm;
  uint32_t llenoMm;
  uint32_t encendido100;
  uint32_t apagado100;
  uint32_t maxLlenadoMs;
  uint32_t bloqueoMs;
  uint32_t bajo100;
  uint32_t normal100;
  uint32_t histeresis100;
};

bool decodificarEstado(char *const campos[], EstadoArduino &nuevo);
bool decodificarConfig(char *const campos[], ConfigArduino &nueva);

EstadoArduino estado{};
ConfigArduino configuracion{};
bool hayRespuesta = false;
bool hayEstado = false;
bool hayConfiguracion = false;
uint32_t ultimaRespuesta = 0;
uint32_t ultimoEstado = 0;
uint32_t ultimaConfiguracion = 0;

char linea[100];
size_t longitudLinea = 0;
bool descartarLinea = false;
char consultaPendiente = '\0';
uint16_t idConsulta = 0;
uint32_t envioConsulta = 0;
uint32_t ultimaSolicitudEstado = 0;
uint32_t ultimaSolicitudConfig = 0;

bool servidorActivo = false;
uint32_t ultimoIntentoWifi = 0;

bool leerNumero(const char *texto, uint32_t maximo, uint32_t &valor) {
  valor = 0;
  if (*texto == '\0') return false;
  while (*texto) {
    if (*texto < '0' || *texto > '9') return false;
    const uint32_t digito = *texto++ - '0';
    if (valor > maximo / 10 || (valor == maximo / 10 && digito > maximo % 10)) return false;
    valor = valor * 10 + digito;
  }
  return true;
}

bool decodificarEstado(char *const campos[], EstadoArduino &nuevo) {
  if (strlen(campos[2]) != 1 || !strchr("AVFC", campos[2][0])) return false;
  nuevo.sensor = campos[2][0];

  uint32_t rele, bloqueo;
  if (!leerNumero(campos[7], 1, rele) || !leerNumero(campos[8], 1, bloqueo) ||
      (rele && bloqueo) || ((nuevo.sensor == 'F' || nuevo.sensor == 'C') && rele)) return false;

  nuevo.rele = rele;
  nuevo.bloqueo = bloqueo;
  if (nuevo.sensor != 'V') {
    for (size_t i = 3; i <= 6; i++) {
      if (strcmp(campos[i], "-") != 0) return false;
    }
    return true;
  }

  if (strlen(campos[6]) != 1 || !strchr("BMN", campos[6][0])) return false;
  nuevo.nivel = campos[6][0];

  return leerNumero(campos[3], 3500, nuevo.distanciaMm) && nuevo.distanciaMm >= 30 &&
         leerNumero(campos[4], 10000, nuevo.porcentaje100) &&
         leerNumero(campos[5], 1000000000, nuevo.volumenMl);
}

bool decodificarConfig(char *const campos[], ConfigArduino &nueva) {
  uint32_t valida;
  if (!leerNumero(campos[2], 1, valida) ||
      !leerNumero(campos[3], 1000000000, nueva.capacidadMl) ||
      !leerNumero(campos[4], 3500, nueva.fondoMm) ||
      !leerNumero(campos[5], 3500, nueva.llenoMm) ||
      !leerNumero(campos[6], 10000, nueva.encendido100) ||
      !leerNumero(campos[7], 10000, nueva.apagado100) ||
      !leerNumero(campos[8], UINT32_MAX, nueva.maxLlenadoMs) ||
      !leerNumero(campos[9], UINT32_MAX, nueva.bloqueoMs) ||
      !leerNumero(campos[10], 10000, nueva.bajo100) ||
      !leerNumero(campos[11], 10000, nueva.normal100) ||
      !leerNumero(campos[12], 10000, nueva.histeresis100)) return false;

  nueva.valida = valida;
  return !nueva.valida ||
         (nueva.capacidadMl > 0 && nueva.llenoMm >= 30 && nueva.fondoMm > nueva.llenoMm &&
          nueva.encendido100 < nueva.apagado100 && nueva.maxLlenadoMs > 0 &&
          nueva.bloqueoMs > 0 && nueva.bajo100 < nueva.normal100);
}

void procesarLinea(uint32_t ahora) {
  if (!consultaPendiente || ahora - envioConsulta >= TIMEOUT_UART_MS) return;

  char *campos[13] = {linea};
  size_t cantidad = 1;
  for (char *p = linea; *p; p++) {
    if (*p != ',') continue;
    if (cantidad == sizeof(campos) / sizeof(campos[0])) return;
    *p = '\0';
    campos[cantidad++] = p + 1;
  }

  uint32_t id;
  if (cantidad < 2 || strlen(campos[0]) != 1 || campos[0][0] != consultaPendiente ||
      !leerNumero(campos[1], 65535, id) || id != idConsulta) return;

  if (consultaPendiente == 'S' && cantidad == 9) {
    EstadoArduino nuevo{};
    if (!decodificarEstado(campos, nuevo)) return;
    estado = nuevo;
    hayEstado = true;
    ultimoEstado = ahora;
  } else if (consultaPendiente == 'C' && cantidad == 13) {
    ConfigArduino nueva{};
    if (!decodificarConfig(campos, nueva)) return;
    configuracion = nueva;
    hayConfiguracion = true;
    ultimaConfiguracion = ahora;
  } else {
    return;
  }

  if (!hayRespuesta || ahora - ultimaRespuesta > MAX_SILENCIO_MS) {
    Serial.println("UART Arduino disponible.");
  }
  hayRespuesta = true;
  ultimaRespuesta = ahora;
  consultaPendiente = '\0';
}

void recibirArduino() {
  for (size_t i = 0; i < 128 && arduino.available(); i++) {
    const char recibido = static_cast<char>(arduino.read());
    if (recibido == '\n') {
      if (!descartarLinea && longitudLinea) {
        if (linea[longitudLinea - 1] == '\r') longitudLinea--;
        linea[longitudLinea] = '\0';
        procesarLinea(millis());
      }
      longitudLinea = 0;
      descartarLinea = false;
    } else if (longitudLinea < sizeof(linea) - 1 && recibido != '\0' && !descartarLinea) {
      linea[longitudLinea++] = recibido;
    } else {
      descartarLinea = true;
    }
  }
}

void consultarArduino(uint32_t ahora) {
  if (consultaPendiente && ahora - envioConsulta >= TIMEOUT_UART_MS) {
    consultaPendiente = '\0';
    // Una respuesta parcial no debe contaminar la siguiente consulta.
    longitudLinea = 0;
    descartarLinea = false;
  }
  if (consultaPendiente) return;

  if (ahora - ultimaSolicitudEstado >= INTERVALO_ESTADO_MS) {
    consultaPendiente = 'S';
    ultimaSolicitudEstado = ahora;
  } else if (ahora - ultimaSolicitudConfig >= INTERVALO_CONFIG_MS) {
    consultaPendiente = 'C';
    ultimaSolicitudConfig = ahora;
  } else {
    return;
  }

  if (++idConsulta == 0) idConsulta = 1;
  envioConsulta = ahora;
  arduino.printf("%c,%u\n", consultaPendiente, static_cast<unsigned>(idConsulta));
}

bool arduinoDisponible(uint32_t ahora) {
  return hayRespuesta && ahora - ultimaRespuesta <= MAX_SILENCIO_MS;
}

bool estadoActual(uint32_t ahora) {
  return arduinoDisponible(ahora) && hayEstado && ahora - ultimoEstado <= MAX_EDAD_ESTADO_MS;
}

bool configActual(uint32_t ahora) {
  return arduinoDisponible(ahora) && hayConfiguracion && ahora - ultimaConfiguracion <= MAX_EDAD_CONFIG_MS;
}

const char *boolJson(bool valor) {
  return valor ? "true" : "false";
}

const char *nombreSensor(char codigo) {
  switch (codigo) {
    case 'V': return "valido";
    case 'A': return "iniciando";
    case 'F': return "falla_sensor";
    case 'C': return "configuracion_invalida";
    default: return "desconocido";
  }
}

const char *nombreNivel(char codigo) {
  switch (codigo) {
    case 'B': return "bajo";
    case 'M': return "medio";
    case 'N': return "normal";
    default: return "desconocido";
  }
}

void enviarJson(int codigo, const char *json) {
  servidor.sendHeader("Cache-Control", "no-store");
  servidor.send(codigo, "application/json; charset=utf-8", json);
}

void servirEstado() {
  const uint32_t ahora = millis();
  if (!estadoActual(ahora)) {
    if (!arduinoDisponible(ahora)) {
      enviarJson(503, R"({"valido":false,"motivo":"sin_respuesta_arduino","medicion":null})");
    } else if (!hayEstado) {
      enviarJson(503, R"({"valido":false,"motivo":"sin_medicion","medicion":null})");
    } else {
      enviarJson(503, R"({"valido":false,"motivo":"medicion_antigua","medicion":null})");
    }
    return;
  }

  char json[320];
  const unsigned long edad = ahora - ultimoEstado;
  const bool valida = estado.sensor == 'V';
  if (!valida) {
    snprintf(json, sizeof(json),
             R"({"valido":false,"sensor":"%s","edad_ms":%lu,"rele_activo":%s,"bloqueado":%s,"medicion":null})",
             nombreSensor(estado.sensor), edad, boolJson(estado.rele), boolJson(estado.bloqueo));
    enviarJson(503, json);
    return;
  }

  char capacidad[24] = "null";
  if (configActual(ahora) && configuracion.valida) {
    snprintf(capacidad, sizeof(capacidad), "%.3f", configuracion.capacidadMl / 1000.0);
  }
  snprintf(json, sizeof(json),
           R"({"valido":true,"sensor":"valido","edad_ms":%lu,"rele_activo":%s,"bloqueado":%s,"capacidad_l":%s,"medicion":{"distancia_cm":%.1f,"porcentaje":%.2f,"litros":%.3f,"nivel":"%s"}})",
           edad, boolJson(estado.rele), boolJson(estado.bloqueo), capacidad,
           estado.distanciaMm / 10.0, estado.porcentaje100 / 100.0,
           estado.volumenMl / 1000.0, nombreNivel(estado.nivel));
  enviarJson(200, json);
}

void servirConfiguracion() {
  const uint32_t ahora = millis();
  if (!configActual(ahora)) {
    const char *motivo = !arduinoDisponible(ahora) ? "sin_respuesta_arduino" :
                         !hayConfiguracion ? "sin_configuracion" : "configuracion_antigua";
    char json[96];
    snprintf(json, sizeof(json), R"({"valida":false,"motivo":"%s","configuracion":null})", motivo);
    enviarJson(503, json);
    return;
  }

  char json[390];
  snprintf(json, sizeof(json),
           R"({"valida":%s,"edad_ms":%lu,"configuracion":{"capacidad_l":%.3f,"distancia_fondo_cm":%.1f,"distancia_lleno_cm":%.1f,"encendido_pct":%.2f,"apagado_pct":%.2f,"max_llenado_ms":%lu,"bloqueo_ms":%lu,"led_bajo_pct":%.2f,"led_normal_pct":%.2f,"histeresis_pct":%.2f}})",
           boolJson(configuracion.valida), static_cast<unsigned long>(ahora - ultimaConfiguracion),
           configuracion.capacidadMl / 1000.0, configuracion.fondoMm / 10.0,
           configuracion.llenoMm / 10.0, configuracion.encendido100 / 100.0,
           configuracion.apagado100 / 100.0, static_cast<unsigned long>(configuracion.maxLlenadoMs),
           static_cast<unsigned long>(configuracion.bloqueoMs),
           configuracion.bajo100 / 100.0, configuracion.normal100 / 100.0,
           configuracion.histeresis100 / 100.0);
  enviarJson(configuracion.valida ? 200 : 503, json);
}

void servirConexion() {
  const uint32_t ahora = millis();
  char edad[16] = "null";
  if (hayRespuesta) {
    snprintf(edad, sizeof(edad), "%lu", static_cast<unsigned long>(ahora - ultimaRespuesta));
  }

  char json[224];
  snprintf(json, sizeof(json),
           R"({"wifi_conectado":true,"arduino_conectado":%s,"ultima_respuesta_ms":%s,"estado_actual":%s,"medicion_valida":%s,"configuracion_actual":%s})",
           boolJson(arduinoDisponible(ahora)), edad, boolJson(estadoActual(ahora)),
           boolJson(estadoActual(ahora) && estado.sensor == 'V'), boolJson(configActual(ahora)));
  enviarJson(200, json);
}

void atenderPeticionHttp() {
  const uint32_t mascara = static_cast<uint32_t>(WiFi.subnetMask());
  const uint32_t cliente = static_cast<uint32_t>(servidor.client().remoteIP());
  const uint32_t local = static_cast<uint32_t>(WiFi.localIP());
  if (!mascara || (cliente & mascara) != (local & mascara)) {
    enviarJson(403, R"({"error":"fuera_de_subred"})");
    return;
  }

  const String ruta = servidor.uri();
  if (ruta != "/api/estado" && ruta != "/api/configuracion" && ruta != "/api/conexion") {
    enviarJson(404, R"({"error":"ruta_desconocida"})");
  } else if (servidor.method() != HTTP_GET) {
    servidor.sendHeader("Allow", "GET");
    enviarJson(405, R"({"error":"metodo_no_permitido"})");
  } else if (ruta == "/api/estado") {
    servirEstado();
  } else if (ruta == "/api/configuracion") {
    servirConfiguracion();
  } else {
    servirConexion();
  }
}

void atenderWifi(uint32_t ahora) {
  if (!WIFI_SSID[0]) return;

  if (WiFi.status() == WL_CONNECTED) {
    if (!servidorActivo) {
      servidor.begin();
      servidorActivo = true;
      Serial.print("IP local ESP32: ");
      Serial.println(WiFi.localIP());
    }
    servidor.handleClient();
  } else {
    if (servidorActivo) {
      servidor.stop();
      servidorActivo = false;
      Serial.println("Wi-Fi desconectado.");
    }
    if (ahora - ultimoIntentoWifi >= REINTENTO_WIFI_MS) {
      ultimoIntentoWifi = ahora;
      Serial.println("Reintentando Wi-Fi...");
      WiFi.reconnect();
    }
  }
}

void setup() {
  Serial.begin(115200);
  arduino.begin(9600, SERIAL_8N1, RX_ARDUINO, TX_ARDUINO);
  ultimaSolicitudEstado = millis() - INTERVALO_ESTADO_MS;
  ultimaSolicitudConfig = millis() - INTERVALO_CONFIG_MS;

  servidor.on("/api/estado", HTTP_GET, atenderPeticionHttp);
  servidor.on("/api/configuracion", HTTP_GET, atenderPeticionHttp);
  servidor.on("/api/conexion", HTTP_GET, atenderPeticionHttp);
  servidor.onNotFound(atenderPeticionHttp);

  if (WIFI_SSID[0]) {
    WiFi.persistent(false);
    WiFi.mode(WIFI_STA);
    WiFi.setAutoReconnect(false);
    ultimoIntentoWifi = millis();
    WiFi.begin(WIFI_SSID, WIFI_PASSWORD);
    Serial.println("Conectando a la red Wi-Fi local...");
  } else {
    Serial.println("Wi-Fi sin configurar. La consulta UART sigue activa.");
  }
}

void loop() {
  recibirArduino();
  const uint32_t ahora = millis();
  consultarArduino(ahora);
  atenderWifi(ahora);
}

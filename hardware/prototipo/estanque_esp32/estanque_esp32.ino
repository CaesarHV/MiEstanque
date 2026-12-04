/*
  ============================================================
  MiEstanque - ESP32 DevKit (ESP-WROOM-32): PUENTE Wi-Fi
  ------------------------------------------------------------
  - Recibe del Arduino UNO, por UART (Serial2), una linea de datos por segundo.
  - Crea su propia red Wi-Fi (punto de acceso con WPA2) y publica:
      GET  /             panel web para el telefono (demo sin app)
      GET  /api/estado   datos en JSON (lo que consume la app Android)
      POST /api/comando  comandos de la lista cerrada, con token
  - NO decide sobre la bomba: solo valida y reenvia. El Arduino vuelve a validar.

  Conexiones:
    ESP32 RX2 (GPIO16) <- divisor 1k/2k <- Arduino D3 (TX)   [el ESP32 NO tolera 5 V]
    ESP32 TX2 (GPIO17) -> Arduino D2 (RX)                     [directo]
    ESP32 GND          -> GND comun con el Arduino
    Alimentacion: por su propio USB.

  Uso: conecta el telefono a la red "MiEstanque" y abre http://192.168.4.1
  ============================================================
*/
#include <WiFi.h>
#include <WebServer.h>
#include "wifi_secrets.h"

// ================== 1. CONFIGURACION (cambiar antes de la demo) ==================

const char *AP_SSID   = "MiEstanque";

const int  UART_RX  = 16;   // RX2
const int  UART_TX  = 17;   // TX2
const long BAUD_UNO = 9600; // debe coincidir con el Arduino

const unsigned long DATO_VIGENTE_MS    = 3000;  // sin datos por mas de 3 s = desconectado
const unsigned long ESPERA_RESPUESTA_MS = 700;  // espera de la respuesta del Arduino
const unsigned long PAUSA_ENTRE_CMD_MS  = 500;  // limite de comandos (anti saturacion)

// ================== 2. ESTADO ==================

WebServer server(80);

struct EstadoEstanque {
  bool valido = false;
  float distanciaCm = -1, porcentaje = -1, litros = -1, capacidadL = -1;
  String estado = "INICIO", bomba = "OFF", modo = "AUTO";
  unsigned long recibidoMs = 0;
} est;

String bufLinea;
String ultimaRespuesta = "";
bool   respuestaNueva  = false;
unsigned long ultimoComandoMs = 0;

const char *ESTADOS[] = {"INICIO", "BAJO", "MEDIO", "NORMAL", "ERROR"};
const char *BOMBAS[]  = {"ON", "OFF", "BLOQ"};
const char *MODOS[]   = {"AUTO", "MANUAL", "PAUSA"};

// ================== 3. VALIDACION DE PAYLOADS DEL ARDUINO ==================

bool enLista(const String &v, const char *const *lista, int n) {
  for (int i = 0; i < n; i++) if (v == lista[i]) return true;
  return false;
}

// Acepta solo "-1" o un numero dentro de [min, max]
bool numeroValido(const String &s, float minimo, float maximo, float &salida) {
  if (s.length() == 0 || s.length() > 10) return false;
  for (size_t i = 0; i < s.length(); i++) {
    char c = s[i];
    if (!isdigit(c) && c != '.' && c != '-') return false;
  }
  salida = s.toFloat();
  if (s == "-1") return true;
  return salida >= minimo && salida <= maximo;
}

int dividir(const String &s, String *partes, int maximo) {
  int n = 0, inicio = 0;
  while (n < maximo) {
    int p = s.indexOf(';', inicio);
    if (p < 0) { partes[n++] = s.substring(inicio); break; }
    partes[n++] = s.substring(inicio, p);
    inicio = p + 1;
  }
  return n;
}

void procesarLinea(const String &linea) {
  Serial.print("UNO> ");
  Serial.println(linea);

  if (linea.startsWith("D;")) {
    String c[9];
    if (dividir(linea, c, 9) != 8) return;            // cantidad de campos exacta
    float d, p, l, cap;
    if (!numeroValido(c[1], 0, 400, d))      return;
    if (!numeroValido(c[2], 0, 100, p))      return;
    if (!numeroValido(c[3], 0, 100000, l))   return;
    if (!numeroValido(c[7], 0.1, 100000, cap)) return;
    if (!enLista(c[4], ESTADOS, 5) || !enLista(c[5], BOMBAS, 3) || !enLista(c[6], MODOS, 3)) return;

    est.distanciaCm = d; est.porcentaje = p; est.litros = l; est.capacidadL = cap;
    est.estado = c[4];   est.bomba = c[5];   est.modo = c[6];
    est.valido = true;
    est.recibidoMs = millis();

  } else if (linea.startsWith("R;")) {
    // Solo mayusculas, numeros, '_' y ';' (evita inyectar texto en el JSON o la pagina)
    for (size_t i = 0; i < linea.length(); i++) {
      char c = linea[i];
      if (!isupper(c) && !isdigit(c) && c != '_' && c != ';') return;
    }
    ultimaRespuesta = linea;
    respuestaNueva  = true;
  }
}

void leerArduino() {
  while (Serial2.available()) {
    char c = (char)Serial2.read();
    if (c == '\r') continue;
    if (c == '\n') { procesarLinea(bufLinea); bufLinea = ""; continue; }
    if (bufLinea.length() < 96) bufLinea += c;
    else bufLinea = "";                                // linea anomala: se descarta
  }
}

// Envia un comando y espera la respuesta. Reintenta una vez: el Arduino no puede
// recibir mientras transmite (SoftwareSerial), asi que un comando puede perderse.
String enviarAlArduino(const String &linea) {
  for (int intento = 0; intento < 2; intento++) {
    respuestaNueva = false;
    Serial2.print(linea);
    Serial2.print('\n');
    unsigned long t0 = millis();
    while (millis() - t0 < ESPERA_RESPUESTA_MS) {
      leerArduino();
      if (respuestaNueva) return ultimaRespuesta;
      delay(2);
    }
  }
  return "";
}

// ================== 4. API HTTP ==================

// Comparacion en tiempo constante: no revela cuantos caracteres coinciden
bool tokenValido(const String &t) {
  size_t n = strlen(API_TOKEN);
  if (t.length() != n) return false;
  uint8_t dif = 0;
  for (size_t i = 0; i < n; i++) dif |= (uint8_t)(t[i] ^ API_TOKEN[i]);
  return dif == 0;
}

void responderJson(int codigo, bool ok, const String &respuesta) {
  String json = String("{\"ok\":") + (ok ? "true" : "false") + ",\"respuesta\":\"" + respuesta + "\"}";
  server.sendHeader("Cache-Control", "no-store");
  server.send(codigo, "application/json", json);
}

void handleEstado() {
  bool conectado = est.valido && (millis() - est.recibidoMs < DATO_VIGENTE_MS);
  char json[360];
  snprintf(json, sizeof(json),
           "{\"conectado\":%s,\"edad_ms\":%lu,\"distancia_cm\":%.1f,\"porcentaje\":%.1f,"
           "\"litros\":%.2f,\"capacidad_l\":%.2f,\"estado\":\"%s\",\"bomba\":\"%s\",\"modo\":\"%s\"}",
           conectado ? "true" : "false",
           est.valido ? (unsigned long)(millis() - est.recibidoMs) : 0UL,
           est.distanciaCm, est.porcentaje, est.litros, est.capacidadL,
           est.estado.c_str(), est.bomba.c_str(), est.modo.c_str());
  server.sendHeader("Cache-Control", "no-store");
  server.send(200, "application/json", String(json));
}

void handleComando() {
  if (!tokenValido(server.arg("token"))) { responderJson(401, false, "R;ERR;TOKEN"); return; }
  if (millis() - ultimoComandoMs < PAUSA_ENTRE_CMD_MS) { responderJson(429, false, "R;ERR;LIMITE"); return; }

  String cmd = server.arg("cmd");
  String linea;
  if (cmd == "ON" || cmd == "OFF" || cmd == "AUTO") {
    linea = "C;" + cmd;
  } else if (cmd == "CAP") {
    float v;
    String valor = server.arg("valor");
    if (valor.indexOf('-') >= 0 || !numeroValido(valor, 0.1, 100000, v)) {
      responderJson(400, false, "R;ERR;RANGO");
      return;
    }
    linea = "C;CAP;" + String(v, 2);
  } else {
    responderJson(400, false, "R;ERR;COMANDO");        // lista cerrada
    return;
  }

  ultimoComandoMs = millis();
  Serial.print("APP> ");
  Serial.println(linea);
  String r = enviarAlArduino(linea);
  if (r.length() == 0) { responderJson(504, false, "R;ERR;SIN_RESPUESTA"); return; }
  bool ok = r.startsWith("R;OK");
  responderJson(ok ? 200 : 409, ok, r);
}

// ================== 5. PANEL WEB (demo desde el navegador del telefono) ==================

const char PAGINA[] = R"rawliteral(<!DOCTYPE html><html lang="es"><head><meta charset="utf-8">
<meta name="viewport" content="width=device-width,initial-scale=1"><title>MiEstanque</title>
<style>
body{font-family:system-ui,sans-serif;margin:0;background:#eef3f8;color:#1d2733}
header{background:#1b2a41;color:#fff;padding:14px 18px;font-size:20px;font-weight:600;display:flex;justify-content:space-between;align-items:center}
#conexion{font-size:13px}
main{padding:14px;max-width:460px;margin:auto}
.card{background:#fff;border-radius:12px;padding:16px;margin-bottom:12px;box-shadow:0 1px 3px #0002}
.fila{display:flex;justify-content:space-between;padding:5px 0;border-bottom:1px solid #eef1f4}
.tanque{height:170px;width:110px;border:3px solid #5a7a99;border-top:0;border-radius:0 0 8px 8px;position:relative;margin:4px auto;background:#f5f9fc;overflow:hidden}
#agua{position:absolute;bottom:0;left:0;right:0;background:#4aa3df;transition:height .6s}
#pct{text-align:center;font-size:40px;font-weight:700;margin:6px 0 4px}
.badge{padding:3px 10px;border-radius:12px;color:#fff;font-weight:600;background:#888}
button{border:0;border-radius:8px;padding:12px;font-size:15px;font-weight:600;color:#fff;width:100%;margin-top:8px}
input{width:100%;box-sizing:border-box;padding:10px;border:1px solid #c5cfda;border-radius:8px;font-size:15px;margin-top:8px}
#msg{min-height:20px;font-size:14px;margin-top:10px}
</style></head><body>
<header>MiEstanque <span id="conexion">...</span></header>
<main>
<div class="card">
 <div class="tanque"><div id="agua" style="height:0"></div></div>
 <div id="pct">--%</div>
 <div class="fila"><span>Volumen</span><b id="litros">-- L</b></div>
 <div class="fila"><span>Distancia</span><b id="dist">-- cm</b></div>
 <div class="fila"><span>Nivel</span><span id="estado" class="badge">--</span></div>
 <div class="fila"><span>Bomba</span><b id="bomba">--</b></div>
 <div class="fila"><span>Modo</span><b id="modo">--</b></div>
 <div class="fila"><span>Capacidad</span><b id="cap">-- L</b></div>
</div>
<div class="card"><b>Control</b>
 <input id="token" type="password" placeholder="Token de acceso" autocomplete="off">
 <button style="background:#1f6fd1" onclick="cmd('ON')">Llenar ahora (manual, 15 s)</button>
 <button style="background:#d62828" onclick="cmd('OFF')">Detener bomba (pausa 30 s)</button>
 <button style="background:#2e7d32" onclick="cmd('AUTO')">Volver a modo automatico</button>
 <input id="valor" type="number" min="0.1" step="0.1" placeholder="Capacidad del estanque (litros)">
 <button style="background:#555" onclick="cmd('CAP')">Guardar capacidad</button>
 <div id="msg"></div>
</div>
</main>
<script>
const COLOR={BAJO:'#d62828',MEDIO:'#d9a100',NORMAL:'#2e7d32',ERROR:'#555',INICIO:'#888'};
const MOTIVO={ON:'Llenado manual iniciado',OFF:'Bomba detenida (pausa 30 s)',AUTO:'Modo automatico activo',
 CAP:'Capacidad guardada',TOKEN:'Token incorrecto',LIMITE:'Espera un momento entre comandos',
 COMANDO:'Comando no permitido',RANGO:'Valor fuera de rango',SENSOR:'Falla del sensor: bomba no disponible',
 BLOQUEADA:'Bomba bloqueada por tiempo maximo',NIVEL_ALTO:'El estanque ya esta lleno',
 FORMATO:'Formato invalido',SIN_RESPUESTA:'El Arduino no respondio'};
const $=id=>document.getElementById(id);
function txt(id,v){$(id).textContent=v;}  // textContent: nunca interpreta HTML (evita XSS)
async function actualizar(){
 try{
  const e=await (await fetch('/api/estado',{cache:'no-store'})).json();
  txt('conexion',e.conectado?'● En linea':'● Sin datos del Arduino');
  $('conexion').style.color=e.conectado?'#7CFC9A':'#ff9a9a';
  const ok=e.conectado&&e.porcentaje>=0;
  txt('pct',ok?e.porcentaje.toFixed(1)+'%':'--%');
  $('agua').style.height=(ok?e.porcentaje:0)+'%';
  txt('litros',ok?e.litros.toFixed(2)+' L':'-- L');
  txt('dist',ok?e.distancia_cm.toFixed(1)+' cm':'-- cm');
  const est=e.conectado?e.estado:'--';
  txt('estado',est);$('estado').style.background=COLOR[est]||'#888';
  txt('bomba',e.conectado?e.bomba:'--');txt('modo',e.conectado?e.modo:'--');
  txt('cap',e.capacidad_l>0?e.capacidad_l.toFixed(2)+' L':'-- L');
 }catch(err){txt('conexion','● Sin conexion con el ESP32');$('conexion').style.color='#ff9a9a';}
}
async function cmd(c){
 const p=new URLSearchParams({token:$('token').value,cmd:c});
 if(c==='CAP')p.append('valor',$('valor').value);
 try{
  const j=await (await fetch('/api/comando',{method:'POST',body:p})).json();
  const clave=j.respuesta.split(';').pop();
  txt('msg',(j.ok?'✔ ':'✖ ')+(MOTIVO[clave]||j.respuesta));
  $('msg').style.color=j.ok?'#2e7d32':'#d62828';
 }catch(err){txt('msg','✖ Sin respuesta del ESP32');$('msg').style.color='#d62828';}
 actualizar();
}
setInterval(actualizar,1000);actualizar();
</script></body></html>)rawliteral";

void handleRaiz() {
  server.send(200, "text/html; charset=utf-8", String(PAGINA));
}

void handleNoEncontrado() {
  server.send(404, "text/plain", "No encontrado");
}

// ================== 6. SETUP / LOOP ==================

void setup() {
  Serial.begin(115200);                                  // USB: Monitor Serie del ESP32
  Serial2.begin(BAUD_UNO, SERIAL_8N1, UART_RX, UART_TX); // enlace con el Arduino
  bufLinea.reserve(100);

  WiFi.mode(WIFI_AP);
  if (!WiFi.softAP(AP_SSID, AP_PASS)) {
    Serial.println("ERROR: no se pudo crear la red Wi-Fi (revisa que la clave tenga 8+ caracteres)");
  }
  Serial.println();
  Serial.println("=== MiEstanque - ESP32 ===");
  Serial.print("Red Wi-Fi: ");    Serial.println(AP_SSID);
  Serial.print("Panel web: http://");
  Serial.println(WiFi.softAPIP());

  server.on("/", HTTP_GET, handleRaiz);
  server.on("/api/estado", HTTP_GET, handleEstado);
  server.on("/api/comando", HTTP_POST, handleComando);
  server.onNotFound(handleNoEncontrado);
  server.begin();
}

void loop() {
  leerArduino();
  server.handleClient();
}

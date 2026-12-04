/*
  ============================================================
  MiEstanque - Arduino UNO R3 (CONTROL LOCAL)
  Sensor Grove Ultrasonic Ranger v2.0 + 3 LEDs + rele/bomba
  + enlace UART con el ESP32 (puente Wi-Fi hacia la app)
  ------------------------------------------------------------
  El Arduino es el UNICO que decide sobre la bomba.
  El ESP32 solo transmite datos y comandos: si se cae el
  Wi-Fi o el ESP32, el control automatico sigue funcionando.

  Protocolo UART (texto, una linea por mensaje, 9600 bps):
    Arduino -> ESP32 (cada 1 s):
      D;<dist_cm>;<porcentaje>;<litros>;<estado>;<bomba>;<modo>;<capacidad_L>
      estado: INICIO | BAJO | MEDIO | NORMAL | ERROR
      bomba : ON | OFF | BLOQ          modo: AUTO | MANUAL | PAUSA
    ESP32 -> Arduino (comandos permitidos, lista cerrada):
      C;ON          llenado manual (max 15 s o hasta nivel alto)
      C;OFF         detiene la bomba y pausa el modo automatico 30 s
      C;AUTO        vuelve al modo automatico
      C;CAP;<L>     cambia la capacidad del estanque (litros)
    Arduino -> ESP32 (respuesta a cada comando):
      R;OK;<ORDEN>  o  R;ERR;<MOTIVO>
  ============================================================
*/
#include <SoftwareSerial.h>

// ================== 1. CONFIGURACION ==================

// --- Pines ---
const byte PIN_SIG      = 9;   // Grove: cable amarillo (SIG). Un solo pin dispara y recibe el eco
const byte LED_ROJO     = 7;
const byte LED_AMARILLO = 6;
const byte LED_VERDE    = 5;
const byte PIN_RELE     = 8;
const byte PIN_ESP_RX   = 2;   // recibe desde ESP32 TX2 (GPIO17)  - conexion directa
const byte PIN_ESP_TX   = 3;   // envia a ESP32 RX2 (GPIO16)       - SIEMPRE por divisor 1k/2k
const long BAUD_ESP     = 9600;

// --- Rele: true si el modulo se activa con LOW. Si la bomba parte encendida, cambia a false.
const bool RELE_ACTIVO_EN_BAJO = true;

// --- Geometria (DEMO con tapa). Con el estanque real, medir y reemplazar ---
const float D_VACIO_CM          = 30.0;  // distancia sensor -> fondo        (0 %)
const float D_LLENO_CM          = 5.0;   // distancia sensor -> nivel maximo (100 %)
const float CAPACIDAD_INICIAL_L = 1.0;   // litros entre 0 % y 100 % (la app puede cambiarla)
const float CAPACIDAD_MIN_L     = 0.1;   // rango aceptado para el comando CAP
const float CAPACIDAD_MAX_L     = 100000.0;

// --- Umbrales de los LEDs (%) ---
const float UMBRAL_BAJO   = 20.0;  // nivel <= 20 %   -> LED rojo
const float UMBRAL_NORMAL = 60.0;  // nivel >  60 %   -> LED verde (entre ambos: amarillo)
const float HISTERESIS    = 3.0;   // margen para que el LED no "titile" en el limite

// --- Bomba ---
const float PCT_ENCENDER = 20.0;   // modo AUTO: enciende con nivel <= 20 %
const float PCT_APAGAR   = 90.0;   // apaga con nivel >= 90 % (en todos los modos)
const unsigned long TIEMPO_MAX_BOMBA_MS = 20000UL;  // DEMO: 20 s maximo encendida en AUTO
const unsigned long TIEMPO_BLOQUEO_MS   = 30000UL;  // espera tras superar el maximo
const unsigned long DURACION_MANUAL_MS  = 15000UL;  // el llenado manual vence solo
const unsigned long DURACION_PAUSA_MS   = 30000UL;  // la pausa vence sola

// --- Sensor ---
const float DIST_MIN_VALIDA = 3.0;            // zona ciega aprox. del sensor Grove
const float DIST_MAX_VALIDA = 350.0;          // alcance nominal aprox. del sensor Grove
const unsigned long TIMEOUT_ECO_US = 30000UL; // evita que pulseIn congele el programa
const unsigned long INTERVALO_LECTURA_MS    = 60;
const unsigned long INTERVALO_REPORTE_MS    = 500;   // Monitor Serie (USB)
const unsigned long INTERVALO_TELEMETRIA_MS = 1000;  // envio al ESP32
const byte N_LECTURAS  = 5;   // ventana del filtro de mediana
const byte MIN_VALIDAS = 3;   // lecturas validas minimas para confiar en el dato

// ================== 2. ESTADO DEL SISTEMA ==================

enum Nivel { SIN_DATO, BAJO, MEDIO, NORMAL };
enum Modo  { AUTO, MANUAL, PAUSA };

SoftwareSerial enlaceEsp(PIN_ESP_RX, PIN_ESP_TX);

float lecturas[N_LECTURAS];
byte  indiceLectura   = 0;
byte  lecturasTomadas = 0;

bool  configOk    = false;
bool  sensorOk    = false;
Nivel nivelActual = SIN_DATO;
float distanciaCm = 0.0;
float porcentaje  = 0.0;
float litros      = 0.0;
float capacidadL  = CAPACIDAD_INICIAL_L;

Modo modo = AUTO;
unsigned long inicioModo = 0;

bool bombaEncendida = false;
bool bombaBloqueada = false;
unsigned long inicioBomba   = 0;
unsigned long inicioBloqueo = 0;

unsigned long ultimaLectura    = 0;
unsigned long ultimoReporte    = 0;
unsigned long ultimaTelemetria = 0;

char bufCmd[32];          // linea de comando recibida del ESP32
byte lenCmd = 0;
bool descartando = false; // linea demasiado larga o con caracteres invalidos

// ================== 3. RELE / BOMBA ==================

void escribirRele(bool encender) {
  digitalWrite(PIN_RELE, (encender != RELE_ACTIVO_EN_BAJO) ? HIGH : LOW);
}

void encenderBomba(unsigned long ahora, const __FlashStringHelper *motivo) {
  escribirRele(true);
  bombaEncendida = true;
  inicioBomba = ahora;
  Serial.print(F(">> Bomba ENCENDIDA: "));
  Serial.println(motivo);
}

void apagarBomba(const __FlashStringHelper *motivo) {
  escribirRele(false);
  if (bombaEncendida) {
    Serial.print(F(">> Bomba APAGADA: "));
    Serial.println(motivo);
  }
  bombaEncendida = false;
}

void volverAAuto(const __FlashStringHelper *motivo) {
  modo = AUTO;
  Serial.print(F(">> Modo AUTO: "));
  Serial.println(motivo);
}

void controlarBomba(unsigned long ahora) {
  // Falla segura: sin dato confiable, la bomba nunca queda encendida
  if (!sensorOk) {
    apagarBomba(F("falla del sensor"));
    return;
  }

  // Los modos manuales vencen solos: una perdida de conexion no deja nada "pegado"
  if (modo == MANUAL && ahora - inicioModo >= DURACION_MANUAL_MS) {
    apagarBomba(F("vencio el llenado manual"));
    volverAAuto(F("fin del llenado manual"));
  }
  if (modo == PAUSA && ahora - inicioModo >= DURACION_PAUSA_MS) {
    volverAAuto(F("fin de la pausa"));
  }

  if (modo == PAUSA) {
    apagarBomba(F("pausa solicitada"));
    return;
  }

  if (modo == MANUAL) {
    if (porcentaje >= PCT_APAGAR) {
      apagarBomba(F("nivel alto alcanzado"));
      volverAAuto(F("estanque lleno"));
    } else if (!bombaEncendida) {
      encenderBomba(ahora, F("llenado manual desde la app"));
    }
    return;
  }

  // ----- Modo AUTO -----
  if (bombaBloqueada) {
    // Se libera al cumplir la espera o si el nivel ya subio (estanque rellenado)
    if (porcentaje >= PCT_APAGAR || ahora - inicioBloqueo >= TIEMPO_BLOQUEO_MS) {
      bombaBloqueada = false;
      Serial.println(F(">> Fin del bloqueo: la bomba puede volver a operar"));
    }
    return;
  }

  if (bombaEncendida) {
    if (porcentaje >= PCT_APAGAR) {
      apagarBomba(F("nivel alto alcanzado"));
    } else if (ahora - inicioBomba >= TIEMPO_MAX_BOMBA_MS) {
      apagarBomba(F("tiempo maximo superado"));
      bombaBloqueada = true;
      inicioBloqueo = ahora;
      Serial.println(F("!! Bomba BLOQUEADA temporalmente (revisar agua / fuga)"));
    }
  } else if (porcentaje <= PCT_ENCENDER) {
    encenderBomba(ahora, F("nivel bajo"));
  }
}

// ================== 4. SENSOR ==================

float leerDistanciaCm() {
  // El sensor Grove usa el MISMO pin para disparar y para escuchar el eco
  pinMode(PIN_SIG, OUTPUT);       // 1) el pin habla: pulso de disparo
  digitalWrite(PIN_SIG, LOW);
  delayMicroseconds(2);
  digitalWrite(PIN_SIG, HIGH);
  delayMicroseconds(5);
  digitalWrite(PIN_SIG, LOW);
  pinMode(PIN_SIG, INPUT);        // 2) el mismo pin escucha el eco

  unsigned long duracion = pulseIn(PIN_SIG, HIGH, TIMEOUT_ECO_US);
  if (duracion == 0) return -1.0;               // sin eco (timeout)

  float d = duracion * 0.0343 / 2.0;            // ida y vuelta del sonido
  if (d < DIST_MIN_VALIDA || d > DIST_MAX_VALIDA) return -1.0;
  return d;
}

// Mediana de las lecturas validas: ignora valores absurdos aislados
bool calcularMediana(float &resultado) {
  float validas[N_LECTURAS];
  byte n = 0;
  for (byte i = 0; i < N_LECTURAS; i++) {
    if (lecturas[i] > 0) validas[n++] = lecturas[i];
  }
  if (n < MIN_VALIDAS) return false;

  for (byte i = 1; i < n; i++) {               // ordenamiento por insercion
    float x = validas[i];
    int j = i - 1;
    while (j >= 0 && validas[j] > x) {
      validas[j + 1] = validas[j];
      j--;
    }
    validas[j + 1] = x;
  }
  resultado = (n % 2 == 1) ? validas[n / 2] : (validas[n / 2 - 1] + validas[n / 2]) / 2.0;
  return true;
}

// ================== 5. CALCULO Y CLASIFICACION ==================

float calcularPorcentaje(float d) {
  float pct = (D_VACIO_CM - d) / (D_VACIO_CM - D_LLENO_CM) * 100.0;
  return constrain(pct, 0.0, 100.0);
}

Nivel clasificarSinHisteresis(float pct) {
  if (pct <= UMBRAL_BAJO)   return BAJO;
  if (pct >  UMBRAL_NORMAL) return NORMAL;
  return MEDIO;
}

// Solo cambia de estado si el nivel cruza el limite con un margen (histeresis)
Nivel clasificar(float pct, Nivel actual) {
  switch (actual) {
    case BAJO:
      if (pct > UMBRAL_BAJO + HISTERESIS) {
        return (pct > UMBRAL_NORMAL + HISTERESIS) ? NORMAL : MEDIO;
      }
      return BAJO;
    case MEDIO:
      if (pct < UMBRAL_BAJO - HISTERESIS)   return BAJO;
      if (pct > UMBRAL_NORMAL + HISTERESIS) return NORMAL;
      return MEDIO;
    case NORMAL:
      if (pct < UMBRAL_NORMAL - HISTERESIS) {
        return (pct < UMBRAL_BAJO - HISTERESIS) ? BAJO : MEDIO;
      }
      return NORMAL;
    default:
      return clasificarSinHisteresis(pct);
  }
}

// ================== 6. INDICADORES LED ==================

void escribirLeds(bool rojo, bool amarillo, bool verde) {
  digitalWrite(LED_ROJO, rojo ? HIGH : LOW);
  digitalWrite(LED_AMARILLO, amarillo ? HIGH : LOW);
  digitalWrite(LED_VERDE, verde ? HIGH : LOW);
}

void actualizarIndicadores(unsigned long ahora) {
  bool fase = (ahora / 250) % 2;               // parpadeo sin delay()
  if (lecturasTomadas < N_LECTURAS) { escribirLeds(false, false, false); return; }
  if (!sensorOk) { escribirLeds(false, fase, false); return; }  // amarillo parpadea: falla del sensor

  // Los LEDs siempre muestran el nivel. Si la bomba esta bloqueada, el LED activo parpadea.
  bool encendido = bombaBloqueada ? fase : true;
  escribirLeds(nivelActual == BAJO   && encendido,
               nivelActual == MEDIO  && encendido,
               nivelActual == NORMAL && encendido);
}

// ================== 7. TEXTOS DE ESTADO ==================

const __FlashStringHelper *textoEstado() {
  if (lecturasTomadas < N_LECTURAS) return F("INICIO");
  if (!sensorOk) return F("ERROR");
  switch (nivelActual) {
    case BAJO:   return F("BAJO");
    case MEDIO:  return F("MEDIO");
    case NORMAL: return F("NORMAL");
    default:     return F("ERROR");
  }
}

const __FlashStringHelper *textoBomba() {
  if (bombaBloqueada) return F("BLOQ");
  return bombaEncendida ? F("ON") : F("OFF");
}

const __FlashStringHelper *textoModo() {
  switch (modo) {
    case MANUAL: return F("MANUAL");
    case PAUSA:  return F("PAUSA");
    default:     return F("AUTO");
  }
}

// ================== 8. MONITOR SERIE (USB, depuracion) ==================

void reportarSerial() {
  if (lecturasTomadas < N_LECTURAS) { Serial.println(F("Midiendo...")); return; }
  if (!sensorOk) {
    Serial.println(F("ERROR SENSOR: sin lecturas validas (revisar conexiones o distancia minima)"));
    return;
  }
  Serial.print(F("Dist: "));        Serial.print(distanciaCm, 1);
  Serial.print(F(" cm | Nivel: ")); Serial.print(porcentaje, 1);
  Serial.print(F(" % | Vol: "));    Serial.print(litros, 2);
  Serial.print(F(" L | Estado: ")); Serial.print(textoEstado());
  Serial.print(F(" | Bomba: "));    Serial.print(textoBomba());
  Serial.print(F(" | Modo: "));     Serial.println(textoModo());
}

// ================== 9. ENLACE CON EL ESP32 ==================

void enviarTelemetria() {
  enlaceEsp.print(F("D;"));
  if (sensorOk) {
    enlaceEsp.print(distanciaCm, 1); enlaceEsp.print(';');
    enlaceEsp.print(porcentaje, 1);  enlaceEsp.print(';');
    enlaceEsp.print(litros, 2);
  } else {
    enlaceEsp.print(F("-1;-1;-1"));
  }
  enlaceEsp.print(';'); enlaceEsp.print(textoEstado());
  enlaceEsp.print(';'); enlaceEsp.print(textoBomba());
  enlaceEsp.print(';'); enlaceEsp.print(textoModo());
  enlaceEsp.print(';'); enlaceEsp.print(capacidadL, 2);
  enlaceEsp.print('\n');
}

void responder(bool ok, const __FlashStringHelper *detalle) {
  enlaceEsp.print(ok ? F("R;OK;") : F("R;ERR;"));
  enlaceEsp.print(detalle);
  enlaceEsp.print('\n');
  Serial.print(ok ? F("<< Comando aceptado: ") : F("<< Comando rechazado: "));
  Serial.println(detalle);
}

// El Arduino vuelve a validar TODO lo que recibe, aunque el ESP32 ya lo haya revisado:
// es quien controla la bomba, asi que no confia en nadie.
void procesarComando(char *linea) {
  if (strncmp(linea, "C;", 2) != 0) { responder(false, F("FORMATO")); return; }

  char *orden = linea + 2;
  char *valor = strchr(orden, ';');
  if (valor != NULL) { *valor = '\0'; valor++; }
  unsigned long ahora = millis();

  if (strcmp(orden, "ON") == 0 && valor == NULL) {
    if (!sensorOk)               { responder(false, F("SENSOR"));     return; }
    if (bombaBloqueada)          { responder(false, F("BLOQUEADA"));  return; }
    if (porcentaje >= PCT_APAGAR) { responder(false, F("NIVEL_ALTO")); return; }
    modo = MANUAL;
    inicioModo = ahora;
    responder(true, F("ON"));

  } else if (strcmp(orden, "OFF") == 0 && valor == NULL) {
    modo = PAUSA;
    inicioModo = ahora;
    apagarBomba(F("pausa solicitada desde la app"));
    responder(true, F("OFF"));

  } else if (strcmp(orden, "AUTO") == 0 && valor == NULL) {
    if (modo == MANUAL) apagarBomba(F("fin del llenado manual"));
    volverAAuto(F("solicitado desde la app"));
    responder(true, F("AUTO"));

  } else if (strcmp(orden, "CAP") == 0 && valor != NULL) {
    char *fin;
    double v = strtod(valor, &fin);
    if (fin == valor || *fin != '\0' || v < CAPACIDAD_MIN_L || v > CAPACIDAD_MAX_L) {
      responder(false, F("RANGO"));
      return;
    }
    capacidadL = v;
    litros = porcentaje / 100.0 * capacidadL;
    responder(true, F("CAP"));

  } else {
    responder(false, F("COMANDO"));
  }
}

void leerEnlaceEsp() {
  while (enlaceEsp.available()) {
    char c = enlaceEsp.read();
    if (c == '\r') continue;
    if (c == '\n') {
      if (!descartando && lenCmd > 0) {
        bufCmd[lenCmd] = '\0';
        procesarComando(bufCmd);
      }
      lenCmd = 0;
      descartando = false;
      continue;
    }
    // Payload invalido (caracter no imprimible o linea demasiado larga): se descarta completo
    if (c < 32 || c > 126 || lenCmd >= sizeof(bufCmd) - 1) {
      descartando = true;
    } else if (!descartando) {
      bufCmd[lenCmd++] = c;
    }
  }
}

// ================== 10. VALIDACION DE LA CONFIGURACION ==================

bool validarConfiguracion() {
  bool ok = true;
  if (D_LLENO_CM < DIST_MIN_VALIDA) { Serial.println(F("CONFIG: D_LLENO_CM esta dentro de la zona ciega")); ok = false; }
  if (D_VACIO_CM <= D_LLENO_CM)     { Serial.println(F("CONFIG: D_VACIO_CM debe ser mayor que D_LLENO_CM")); ok = false; }
  if (D_VACIO_CM > DIST_MAX_VALIDA) { Serial.println(F("CONFIG: D_VACIO_CM supera el alcance del sensor")); ok = false; }
  if (CAPACIDAD_INICIAL_L < CAPACIDAD_MIN_L) { Serial.println(F("CONFIG: capacidad inicial fuera de rango")); ok = false; }
  if (UMBRAL_BAJO >= UMBRAL_NORMAL) { Serial.println(F("CONFIG: UMBRAL_BAJO debe ser menor que UMBRAL_NORMAL")); ok = false; }
  if (PCT_ENCENDER >= PCT_APAGAR)   { Serial.println(F("CONFIG: PCT_ENCENDER debe ser menor que PCT_APAGAR")); ok = false; }
  return ok;
}

// ================== 11. SETUP ==================

void setup() {
  // Rele APAGADO antes de configurarlo como salida: evita un pulso al arrancar
  escribirRele(false);
  pinMode(PIN_RELE, OUTPUT);
  escribirRele(false);

  pinMode(PIN_SIG, INPUT);
  pinMode(LED_ROJO, OUTPUT);
  pinMode(LED_AMARILLO, OUTPUT);
  pinMode(LED_VERDE, OUTPUT);

  Serial.begin(9600);          // USB: Monitor Serie para depurar
  enlaceEsp.begin(BAUD_ESP);   // D2/D3: enlace con el ESP32
  Serial.println(F("=== MiEstanque - Arduino UNO ==="));

  for (byte i = 0; i < N_LECTURAS; i++) lecturas[i] = -1.0;

  // Autoprueba de LEDs: rojo, amarillo, verde
  escribirLeds(true, false, false);  delay(300);
  escribirLeds(false, true, false);  delay(300);
  escribirLeds(false, false, true);  delay(300);
  escribirLeds(false, false, false);

  configOk = validarConfiguracion();
  if (!configOk) Serial.println(F("Configuracion invalida: control detenido (los 3 LEDs parpadean)"));
}

// ================== 12. LOOP (sin bloqueos) ==================

void loop() {
  unsigned long ahora = millis();

  if (!configOk) {
    escribirRele(false);
    bool fase = (ahora / 250) % 2;
    escribirLeds(fase, fase, fase);
    return;
  }

  leerEnlaceEsp();

  if (ahora - ultimaLectura >= INTERVALO_LECTURA_MS) {
    ultimaLectura = ahora;

    lecturas[indiceLectura] = leerDistanciaCm();
    indiceLectura = (indiceLectura + 1) % N_LECTURAS;
    if (lecturasTomadas < N_LECTURAS) lecturasTomadas++;

    float d;
    if (calcularMediana(d)) {
      sensorOk    = true;
      distanciaCm = d;
      porcentaje  = calcularPorcentaje(d);
      litros      = porcentaje / 100.0 * capacidadL;
      nivelActual = clasificar(porcentaje, nivelActual);
    } else {
      sensorOk    = false;
      nivelActual = SIN_DATO;
    }

    controlarBomba(ahora);
  }

  actualizarIndicadores(ahora);

  if (ahora - ultimaTelemetria >= INTERVALO_TELEMETRIA_MS) {
    ultimaTelemetria = ahora;
    enviarTelemetria();
  }

  if (ahora - ultimoReporte >= INTERVALO_REPORTE_MS) {
    ultimoReporte = ahora;
    reportarSerial();
  }
}

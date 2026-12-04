#pragma once

// Copia este archivo como wifi_secrets.h y completa los valores solo en esa copia.
constexpr char AP_PASS[] = "";
constexpr char API_TOKEN[] = "";

static_assert(sizeof(AP_PASS) >= 9 && sizeof(AP_PASS) <= 64,
              "Configura AP_PASS con 8 a 63 caracteres ASCII.");
static_assert(sizeof(API_TOKEN) > 1, "Configura API_TOKEN con un token no vacio.");

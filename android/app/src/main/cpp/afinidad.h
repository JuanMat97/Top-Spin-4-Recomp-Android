// Top Spin 4 - hilos fijados a nucleos en Android (ver afinidad.cpp)

#pragma once

#include <memory>

namespace topspin4::afinidad {

class Vigilante;

struct BorrarVigilante {
  void operator()(Vigilante* v) const;
};

using VigilantePtr = std::unique_ptr<Vigilante, BorrarVigilante>;

// Lee el cvar thread_affinity y, si hay reglas que aplicar, arranca el
// vigilante. Devuelve nullptr si no hay nada que hacer. Destruirlo lo para.
VigilantePtr Arrancar();

// Suspende los sondeos sin temporizador; al reanudar repone las mascaras.
void Pausar(Vigilante* vigilante, bool pausa);

}  // namespace topspin4::afinidad

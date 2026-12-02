#pragma once

#include <cstdint>
#include <vector>

namespace topspin4::native::sin_mascara {

// Reescribe un modulo SPIR-V para que no escriba la salida BuiltIn
// SampleMask: cada OpStore a SampleMask se convierte en
// "si (v & 1) == 0, OpKill". Devuelve true si cambio el modulo; si no hay
// SampleMask o algo no encaja, devuelve false y deja `spirv` intacto.
inline bool QuitarSampleMask(std::vector<uint32_t>& spirv, uint32_t* reemplazos = nullptr) {
  if (reemplazos) *reemplazos = 0;
  if (spirv.size() < 5) return false;
  if (spirv[0] != 0x07230203u) return false;

  const uint32_t bound0 = spirv[3];

  // --- Primera pasada: recolectar mascara, tipos, constantes, cadenas. ---
  uint32_t mascara = 0;
  uint32_t tipoUint = 0;
  uint32_t tipoBool = 0;
  uint32_t c0 = 0;
  uint32_t c1 = 0;
  // OpConstant de tipoUint: id -> valor (un store de una constante con el bit 0 prendido,
  // como el 0xFFFFFFFF de los shaders sin alpha-to-mask, se borra sin agregar nada).
  std::vector<uint32_t> constIds, constVals;

  // mascara + tipos + constantes
  {
    size_t at = 5;
    while (at < spirv.size()) {
      const uint32_t wc = spirv[at] >> 16;
      if (!wc || at + wc > spirv.size()) break;
      const uint32_t op = spirv[at] & 0xFFFFu;
      if (op == 71 && wc >= 4 && spirv[at + 2] == 11u && spirv[at + 3] == 20u) {
        mascara = spirv[at + 1];
      } else if (op == 21 && wc == 4 && spirv[at + 2] == 32u && spirv[at + 3] == 0u) {
        if (!tipoUint) tipoUint = spirv[at + 1];
      } else if (op == 20 && wc == 2) {
        if (!tipoBool) tipoBool = spirv[at + 1];
      } else if (op == 43 && wc == 4 && tipoUint && spirv[at + 1] == tipoUint) {
        const uint32_t rid = spirv[at + 2];
        const uint32_t val = spirv[at + 3];
        if (val == 0u && !c0) c0 = rid;
        if (val == 1u && !c1) c1 = rid;
        constIds.push_back(rid);
        constVals.push_back(val);
      }
      at += wc;
    }
  }

  if (!mascara || !tipoUint) return false;

  // cadenas (OpAccessChain/InBounds cuya base sea mascara)
  std::vector<uint32_t> cadenas;
  {
    size_t at = 5;
    while (at < spirv.size()) {
      const uint32_t wc = spirv[at] >> 16;
      if (!wc || at + wc > spirv.size()) break;
      const uint32_t op = spirv[at] & 0xFFFFu;
      if ((op == 65 || op == 66) && wc >= 4 && spirv[at + 3] == mascara) {
        const uint32_t rid = spirv[at + 2];
        bool found = false;
        for (uint32_t x : cadenas) {
          if (x == rid) {
            found = true;
            break;
          }
        }
        if (!found) cadenas.push_back(rid);
      }
      at += wc;
    }
  }

  auto inCadenas = [&](uint32_t id) {
    for (uint32_t x : cadenas) {
      if (x == id) return true;
    }
    return false;
  };

  // stores
  struct Store {
    size_t at;
    uint32_t ptr;
    uint32_t val;
  };
  std::vector<Store> stores;
  {
    size_t at = 5;
    while (at < spirv.size()) {
      const uint32_t wc = spirv[at] >> 16;
      if (!wc || at + wc > spirv.size()) break;
      const uint32_t op = spirv[at] & 0xFFFFu;
      if (op == 62 && wc >= 3) {
        const uint32_t ptr = spirv[at + 1];
        if (ptr == mascara || inCadenas(ptr)) {
          stores.push_back({at, ptr, spirv[at + 2]});
        }
      }
      at += wc;
    }
  }
  if (stores.empty()) return false;

  // abort: OpLoad/OpCopyMemory/OpFunctionCall usa mascara o cadena
  {
    size_t at = 5;
    while (at < spirv.size()) {
      const uint32_t wc = spirv[at] >> 16;
      if (!wc || at + wc > spirv.size()) break;
      const uint32_t op = spirv[at] & 0xFFFFu;
      // Solo los operandos que son punteros: OpLoad (61) el 3.º; OpCopyMemory (63) el 1.º y el
      // 2.º; OpFunctionCall (57) los argumentos, del 4.º en adelante. Los literales (Aligned 16)
      // pueden coincidir con un id.
      uint32_t desde = 0, hasta = 0;
      if (op == 61 && wc >= 4) desde = 3, hasta = 4;
      if (op == 63 && wc >= 3) desde = 1, hasta = 3;
      if (op == 57) desde = 4, hasta = wc;
      for (uint32_t i = desde; i < hasta; ++i) {
        const uint32_t w = spirv[at + i];
        if (w == mascara || inCadenas(w)) return false;
      }
      at += wc;
    }
  }

  // abort: bloque con store tambien tiene OpLoopMerge
  {
    bool inBlock = false;
    bool bs = false, bl = false;
    size_t at = 5;
    while (at < spirv.size()) {
      const uint32_t wc = spirv[at] >> 16;
      if (!wc || at + wc > spirv.size()) break;
      const uint32_t op = spirv[at] & 0xFFFFu;
      if (op == 248) {  // OpLabel
        if (inBlock && bs && bl) return false;
        inBlock = true;
        bs = false;
        bl = false;
      }
      if (op == 246) bl = true;
      if (op == 62 && wc >= 3) {
        const uint32_t ptr = spirv[at + 1];
        if (ptr == mascara || inCadenas(ptr)) bs = true;
      }
      at += wc;
    }
    if (inBlock && bs && bl) return false;
  }

  // --- Segunda pasada: armar vector nuevo. ---
  std::vector<uint32_t> nuevaEtiquetaKeys;
  std::vector<uint32_t> nuevaEtiquetaVals;
  auto setEtiqueta = [&](uint32_t k, uint32_t v) {
    for (size_t i = 0; i < nuevaEtiquetaKeys.size(); ++i) {
      if (nuevaEtiquetaKeys[i] == k) {
        nuevaEtiquetaVals[i] = v;
        return;
      }
    }
    nuevaEtiquetaKeys.push_back(k);
    nuevaEtiquetaVals.push_back(v);
  };
  auto getEtiqueta = [&](uint32_t k, uint32_t& v) {
    for (size_t i = 0; i < nuevaEtiquetaKeys.size(); ++i) {
      if (nuevaEtiquetaKeys[i] == k) {
        v = nuevaEtiquetaVals[i];
        return true;
      }
    }
    return false;
  };

  uint32_t curBound = bound0;
  auto newId = [&]() { return curBound++; };

  std::vector<uint32_t> dst;
  dst.reserve(spirv.size() + stores.size() * 12);

  // header
  for (int i = 0; i < 5; ++i) dst.push_back(spirv[i]);

  size_t p = 5;
  bool addedDecls = false;
  uint32_t originalBlockLabel = 0;
  uint32_t reemplazosCount = 0;

  auto emitDecls = [&]() {
    if (!tipoBool) {
      tipoBool = newId();
      dst.push_back((2u << 16) | 20u);
      dst.push_back(tipoBool);
    }
    if (!c0) {
      c0 = newId();
      dst.push_back((4u << 16) | 43u);
      dst.push_back(tipoUint);
      dst.push_back(c0);
      dst.push_back(0u);
    }
    if (!c1) {
      c1 = newId();
      dst.push_back((4u << 16) | 43u);
      dst.push_back(tipoUint);
      dst.push_back(c1);
      dst.push_back(1u);
    }
  };

  while (p < spirv.size()) {
    const uint32_t wc = spirv[p] >> 16;
    if (!wc || p + wc > spirv.size()) break;
    const uint32_t op = spirv[p] & 0xFFFFu;

    if (op == 54 && !addedDecls) {  // OpFunction
      emitDecls();
      addedDecls = true;
    }

    if (op == 248) {  // OpLabel
      originalBlockLabel = spirv[p + 1];
    }

    // skip
    bool skip = false;
    if ((op == 71 || op == 72) && wc >= 2 && spirv[p + 1] == mascara) skip = true;
    if (op == 5 && wc >= 2 && spirv[p + 1] == mascara) skip = true;
    if (op == 59 && wc >= 3 && spirv[p + 2] == mascara) skip = true;
    if ((op == 65 || op == 66) && wc >= 3) {
      const uint32_t rid = spirv[p + 2];
      if (inCadenas(rid)) skip = true;
    }

    if (skip) {
      p += wc;
      continue;
    }

    // OpEntryPoint: quitar mascara de la lista de interfaz
    if (op == 15) {
      // El nombre es un string con su 0 final dentro de la última palabra que ocupa.
      size_t idx = 3;
      while (idx < wc) {
        const uint32_t w = spirv[p + idx++];
        if ((w & 0xFFu) == 0 || (w & 0xFF00u) == 0 || (w & 0xFF0000u) == 0 ||
            (w & 0xFF000000u) == 0) {
          break;
        }
      }
      std::vector<uint32_t> inst;
      inst.push_back(0);
      for (size_t i = 1; i < idx; ++i) inst.push_back(spirv[p + i]);
      for (size_t i = idx; i < wc; ++i) {
        if (spirv[p + i] != mascara) inst.push_back(spirv[p + i]);
      }
      inst[0] = (uint32_t(inst.size()) << 16) | 15u;
      for (uint32_t w : inst) dst.push_back(w);
      p += wc;
      continue;
    }

    // OpStore a SampleMask
    if (op == 62 && wc >= 3) {
      const uint32_t ptr = spirv[p + 1];
      if (ptr == mascara || inCadenas(ptr)) {
        uint32_t v = spirv[p + 2];
        bool constanteConBit0 = false;
        for (size_t i = 0; i < constIds.size(); ++i) {
          if (constIds[i] == v) constanteConBit0 = (constVals[i] & 1u) != 0;
        }
        if (ptr != mascara && constanteConBit0) {
          reemplazosCount++;
          p += wc;
          continue;
        }
        if (ptr == mascara) {
          const uint32_t e = newId();
          dst.push_back((5u << 16) | 81u);
          dst.push_back(tipoUint);
          dst.push_back(e);
          dst.push_back(v);
          dst.push_back(0u);
          v = e;
        }
        const uint32_t a = newId();
        const uint32_t z = newId();
        const uint32_t k = newId();
        const uint32_t m = newId();
        dst.push_back((5u << 16) | 199u);
        dst.push_back(tipoUint);
        dst.push_back(a);
        dst.push_back(v);
        dst.push_back(c1);
        dst.push_back((5u << 16) | 170u);
        dst.push_back(tipoBool);
        dst.push_back(z);
        dst.push_back(a);
        dst.push_back(c0);
        dst.push_back((3u << 16) | 247u);
        dst.push_back(m);
        dst.push_back(0u);
        dst.push_back((4u << 16) | 250u);
        dst.push_back(z);
        dst.push_back(k);
        dst.push_back(m);
        dst.push_back((2u << 16) | 248u);
        dst.push_back(k);
        dst.push_back((1u << 16) | 252u);
        dst.push_back((2u << 16) | 248u);
        dst.push_back(m);

        setEtiqueta(originalBlockLabel, m);
        reemplazosCount++;
        p += wc;
        continue;
      }
    }

    // default: copiar
    for (uint32_t i = 0; i < wc; ++i) dst.push_back(spirv[p + i]);
    p += wc;
  }

  if (!addedDecls) {
    // sin funcion: agregamos al final (caso raro)
    emitDecls();
  }

  dst[3] = curBound;

  // --- Tercera pasada: OpPhi padres. ---
  {
    size_t q = 5;
    while (q < dst.size()) {
      const uint32_t wc = dst[q] >> 16;
      if (!wc || q + wc > dst.size()) break;
      const uint32_t op = dst[q] & 0xFFFFu;
      if (op == 245 && wc >= 3) {  // OpPhi
        for (size_t i = 3; i + 1 < wc; i += 2) {
          uint32_t parent = dst[q + i + 1];
          uint32_t nv = 0;
          if (getEtiqueta(parent, nv)) dst[q + i + 1] = nv;
        }
      }
      q += wc;
    }
  }

  spirv.swap(dst);
  if (reemplazos) *reemplazos = reemplazosCount;
  return reemplazosCount > 0;
}

}  // namespace topspin4::native::sin_mascara

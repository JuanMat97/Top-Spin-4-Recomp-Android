// native/spirv_sin_mascara.h: los pixel shaders del pack escriben SampleMask (SV_Coverage, parche
// 0006 de XenosRecomp); en Android, con 1 muestra, la escritura pasa a un descarte condicional y el
// driver de Adreno recupera el Z temprano. Módulos armados con spirv-as --target-env vulkan1.0 (NDK
// shader-tools) y validados con spirv-val antes y después de la reescritura.

#include <catch_amalgamated.hpp>

#include <cstdint>
#include <vector>

#include "native/spirv_sin_mascara.h"

using topspin4::native::sin_mascara::QuitarSampleMask;

namespace {

// (a) Máscara de un valor no constante (OpSelect) por OpAccessChain, nombre de entrada de 6 letras
// (su 0 final cae dentro de la segunda palabra) y un OpPhi cuyo padre es el bloque del store:
//                  OpCapability Shader
//                  OpMemoryModel Logical GLSL450
//                  OpEntryPoint Fragment %main "PSMain" %mask %color
//                  OpExecutionMode %main OriginUpperLeft
//                  OpName %mask "oMask"
//                  OpDecorate %mask BuiltIn SampleMask
//                  OpDecorate %color Location 0
//          %void = OpTypeVoid
//          %bool = OpTypeBool
//         %float = OpTypeFloat 32
//          %uint = OpTypeInt 32 0
//           %one = OpConstant %uint 1
//          %zero = OpConstant %uint 0
//           %two = OpConstant %uint 2
//        %fhalf = OpConstant %float 0.5
//          %true = OpConstantTrue %bool
//           %arr = OpTypeArray %uint %one
//           %ptr = OpTypePointer Output %arr
//      %ptr_uint = OpTypePointer Output %uint
//     %ptr_float = OpTypePointer Output %float
//            %fn = OpTypeFunction %void
//          %mask = OpVariable %ptr Output
//         %color = OpVariable %ptr_float Output
//          %main = OpFunction %void None %fn
//         %entry = OpLabel
//             %v = OpSelect %uint %true %two %one
//         %chain = OpAccessChain %ptr_uint %mask %zero
//                  OpStore %chain %v
//                  OpSelectionMerge %merge None
//                  OpBranchConditional %true %then %merge
//          %then = OpLabel
//                  OpBranch %merge
//         %merge = OpLabel
//           %phi = OpPhi %uint %v %entry %one %then
//             %f = OpConvertUToF %float %phi
//                  OpStore %color %f
//                  OpReturn
//                  OpFunctionEnd
constexpr uint32_t kConSelect[] = {
    0x07230203u, 0x00010000u, 0x00070000u, 0x00000019u, 0x00000000u, 0x00020011u,
    0x00000001u, 0x0003000Eu, 0x00000000u, 0x00000001u, 0x0007000Fu, 0x00000004u,
    0x00000001u, 0x614D5350u, 0x00006E69u, 0x00000002u, 0x00000003u, 0x00030010u,
    0x00000001u, 0x00000007u, 0x00040005u, 0x00000002u, 0x73614D6Fu, 0x0000006Bu,
    0x00040047u, 0x00000002u, 0x0000000Bu, 0x00000014u, 0x00040047u, 0x00000003u,
    0x0000001Eu, 0x00000000u, 0x00020013u, 0x00000004u, 0x00020014u, 0x00000005u,
    0x00030016u, 0x00000006u, 0x00000020u, 0x00040015u, 0x00000007u, 0x00000020u,
    0x00000000u, 0x0004002Bu, 0x00000007u, 0x00000008u, 0x00000001u, 0x0004002Bu,
    0x00000007u, 0x00000009u, 0x00000000u, 0x0004002Bu, 0x00000007u, 0x0000000Au,
    0x00000002u, 0x0004002Bu, 0x00000006u, 0x0000000Bu, 0x3F000000u, 0x00030029u,
    0x00000005u, 0x0000000Cu, 0x0004001Cu, 0x0000000Du, 0x00000007u, 0x00000008u,
    0x00040020u, 0x0000000Eu, 0x00000003u, 0x0000000Du, 0x00040020u, 0x0000000Fu,
    0x00000003u, 0x00000007u, 0x00040020u, 0x00000010u, 0x00000003u, 0x00000006u,
    0x00030021u, 0x00000011u, 0x00000004u, 0x0004003Bu, 0x0000000Eu, 0x00000002u,
    0x00000003u, 0x0004003Bu, 0x00000010u, 0x00000003u, 0x00000003u, 0x00050036u,
    0x00000004u, 0x00000001u, 0x00000000u, 0x00000011u, 0x000200F8u, 0x00000012u,
    0x000600A9u, 0x00000007u, 0x00000013u, 0x0000000Cu, 0x0000000Au, 0x00000008u,
    0x00050041u, 0x0000000Fu, 0x00000014u, 0x00000002u, 0x00000009u, 0x0003003Eu,
    0x00000014u, 0x00000013u, 0x000300F7u, 0x00000015u, 0x00000000u, 0x000400FAu,
    0x0000000Cu, 0x00000016u, 0x00000015u, 0x000200F8u, 0x00000016u, 0x000200F9u,
    0x00000015u, 0x000200F8u, 0x00000015u, 0x000700F5u, 0x00000007u, 0x00000017u,
    0x00000013u, 0x00000012u, 0x00000008u, 0x00000016u, 0x00040070u, 0x00000006u,
    0x00000018u, 0x00000017u, 0x0003003Eu, 0x00000003u, 0x00000018u, 0x000100FDu,
    0x00010038u,
};

// (b) Sin SampleMask:
//                  OpCapability Shader
//                  OpMemoryModel Logical GLSL450
//                  OpEntryPoint Fragment %main "main" %color
//                  OpExecutionMode %main OriginUpperLeft
//                  OpDecorate %color Location 0
//          %void = OpTypeVoid
//         %float = OpTypeFloat 32
//        %fhalf = OpConstant %float 0.5
//     %ptr_float = OpTypePointer Output %float
//            %fn = OpTypeFunction %void
//         %color = OpVariable %ptr_float Output
//          %main = OpFunction %void None %fn
//         %entry = OpLabel
//                  OpStore %color %fhalf
//                  OpReturn
//                  OpFunctionEnd
constexpr uint32_t kSinMascara[] = {
    0x07230203u, 0x00010000u, 0x00070000u, 0x00000009u, 0x00000000u, 0x00020011u,
    0x00000001u, 0x0003000Eu, 0x00000000u, 0x00000001u, 0x0006000Fu, 0x00000004u,
    0x00000001u, 0x6E69616Du, 0x00000000u, 0x00000002u, 0x00030010u, 0x00000001u,
    0x00000007u, 0x00040047u, 0x00000002u, 0x0000001Eu, 0x00000000u, 0x00020013u,
    0x00000003u, 0x00030016u, 0x00000004u, 0x00000020u, 0x0004002Bu, 0x00000004u,
    0x00000005u, 0x3F000000u, 0x00040020u, 0x00000006u, 0x00000003u, 0x00000004u,
    0x00030021u, 0x00000007u, 0x00000003u, 0x0004003Bu, 0x00000006u, 0x00000002u,
    0x00000003u, 0x00050036u, 0x00000003u, 0x00000001u, 0x00000000u, 0x00000007u,
    0x000200F8u, 0x00000008u, 0x0003003Eu, 0x00000002u, 0x00000005u, 0x000100FDu,
    0x00010038u,
};

// (c) El caso de casi todo el pack: 0xFFFFFFFF constante (sin alpha-to-mask):
//                  OpCapability Shader
//                  OpMemoryModel Logical GLSL450
//                  OpEntryPoint Fragment %main "main" %mask
//                  OpExecutionMode %main OriginUpperLeft
//                  OpDecorate %mask BuiltIn SampleMask
//          %void = OpTypeVoid
//          %uint = OpTypeInt 32 0
//           %one = OpConstant %uint 1
//          %zero = OpConstant %uint 0
//           %all = OpConstant %uint 4294967295
//           %arr = OpTypeArray %uint %one
//           %ptr = OpTypePointer Output %arr
//      %ptr_uint = OpTypePointer Output %uint
//            %fn = OpTypeFunction %void
//          %mask = OpVariable %ptr Output
//          %main = OpFunction %void None %fn
//         %entry = OpLabel
//         %chain = OpAccessChain %ptr_uint %mask %zero
//                  OpStore %chain %all
//                  OpReturn
//                  OpFunctionEnd
constexpr uint32_t kTodoUno[] = {
    0x07230203u, 0x00010000u, 0x00070000u, 0x0000000Eu, 0x00000000u, 0x00020011u,
    0x00000001u, 0x0003000Eu, 0x00000000u, 0x00000001u, 0x0006000Fu, 0x00000004u,
    0x00000001u, 0x6E69616Du, 0x00000000u, 0x00000002u, 0x00030010u, 0x00000001u,
    0x00000007u, 0x00040047u, 0x00000002u, 0x0000000Bu, 0x00000014u, 0x00020013u,
    0x00000003u, 0x00040015u, 0x00000004u, 0x00000020u, 0x00000000u, 0x0004002Bu,
    0x00000004u, 0x00000005u, 0x00000001u, 0x0004002Bu, 0x00000004u, 0x00000006u,
    0x00000000u, 0x0004002Bu, 0x00000004u, 0x00000007u, 0xFFFFFFFFu, 0x0004001Cu,
    0x00000008u, 0x00000004u, 0x00000005u, 0x00040020u, 0x00000009u, 0x00000003u,
    0x00000008u, 0x00040020u, 0x0000000Au, 0x00000003u, 0x00000004u, 0x00030021u,
    0x0000000Bu, 0x00000003u, 0x0004003Bu, 0x00000009u, 0x00000002u, 0x00000003u,
    0x00050036u, 0x00000003u, 0x00000001u, 0x00000000u, 0x0000000Bu, 0x000200F8u,
    0x0000000Cu, 0x00050041u, 0x0000000Au, 0x0000000Du, 0x00000002u, 0x00000006u,
    0x0003003Eu, 0x0000000Du, 0x00000007u, 0x000100FDu, 0x00010038u,
};

struct Instruccion {
  uint32_t op;
  std::vector<uint32_t> w;  // operandos
};

std::vector<Instruccion> Instrucciones(const std::vector<uint32_t>& m) {
  std::vector<Instruccion> r;
  for (size_t at = 5; at < m.size();) {
    const uint32_t wc = m[at] >> 16;
    REQUIRE(wc > 0);
    r.push_back({m[at] & 0xFFFFu, std::vector<uint32_t>(m.begin() + at + 1, m.begin() + at + wc)});
    at += wc;
  }
  return r;
}

size_t Cuantas(const std::vector<Instruccion>& is, uint32_t op) {
  size_t n = 0;
  for (const Instruccion& i : is) n += i.op == op;
  return n;
}

bool TieneSampleMask(const std::vector<Instruccion>& is) {
  for (const Instruccion& i : is) {
    if (i.op == 71 && i.w.size() >= 3 && i.w[1] == 11 && i.w[2] == 20) return true;
  }
  return false;
}

}  // namespace

TEST_CASE("una máscara no constante pasa a un descarte y el OpPhi sigue a su bloque partido") {
  std::vector<uint32_t> m(std::begin(kConSelect), std::end(kConSelect));
  const std::vector<Instruccion> antes = Instrucciones(m);
  uint32_t mascara = 0, etiqueta_store = 0, etiqueta = 0;
  for (const Instruccion& i : antes) {
    if (i.op == 71 && i.w[1] == 11 && i.w[2] == 20) mascara = i.w[0];
    if (i.op == 248) etiqueta = i.w[0];
    if (i.op == 62 && etiqueta_store == 0 && i.w[0] != 0) etiqueta_store = etiqueta;
  }
  uint32_t reemplazos = 0;
  REQUIRE(QuitarSampleMask(m, &reemplazos));
  CHECK(reemplazos == 1);
  CHECK(m[3] > kConSelect[3]);
  const std::vector<Instruccion> despues = Instrucciones(m);
  CHECK_FALSE(TieneSampleMask(despues));
  CHECK(Cuantas(despues, 252) == 1);  // OpKill
  CHECK(Cuantas(despues, 5) == 0);    // el OpName de oMask
  for (const Instruccion& i : despues) {
    if (i.op == 15) {  // OpEntryPoint: queda la salida de color, no la máscara
      CHECK(i.w.back() != mascara);
      CHECK(i.w.size() == 5);  // modelo, función, "PSMain" (2 palabras), %color
    }
    if (i.op == 59) CHECK(i.w[1] != mascara);
  }
  // El OpPhi ya no nombra al bloque del store sino al último de los que lo partieron.
  uint32_t ultima = 0, padre = 0;
  for (const Instruccion& i : despues) {
    if (i.op == 248) ultima = i.w[0];
    if (i.op == 250) padre = ultima;  // el último bloque con salto condicional: el del branch original
    if (i.op == 245) {
      CHECK(i.w[3] != etiqueta_store);
      CHECK(i.w[3] == padre);
    }
  }
}

TEST_CASE("un módulo sin SampleMask queda igual") {
  std::vector<uint32_t> m(std::begin(kSinMascara), std::end(kSinMascara));
  uint32_t reemplazos = 7;
  CHECK_FALSE(QuitarSampleMask(m, &reemplazos));
  CHECK(reemplazos == 0);
  CHECK(m == std::vector<uint32_t>(std::begin(kSinMascara), std::end(kSinMascara)));
}

TEST_CASE("0xFFFFFFFF constante se borra sin agregar un descarte") {
  std::vector<uint32_t> m(std::begin(kTodoUno), std::end(kTodoUno));
  uint32_t reemplazos = 0;
  REQUIRE(QuitarSampleMask(m, &reemplazos));
  CHECK(reemplazos == 1);
  const std::vector<Instruccion> despues = Instrucciones(m);
  CHECK_FALSE(TieneSampleMask(despues));
  CHECK(Cuantas(despues, 252) == 0);
  CHECK(Cuantas(despues, 62) == 0);
  CHECK(Cuantas(despues, 59) == 0);
}

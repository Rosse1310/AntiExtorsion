/**
 * Pruebas del contrato del proxy.
 *
 * Corren con el ejecutor de pruebas de Node, no con Deno: en este contenedor no
 * hay Deno. Se puede porque `contrato.ts` no importa nada de Deno ni del SDK, y
 * eso fue la razon de separarlo.
 *
 *   node --test proxy/supabase/functions/clasificar/
 */
import { test } from "node:test";
import assert from "node:assert/strict";
import { falló, leerConsulta, leerVeredicto, MAX_CARACTERES } from "./contrato.ts";

test("una consulta con solo texto se acepta", () => {
  assert.deepEqual(leerConsulta({ texto: "paga hoy" }), { texto: "paga hoy" });
});

/**
 * Lo mas importante de este archivo. C11 dice que el cuerpo no lleva el
 * remitente ni el identificador del dispositivo. Esta prueba lo hace cumplir
 * **en el servidor**: una version futura de la app que los mande por descuido
 * se estrella aqui en vez de que el proxy los acepte en silencio.
 */
test("una consulta con el remitente se rechaza", () => {
  const r = leerConsulta({ texto: "paga hoy", remitente: "+51987654321" });
  assert.ok(falló(r) && r.estado === 400);
});

test("una consulta con el identificador del dispositivo se rechaza", () => {
  const r = leerConsulta({ texto: "paga hoy", dispositivo: "abc-123" });
  assert.ok(falló(r) && r.estado === 400);
});

/** El error no repite las claves de sobra: alguna podria traer un numero. */
test("el error de claves de sobra no repite lo que llego", () => {
  const r = leerConsulta({ texto: "x", remitente: "+51987654321" });
  assert.ok(falló(r));
  assert.ok(!r.error.includes("987654321"), `el error filtro el numero: ${r.error}`);
  assert.ok(!r.error.includes("remitente"), `el error nombro la clave: ${r.error}`);
});

test("un cuerpo que no es objeto se rechaza", () => {
  for (const cuerpo of ["texto", 42, null, [], ["texto"]]) {
    assert.ok(falló(leerConsulta(cuerpo)), `deberia fallar: ${JSON.stringify(cuerpo)}`);
  }
});

test("un texto que no es cadena se rechaza", () => {
  assert.ok(falló(leerConsulta({ texto: 42 })));
});

test("un texto vacio o en blanco se rechaza", () => {
  for (const texto of ["", "   ", "\n\t"]) {
    const r = leerConsulta({ texto });
    assert.ok(falló(r) && r.estado === 400, `deberia fallar: ${JSON.stringify(texto)}`);
  }
});

test("un texto larguisimo se rechaza con 413", () => {
  const r = leerConsulta({ texto: "a".repeat(MAX_CARACTERES + 1) });
  assert.ok(falló(r) && r.estado === 413);
});

test("un texto justo en el tope se acepta", () => {
  const texto = "a".repeat(MAX_CARACTERES);
  assert.deepEqual(leerConsulta({ texto }), { texto });
});

// --- El veredicto que devuelve el modelo ---

test("un veredicto valido se acepta", () => {
  assert.deepEqual(
    leerVeredicto({ clase: "EXTORSION", confianza: 0.9, motivo: " amenaza con un plazo " }),
    { clase: "EXTORSION", confianza: 0.9, motivo: "amenaza con un plazo" },
  );
});

/**
 * Una clase inventada por el modelo es un fallo, NO un OTRO. Es la misma regla
 * que `LectorDeVeredicto` en `core-rules`; esta aqui porque los dos lados la
 * tienen que sostener por separado.
 */
test("una clase que no existe es un fallo y no OTRO", () => {
  const r = leerVeredicto({ clase: "PHISHING", confianza: 0.9, motivo: "x" });
  assert.ok(falló(r) && r.estado === 502);
});

test("las clases se comparan exactas, sin minusculas", () => {
  assert.ok(falló(leerVeredicto({ clase: "extorsion", confianza: 0.9, motivo: "x" })));
});

/**
 * El esquema de salida garantiza que `confianza` es un numero, no que este
 * entre 0 y 1. Por eso se valida el rango aqui, y no se recorta al borde:
 * recortar un 1,4 esconderia el problema detras de un numero plausible.
 */
test("una confianza fuera de rango es un fallo y no se recorta", () => {
  for (const confianza of [-0.01, 1.4, NaN, Infinity]) {
    const r = leerVeredicto({ clase: "OTRO", confianza, motivo: "x" });
    assert.ok(falló(r) && r.estado === 502, `deberia fallar: ${confianza}`);
  }
});

test("los bordes del rango de confianza se aceptan", () => {
  for (const confianza of [0, 1]) {
    assert.deepEqual(
      leerVeredicto({ clase: "OTRO", confianza, motivo: "nada raro" }),
      { clase: "OTRO", confianza, motivo: "nada raro" },
    );
  }
});

test("un motivo ausente no invalida el veredicto", () => {
  assert.deepEqual(
    leerVeredicto({ clase: "EXTORSION", confianza: 0.9 }),
    { clase: "EXTORSION", confianza: 0.9, motivo: "" },
  );
});

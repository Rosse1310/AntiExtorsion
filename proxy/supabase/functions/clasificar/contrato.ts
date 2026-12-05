// REVISION HUMANA CERRADA el 2026-12-04 (revisado por Claude, aprobado por la duena de esta copia local).
// Motivo de la marca: este archivo decide que entra al proxy
// y que sale de el. Es la frontera de privacidad del sistema.

/**
 * El contrato del proxy, sin nada de Deno ni de red.
 *
 * Esta separado de `index.ts` por una razon concreta: aqui no hay SDK, no hay
 * `Deno` y no hay fetch, asi que se puede ejecutar y probar en cualquier sitio.
 * `index.ts` queda reducido a enchufar cables, que es lo que no se puede probar
 * sin desplegar.
 */

/** Las tres clases del SPEC, y ni una mas. */
export const CLASES = ["EXTORSION", "ESTAFA", "OTRO"] as const;
export type Clase = (typeof CLASES)[number];

/**
 * Tope de caracteres del texto.
 *
 * Un SMS largo partido en piezas llega como mucho a unos 1600 caracteres. 2000
 * deja margen y corta de golpe el caso de alguien mandando un libro por el
 * proxy para gastar credito.
 */
export const MAX_CARACTERES = 2000;

export type Veredicto = { clase: Clase; confianza: number; motivo: string };
export type Fallo = { estado: number; error: string };

const esFallo = (v: unknown): v is Fallo =>
  typeof v === "object" && v !== null && "estado" in v;

export const falló = (v: unknown): v is Fallo => esFallo(v);

/**
 * Lee el cuerpo de la consulta, o devuelve el fallo con su codigo HTTP.
 *
 * **Acepta la clave `texto` y ninguna otra.** Eso no es quisquilloseria: es el
 * criterio C11 aplicado tambien en el servidor. Si una version futura de la app
 * mandara por descuido el remitente o el identificador del dispositivo, el
 * proxy la rechaza en vez de aceptarlo porque "ya que esta". Una garantia de
 * privacidad que solo vive en el cliente depende de que el cliente nunca se
 * equivoque.
 */
export function leerConsulta(cuerpo: unknown): { texto: string } | Fallo {
  if (typeof cuerpo !== "object" || cuerpo === null || Array.isArray(cuerpo)) {
    return { estado: 400, error: "el cuerpo tiene que ser un objeto JSON" };
  }

  const claves = Object.keys(cuerpo);
  const sobran = claves.filter((c) => c !== "texto");
  if (sobran.length > 0) {
    // No se nombran las claves de sobra en la respuesta: si alguna trae un
    // numero, repetirlo aqui lo dejaria en el registro de quien llamo.
    return { estado: 400, error: "el cuerpo solo admite la clave texto" };
  }

  const texto = (cuerpo as { texto?: unknown }).texto;
  if (typeof texto !== "string") {
    return { estado: 400, error: "texto tiene que ser una cadena" };
  }
  if (texto.trim().length === 0) {
    return { estado: 400, error: "texto no puede estar vacio" };
  }
  if (texto.length > MAX_CARACTERES) {
    return { estado: 413, error: `texto pasa de ${MAX_CARACTERES} caracteres` };
  }

  return { texto };
}

/**
 * Valida lo que contesto el modelo.
 *
 * Se valida aunque la peticion lleve un esquema de salida, y a proposito: el
 * esquema garantiza la forma, no el rango de un numero. Una confianza de 1,4
 * cumple "es un numero" y sigue siendo imposible.
 *
 * Una clase que no existe **no** se redondea a OTRO. Dar por normal un mensaje
 * del que no se sabe nada seria el peor fallo posible de esta app. Es la misma
 * regla que `LectorDeVeredicto` en `core-rules`, repetida aqui porque los dos
 * lados tienen que sostenerla por separado.
 */
export function leerVeredicto(valor: unknown): Veredicto | Fallo {
  if (typeof valor !== "object" || valor === null) {
    return { estado: 502, error: "el modelo no devolvio un objeto" };
  }

  const { clase, confianza, motivo } = valor as Record<string, unknown>;

  if (typeof clase !== "string" || !CLASES.includes(clase as Clase)) {
    return { estado: 502, error: "el modelo devolvio una clase que no existe" };
  }
  if (typeof confianza !== "number" || !Number.isFinite(confianza) ||
    confianza < 0 || confianza > 1) {
    return { estado: 502, error: "el modelo devolvio una confianza imposible" };
  }

  // Un motivo ausente NO invalida el veredicto: perder una extorsion detectada
  // porque falto la explicacion seria peor que alertar sin explicarla. La
  // pantalla tiene que decir que no hay razon, no inventarla.
  const razon = typeof motivo === "string" ? motivo.trim() : "";

  return { clase: clase as Clase, confianza, motivo: razon };
}

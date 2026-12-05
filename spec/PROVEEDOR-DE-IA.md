# Qué proveedor de IA usa el proxy

Propuesta, 2026-11-29. **No toca `SPEC.md`, `PLAN.md` ni el código**, como manda la regla 2
de `CLAUDE.md`. Lo escribo porque elegiste la capa gratuita y, al verificarla, encontré algo
que no estaba sobre la mesa cuando elegiste.

---

## 1. Lo que encontré, en una frase

**La capa gratuita de Gemini es gratis porque Google usa lo que le mandas para mejorar sus
productos, y personas de Google pueden leerlo.** Sus propios términos dicen que no le mandes
información personal. Tu app manda mensajes de otras personas.

## 2. Las tres frases de sus términos que deciden esto

De los *Gemini API Additional Terms of Service*, sección "How Google Uses Your Data",
apartado **Unpaid Services** (lo leí el 2026-11-29 en la página oficial):

1. "Google uses the content you submit to the Services and any generated responses to
   provide, improve, develop Google products and services and machine learning technologies".
2. "human reviewers may read, annotate, and process your API input and output".
3. "Do not submit sensitive, confidential, or personal information to the Unpaid Services."

Y del apartado **Paid Services**, que es lo contrario:

4. "Google doesn't use your prompts (including associated system instructions, cached
   content, and files such as images, videos, or documents) or responses to improve our
   products".

## 3. Por qué te afecta más que a otro proyecto

Tu app no manda tus mensajes: manda **los mensajes que reciben tus compañeros**, de cualquier
número, sin que ellos toquen nada. El anonimizador saca teléfonos y números de cuenta, pero
el texto sigue siendo un mensaje que una persona real recibió, y una amenaza de extorsión es
justo lo que la frase 3 llama información sensible.

Esto no es un detalle de abogados. `SPEC.md` §6 te obliga a advertirle de palabra a cada
participante que el texto sale hacia "la API de un tercero". Con la capa gratuita esa
advertencia tiene que decir además que ese tercero **lo guarda para entrenar sus modelos y
que puede leerlo gente**. Es una advertencia bastante peor de dar, y es la que tocaría.

## 4. Las tres salidas

| | Qué implica | Coste |
| --- | --- | --- |
| **A. Pagar los 5 USD** (recomendada si vas a instalar la app en teléfonos de compañeros) | Nada cambia en el código. Es la única que te deja hacer la prueba de campo tal como está escrita en el SPEC. | 5 USD una vez, prepagados; la demo gasta centavos |
| **B. Capa gratuita, pero solo con mensajes tuyos** (recomendada si lo que quieres es la demo de clase) | La app corre en TU teléfono y clasifica mensajes que escribes tú o que tú mismo redactas para el conjunto de prueba. **No se instala en teléfonos de compañeros.** Son tus datos y los mandas tú: la frase 3 ya no te aplica. | 0 USD + un archivo del repo |
| **C. Capa gratuita con mensajes de compañeros** | Va contra la frase 3 y obliga a reescribir la advertencia del §6. No la recomiendo. | 0 USD y un problema |

**Mi recomendación: B.** Lo que dijiste que importa para tu clase es *el detector funcionando*,
y para eso no necesitas los SMS reales de nadie: necesitas mensajes de extorsión realistas, y
esos los escribes tú (el conjunto de prueba de 50-60 mensajes tampoco existe todavía). Si
después quieres la prueba de campo, pagas los 5 USD en ese momento y no cambias nada más.

## 5. Si eliges B o C: qué cambia en el repo

**Un archivo**: `proxy/supabase/functions/clasificar/index.ts`. Nada más.

- `contrato.ts` **no se toca**, y sus 15 pruebas siguen siendo la garantía de que la app no
  nota el cambio. La app sigue recibiendo `{clase, confianza, motivo}`.
- `core-rules` no se toca: solo declara `ClasificadorRemoto`, no sabe quién clasifica.
- El APK no se toca ni se vuelve a compilar.

**Lo que se cae:** el import de `@anthropic-ai/sdk` en `deno.json`, el secreto
`ANTHROPIC_API_KEY` (pasa a llamarse `GEMINI_API_KEY`), y el paso del `README` que te manda a
`console.anthropic.com`.

**Lo que se pierde de verdad:** los precios que ya tenías medidos y el modelo que ya estaba
elegido con criterio. Y la línea base de comparación de T26 se mide contra otro modelo.

## 6. Lo verificado de la API de Gemini, y lo que no

Verificado el 2026-11-29 en la documentación oficial. **Importante: la API cambió de forma.**
Lo que yo recordaba (`:generateContent`, `generationConfig`, `responseSchema`) es viejo. Si un
hilo futuro lo "arregla" para volver a eso, lo está rompiendo.

Lo que la referencia oficial dice, textual: "The **Interactions API** is the recommended
standard API for all new projects and applications using Gemini."

- `POST https://generativelanguage.googleapis.com/v1beta/interactions`
- Encabezados: `x-goog-api-key: <clave>` y `Content-Type: application/json`
- Cuerpo: `model`, `input` (puede ser un string suelto), `system_instruction` (string),
  `response_format`
- La respuesta trae el texto en `steps[]` (el que tenga `type: "model_output"`) →
  `content[]` (el que tenga `type: "text"`) → `.text`. **No** en `candidates[0]`.
- Modelos: `gemini-flash-latest`, `gemini-3.8-flash`

**Lo que NO pude verificar, y hay que decirlo:**

- Los subcampos de `response_format` (`{type, mime_type, schema}`) salen en la página de
  salida estructurada, pero **la referencia de la API no los define**. Una sola fuente.
- Esa misma página manda un encabezado `Api-Revision: 2026-05-20` que la referencia no
  menciona en ningún ejemplo.
- **El cuerpo de un error y qué código devuelve al agotarse la cuota gratuita no están
  documentados.** Para una capa gratuita eso es justo lo que vas a chocar.
- La API está en `/v1beta/` y la propia página dice que es la versión beta.

Consecuencia honesta: el proxy con Gemini se puede escribir, pero el manejo de "se acabó la
cuota" habrá que ajustarlo con la primera llamada real, no antes.

---

Ver `ARQUITECTURA-API-IA.md` (por qué la clasificación salió del teléfono) y `proxy/README.md`
en el repositorio (los pasos del despliegue).

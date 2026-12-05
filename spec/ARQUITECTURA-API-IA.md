# Clasificar con una API de IA — opciones y arquitectura actualizada

**Fecha:** 2026-11-28
**Estado:** **VERIFICADO POR TI EL 2026-11-28.** Elegiste la opción 1 (la API clasifica todos los mensajes), quitaste el filtro de entrada, y luego decidiste conservar dos de sus reglas: la de remitentes cortos y la de mensajes repetidos. [SPEC.md](/mnt/project-files/spec/SPEC.md) y [PLAN.md](/mnt/project-files/spec/PLAN.md) ya están actualizados con todo eso; este documento queda como el registro de por qué.
**Diagrama que verificaste:** https://claude.ai/artifact/QamqK99NG7Ze9j31GwsGmA
**Corrección de numeración:** las tareas nuevas que aquí llamé T15 a T20 son en realidad **T21 a T26**. T15 a T20 ya estaban ocupadas por los días 6 y 7 del PLAN. Fue un error mío al escribir este documento; la numeración correcta está en el PLAN.
**Qué quedó distinto de lo que recomendé:** recomendé el híbrido (opción 3) y elegiste la opción 1. El filtro de entrada por agenda se quitó, y tenías razón en eso.
**No reemplaza:** [ARQUITECTURA.md](/mnt/project-files/spec/ARQUITECTURA.md). La decisión de arquitectura (EDA en el dispositivo, monolito modular en el servidor, sin broker) sigue en pie y este cambio encaja dentro de ella.

---

## 0. Primero, el supuesto débil de tu pedido

Dijiste: *"al no tener un dataset básico, conectar la app a una IA mediante una API"*. Hay un error de diagnóstico ahí, y conviene verlo antes de decidir.

**El dataset nunca fue necesario para que el clasificador funcione. Era necesario para medir que funciona.** Las reglas que están en `main` clasifican hoy, sin ningún dato etiquetado: el léxico lo escribí a mano. Lo que no se puede hacer sin mensajes etiquetados es llenar C1 y C2 (recall ≥ 0,85, precisión ≥ 0,90): esos números salen de comparar predicciones contra etiquetas, y eso no cambia si el clasificador es un léxico, un modelo entrenado o Claude.

Con una API tampoco podrás decir "mi detector tiene 0,91 de precisión" sin un conjunto de prueba. Lo que sí cambia es **cuántos mensajes etiquetados necesitas**: hoy necesitas dos conjuntos (uno de desarrollo para ajustar el léxico y uno de prueba congelado); con una API el de desarrollo desaparece, porque no hay léxico que ajustar. Eso recorta la necesidad de ~150 mensajes a unos 50 o 60. Es una ganancia real, pero es la mitad de la ganancia que crees que estás comprando.

Y hay una consecuencia que probablemente sí es la que buscas: **una API clasifica bien mensajes cuyo vocabulario yo no anticipé.** El léxico solo reconoce lo que está escrito en él. Esa es la razón fuerte para hacer el cambio, y es mejor razón que la del dataset.

**Lo segundo que hay que decir en voz alta:** el SPEC que aprobaste dice, en F1, *"el texto del SMS no se envía a ningún servidor en modo automático"*, y C8 es una prueba automática que lo verifica. Mandar cada mensaje a una API externa **rompe eso por diseño**, no por descuido. No es un detalle de implementación: es el compromiso que vas a tener que decirles de palabra a tus compañeros antes de que instalen la app, y pasa de *"solo sale el texto si tú pulsas corregir"* a *"cada mensaje que te llegue de un número desconocido sale de tu teléfono"*. Esa frase es la decisión. El resto de este documento es cómo se construye cada opción.

---

## 1. Las opciones

### Opción 0 — Lo que hay hoy: reglas en el dispositivo

La línea base, para comparar.

| | |
| --- | --- |
| Costo | 0 días. Está en `main`, con 150 pruebas en verde. |
| Latencia | Milisegundos. C3 (p95 ≤ 300 ms) se cumple con holgura. |
| Privacidad | El texto no sale nunca sin que el usuario pulse. C8 se cumple. |
| Sin internet | Funciona igual. |
| Costo por mensaje | 0 |
| Debilidad | Solo reconoce el vocabulario que está en el léxico. Un extorsionador que escribe distinto pasa. |

### Opción 1 — API en la nube para todos los mensajes

Cada SMS que pasa el filtro de entrada (no es de la agenda, no es código corto, no es duplicado) se manda a un modelo que devuelve clase, confianza y motivo.

**Cómo se conecta, concretamente.** La clave de la API **no puede ir en el APK**. Si va, cualquiera que extraiga el APK gasta tu crédito. Así que la app no habla con el proveedor: habla con un proxy tuyo que guarda la clave. Con Supabase ya elegido, eso es una Edge Function (~60 líneas de TypeScript sobre Deno). Cadena: `app → POST /clasificar en tu proxy → API del modelo → respuesta → app`.

**Proveedor y modelo.** Recomiendo **Claude Haiku 5.5** (`claude-haiku-5-5`), que es el modelo barato y rápido de la familia, pensado justo para clasificación.

**Costo, con números verificados.** Precios de la API de Anthropic: **0,10 USD por millón de tokens de entrada y 0,50 USD por millón de salida** para Haiku 5.5 (precio verificado hoy; es el de la API de primera parte, no de Bedrock ni Vertex, que cobran aparte).

La estimación de tokens por mensaje es **mía, no verificada**: instrucciones del sistema ~600 tokens, el SMS ~80, la respuesta JSON ~100.

| | |
| --- | --- |
| Por mensaje | ≈ 0,00012 USD |
| 1 000 mensajes | ≈ 0,12 USD |
| 10 000 mensajes | ≈ 1,20 USD |

Para tu demo (4 teléfonos, unas decenas o cientos de mensajes) el costo es de **céntimos de dólar**. El costo no es el problema de esta opción.

| | |
| --- | --- |
| Costo en días | ~1,5 días: proxy, cliente HTTP, cola con reintentos, cambio del criterio de latencia, pruebas con servidor falso. |
| Latencia | **1 a 3 segundos** sobre red móvil. Supuesto, hay que medirlo. **C3 (p95 ≤ 300 ms) se vuelve inalcanzable** y hay que reescribirlo. |
| Privacidad | Cada mensaje de un desconocido sale del teléfono, automáticamente. **C8 falla por diseño.** |
| Sin internet | **No clasifica.** Hoy sí clasifica. Hay que decidir qué hace la app mientras espera: encolar y alertar tarde, o quedarse muda. |
| Lo que se cae | El motor de reglas (F2), el léxico en JSON (ADR-5), el conjunto de desarrollo, y el argumento de "funciona sin conexión". |
| Riesgo nuevo | Si alguien saca la clave anónima del APK, llama a tu proxy y gasta tu crédito. Mitigable con un tope por dispositivo y día en el proxy, igual que el tope de 50 reportes. |

### Opción 2 — Modelo dentro del teléfono

**Descartada, y lo verifiqué.** Las APIs de ML Kit GenAI / Gemini Nano corren el modelo en el dispositivo sin internet y sin costo, pero solo en teléfonos de la lista de soportados: Pixel 9/10/11, Galaxy S25/S26, Xiaomi 15/17, OnePlus, OPPO Find y similares — todos gama alta de 2024 en adelante ([lista oficial de dispositivos](https://developers.google.com/ml-kit/genai)). **El Samsung Galaxy A31 con Android 11 no está en ninguna de las listas**, y no va a estar.

La otra vía dentro del teléfono es entrenar tu propio modelo pequeño y meterlo con TensorFlow Lite. Eso **exige exactamente el dataset que dices no tener**, así que es circular. Queda como el trabajo futuro que ya estaba en el SPEC §7.

### Opción 3 — Híbrido: reglas primero, API solo para los dudosos

**Esta es mi recomendación.**

Las reglas corren siempre, en el teléfono, en milisegundos, y parten los mensajes en tres bandas en vez de dos:

```
  mensaje normalizado
        │
        ▼
   reglas locales (ya existen)
        │
        ├── claramente fraude      → alerta YA, sin red, sin costo
        ├── claramente normal      → silencio, sin red, sin costo
        └── BANDA DUDOSA           → consulta al proxy
                                      ├── responde a tiempo → su veredicto manda
                                      └── no responde / sin internet → manda el veredicto local
```

La banda dudosa es la que hoy se pierde: mensajes con señales a medias, que las reglas resuelven mal porque el vocabulario no estaba en el léxico. Es también la banda donde un modelo de lenguaje aporta de verdad; en los casos obvios no aporta nada y cuesta segundos.

**Lo que esto te compra, en orden de importancia:**

1. **La app nunca se queda muda.** Sin internet, sin crédito, con el proxy caído: las reglas siguen clasificando. Eso mantiene vivo el caso borde "sin conexión" del SPEC y es lo que vas a querer el día de la sustentación, cuando el wifi del aula falle.
2. **Menos mensajes salen del teléfono.** Solo la banda dudosa, no todo. Sigue siendo un cambio de privacidad real y sigue habiendo que decírselo a tus compañeros, pero es mucho menos de lo que sale en la opción 1.
3. **C3 se salva partido en dos:** el camino local conserva p95 ≤ 300 ms (hay prueba y ya pasa); el camino de la API recibe su propio criterio, más laxo, con tiempo límite y degradación.
4. **Lo que ya está construido no se tira.** El motor de reglas, las 150 pruebas, el léxico, el evaluador, el despachador de eventos: todo sigue sirviendo. Solo se agrega un consumidor más.
5. **Las respuestas de la API te etiquetan el dataset gratis.** Cada consulta deja una clase y un motivo. Revisas esas etiquetas tú y ya tienes el conjunto que no tenías. Eso resuelve el problema que dijiste querer resolver, sin depender de que tus compañeros reporten nada.
6. **Para la clase es el argumento más fuerte.** No es "le pregunto a una IA": es un detector en cascada que decide cuándo vale la pena pagar por una segunda opinión, con un criterio escrito y medible. Y puedes mostrar la tabla de las tres variantes (reglas solas, API sola, híbrido) medidas sobre el mismo conjunto congelado. Esa tabla es evidencia, y es exactamente lo que el curso te va a pedir.

| | |
| --- | --- |
| Costo en días | **1 a 1,5 días.** Mismo trabajo que la opción 1 (proxy, cliente, cola) más el criterio de triaje, menos el trabajo de desmontar las reglas. |
| Latencia | Local, siempre: ms. Dudosos: 1 a 3 s, con tiempo límite y repliegue al veredicto local. |
| Privacidad | Solo la banda dudosa sale. Cambia el compromiso, pero menos. |
| Sin internet | Clasifica con reglas. |
| Costo por mensaje | Una fracción de la opción 1: solo paga la banda dudosa. |
| Debilidad | Dos caminos que probar en vez de uno, y un criterio más que justificar (dónde empieza y acaba "dudoso"). Eso es media jornada de pruebas, no un riesgo. |

### Opción 4 — La API como etiquetadora, no como clasificadora

Vale nombrarla aparte porque **es la respuesta más barata al problema literal que planteaste**, y si lo único que te pesa es el dataset, es la que deberías elegir.

Claude no corre dentro de la app: lo usas desde tu laptop, una sola vez, para etiquetar un corpus de mensajes que juntes (reales de tus compañeros, y sintéticos para cubrir vocabulario que no aparezca). Tú revisas las etiquetas, y el conjunto de prueba congelado sale de ahí. La app sigue siendo la de hoy.

| | |
| --- | --- |
| Costo en días | **Horas**, no días. |
| Qué cambia en el SPEC | **Nada.** F1 y C8 se mantienen intactos. No hay que avisar nada nuevo a tus compañeros. |
| Qué no te da | El detector sigue limitado a su léxico. No hay "IA en la app" que mostrar. |

**Esta opción está incluida dentro de la 3**, como efecto secundario. No son excluyentes.

---

## 2. Comparación

| | 0: reglas | 1: API sola | 2: en el teléfono | **3: híbrido** | 4: solo etiquetar |
| --- | --- | --- | --- | --- | --- |
| Costo en días | 0 | 1,5 | — | **1 a 1,5** | horas |
| Vocabulario nuevo | No | **Sí** | — | **Sí** | No |
| Funciona sin internet | Sí | **No** | — | **Sí** | Sí |
| Latencia local ≤ 300 ms | Sí | **No** | — | **Sí (banda local)** | Sí |
| El texto sale del teléfono | Solo si pulsas | **Siempre** | No | **Solo los dudosos** | Solo si pulsas |
| Rompe F1 y C8 del SPEC | No | **Sí** | — | **Sí, en parte** | No |
| Viable en el A31 | Sí | Sí | **No, verificado** | Sí | Sí |
| Te resuelve el dataset | No | En parte | — | **Sí** | **Sí** |
| Tira lo ya construido | — | Casi todo | — | **Nada** | Nada |

---

## 3. Recomendación

**Opción 3, el híbrido, con el etiquetado de la opción 4 incluido.** Reglas en el teléfono como primera línea y única línea obligatoria; Claude Haiku 5.5 a través de un proxy tuyo solo para la banda dudosa; las respuestas guardadas como etiquetas que tú revisas.

Las tres razones, por peso:

1. **No pierdes la app cuando falla la red.** Es lo único irreversible de la opción 1: si el único clasificador está en la nube, un aula sin wifi deja tu demo sin nada que mostrar.
2. **Cuesta lo mismo que la opción 1 y no te obliga a desmontar lo que funciona.** El trabajo caro (proxy, cliente HTTP, cola, cambio de criterios) es idéntico en las dos.
3. **El argumento para la clase es mejor.** "Elegí cuándo pagar por una segunda opinión, y lo medí" es ingeniería. "Le pregunto a una IA" es una llamada HTTP.

**Y la advertencia:** sea la 1 o la 3, el compromiso de privacidad cambia y eso **no es reversible una vez instalada la app en el teléfono de otra persona**. Antes de que alguien la instale tienes que decirle que algunos de sus mensajes de números desconocidos salen de su teléfono hacia un servidor tuyo y hacia la API de un tercero. Si eso no te parece aceptable para tus compañeros, la respuesta correcta es la opción 4.

---

## 4. Arquitectura actualizada

Mismo estilo que aprobaste: eventos explícitos en el dispositivo, monolito modular en el servidor, sin broker. La API entra como **un consumidor más**, no como una capa nueva.

### 4.1 Cadena de eventos

Lo que cambia está marcado con `★`.

```
  SMS entrante
      │
      ▼
  SmsRecibido ───────────► filtro: agenda, código corto, duplicado
      │
      ▼
  MensajeClasificadoLocal ──┬── banda clara ──────────────────┐
      │                     │                                 │
      │                     └── banda dudosa                   │
      ▼                           │                           │
  ★ ConsultaDeIaEncolada ──────────┘                           │
      │                                                        │
      ├── (proxy responde)  ★ ConsultaDeIaResuelta ────────────┤
      └── (tiempo límite / sin red / error)                     │
                ★ ConsultaDeIaFallida ──────────────────────────┤
                                                               │
                                                               ▼
                                                    VeredictoFinal
                                                               │
                                        ┌──────────────────────┴──────────┐
                                        ▼                                 ▼
                                  AlertaEmitida                    ReporteEncolado
                                  (notificación)                   (cola durable)
                                                                          │
                                                                          ▼
                                                                  ReporteEntregado
                                                                          │
                                                                          ▼
                                                                    NumeroVetado
                                                                          │
                                                                          ▼
                                                                  ListaSincronizada
                                                                          │
                                                                          ▼
                                                                  LlamadaFiltrada
```

Dos propiedades que quiero que sobrevivan, y que la forma de arriba garantiza:

- **`VeredictoFinal` se emite siempre.** Si la consulta falla, se emite con el veredicto local. No hay ningún camino en el que el mensaje se quede sin clasificar.
- **El reporte al servidor solo sale de `VeredictoFinal`.** La API nunca reporta por su cuenta, así que el veto sigue siendo una proyección del mismo log de siempre y C5 y C6 no se tocan.

### 4.2 Módulos

```
core-rules ──> (nada)              Kotlin puro. Reglas, triaje, fusión de veredictos.
                                   Declara la INTERFAZ del clasificador remoto; no la implementa.
app        ──> core-rules          Android. Implementa la interfaz con OkHttp. Anonimiza. Encola.
proxy      ──> (nada)              ★ NUEVO. ~60 líneas. Guarda la clave. Llama al modelo.
server     ──> (nada)              SQL. Igual que hoy: log de reportes y proyecciones.
```

La regla de dependencia que ya verifica el CI sigue valiendo y ahora vale más: **`core-rules` no importa Android ni red.** El clasificador remoto es una interfaz de una función en `core-rules`; la implementación con OkHttp vive en `app`, y la prueba usa una implementación falsa. Eso es lo que permite probar toda la lógica de triaje y fusión en la JVM, en segundos, sin teléfono y sin gastar un centavo de API.

### 4.3 El proxy, en detalle

Es la pieza nueva y la única que toca una credencial, así que va completa:

- **Entrada:** `POST /clasificar`, cuerpo `{ "texto": "..." }`. **Nada más.** Sin número de remitente, sin identificador de dispositivo, sin fecha.
- **Salida:** `{ "clase": "EXTORSION|ESTAFA|OTRO", "confianza": 0.0-1.0, "motivo": "..." }`.
- **La clave de la API vive solo aquí**, como variable de entorno del servidor. Nunca en el APK, nunca en git.
- **Tope por dispositivo y día**, igual que el tope de reportes, para que una clave anónima filtrada no pueda vaciar tu crédito.
- **No registra el texto.** El cuerpo de la petición no se guarda en ninguna tabla ni en ningún log.
- **No conoce al usuario.** No recibe el identificador de dispositivo, así que no puede ligar un mensaje a una persona ni aunque quisiera.

**Marcado para tu revisión humana explícita**, por la regla del proyecto: toca una credencial y datos personales. No lo doy por cerrado yo.

### 4.4 Qué se anonimiza antes de enviar

Antes de que el texto salga del teléfono, en `core-rules` (probable, en la JVM):

- Los números de teléfono del cuerpo del mensaje → `[TELEFONO]`
- Los números de cuenta y de tarjeta → `[CUENTA]`
- El número del remitente **no se envía nunca**: no hace falta para clasificar.

Lo que sí sale: el texto con las amenazas, los montos y los plazos, porque es justo lo que hay que clasificar. No hay forma de anonimizar eso y seguir clasificando. Hay que decirlo así, sin adornos.

---

## 5. Lo que hay que cambiar en el SPEC

| Dónde | Hoy dice | Pasaría a decir |
| --- | --- | --- |
| **F1** | "El texto del SMS no se envía a ningún servidor en modo automático" | "El texto de los mensajes de la banda dudosa, anonimizado y sin el número del remitente, se envía automáticamente al proxy de clasificación. Los de banda clara no salen del teléfono." |
| **F2** | El motor de reglas decide | El motor de reglas decide las bandas claras y hace el triaje. Se agrega F2b: consulta remota, y F2c: cómo se fusionan los dos veredictos. |
| **F5** | Reporte cuando confianza > 0,90 | Igual, pero sobre `VeredictoFinal`. (Y sigue abierta la decisión del umbral 0,90 → 0,70, que es otra tarjeta.) |
| **C1, C2** | Medidos sobre el conjunto congelado | Igual, pero **tres mediciones sobre el mismo conjunto**: reglas solas, API sola, híbrido. Esa tabla es tu resultado. |
| **C3** | p95 ≤ 300 ms por mensaje | **Se parte.** C3a: camino local, p95 ≤ 300 ms (ya pasa). C3b: camino remoto, tiempo límite de 5 s y repliegue garantizado al veredicto local. |
| **C8** | El cuerpo del reporte no contiene el texto | **Se mantiene** (el reporte al servidor sigue sin texto) y se agrega C8b: el cuerpo de la consulta al proxy no contiene el número del remitente ni el identificador de dispositivo. |
| **Caso borde "sin conexión"** | Se encola el reporte | Se agrega: sin conexión, la clasificación se resuelve con reglas y la alerta sale igual. |
| **§6 Restricciones** | Consentimiento verbal: "al pulsar una corrección el texto sale" | Hay que agregar: "algunos mensajes de números desconocidos salen automáticamente del teléfono, anonimizados, hacia un servidor propio y hacia la API de un tercero". |
| **§7 Fuera de alcance** | "Modelo entrenado" | Se mantiene fuera. El modelo en el dispositivo también, con la razón verificada: el A31 no está en la lista de dispositivos soportados. |

---

## 6. Criterios nuevos, escritos como pruebas automáticas

Tu regla: si no se puede escribir como prueba automática, está mal redactado. Estos sí se pueden, y los cuatro son prueba de JVM, sin teléfono:

| # | Criterio | Prueba |
| --- | --- | --- |
| C11 | Sin red, todo mensaje recibe un `VeredictoFinal` | Clasificador remoto falso que lanza error en toda llamada; se afirma que hay veredicto y que es el local |
| C12 | El cuerpo de la consulta al proxy no lleva número de remitente ni identificador de dispositivo | Se inspecciona el JSON construido, igual que ya hace `CuerpoDeReporteTest` |
| C13 | Un mensaje de banda clara **nunca** llama al clasificador remoto | Clasificador falso que cuenta llamadas; se recorren los casos claros y el contador queda en cero |
| C14 | La clave de la API no está en el APK | Se busca el patrón de la clave en el APK que produce el CI; el CI falla si aparece |

C14 es la que más me importa: es la única que impide que un descuido futuro meta la clave en el binario.

---

## 7. Costo, y qué se recorta si no alcanza

El orden de recorte que fijaste sigue valiendo: primero el panel de administrador, después el servidor, después el modelo. Nunca se recortan clasificación, bloqueo de llamadas ni medición.

Este cambio cuesta **1 a 1,5 días** y los paga el panel de administrador, que ya era lo primero en la lista. El bloqueo de llamadas (que está hecho y a falta de las 10 llamadas de prueba en tu A31) no se toca.

Tareas nuevas, en el formato del PLAN:

| | Tarea | Dónde | Costo |
| --- | --- | --- | --- |
| **T21** | Interfaz del clasificador remoto + triaje + manejo del error, con pruebas | `core-rules` | media jornada |
| **T22** | Anonimizador de texto, con pruebas | `core-rules` | 1 h |
| **T23** | Proxy `/clasificar`: clave en variable de entorno, tope por dispositivo, sin registro del texto | `proxy` (nuevo) | media jornada |
| **T24** | Cliente OkHttp del proxy, con tiempo límite y cola | `app` | 2 h |
| **T25** | El CI busca la clave en el APK | CI | 1 h |
| **T26** | Medición comparada sobre el conjunto congelado | `core-rules` | 2 h |

ADRs nuevos: **ADR-11** (triaje híbrido: las reglas son la línea obligatoria, la API es opcional por diseño), **ADR-12** (la clave nunca en el APK; proxy propio), **ADR-13** (anonimizar y no enviar el remitente), **ADR-14** (la API etiqueta el conjunto, tú lo revisas, ninguna etiqueta de la API entra al conjunto de prueba sin tu revisión).

---

## 8. Lo que necesito de ti

1. **La decisión de privacidad.** Opción 1, 3 o 4. Está en la tarjeta del hilo.
2. **Una cuenta de API con crédito.** Para Haiku 5.5, con unos pocos dólares te sobra para todo el proyecto. Si prefieres una capa gratuita de otro proveedor: la documentación oficial de Gemini ya **no publica los límites por modelo** de su capa gratuita (remite a AI Studio, lo verifiqué hoy), así que no puedo planificar sobre un número que no puedo leer. Y antes de mandar mensajes de terceros por cualquier capa gratuita, lee sus términos para ver si usan las entradas para entrenar: no son tus mensajes, son los de tus compañeros.
3. **Confirmar que el proxy puede ser una Edge Function de Supabase.** Eso agrega TypeScript sobre Deno al proyecto, unas 60 líneas. Si prefieres no agregar otro lenguaje, dímelo y lo pensamos de otra forma.
4. Siguen pendientes de antes: **cuántos compañeros participan** y la **fecha de la primera entrega**.

---

## 9. Lo verificado y lo supuesto

**Verificado hoy:**
- Precios de Claude Haiku 5.5: 0,10 USD / millón de tokens de entrada, 0,50 USD / millón de salida, API de Anthropic.
- El Samsung Galaxy A31 no aparece en ninguna de las listas de dispositivos soportados por las APIs de ML Kit GenAI / Gemini Nano. Todas las entradas son gama alta de 2024 en adelante.
- La documentación de límites de la API de Gemini no publica cifras de requests por minuto ni por día de la capa gratuita; remite a AI Studio.
- Estado del repositorio: `main` en `cef72df`, sin PRs abiertos, 150 pruebas JVM, módulos `core-rules`, `app` y `server`.

**Supuesto, sin verificar:**
- La estimación de tokens por mensaje (600 de sistema, 80 de mensaje, 100 de respuesta) y por tanto todas las cifras de costo por mensaje.
- La latencia de 1 a 3 segundos sobre red móvil peruana. Hay que medirla en el A31.
- Que una Edge Function de Supabase sirve como proxy con la clave en variable de entorno. No tengo una instancia donde comprobarlo, así que no voy a escribir el código del proxy dando por buenos nombres de API que no leí.
- Qué fracción de los mensajes cae en la banda dudosa. Depende del criterio de triaje y solo se sabrá midiendo.

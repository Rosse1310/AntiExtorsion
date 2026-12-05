# Propuestas de arquitectura — App antiextorsión SMS

**Fecha:** 2026-11-24
**Para decidir antes de:** T0 (andamiaje), que está en pausa esperando esta decisión.
**Documentos relacionados:** [SPEC.md](/mnt/project-files/spec/SPEC.md), [PLAN.md](/mnt/project-files/spec/PLAN.md)

---

## Lo primero, porque cambia cómo leer todo lo demás

Tu sistema tiene, en el área de prueba, **4 dispositivos, 3 operaciones de servidor y menos de mil filas**. Las operaciones son: registrar un reporte, registrar una corrección, leer la lista de vetados.

Ese tamaño no es un detalle: es el dato que decide la arquitectura. Microservicios y colas distribuidas existen para resolver dos problemas que tú no tienes, escalar partes del sistema por separado y permitir que varios equipos desplieguen sin pisarse. Tú eres un equipo de una persona con siete días. Si eliges una arquitectura por su prestigio y no por su problema, el costo no lo paga el diseño: lo paga la medición de C1 y C2, que es lo único que demuestra que la app funciona.

Dicho eso, hay una respuesta honesta y además buena para la sustentación, y no es "monolito y ya". Está en la opción B.

## Opción A — Monolito modular

Un solo artefacto por lado: la app Android y un Postgres con funciones. La separación es por **módulos con una regla de dependencia estricta**, no por procesos.

```
core-rules ──> (nada)                 Kotlin puro: clasificar es una función pura
app        ──> core-rules             Android: eventos, almacenamiento, red, UI
server     ──> (nada)                 SQL: tablas, proyección del veto, funciones
```

La regla que hace que esto sea arquitectura y no solo carpetas: **`core-rules` no puede importar Android.** Eso se verifica en CI, no con buena voluntad: si alguien mete un `import android.*` en `core-rules`, el módulo no compila.

| | |
| --- | --- |
| Costo | 0 días. Es lo que ya está en el PLAN. |
| Unidades de despliegue | 2 (APK y base de datos) |
| Qué puede fallar | La app o la base. Dos modos de fallo. |
| Lo que muestras | Diagrama de módulos y la regla de dependencia comprobada por el compilador. |
| Debilidad | Suena poco ambicioso si el curso espera que nombres un estilo arquitectónico. |

## Opción B — Orientada a eventos (EDA) en el dispositivo, monolito modular en el servidor

**Esta es mi recomendación.**

La razón no es diplomática. Tu sistema **ya es** orientado a eventos, porque el problema lo es: nadie abre la app, llega un SMS y eso dispara una cadena. Hacerlo explícito no agrega ceremonia, le pone nombre a lo que el SPEC obliga a construir de todos modos.

### La cadena de eventos real

```
  SMS entrante
      │
      ▼
  SmsRecibido ──────────► (filtro: agenda, código corto, duplicado)
      │
      ▼
  MensajeClasificado ────┬──► AlertaEmitida            notificación
      │                  └──► ReporteEncolado          cola durable en Room
      ▼
  ReporteEntregado ──────────► servidor: append en el log
      │
      ▼
  NumeroVetado ──────────────► proyección: 3 dispositivos distintos
      │
      ▼
  ListaSincronizada ─────────► copia local
      │
      ▼
  LlamadaFiltrada ───────────► silenciada
```

Y aparte, un solo evento que entra por voluntad del usuario:

```
  CorreccionEnviada ─────────► servidor: opinión con autor y fecha
```

### Por qué esto es honesto y no una etiqueta

Tres piezas del SPEC ya son patrones de eventos, con otro nombre:

1. **La cola de reportes es un log durable.** F5 y el caso borde de "sin conexión" exigen una cola persistente con reintentos e idempotencia. Eso es Room más WorkManager: un log de eventos pendientes que sobrevive al reinicio. No lo agrego yo, lo pide el SPEC.

2. **La tabla `reports` del servidor es un log append-only** y **`banned_numbers` es una proyección sobre ese log** (el ADR-2 del PLAN). Eso es *event sourcing* con una vista materializada, exactamente. Y tiene una consecuencia que vale oro en la sustentación: **C5, el determinismo del veto, se cumple por construcción**. No hay que confiar en que un contador se mantuvo bien, porque no hay contador; el estado se deriva de los hechos cada vez que se consulta. Si te preguntan "¿cómo garantizas que la misma secuencia de reportes da el mismo veto?", la respuesta es estructural, no "lo probé".

3. **El filtrado de llamadas es un consumidor de la proyección**, desacoplado en el tiempo del evento que lo originó: la llamada se silencia con la copia local, sin red, horas o días después del reporte que vetó el número.

### Lo que agrega, concretamente

- Una jerarquía sellada de eventos de dominio en `core-rules` (`sealed interface EventoDominio`), que es lo que permite probar cada manejador aislado, con un evento de entrada y un estado esperado de salida.
- Un despachador propio de unas 40 líneas. **Sin broker.** Nada de Kafka, RabbitMQ ni MQTT: para 4 dispositivos sería indefendible y cuesta dos días que no tienes.
- Nombrar las tablas por lo que son: log de eventos y proyecciones.

| | |
| --- | --- |
| Costo | **Media jornada**, dentro del día 2. No desplaza ninguna tarea. |
| Unidades de despliegue | 2, igual que A |
| Qué puede fallar | Igual que A |
| Lo que muestras | El diagrama de arriba, el log de eventos, la proyección, y el argumento de determinismo por construcción. |
| Ganancia real | Cada manejador se prueba solo. El panel de administrador (F9) se vuelve trivial: son consultas a proyecciones, no cálculos nuevos. |
| Debilidad | Hay que resistir la tentación de meter un broker. Si lo metes, el día 4 se te va en configurarlo. |

## Opción C — Microservicios

La separación mínima que alguien propondría para este dominio:

```
  ingest-service        recibe reportes
  ban-service           calcula el veto
  sync-service          sirve la lista
  corrections-service   guarda textos corregidos
  admin-api             lee agregados
```

Cinco servicios, cinco despliegues, cinco pipelines de CI, cinco pares de contratos entre servicios, y un problema nuevo que ahora mismo no existe: **la regla de veto deja de ser transaccional.** Contar dispositivos distintos por número es hoy una consulta dentro de una base de datos; repartido entre `ingest-service` y `ban-service` pasa a ser coordinación entre procesos, con lo que C5 y C6 (determinismo y umbral exacto) se vuelven más difíciles de garantizar, no más fáciles. Se cambia una propiedad que hoy es gratis por una que hay que defender.

| | |
| --- | --- |
| Costo | **3 a 4 días de los 7.** Se recorta clasificación o medición, que el PLAN prohíbe recortar. |
| Unidades de despliegue | 6 |
| Qué puede fallar | Cada servicio, cada enlace entre servicios, y las particiones de red entre ellos. |
| Cuándo sería la respuesta correcta | Miles de dispositivos, partes que escalan distinto, varios equipos desplegando por separado. |
| Lo que realmente tienes | 4 dispositivos, una persona, 7 días. |

### Si el curso obliga a microservicios

Entonces no se hacen cinco, se hacen **dos**, y por una frontera que se puede defender con un argumento y no con un diagrama:

```
  core-api    reportes + veto + sincronización   una sola base, veto transaccional
  admin-api   solo lectura de agregados          seguridad distinta, y es lo primero que se recorta
```

El límite está donde cambian dos cosas de verdad: `admin-api` tiene otro perfil de seguridad (clave de administrador, nunca escribe) y es la pieza que el plan ya marcó como primera en recortarse. Costo: **1 día**, y se paga sacando el panel de administrador de su día actual. No rompe C5 porque el veto se queda entero dentro de `core-api`.

## Comparación

| | A: Monolito modular | **B: EDA + monolito** | C: Microservicios | C': Dos servicios |
| --- | --- | --- | --- | --- |
| Costo en días | 0 | **0,5** | 3 a 4 | 1 |
| Riesgo para C1/C2 (medición) | Ninguno | Ninguno | **Alto** | Medio |
| Riesgo para C5/C6 (veto) | Ninguno | Ninguno, y mejora el argumento | **Sube** | Ninguno |
| Estilo que puedes nombrar y defender | Modular | **Orientada a eventos, con log y proyecciones** | Microservicios | Microservicios |
| Encaja en 7 días con una persona | Sí | **Sí** | No | Ajustado |

## Recomendación

**Opción B.** Hazla explícita en el dispositivo, mantén el servidor como un monolito modular con log de eventos y proyecciones, y no metas ningún broker.

Las tres razones, en orden de peso:

1. Es la arquitectura que el problema ya tiene. No estás eligiendo un estilo, estás nombrando correctamente lo que el SPEC obliga a construir.
2. Te da el argumento más fuerte de la sustentación gratis: el determinismo del veto es una propiedad de la estructura, no una afirmación tuya.
3. Cuesta media jornada. Microservicios cuesta entre tres y cuatro días, y en un plazo de siete el único sitio de donde salen esos días es la medición, que es justo lo que demuestra que tu app sirve para algo.

Si el curso exige explícitamente microservicios, dímelo y vamos a C' (dos servicios), no a C. Y si eso pasa, el panel de administrador sale de su día actual para pagar la diferencia.

## Qué cambia en el PLAN si eliges B

- **ADR nuevo (ADR-10):** eventos de dominio explícitos, con despachador propio y sin broker.
- **ADR-2 se reescribe** para decir lo que ya hace con el vocabulario correcto: log append-only y proyección.
- **Tarea nueva T4b (media jornada, día 2):** definir la jerarquía sellada de eventos y el despachador, con pruebas de cada manejador aislado. No desplaza T6 ni T7.
- Los nombres del esquema SQL del día 4 cambian para reflejar log y proyecciones. Mismo contenido.

Nada más. El resto del plan queda igual.

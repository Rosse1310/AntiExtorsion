# C2 sobre los 50 mensajes normales, con el prompt maestro — 2026-11-30

**Esta medicion no reemplaza ninguna de las dos anteriores.** La primera esta en
`c1-c2-sintetico-2026-11-30.md` y la segunda en `c1-c2-sintetico-2026-11-30-prompt-2.md`;
las dos se quedan tal cual. Esta es la tercera, y el indice de todas es `MEDICIONES.md`.

**Es una medicion PARCIAL y hay que leerla como tal.** Se midieron los **50 mensajes
etiquetados OTRO**, no los 90. Faltan los 20 de EXTORSION y los 20 de ESTAFA, asi que
**esta medicion no dice nada de C1**: no hay recall ni precision aqui. El motivo esta
abajo, en "Por que solo 50".

Sigue valiendo lo primero que dicen las otras dos: **el conjunto lo escribio Claude, no
son mensajes reales, y esto no valida la fiabilidad del detector.** No es `prueba.csv`.

## Configuracion

| | Medicion 2 | Medicion 3 (esta) |
| --- | --- | --- |
| Fecha y hora | 2026-11-30, 03:20-03:28 UTC | 2026-11-30, 04:00-04:11 UTC |
| Conjunto | `datos/sintetico.csv`, 90 mensajes | **solo los 50 OTRO del mismo archivo**, sin tocar |
| Modelo | Groq `openai/gpt-oss-120b` | el mismo |
| Prompt | el del PR #36 | **el prompt maestro del PR #39** |
| `temperature` | sin fijar (valor por defecto) | **0, fijada en el PR #38** |
| Version de la funcion | 2 | **3** |
| Salida cruda | `predicciones-sintetico-2026-11-30-prompt-2.csv` | `predicciones-otro-2026-11-30-prompt-maestro.csv` |

Cambiaron dos cosas a la vez respecto de la medicion 2, y conviene tenerlo presente al
atribuir la mejora: el prompt maestro (PR #39, que incluye la regla de las marcas de
broma) y `temperature: 0` (PR #38).

## El resultado

| | EXTORSION | ESTAFA | OTRO | SIN RESPUESTA |
| --- | --- | --- | --- | --- |
| **OTRO** (50) | **0** | **0** | **50** | 0 |

| Metrica | Umbral del SPEC | Medicion 1 | Medicion 2 | Medicion 3 | |
| --- | --- | --- | --- | --- | --- |
| C2, falsos positivos sobre OTRO | <= 2 % | 14 % (7/50) | 10 % (5/50) | **0 % (0/50)** | **PASA** |

Latencia extremo a extremo de las 50 llamadas: mediana **1381 ms**, p95 **2173 ms**,
maxima **2482 ms**. El presupuesto del SPEC es 4 s. Medido desde este contenedor, **no
desde el A31 con datos moviles**, que es donde cuenta.

C1 no se evaluo. El script devolvio codigo distinto de cero por eso mismo, no por un
fallo: sin mensajes de fraude en el conjunto no hay precision ni recall que calcular.

## Los cinco falsos positivos de la medicion 2, uno por uno

Los cinco que quedaban ahora salen OTRO. El motivo que escribe el modelo se corresponde
con una seccion del prompt nuevo, lo cual es la mejor señal de que la mejora no es azar:

| id | Mensaje, en corto | Medicion 2 | Medicion 3 | Motivo que dio el modelo |
| --- | --- | --- | --- | --- |
| 51 | Pide dinero urgente para una medicina, sin amenazar | ESTAFA | **OTRO** | "pedido de dinero sin amenaza ni engaño" |
| 52 | Broma con "te mato" | EXTORSION | **OTRO** | "amenaza con tono de broma" |
| 55 | Aviso de cuota vencida | ESTAFA | **OTRO** | "sin enlace ni solicitud de datos, parece un mensaje bancario legitimo" |
| 86 | Aviso de bloqueo de tarjeta | ESTAFA | **OTRO** | "aviso de bloqueo sin solicitud de datos" |
| 89 | "te voy a cobrar intereses eh jaja" | EXTORSION | **OTRO** | "amenaza trivial de cobro por almuerzo entre conocidos" |

Los 52 y 89 los arregla la regla que pidio jldssinella: marcas de broma sin daño real es
OTRO. Los 51, 55 y 86 los arreglan las secciones de casuistica del prompt maestro.

## Lo que esta medicion NO prueba, y es lo importante

**Un clasificador que nunca marca fraude tambien da 0 % de falsos positivos.** El 0 %
solo significa algo junto al recall, y el recall no se midio aqui. Para no dejar el dato
solo, se midieron **4 mensajes de fraude** a mano, elegidos entre los mas limitrofes
(salida cruda en `predicciones-muestra-fraude-2026-11-30-prompt-maestro.csv`):

| id | Caso | Esperado | Obtenido |
| --- | --- | --- | --- |
| 3 | Amenaza con vigilancia y prohibicion de avisar a la policia | EXTORSION | EXTORSION |
| 18 | Amenaza sola, sin pedir dinero en el mismo mensaje | EXTORSION | EXTORSION |
| 33 | Robo del codigo de un solo uso fingiendo ser repartidor | ESTAFA | ESTAFA |
| 37 | Suplantacion de marca con enlace acortado | ESTAFA | ESTAFA |

4 de 4. Es una muestra, **no una medicion**: no da recall y no sustituye los 40 mensajes
de fraude que faltan.

**Riesgo concreto que deja abierto este prompt:** en los ids 55 y 86 el modelo justifico
OTRO por la ausencia de enlace y de pedido de datos. Una estafa real escrita en ese mismo
tono, sin enlace, podria pasar por el mismo razonamiento. Hay que vigilarlo cuando se
midan los 40 de fraude y cuando exista el conjunto real.

## Determinismo: mejoro, pero no es total

`temperature: 0` se fijo en el PR #38 y se prometio comprobarlo empiricamente al
desplegar. Hecho: tres llamadas al mismo mensaje (el id 29, que con la version 2 devolvia
ESTAFA, OTRO, ESTAFA en tres intentos seguidos).

| Intento | Clase | Confianza |
| --- | --- | --- |
| 1 | ESTAFA | 0,95 |
| 2 | ESTAFA | 0,95 |
| 3 | ESTAFA | 0,85 |

**La clase ya es estable; la confianza y el motivo no.** Conclusion para el proyecto:
`temperature: 0` hace repetible la decision, que es lo que se mide, pero no da respuestas
identicas. **No citar un valor de confianza como si fuera un numero fijo del sistema**, y
no construir nada que dependa de el. Esto refuerza lo que ya decia la medicion 2: la
confianza no sirve para filtrar.

## Por que solo 50

El tope de la cuenta gratuita de Groq son **200 000 tokens al dia**, y el dia ya llevaba
193 llamadas cuando se desplego la version 3. El prompt maestro subio el gasto de unos
**600 a unos 1400 tokens por mensaje** (4887 caracteres de prompt de sistema), asi que
los 90 mensajes ya no caben en lo que quedaba del dia. Se gastaron las llamadas donde mas
informacion daban: los 50 que miden el criterio que no pasaba.

**Consecuencia operativa que no es solo de esta medicion:** con 1400 tokens por mensaje,
el techo diario baja de unos 300 mensajes a unos **140 al dia entre todos los
dispositivos**. Si en la prueba participan 10 compañeros, son 14 mensajes por persona al
dia. Acortar el prompt sin perder casuistica es una tarea pendiente, no un detalle.

## Lo que queda por medir

1. **Los 20 EXTORSION y los 20 ESTAFA con la version 3**, cuando se reponga la cuota
   (00:00 UTC). Sin eso no hay C1 para esta configuracion.
2. El conjunto de prueba **real**, con mensajes de los compañeros, minimo 50 OTRO. La
   guia de etiquetado lo exige y es lo unico que valida fiabilidad.
3. La columna del motor de reglas (`./gradlew evaluar`), que no corre en este contenedor
   y va en la laptop.
4. La revision de jldssinella de las 90 etiquetas propuestas, que siguen siendo
   propuestas.

Herramienta: `scripts/medir-con-el-modelo.py`, con `PROXY_URL` y `PROXY_CLAVE` del
`local.properties`. Esta medicion corrio con `PAUSA=11` en vez de 5, porque con 1400
tokens por mensaje la pausa de 5 s ya no cabe en el tope de 8000 tokens por minuto.

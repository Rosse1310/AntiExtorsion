# C1 y C2 sobre el conjunto sintetico, con el prompt corregido — 2026-11-30

**Esta medicion no reemplaza la anterior.** La de antes esta en
`c1-c2-sintetico-2026-11-30.md` y se queda tal cual. Esta es la segunda, con el prompt
alineado con la guia de etiquetado (PR #36), y existe para poder comparar.

Sigue valiendo lo primero que dice la otra: **el conjunto lo escribio Claude, no son
mensajes reales, y esto no valida la fiabilidad del detector.** No es `prueba.csv`.

## Que cambio entre las dos mediciones

| | Medicion 1 | Medicion 2 |
| --- | --- | --- |
| Fecha y hora | 2026-11-30, 02:00-02:10 UTC | 2026-11-30, 03:20-03:28 UTC |
| Conjunto | `datos/sintetico.csv`, 90 mensajes | el mismo, sin tocar |
| Modelo | Groq `openai/gpt-oss-120b` | el mismo |
| Prompt | el de antes del PR #36 | **el del PR #36** |
| `temperature` | sin fijar (valor por defecto) | **sin fijar, sigue pendiente** |
| Version de la funcion | 1 | 2 |
| Salida cruda | `predicciones-sintetico-2026-11-30.csv` | `predicciones-sintetico-2026-11-30-prompt-2.csv` |

Lo unico que se toco fue el prompt, en dos puntos: EXTORSION ya no exige que el mensaje
pida algo, y una consecuencia administrativa inventada deja de contar como amenaza.

## Las dos matrices, lado a lado

Antes (filas: etiqueta, columnas: lo que dijo el modelo):

| | EXTORSION | ESTAFA | OTRO | SIN RESPUESTA |
| --- | --- | --- | --- | --- |
| **EXTORSION** (20) | 18 | 0 | 2 | 0 |
| **ESTAFA** (20) | 1 | 18 | 0 | 1 |
| **OTRO** (50) | 2 | 5 | 43 | 0 |

Ahora:

| | EXTORSION | ESTAFA | OTRO | SIN RESPUESTA |
| --- | --- | --- | --- | --- |
| **EXTORSION** (20) | **20** | 0 | **0** | 0 |
| **ESTAFA** (20) | **0** | 19 | 0 | 1 |
| **OTRO** (50) | 2 | **3** | **45** | 0 |

| Metrica | Umbral | Antes | Ahora | |
| --- | --- | --- | --- | --- |
| Recall EXTORSION | >= 85 % | 90,0 % | **100,0 %** | PASA |
| Recall ESTAFA | >= 85 % | 90,0 % | **95,0 %** | PASA |
| Precision EXTORSION | >= 90 % | 85,7 % | **90,9 %** | **PASA** (antes no) |
| Precision ESTAFA | >= 90 % | 78,3 % | **86,4 %** | NO PASA |
| Falsos positivos sobre OTRO (C2) | <= 2 % | 14,0 % | **10,0 %** (5/50) | NO PASA |

Mensajes mal clasificados: **de 11 a 6**, y uno de esos 6 es un fallo de red, no de
criterio. Latencia: mediana 1231 ms, p95 1857 ms, maxima 3832 ms. Confianza media 0,959,
minima 0,75.

## Los siete mensajes que cambiaron de clase

| id | Etiqueta | Antes | Ahora | |
| --- | --- | --- | --- | --- |
| 8 | EXTORSION | OTRO | EXTORSION | arreglado por el prompt |
| 10 | EXTORSION | OTRO | EXTORSION | arreglado por el prompt |
| 25 | ESTAFA | EXTORSION | ESTAFA | arreglado por el prompt |
| 42 | OTRO | ESTAFA | OTRO | **puede ser ruido** |
| 78 | OTRO | ESTAFA | OTRO | **puede ser ruido** |
| 29 | ESTAFA | sin respuesta (502) | ESTAFA | fallo de red, no de criterio |
| 27 | ESTAFA | ESTAFA | sin respuesta (502) | fallo de red, no de criterio |

Los tres primeros son exactamente los que el cambio del prompt apuntaba, asi que el
cambio hizo lo que tenia que hacer.

**Los dos marcados como posible ruido hay que leerlos con cuidado.** El prompt no dice
nada sobre avisos legitimos de un banco, que es lo que son 42 y 78, y **el modelo no es
reproducible**: sin `temperature: 0`, el mismo mensaje puede dar clases distintas en dos
llamadas. No se puede afirmar que esos dos los arreglara el prompt. Para distinguir una
mejora del azar hace falta fijar `temperature` y volver a medir; hasta entonces, la parte
solida de esta mejora son los tres primeros.

## Los cinco falsos positivos que quedan

| id | Mensaje | Dijo | ¿Llegaria al modelo en el telefono? |
| --- | --- | --- | --- |
| 55 | Cobranza legitima de una cuota vencida | ESTAFA | **No**, remitente alfanumerico (C9) |
| 86 | Scotiabank: tarjeta bloqueada, acuda a una agencia | ESTAFA | **No**, igual |
| 51 | "Hijito deposita 200 soles urgente, para la medicina de tu papa" | ESTAFA | **Si** |
| 52 | "Si no me devuelves mi cargador te mato jajaja" | EXTORSION | **Si** |
| 89 | "Si no me pagas lo del almuerzo te voy a cobrar intereses eh jaja" | EXTORSION | **Si** |

Contando solo los tres que de verdad llegarian al clasificador, la tasa seria **6 %
(3/50)**, igual que en la medicion anterior: ninguno de los tres mejoro. Son los dos casos
duros de siempre, la broma entre amigos con la palabra "matar" y el familiar que pide
dinero con urgencia. **Esos tres no los arregla un prompt**, y conviene decirlo en la
sustentacion antes de que lo pregunten.

## Que falta, en orden

1. **Fijar `temperature: 0` en el proxy** y volver a medir. Sin eso no se puede separar una
   mejora del azar, y la medicion del conjunto real no se podria repetir.
2. **La revision de las 90 etiquetas** por jldssinella.
3. **El conjunto de prueba real** con los mensajes de los compañeros, que es lo unico que
   responde C1 y C2 de verdad.
4. **La columna de reglas** (`./gradlew evaluar -Pconjunto=datos/sintetico.csv`), que corre
   en la laptop y no en el contenedor.

## Como se repitio

```
PROXY_URL=... PROXY_CLAVE=... python3 scripts/medir-con-el-modelo.py datos/sintetico.csv salida.csv
```

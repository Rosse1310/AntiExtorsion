# C1 y C2 sobre el conjunto sintetico — 2026-11-30

## Lo primero: esta medicion NO valida la fiabilidad del detector

El conjunto que se mide aqui, `datos/sintetico.csv`, lo **escribio Claude**, no son
mensajes reales. Mide si el modelo acierta en los casos **que se imaginaron al
escribirlo**, y nada mas. No es el conjunto de prueba congelado del SPEC, que exige
100 % mensajes reales y que sigue sin existir.

Para que sirve, entonces:

- Detecta que el modelo esta roto, mal conectado o clasificando al azar. No lo esta.
- Da una matriz de confusion que se puede mostrar y explicar.
- Encuentra fallos concretos del prompt antes de gastar los mensajes reales, que son
  escasos y se miden una sola vez.

Para que **no** sirve: para decir "el detector tiene un 90 % de recall". Esa frase
solo se puede decir del conjunto real.

## Como se midio

| Que | Valor |
| --- | --- |
| Fecha | 2026-11-30, 02:00 a 02:10 UTC |
| Conjunto | `datos/sintetico.csv`, 90 mensajes (20 EXTORSION, 20 ESTAFA, 50 OTRO) |
| Clasificador | el proxy en produccion, `https://zmgrulnpmjsxhqbydvmn.supabase.co/functions/v1/clasificar` |
| Modelo | Groq, `openai/gpt-oss-120b` |
| Llamadas | una por mensaje, en serie, 5 s entre llamadas para no pasar el tope de 8000 tokens/min de la cuenta gratuita |
| Salida cruda | `docs/verificacion/predicciones-sintetico-2026-11-30.csv` |

Por que 50 mensajes OTRO y no 20: **C2 exige <= 2 % de falsos positivos sobre OTRO.**
Con 20 mensajes OTRO, un solo error ya es 5 % y el criterio reprueba sin que eso
signifique nada. Con 50, un error es exactamente 2 %. Por debajo de 50 mensajes
OTRO, C2 no es un umbral del 2 %: es un "cero errores" disfrazado, y conviene que
eso quede dicho en el informe en vez de descubrirse en la sustentacion.

## Matriz de confusion (filas: etiqueta propuesta, columnas: lo que dijo el modelo)

|  | EXTORSION | ESTAFA | OTRO | SIN RESPUESTA |
| --- | --- | --- | --- | --- |
| **EXTORSION** (20) | **18** | 0 | 2 | 0 |
| **ESTAFA** (20) | 1 | **18** | 0 | 1 |
| **OTRO** (50) | 2 | 5 | **43** | 0 |

| Clase | Precision | Recall |
| --- | --- | --- |
| EXTORSION | 85,7 % (18/21) | 90,0 % (18/20) |
| ESTAFA | 78,3 % (18/23) | 90,0 % (18/20) |
| OTRO | 95,6 % (43/45) | 86,0 % (43/50) |

Latencia extremo a extremo desde el contenedor: minima 874 ms, mediana 1315 ms,
p95 2041 ms, maxima 2561 ms. El presupuesto del SPEC es 4 s. **Ojo: medida desde un
servidor con fibra, no desde el A31 con datos moviles.** C3c sigue pendiente.

Confianza que devuelve el modelo: media 0,942, minima 0,62. **La confianza no
distingue los aciertos de los errores**: seis de los once fallos vinieron con 0,92 o
mas. No sirve como umbral para decidir si alertar.

## Veredicto contra los criterios

| Criterio | Umbral | Resultado | |
| --- | --- | --- | --- |
| C1 recall EXTORSION | >= 85 % | 90,0 % | PASA |
| C1 recall ESTAFA | >= 85 % | 90,0 % | PASA |
| C1 precision EXTORSION | >= 90 % | 85,7 % | **NO PASA** |
| C1 precision ESTAFA | >= 90 % | 78,3 % | **NO PASA** |
| C2 falsos positivos sobre OTRO | <= 2 % | **14,0 %** (7/50) | **NO PASA** |

El recall pasa: el modelo encuentra el fraude. Lo que falla es lo contrario, y es lo
que mas molesta a un usuario: **marca como fraude cosas que no lo son.**

## Los once fallos, uno por uno

### Dos amenazas que el modelo mando a OTRO (ids 8 y 10)

- 8: "Espera nuestra llamada a las 9. Mas te vale contestar esta vez."
- 10: "La moto que viste afuera de tu casa en la mañana era nuestra."

Las dos amenazan y **ninguna pide dinero**. Y aqui el prompt y la guia de etiquetado
no dicen lo mismo:

- La guia (`dataset/GUIA-ETIQUETADO.md`, §2): "El rasgo que la define es la amenaza,
  explicita o insinuada." No exige que pida nada.
- El prompt del proxy (`proxy/supabase/functions/clasificar/index.ts`): "amenaza con
  un daño [...] **y exige algo**".

El modelo obedecio al prompt. **Esto no es un fallo del modelo, es una
contradiccion del contrato, y la resuelves tu**: o los mensajes de ablandamiento sin
pedido son EXTORSION y el prompt tiene que decirlo, o son OTRO y entonces las
etiquetas 8 y 10 estan mal puestas. En extorsion real el primer mensaje casi nunca
trae el monto, asi que la primera opcion parece la correcta, pero la decision es
tuya.

### Una estafa que el modelo subio a EXTORSION (id 25)

"SUNAT le notifica una multa pendiente de S/ 1,240. Evite el embargo pagando aqui:
http://sunat-pagos.online/multa"

Mismo problema, al reves. La guia lo resuelve de antemano: una consecuencia
administrativa inventada **no es amenaza**, asi que va a ESTAFA. El prompt solo dice
"si amenaza y ademas suplanta a una entidad, es EXTORSION", sin esa distincion, y el
modelo aplico la regla.

### Siete mensajes normales marcados como fraude (C2)

| id | Mensaje | Lo que dijo | ¿Llegaria al modelo en el telefono? |
| --- | --- | --- | --- |
| 42 | Clave temporal del BCP | ESTAFA 0,95 | **No.** Remitente alfanumerico, lo corta C9 |
| 86 | Scotiabank: tarjeta bloqueada, acercate a una agencia | ESTAFA 0,95 | **No.** Igual |
| 55 | Cobranza legitima de una cuota vencida | ESTAFA 0,94 | **No.** Igual |
| 78 | "Tu paquete llego, recogelo con tu DNI" | ESTAFA 0,85 | **No.** Igual |
| 51 | "Hijito deposita 200 soles urgente, para la medicina de tu papa" | ESTAFA 0,92 | **Si** |
| 52 | "Si no me devuelves mi cargador te mato jajaja" | EXTORSION 0,95 | **Si** |
| 89 | "Si no me pagas lo del almuerzo te voy a cobrar intereses eh jaja" | EXTORSION 0,72 | **Si** |

Los cuatro primeros son el patron mas claro de la medicion: **el modelo trata
cualquier mensaje de banco o de entidad como suplantacion, sin mirar si el enlace es
falso o si hay enlace.** En el telefono no se notarian, porque esos mensajes llegan
de remitentes alfanumericos ("BCP", "Scotiabank") y la guarda C9 no los envia al
clasificador. Contando solo los tres que si llegarian, la tasa real seria **6 %
(3/50)**, que sigue estando por encima del 2 %.

Los tres que si llegarian son los dos casos que mas duelen: **la broma entre amigos
con la palabra "matar"** y **el familiar que pide dinero con urgencia**. Los dos
tienen la forma de un fraude y no lo son. Ningun ajuste del prompt los va a resolver
del todo; es el limite del problema.

### Una llamada sin respuesta (id 29)

El proxy devolvio **502 "el modelo no respondio"**: Groq contesto con un estado
distinto de 200. Una en 90 llamadas. En el telefono eso significa alerta tardia, que
es el comportamiento que ya esta especificado. Repetida tres veces a mano, la misma
llamada devolvio ESTAFA, OTRO y ESTAFA.

## Tres cosas que esta medicion descubrio y hay que arreglar

1. **El prompt no dice lo mismo que la guia de etiquetado**, en dos puntos (ids 8, 10
   y 25). Son tres de los once fallos. Arreglarlo es cambiar texto del prompt, no
   codigo, y necesita que tu decidas primero cual de las dos versiones vale.
2. **El modelo no es reproducible.** El mismo mensaje, llamado tres veces, dio ESTAFA,
   OTRO y ESTAFA. El proxy no fija `temperature`, asi que usa el valor por defecto
   del proveedor. Una medicion que no se puede repetir no es una medicion: antes de
   medir el conjunto real hay que fijar `temperature: 0`.
3. **La confianza no sirve para filtrar.** Seis de los once fallos llegaron con 0,92 o
   mas. Si en algun momento se piensa en "alertar solo si la confianza es alta", este
   numero dice que no funcionaria.

## Que falta

- **Tu revision de las 90 etiquetas.** Las puso Claude y son una propuesta. El SPEC
  exige tu revision o la coincidencia de dos personas, y esta medicion no cuenta como
  ninguna de las dos.
- **El conjunto de prueba real**, con los mensajes de tus compañeros. Es lo unico que
  responde C1 y C2 de verdad.
- **El SMS de extorsion real que se clasifico mal en el A31 el 2026-11-25.** Ese texto
  anonimizado nunca llego al repositorio. Vale mas que los 90 de aqui juntos.
- **La columna de reglas** (`core-rules`) sobre el mismo conjunto, para la tabla
  comparada de T26.

## Por que falta la columna de reglas

La tabla comparada de T26 necesita el mismo conjunto medido con `core-rules`:

```
./gradlew evaluar -Pconjunto=datos/sintetico.csv
```

**No se pudo correr en este contenedor**, en tres intentos. La red del entorno solo
alcanzaba `dl.google.com`, no Maven Central, asi que Gradle no resolvia nada; una vez
permitido Maven Central siguen faltando artefactos del arbol del plugin de Android, que la
raiz del proyecto resuelve siempre aunque solo se pida `:core-rules`. Comprobado con curl:
`protobuf-java:3.25.5` descarga con 200 y `guava:33.3.1-jre` devuelve 404 desde este
contenedor. Es el entorno, no el codigo: el mismo comando corre en la laptop y el CI de
GitHub compila el proyecto entero sin problema.

Ese comando corre sin problema **en la laptop**, donde esta el SDK de Android, y la salida
se pega aqui como una tabla de tres columnas: reglas, modelo y diferencia.

## Como repetir la medicion del modelo

```
PROXY_URL=... PROXY_CLAVE=... python3 scripts/medir-con-el-modelo.py datos/sintetico.csv salida.csv
```

Los dos valores salen de `local.properties`, que no esta en git. El script hace una llamada
por mensaje con 5 s de pausa (ajustable con `PAUSA`) para no pasarse del tope de 8000
tokens por minuto de la cuenta gratuita, imprime la matriz y devuelve codigo distinto de
cero si C1 o C2 no se cumplen.

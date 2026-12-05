# SPEC.md — App de detección de extorsión y estafa por SMS

**Estado:** aprobado el 2026-11-24. **Revisado el 2026-11-28**, con tu verificación de ese día, para que la clasificación la haga una API de IA fuera del teléfono.
**Fecha:** 2026-11-24, revisado el 2026-11-28
**Plazo:** 7 días de desarrollo.
**Propuesta de origen:** https://claude.ai/artifact/SxuCsvKKyAKzPsRVMD4DHy
**Revisión de arquitectura que aplica esta versión:** [ARQUITECTURA-API-IA.md](/mnt/project-files/spec/ARQUITECTURA-API-IA.md), y su diagrama en https://claude.ai/artifact/QamqK99NG7Ze9j31GwsGmA

---

## 1. Objetivo

Una app Android que, sin intervención del usuario, clasifica cada SMS entrante como extorsión, estafa u otro **consultando un modelo de lenguaje fuera del teléfono**; alerta cuando corresponde; reporta el número a un servidor compartido que lo veta por regla automática; y bloquea las llamadas de los números vetados.

El cambio del 2026-11-28 respecto de la primera versión: el clasificador ya no vive en el teléfono. El teléfono solo reensambla el mensaje, lo anonimiza y lo manda; quien decide la clase es el modelo. La consecuencia que esta versión del SPEC asume de forma explícita y no como descuido: **el texto de los mensajes sale del teléfono automáticamente.**

**Criterio de éxito del proyecto:** en el área de prueba, un SMS de extorsión enviado a tres dispositivos produce, sin que nadie toque la pantalla, una alerta en cada uno y el veto del número; una llamada posterior de ese número queda bloqueada en los tres.

## 2. Actores

| Actor | Qué hace |
| --- | --- |
| Usuario | Instala la app, concede permisos una vez, recibe alertas. Opcionalmente corrige una clasificación. |
| Administrador | Consulta el panel de agregados. No clasifica, no veta, no edita la lista. |
| Sistema | Todo lo demás en el teléfono y en el servidor propio. |
| Modelo (tercero) | Recibe el texto anonimizado de cada mensaje y devuelve clase, confianza y motivo. No sabe de quién es el mensaje, no reporta, no veta y no guarda nada del sistema. Está listado como actor a propósito: a partir del 2026-11-28 hay una parte del sistema que no es tuya. |

## 3. Comportamiento

### F1 — Recepción y clasificación

La app recibe cada SMS entrante, reensambla sus partes si vino partido, anonimiza el texto y lo envía al proxy de clasificación, que devuelve `EXTORSION`, `ESTAFA` u `OTRO` con una confianza entre 0 y 1 y un motivo en lenguaje llano.

- **El texto del SMS sale del teléfono automáticamente**, anonimizado, hacia un proxy propio y de ahí a la API del modelo. Esto invierte lo que decía la primera versión de este SPEC, y es una decisión tomada el 2026-11-28 sabiendo lo que implica.
- **Sí se clasifican los SMS de números que están en la agenda del usuario.** Se quitó esa exclusión porque daba por supuesto que un contacto no puede extorsionar, y un número guardado tras un primer contacto sí puede.
- **No se envían, y por tanto no se clasifican, los mensajes cuyo remitente no tiene forma de número de celular:** seis dígitos o menos, o un remitente alfanumérico tipo `BCP`. De ahí vienen los códigos de verificación de un solo uso de bancos y servicios, y mandarlos fuera del teléfono no aporta nada: un código corto se asigna a una empresa, así que un extorsionador no envía desde ahí, y además no se puede vetear ni bloquearle una llamada. La regla mira el **formato del remitente**, no el contenido: es una comprobación de un dato, no un juicio, así que no puede fallar como falla un clasificador.
- **No se envía dos veces el mismo mensaje del mismo número.** La app guarda una huella SHA-256 del número más el texto normalizado, nunca el texto. Cualquier cambio de número o de texto cambia la huella y el mensaje se envía; solo se omite la repetición exacta, que ya fue clasificada.
- Un mensaje que no se envía queda anotado en el diario de recepción, **sin su texto**, con el motivo por el que se omitió. Nada desaparece en silencio.
- La clasificación ocurre sin abrir la app y sin interacción.
- Si no hay red, la consulta se encola y la alerta llega cuando se resuelva. Ver §5.

### F2 — Clasificación con el modelo, fuera del teléfono

| Pieza | Qué hace | Dónde vive |
| --- | --- | --- |
| Anonimizador | Sustituye por `[TELEFONO]` y `[CUENTA]` los números de teléfono y de cuenta que aparezcan **en el cuerpo** del mensaje | En el teléfono |
| Cliente de clasificación | `POST /clasificar` con cuerpo `{ "texto": "..." }` y nada más | En el teléfono |
| Proxy | Guarda la clave de la API, aplica un tope por dispositivo y día, llama al modelo y devuelve el veredicto | Servidor propio |
| Modelo | `claude-haiku-5-5` de la API de Anthropic. Devuelve clase, confianza y motivo | API de un tercero |

Reglas que esta parte tiene que cumplir, y que son verificables:

- El cuerpo de la consulta **no lleva el número del remitente ni el identificador de dispositivo**. Sin ellos el proxy no puede ligar un mensaje con una persona.
- La **clave de la API nunca está en el APK** ni en el repositorio. Vive solo en el proxy, como variable de entorno.
- El proxy **no registra el texto** en ninguna tabla ni en ningún log.
- Lo que sí sale del teléfono, y no se puede evitar sin dejar de clasificar, son las amenazas, los montos y los plazos: son justamente lo que hay que clasificar.
- Tiempo límite de 5 s. Al expirar, la consulta vuelve a la cola; no se pierde y no se duplica.

**Marcado para revisión humana explícita:** el proxy y el anonimizador tocan una credencial y datos personales.

### F2b — Motor de reglas, solo como línea base de medición

El motor de reglas que clasificaba en la primera versión **no se borra y sale del camino de la alerta**. Se queda en `core-rules`, con sus pruebas, para poder medir en el informe cuánto mejora el modelo sobre las reglas en el mismo conjunto de prueba congelado. Nada de lo que sigue en este apartado decide ya una alerta ni un reporte.

La clasificación por reglas se calcula por puntuación de señales sobre el texto normalizado (minúsculas, sin tildes, sin caracteres repetidos).

| Señal | Ejemplos de disparo | Aporta a |
| --- | --- | --- |
| `AMENAZA` | daño a familia, atentado, "sabemos dónde vives", armas | EXTORSION |
| `PLAZO` | "24 horas", "hoy mismo", "antes de las" | ambas |
| `DINERO` | monto en soles o dólares, Yape, Plin, número de cuenta, cripto | ambas |
| `SILENCIO` | "no avises a la policía", "no le digas a nadie" | EXTORSION |
| `SUPLANTACION` | nombre de banco, operadora o entidad pública | ESTAFA |
| `ENLACE` | URL, acortador, dominio que imita una marca | ESTAFA |
| `PREMIO` | "ganaste", "felicidades", "has sido seleccionado" | ESTAFA |

Reglas de decisión:

- `EXTORSION` si se enciende `AMENAZA` y al menos una de `DINERO`, `PLAZO` o `SILENCIO`.
- `ESTAFA` si se enciende al menos una de `SUPLANTACION`, `PREMIO` o `ENLACE`, y al menos una de `DINERO` o `PLAZO`, sin `AMENAZA`.
- `OTRO` en cualquier otro caso.
- Confianza = número de señales encendidas de la clase ganadora, dividido entre el número de señales posibles de esa clase.

El léxico de cada señal vive en un archivo de configuración, no en el código. Eso se decidió para poder ajustarlo sin recompilar (ADR-5); al pasar las reglas a línea base, ese motivo desaparece, pero el archivo se queda tal cual porque moverlo al código no compra nada.

### F3 — Alerta

Si la clase es `EXTORSION` o `ESTAFA`, la app muestra una notificación con:

- El título `Posible extorsionador` o `Posible estafador` según la clase. Nunca una afirmación categórica.
- El motivo que devolvió el clasificador, en lenguaje llano. En la primera versión eran las señales del léxico; ahora es el motivo del modelo, y la app lo muestra tal como viene, sin reinterpretarlo.
- Si el número ya está vetado, el número de dispositivos que lo reportaron.

La app nunca borra, oculta ni bloquea el SMS: solo alerta.

### F4 — Corrección opcional (fase de aprendizaje)

La notificación ofrece corregir la clasificación: `extorsión`, `estafa`, `spam`, `mensaje normal`.

- Es opcional. La app funciona completa si nadie la pulsa.
- El usuario puede además reportar manualmente **cualquier** mensaje, incluido uno que no generó alerta. Este camino es obligatorio en la implementación porque es la única fuente de falsos negativos.
- Al pulsar una corrección, y solo entonces, se envía el texto del mensaje junto con la etiqueta y el identificador de dispositivo.
- Las correcciones se almacenan como opiniones con autor y fecha, nunca como etiqueta definitiva.

### F5 — Reporte automático

Cuando el veredicto del clasificador es `EXTORSION` o `ESTAFA` y la confianza supera el umbral, la app envía al servidor, sin confirmación del usuario: número remitente, clase, confianza, fecha e identificador de dispositivo. Nunca el texto.

El reporte sale del veredicto, no del modelo: el modelo nunca escribe en el servidor. Eso es lo que mantiene intactos F6, C5 y C6.

El umbral sigue siendo **0,90 y sigue abierto**: queda pendiente tu decisión de bajarlo a 0,70, que es una tarjeta aparte. Con el modelo en lugar de las reglas, la confianza ya no se calcula contando señales, así que el número de 0,90 heredado de las reglas hay que volver a elegirlo midiendo, no por analogía.

El identificador de dispositivo es un UUID aleatorio generado en la primera ejecución, almacenado localmente, borrable al desinstalar. No es ningún identificador del teléfono.

### F6 — Regla de veto (servidor)

1. Un dispositivo cuenta una sola vez por número.
2. Un número queda vetado cuando lo han reportado **3 dispositivos distintos**.
3. Tope de 50 reportes por dispositivo y día. Los que exceden el tope se descartan y se registran.
4. El veto expira **365 días** después del último reporte recibido.
5. Los códigos cortos y los remitentes alfanuméricos no se reportan ni se vetan: no son números a los que se pueda bloquear una llamada.
6. **Revisado el 2026-11-28:** un número que esté en la agenda del usuario **sí** se reporta y se puede vetar, porque la exclusión por agenda se quitó. En las **llamadas** la agenda sigue mandando sobre la lista de vetados (F8), y eso no es una decisión del diseño: el filtro de llamadas de Android solo recibe los números que no están en los contactos.

La regla es determinista: la misma secuencia de reportes produce siempre el mismo estado.

### F7 — Sincronización de la lista

La app descarga la lista de números vetados al iniciar y cada 6 horas. La guarda localmente. El bloqueo de llamadas funciona sin conexión usando esa copia.

### F8 — Bloqueo de llamadas

Al recibir una llamada de un número que está en la lista vetada local, la app la **silencia** y deja constancia en el registro de llamadas. No la rechaza.

Solo aplica a números fuera de la agenda del usuario (limitación de la plataforma).

### F9 — Panel de administrador

Pantalla de solo lectura dentro de la misma app, protegida por una clave local, que muestra:

- Reportes por clase y por día.
- Números vetados activos y vetos expirados.
- Distribución de confianza de los reportes.
- Correcciones recibidas por clase.

Sin texto de mensajes y sin identidades. No tiene ningún control para vetar o desvetar.

## 4. Criterios de aceptación

| # | Criterio | Umbral | Prueba |
| --- | --- | --- | --- |
| C1 | Calidad del clasificador | Recall ≥ 0,85 y precisión ≥ 0,90 en EXTORSION y ESTAFA | Script sobre el conjunto de prueba congelado |
| C2 | Falsos positivos | ≤ 2 % de mensajes OTRO clasificados como fraude | Mismo script |
| C3a | Latencia del camino local | p95 ≤ 300 ms para reensamblar, anonimizar y encolar | Prueba JVM, puerta de CI |
| C3b | Latencia del camino remoto | Tiempo límite de 5 s; al expirar la consulta vuelve a la cola y no se pierde | Prueba JVM con clasificador falso lento |
| C3c | Latencia real medida | Se registra el p95 extremo a extremo con 200 mensajes en el A31, sin umbral de aprobación | Medición documentada en `docs/verificacion/` |
| C4 | Cero interacción | Un SMS inyectado produce alerta y reporte sin ningún evento de UI | Prueba instrumentada que inyecta el SMS y verifica el estado final |
| C5 | Veto determinista | La misma secuencia de reportes produce el mismo estado | Pruebas unitarias del servidor |
| C6 | Umbral de veto | Ningún número se veta con menos de 3 dispositivos distintos; los reportes repetidos del mismo dispositivo no cuentan | Pruebas unitarias del servidor |
| C7 | Bloqueo de llamadas | Una llamada de un número vetado se silencia en el 100 % de los casos de prueba | Prueba instrumentada |
| C8 | Privacidad del reporte | El cuerpo de la petición de reporte no contiene el texto del SMS | Prueba que inspecciona la petición |
| C9 | Códigos cortos | Un SMS de un remitente de ≤ 6 dígitos o alfanumérico nunca genera consulta, alerta ni reporte | Prueba JVM con clasificador falso que cuenta llamadas |
| C10 | Falsos negativos reportables | Un mensaje clasificado como OTRO puede reportarse manualmente y llega al servidor | Prueba instrumentada |
| C11 | Privacidad de la consulta | El cuerpo de la consulta al proxy no contiene el número del remitente ni el identificador de dispositivo | Prueba que inspecciona el JSON construido |
| C12 | Anonimización | Un texto con teléfonos y números de cuenta sale con `[TELEFONO]` y `[CUENTA]` en su lugar | Prueba JVM del anonimizador |
| C13 | Sin conexión | Sin red, la consulta se encola, no se pierde y no se duplica al reintentar; al volver la red se resuelve y la alerta sale | Prueba instrumentada sin red |
| C14 | Deduplicación | Un mensaje con la misma huella que uno anterior nunca llega al clasificador por segunda vez | Prueba JVM con clasificador falso que cuenta llamadas |
| C15 | La clave no viaja en el APK | El APK que produce el CI no contiene el patrón de una clave de API | Paso de CI que falla si aparece |

**C9, C13 y C14 son las tres que te importan si alguien pregunta en clase si el filtro puede esconder mensajes:** ninguna de las tres mira el texto. C9 mira el formato del remitente, C14 compara huellas, y C13 solo retrasa.

### Criterios que NO son automatizables tal como estaban

Siguiendo tu regla de que un criterio que no se puede escribir como prueba automática está mal redactado, te señalo dos:

- **Supervivencia tras reiniciar el teléfono y 24 horas de inactividad.** No se puede automatizar en el tiempo disponible: requiere reiniciar hardware real y esperar. Propongo reemplazarlo por una **verificación manual documentada** (captura de pantalla con fecha, tras reinicio del A31), declarada como tal en el informe. No es un criterio de aceptación automático.
- **"El modelo entiende la intención".** No es verificable. Lo que se verifica es C1 y C2 sobre el conjunto de prueba. Si alguien pide "que entienda", la respuesta es la matriz de confusión.

### Dependencia que bloquea C1 y C2

El conjunto de prueba no existe todavía, y **esto no lo resuelve la API**: recall y precisión salen de comparar predicciones contra etiquetas, y eso no cambia según quién clasifique.

Lo que sí cambia con la API es **cuántos mensajes hacen falta**. Ya no hay léxico que ajustar, así que desaparece el conjunto de desarrollo y solo queda el de prueba congelado: de unos 150 mensajes se baja a unos 50 o 60. El motivo real para haber cambiado a una API no era el conjunto de datos, sino que el léxico solo reconoce el vocabulario que alguien escribió en él.

La medición se hace **tres veces sobre el mismo conjunto congelado**: solo reglas (F2b), solo modelo, y la diferencia entre ambas. Esa tabla es el resultado del proyecto. Si al medir los umbrales resultan inalcanzables, se ajustan los umbrales en este SPEC; no se maquilla el resultado.

Las etiquetas que devuelva el modelo pueden usarse para preparar el conjunto, pero **ninguna entra al conjunto de prueba sin tu revisión**: un conjunto etiquetado por el propio clasificador que se va a medir no mide nada.

## 5. Casos borde

| Caso | Comportamiento esperado |
| --- | --- |
| SMS vacío o solo emojis | `OTRO`, sin alerta |
| SMS muy largo (concatenado en varias partes) | Se clasifica el mensaje reensamblado, no cada parte |
| Dos SMS idénticos del mismo número | Una sola alerta; un solo reporte; una sola consulta al clasificador |
| Número en formato internacional (+51...) y nacional del mismo abonado | Se normalizan al mismo número antes de reportar y comparar |
| Número remitente alfanumérico (p. ej. "BCP") | No se consulta, no se alerta y no se reporta: no se puede bloquear ni vetar, y de ahí vienen los códigos de un solo uso |
| Sin conexión al enviar el reporte | Se encola y se reintenta; nunca se pierde ni se duplica |
| **Sin conexión al clasificar** | Se encola y se reintenta. **No hay alerta hasta que se resuelva la consulta:** este es el precio de clasificar fuera del teléfono, y está asumido. La primera versión clasificaba sin red |
| El servidor de reportes responde error | Se reintenta con espera creciente |
| El proxy o la API responden error, o se agota el tiempo límite | La consulta vuelve a la cola con espera creciente. La app no inventa un veredicto |
| El proxy devuelve una clase que no existe, o un JSON que no se puede leer | Se trata como error, no como `OTRO`: vuelve a la cola y se registra. Dar por normal un mensaje que no se pudo clasificar sería el peor fallo posible |
| Llamada de un número vetado que además está en la agenda | No se silencia: la agenda manda |
| Usuario revoca el permiso de SMS | La app avisa una vez y deja de clasificar; el bloqueo de llamadas sigue |
| Reloj del teléfono desfasado | Las fechas de veto las fija el servidor, no el cliente |

## 6. Restricciones

- Android 10 o superior. Dispositivo de verificación: Samsung Galaxy A31 con Android 11.
- Distribución por APK. No se publica en Google Play.
- Una sola persona desarrollando, 7 días.
- Área de prueba cerrada: solo números de compañeros que aceptaron participar. El consentimiento es verbal, confidencial y sin datos específicos ni firma (decisión del 2026-11-24): no se recoge ni se guarda ningún formulario.
- **Antes de instalar la app, hay que advertirle de palabra a cada participante que el texto de los mensajes que reciba, de cualquier número y sin que él haga nada, sale de su teléfono hacia un servidor propio y hacia la API de un tercero.** Esta advertencia sustituye a la de la primera versión, que solo cubría las correcciones, y es mucho más amplia. No es opcional: describe lo que la app hace con sus mensajes. Hay que decir también lo que no sale: los mensajes de remitentes cortos, como los códigos del banco.
- Todo código que toque números, identificadores de dispositivo, reportes, el proxy, la clave de la API o el anonimizador se marca para tu revisión humana explícita.

## 7. Fuera de alcance

- iOS.
- WhatsApp, Telegram y cualquier otra app de mensajería.
- Publicación en Google Play.
- Ser la app de SMS predeterminada, y por tanto impedir que el SMS llegue al buzón.
- Moderación humana de reportes o edición manual de la lista vetada.
- Modelo entrenado propio (queda como mejora opcional del día 6).
- **Modelo corriendo dentro del teléfono.** Verificado el 2026-11-28: el Samsung Galaxy A31 no está en ninguna de las listas de dispositivos soportados por las APIs de ML Kit GenAI / Gemini Nano (<https://developers.google.com/ml-kit/genai>), que son todos equipos de gama alta de 2024 en adelante. Entrenar un modelo propio pequeño exigiría el conjunto de datos que todavía no existe.
- Clasificar sin conexión. Se puede alertar tarde, no se puede alertar sin red.
- Usuarios fuera del área de prueba.
- Identificar personas detrás de los números o generar denuncias.

## 8. Preguntas abiertas

Necesito estas respuestas antes de cerrar el SPEC:

1. **¿Cuántos compañeros participarán?** Con N = 3 necesitas al menos tres dispositivos además del tuyo para que la regla se dispare en la demo. Si son menos, hay que bajar N y decirlo en el informe. **Sigue sin responder desde el 2026-11-24.**
2. **¿La fecha de la primera entrega?** Define si el entregable es E0, E1 o E2 del PLAN §4b. **Sigue sin responder desde el 2026-11-24.**
3. **El umbral de reporte, 0,90 o 0,70.** Con el modelo en lugar de las reglas hay que volver a elegirlo midiendo.
4. **¿Hay tecnologías obligatorias del curso** (lenguaje del backend, base de datos, framework)?
5. **¿El proxy puede ser una Edge Function de Supabase?** Agrega TypeScript sobre Deno al proyecto, unas 60 líneas. Es el único lenguaje nuevo que introduce esta revisión.
6. **¿Aceptas la verificación manual documentada** para la supervivencia en segundo plano, en lugar de una prueba automática?

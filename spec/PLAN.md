# PLAN.md — App de detección de extorsión y estafa por SMS

**Estado:** aprobado el 2026-11-24. **Revisado el 2026-11-28** para clasificar con una API de IA, con tu verificación de ese día.
**Fecha:** 2026-11-24, revisado el 2026-11-28
**Contrato que implementa:** [SPEC.md](/mnt/project-files/spec/SPEC.md)
**Revisión de arquitectura que aplica:** [ARQUITECTURA-API-IA.md](/mnt/project-files/spec/ARQUITECTURA-API-IA.md), diagrama en https://claude.ai/artifact/QamqK99NG7Ze9j31GwsGmA
**Plazo:** 7 días, más 1 a 1,5 días que cuesta la revisión y que paga el panel de administrador (T17).

---

## 0. Supuestos con los que avanzo

Las cinco preguntas abiertas del SPEC siguen sin respuesta. No bloqueo el plan por eso: tomo el supuesto más razonable, lo dejo escrito, y al final te pido confirmar solo los dos que cambian el diseño.

| # | Supuesto | Qué pasa si es falso |
| --- | --- | --- |
| A1 | Para la demo bastan 3 identificadores de dispositivo distintos, y un emulador cuenta como dispositivo distinto (el identificador es un UUID aleatorio, no un dato del teléfono). Demo = A31 + 2 emuladores. | Si exiges 3 teléfonos físicos y no los consigues, hay que bajar N a 2 y declararlo en el informe. |
| A2 | Supabase confirmado como servidor, pero el esquema se escribe como migraciones SQL de Postgres estándar, sin SDK de Supabase. Si Supabase pausa el proyecto, las mismas migraciones corren en Postgres local o en Neon sin cambiar una línea del cliente salvo la URL. | Nada: el supuesto está diseñado para fallar sin costo. |
| A3 | ~~No hay tecnologías obligatorias del curso.~~ **Kotlin confirmado por ti el 2026-11-24.** Sigue como supuesto la base de datos: Postgres. | Si el curso exige otra base de datos (MySQL, SQL Server), cambia el módulo `server` y sus pruebas, no el resto. |
| A4 | El panel de administrador es tu valor agregado, no requisito del curso. Por eso es lo primero que se recorta. | Si es requisito, sube a prioridad del día 5 y se recorta antes el servidor en la nube. |
| A5 | Aceptas verificación manual documentada para la supervivencia en segundo plano. | Si exiges prueba automática, no cabe en 7 días; habría que sacar ese criterio del SPEC. |

## 1. Dónde vive el código

**Repositorio: `Jose012002/AntiExtortion`.** Acceso de escritura **confirmado** el 2026-11-24: la cuenta conectada es `Jose012002` y tiene permiso de administrador sobre el repositorio. El repositorio está vacío, sin ningún commit: la rama `main` la crea el primer push, que será el de T0.

`yadiracantorin/Proyecto-Adaptativo` queda intacto. Lo agregué a la lista del proyecto antes de que me lo dijeras; puedes quitarlo en [Project settings](#project-settings/resources).

**Visibilidad: privado**, confirmado el 2026-11-24. Eso resuelve el problema del conjunto de prueba: entra en git **ya anonimizado** (sin nombres, sin números de cuenta, sin números de teléfono) y la medición de C1 y C2 queda versionada junto al código que la produce, es decir, reproducible por quien corrija el proyecto. La anonimización sigue siendo obligatoria aunque el repositorio sea privado: el consentimiento de tus compañeros cubre el uso de los mensajes, no la publicación de sus datos.

Lo que **nunca** entra en el repositorio: la clave de servicio de Supabase y los números de teléfono de tus compañeros.

## 2. Arquitectura

```
repositorio/
├── core-rules/        módulo Kotlin JVM puro (sin Android, sin red)
│   ├── normalizador de texto y de números
│   ├── anonimizador         [NUEVO] tapa teléfonos y cuentas del texto
│   ├── ClasificadorRemoto   [NUEVO] la INTERFAZ, no la implementación
│   ├── léxico (recurso JSON) y detector de 7 señales   ← ahora línea base
│   ├── reglas de decisión y confianza                  ← ahora línea base
│   └── evaluador: CSV → matriz de confusión, precisión, recall
├── app/               módulo Android
│   ├── SmsReceiver          recibe y reensambla
│   ├── ClienteDeProxy       [NUEVO] OkHttp: implementa ClasificadorRemoto
│   ├── Notificador          alerta y acciones de corrección
│   ├── CallFilterService    CallScreeningService, silencia
│   ├── almacenamiento       Room: vetados, cola de reportes, cola de consultas, vistos
│   ├── red                  OkHttp: clasificar, reportar, sincronizar
│   └── ui                   permisos, reporte manual, panel admin
├── proxy/             [NUEVO] ~60 líneas, guarda la clave de la API
├── server/            solo SQL
│   ├── migrations/          tablas, vista de veto, funciones RPC
│   └── tests/               pruebas de la regla de veto
└── scripts/ci.sh      el único comando de CI
```

La decisión estructural que importa, y que la revisión del 2026-11-28 **refuerza en vez de romper**: `core-rules` no depende de Android **ni de la red**. El clasificador remoto entra como una interfaz de una sola función declarada ahí; la implementación con OkHttp vive en `app`, y las pruebas usan una implementación falsa. Por eso toda la lógica de la revisión (anonimizar, encolar, omitir remitentes cortos, omitir repetidos, tratar el error) se prueba en la JVM en segundos, sin teléfono y **sin gastar un centavo de API**.

Y la razón original, que sigue valiendo: **el clasificador no depende de Android.** Eso permite que las ~40 pruebas del motor de reglas corran en la JVM en segundos, dentro de CI, sin emulador, y que el evaluador de C1/C2 sea un comando de Gradle y no un ritual manual. Es lo que hace que el día 6, cuando haya que ajustar el léxico contra datos reales, el ciclo de ajuste dure 10 segundos y no 3 minutos.

### Stack

| Pieza | Elección | Estado |
| --- | --- | --- |
| Lenguaje | Kotlin, Gradle con Kotlin DSL | Estándar de Android Studio |
| UI | Vistas de Android (no Compose) | Corregido el 2026-11-24 al implementar la pantalla del detector: ver ADR-9. Esta fila decía Compose y estaba desactualizada. |
| Base local | Room | Estándar |
| Trabajo diferido | WorkManager (cola de reportes, sincronización) | Estándar |
| Red | OkHttp + kotlinx.serialization | Tres peticiones; Retrofit y el SDK de Supabase son dependencias que el SPEC no pide |
| Servidor | Postgres gestionado (Supabase), acceso vía PostgREST | Capa gratuita se pausa tras una semana sin uso: hay que entrar al panel antes de la sustentación |
| Teléfonos | Normalizador propio para Perú (+51 y 9 dígitos) | Más simple que libphonenumber y suficiente para el área de prueba |
| Clasificador | `claude-haiku-5-5` de la API de Anthropic, tras un proxy propio | Añadido el 2026-11-28. Precio verificado ese día: 0,10 USD por millón de tokens de entrada y 0,50 de salida. El costo por mensaje (~0,00012 USD) es estimación propia sin medir |
| Proxy | Edge Function (TypeScript sobre Deno) o cualquier host que sirva HTTP | **Pendiente de tu confirmación.** Es el único lenguaje nuevo que introduce la revisión. No escribo su código hasta tener una instancia donde comprobar los nombres de su API: el PLAN prohíbe inventar rutas |

**Verificado hoy en documentación oficial de Android** (<https://developer.android.com/develop/connectivity/telecom/dialer-app/screen-calls>, actualizada 2026-11-19):

- El servicio se declara con `android:permission="android.permission.BIND_SCREENING_SERVICE"` y un `intent-filter` con la acción `android.telecom.CallScreeningService`.
- `CallResponse.Builder` tiene `setSilenceCall(...)`, que la documentación describe como silenciar el timbre de la llamada entrante. Es lo que el SPEC pide en F8.
- `onScreenCall` se invoca **solo cuando el número no está en los contactos del usuario**. Es la limitación que el SPEC ya recoge, confirmada en la fuente.
- La documentación **no** menciona límite de tiempo para responder.

**No verificado todavía, y es el riesgo número uno:** cómo obtiene la app el rol de filtrado de llamadas. La referencia de `RoleManager` no se pudo leer completa; `createRequestRoleIntent`, `ROLE_CALL_SCREENING` e `isRoleHeld` los tengo de memoria, no de fuente, y One UI de Samsung puede además interponer su propia pantalla. Por eso el día 1 empieza con un spike, antes de cualquier otra cosa.

## 3. Andamiaje: CI en un comando

`./scripts/ci.sh` corre, en este orden, y falla al primer problema:

1. `./gradlew detekt` — análisis estático de Kotlin. "Sin hallazgos críticos" se define como: cero hallazgos de severidad `error`.
2. `./gradlew lint` — Android Lint. Falla con cualquier hallazgo `Fatal` o `Error`.
3. Comprobación de tipos: el propio compilador de Kotlin, con `allWarningsAsErrors`. No agrego herramienta aparte; en Kotlin sería redundante.
4. `./gradlew test` — pruebas JVM: todo `core-rules` y la lógica de `app` que no toca el framework.
5. `server/tests/run.sh` — levanta Postgres en Docker, aplica las migraciones y corre las pruebas de la regla de veto como SQL que lanza excepción si el estado no es el esperado. Sin dependencias extra.

El mismo script lo ejecuta GitHub Actions en cada push. El workflow no duplica lógica: llama al script.

**Análisis de dependencias:** activo el bloqueo de dependencias de Gradle para generar `gradle.lockfile` y lo paso por OSV-Scanner en Actions. Si el soporte de OSV-Scanner para ese formato no funciona como espero (no lo he verificado), el respaldo es activar las alertas de Dependabot en el repositorio, que son gratis y no cuestan trabajo. En ningún caso agrego OWASP Dependency-Check: descarga la base del NVD y tarda más que todo el resto del CI junto.

**Lo que NO corre en CI:** las pruebas instrumentadas. Un emulador en Actions tarda entre 5 y 10 minutos y falla de forma intermitente; en una semana eso te cuesta más de lo que te da. Las pruebas instrumentadas corren en tu máquina contra el A31 o un emulador, con un comando (`./gradlew connectedCheck`), y la salida de la corrida final se guarda en `docs/verificacion/`. En consecuencia, "CI verde" significa: pasos 1 a 5. Los criterios C3, C4, C7 y C10 se verifican localmente, con el comando y su salida registrados. Lo digo explícito para que nadie confunda después una cosa con la otra.

## 4. Tareas

Una tarea por PR. Cada una: prueba primero, confirmada fallando, luego implementación, CI verde.

### Día 1 — spike y andamiaje

**S1. Spike de plataforma (2 h, timebox duro).** Proyecto desechable que solo pide el rol de filtrado de llamadas, lo obtiene y silencia una llamada de un número fijo en el A31. También: un `BroadcastReceiver` de SMS que escribe en el log, para ver si One UI lo mata en segundo plano. *Hecho cuando:* una llamada real desde otro teléfono se silencia en el A31, y hay captura. *Si falla:* F8 y C7 están en riesgo y el plan cambia ese mismo día; no se sigue adelante fingiendo que funciona.

**T0. Andamiaje.** Esqueleto de los tres módulos, `scripts/ci.sh`, workflow de Actions, detekt, lint, una prueba trivial que pasa y una que falla a propósito para comprobar que CI realmente falla. *Hecho cuando:* `./scripts/ci.sh` pasa en limpio y un PR con una prueba roja aparece en rojo en GitHub.

**T1. Arranque de la recolección del conjunto de prueba.** No es código, y va el día 1 porque depende de otras personas: la guía de etiquetado, y pedir los mensajes a tus compañeros. *Hecho cuando:* se lo has pedido a al menos 3 compañeros. Si esto empieza el día 5, no hay conjunto de prueba y C1 y C2 no se pueden medir.

El consentimiento, por decisión tuya del 2026-11-24, es **verbal y sin datos específicos**: no hay formulario ni firma, y no se guarda ningún archivo de consentimientos. Lo que sí hay que decirles de palabra, porque describe lo que la app hace: que al pulsar una corrección el texto de ese mensaje sale del teléfono hacia el servidor. La firma era la evidencia; la advertencia es la sustancia, y es la que no se puede omitir.

### Día 2 — el clasificador, entero en la JVM

**T2. Normalización.** Texto: minúsculas, sin tildes, sin caracteres repetidos. Números: `+51987654321` y `987654321` del mismo abonado se normalizan igual; remitente alfanumérico y código corto (≤6) se marcan como no reportables. *Pruebas:* casos del SPEC §5. *Cubre:* C9, caso borde de formato internacional.

**T3. Léxico y detector de señales.** `lexicon.json` como recurso con los términos de las 7 señales, cargador, y detector que devuelve qué señales se encendieron. *Pruebas:* una por señal, con texto que la enciende y texto parecido que no. *Cubre:* F2.

**T4. Reglas de decisión y confianza.** La tabla de decisión del SPEC §F2 tal cual, más la fórmula de confianza. *Pruebas:* la tabla completa, incluidos mensaje vacío, solo emojis, y los casos que deben caer en `OTRO`. *Cubre:* F2, casos borde.

**T4b. Eventos de dominio y despachador (media jornada).** Jerarquía sellada de eventos (`SmsRecibido`, `MensajeClasificado`, `AlertaEmitida`, `ReporteEncolado`, `ReporteEntregado`, `NumeroVetado`, `ListaSincronizada`, `LlamadaFiltrada`, `CorreccionEnviada`) y el despachador que los entrega. *Pruebas:* cada manejador por separado, con un evento de entrada y el estado esperado de salida. *Cubre:* ADR-10.

**T5. Evaluador.** `./gradlew evaluate -Pdataset=<ruta>` lee un CSV etiquetado y emite matriz de confusión, precisión y recall por clase, y falla si no se alcanzan los umbrales. *Pruebas:* un CSV mínimo con métricas calculadas a mano. *Cubre:* el mecanismo de C1 y C2.

### Día 3 — el teléfono

**T5b. Pantalla del detector (E0, hecha el 2026-11-24).** Se pega el texto de un SMS y la pantalla muestra la clase, la confianza y las señales encendidas en lenguaje llano. No existía en la primera versión del plan; se adelantó porque es lo único que se puede mostrar funcionando sin permisos de SMS, sin servidor y sin conjunto de datos, y el detector es lo que vas a mostrar en clase. El texto de las explicaciones vive en `core-rules`, no en la pantalla, para poder probarlo. *Pruebas:* JVM, recorriendo las siete señales, de modo que agregar una octava sin su explicación rompe la compilación. *Cubre:* parte de F3. *Nota:* el PR es el #8 y su rama se llama `t6-pantalla-detector` por un error de numeración mío; T6 es la recepción de SMS.

**T6. Recepción de SMS.** Receptor, reensamblado de mensajes multiparte (se clasifica el mensaje completo, no cada parte), exclusión de agenda y códigos cortos, deduplicación de mensajes idénticos del mismo número. *Pruebas:* instrumentada que invoca el receptor con un intent construido. *Cubre:* F1, C9, casos borde. **Modificada el 2026-11-28: la exclusión por agenda sale. Ver "Cambios en tareas ya hechas" al final de la revisión.**

**T7. Alerta.** Notificación con el título `Posible extorsionador` / `Posible estafador` y las señales en lenguaje llano. *Pruebas:* instrumentada que verifica la notificación publicada y su contenido. *Cubre:* F3.

**T8. Almacenamiento local.** Room: números vetados, cola de reportes pendientes, mensajes ya vistos, UUID de dispositivo. *Pruebas:* instrumentadas de la base. *Marcado para tu revisión humana:* guarda números y el identificador de dispositivo.

### Día 4 — el servidor

**T9. Esquema y regla de veto.** Migraciones SQL: tabla `reports`, tabla `corrections`, vista `banned_numbers` que deriva el veto de los reportes, y funciones RPC para reportar, corregir y leer la lista. *Pruebas:* SQL que comprueba que 2 dispositivos no vetan, que 3 sí, que 5 reportes del mismo dispositivo cuentan como 1, que el tope diario descarta y registra el exceso, y que a los 366 días el veto desaparece. *Cubre:* C5, C6, F6. *Marcado para tu revisión humana:* permisos, política de acceso y datos personales.

**T10. Reporte automático con cola.** Envío cuando la clase es fraude y la confianza supera 0,90; cola persistente con WorkManager y espera creciente; idempotencia por UUID de reporte generado en el cliente. *Pruebas:* instrumentada sin red que comprueba que el reporte se encola y no se duplica al reintentar, más una prueba que inspecciona el cuerpo de la petición y falla si contiene el texto del SMS. *Cubre:* F5, C8, casos borde de sin conexión y error del servidor.

**T11. Sincronización de la lista.** Descarga al iniciar y cada 6 horas, persistida localmente. *Pruebas:* instrumentada con servidor simulado; y que el bloqueo funciona sin red usando la copia local. *Cubre:* F7.

### Día 5 — bloqueo y aprendizaje

**T12. Bloqueo de llamadas.** `CallScreeningService` que silencia si el número está en la lista local y no está en la agenda. *Pruebas:* instrumentada del servicio, más 10 llamadas reales de prueba registradas. *Cubre:* F8, C7. *Depende de:* S1. **Hecho el 2026-11-24**, menos las 10 llamadas reales, que solo se pueden hacer en el teléfono: el servicio, el rol del sistema y el panel están en el PR #21. Para poder probarlo sin servidor, el APK de depuración (y solo ese) trae un campo que mete un número en la lista local a mano.

**T13. Corrección y reporte manual.** Las cuatro correcciones desde la notificación, y la pantalla para reportar **cualquier** mensaje, también uno no alertado. El texto sale del teléfono solo en este camino. *Pruebas:* instrumentada que confirma que un mensaje clasificado `OTRO` llega al servidor al reportarlo a mano, y que sin pulsar nada no sale ningún texto. *Cubre:* F4, C10.

**T14. Pantalla de permisos y estado.** Solicitud de permisos, estado de cada uno, y el aviso único cuando se revoca el permiso de SMS (el bloqueo de llamadas sigue). *Cubre:* F1, caso borde de revocación. *Marcado para tu revisión humana:* permisos.

### Revisión del 2026-11-28 — clasificar con la API (1 a 1,5 días)

Estas tareas son nuevas y no tocan `main` todavía. **La numeración empieza en T21 a propósito:** T15 a T20 ya estaban ocupadas por los días 6 y 7, y en el documento de la revisión las había numerado T15 a T20 por error mío. Son estas.

**T21. La interfaz del clasificador remoto y el triaje, en la JVM.** `interface ClasificadorRemoto { fun clasificar(texto: String): Veredicto }` en `core-rules`, sin implementación; el flujo que decide qué se envía (omitir remitente corto o alfanumérico, omitir huella repetida) y qué se hace con cada respuesta, incluido el error y el JSON ilegible. *Pruebas:* JVM con un falso que cuenta llamadas y otro que lanza error. *Cubre:* C9, C13, C14, y el caso borde de clase inexistente. *No necesita:* teléfono, red ni crédito de API.

**T22. Anonimizador.** Sustituye teléfonos y números de cuenta del cuerpo del mensaje por `[TELEFONO]` y `[CUENTA]`. *Pruebas:* JVM, con los formatos peruanos que ya maneja el normalizador. *Cubre:* C12. *Marcado para tu revisión humana explícita:* datos personales.

**T23. El proxy `/clasificar`.** Recibe `{ "texto": ... }` y nada más; la clave de la API en variable de entorno; tope por dispositivo y día; no registra el texto. *Pruebas:* las del propio proxy, más una de contrato contra el cliente. *Marcado para tu revisión humana explícita:* credencial. **Bloqueado** hasta que confirmes el host: no escribo este código dando por buenos nombres de API que no he leído.

**T24. Cliente del proxy y cola de consultas.** OkHttp implementando `ClasificadorRemoto`, con tiempo límite de 5 s; cola durable en Room con WorkManager y espera creciente; idempotencia por huella. *Pruebas:* instrumentada sin red que comprueba que la consulta se encola, no se duplica y se resuelve al volver la red. *Cubre:* C3b, C11, C13.

**T25. El CI busca la clave en el APK.** Paso de `scripts/ci.sh` que falla si el APK que produce el CI contiene el patrón de una clave de API. *Cubre:* C15. Es la tarea que impide que un descuido futuro meta la clave en el binario, y por eso va en el CI y no en una lista de buenas intenciones.

**T26. Medición comparada.** El evaluador corre dos veces sobre el mismo conjunto congelado, con las reglas (F2b) y con el modelo, y emite una tabla con las dos columnas y la diferencia. *Cubre:* el resultado del proyecto. *Depende de:* T15.

**Cambios en tareas ya hechas**, que entran como PR aparte y no como parte de las de arriba:

- **T6** pierde la exclusión por agenda y conserva la de remitentes cortos y la deduplicación. Las pruebas de la parte que se quita se borran con ella; las otras dos se refuerzan con las de T21.
- **T7** deja de mostrar las señales del léxico y muestra el motivo que devuelve el modelo, tal como viene.
- **T10** cambia su disparador: reporta sobre el veredicto del modelo, no sobre la clasificación local. La prueba que inspecciona el cuerpo y falla si contiene el texto se queda tal cual.

### Día 6 — medir

**T15. Cierre del conjunto de prueba y medición.** **Revisado el 2026-11-28:** ya no hace falta un conjunto de desarrollo, porque no hay léxico que ajustar, así que de ~150 mensajes se baja a **~50 o 60**, todos para el conjunto de prueba congelado, que se mide una sola vez al final. El modelo puede ayudar a preparar las etiquetas, pero ninguna entra sin tu revisión: un conjunto etiquetado por el clasificador que se va a medir no mide nada. *Hecho cuando:* hay matriz de confusión y los números de C1 y C2, sean los que sean.

**T16. Latencia.** Medición de p95 con 200 mensajes en el A31, ahora extremo a extremo y por tanto dependiente de la red móvil. *Cubre:* C3c. La puerta automática de CI es C3a, sobre el camino local, que es lo único que no depende de la red.

**T17. Panel de administrador.** Pantalla de solo lectura con clave local: reportes por clase y día, vetados activos y expirados, distribución de confianza, correcciones por clase. **Primera tarea que se recorta si los días 1 a 5 se desbordan.** *Cubre:* F9.

### Día 7 — verificar y entregar

**T18. Verificación manual documentada.** Reinicio del A31 y 24 h de inactividad (empieza el día 6 por la noche), con capturas fechadas. *Cubre:* el criterio no automatizable del SPEC §4.

**T19. Demo de extremo a extremo.** Un SMS de extorsión a 3 dispositivos → alerta en los tres sin tocar nada → veto → llamada silenciada en los tres. Grabada. *Cubre:* el criterio de éxito del proyecto.

**T20. Revisión contra SPEC.md en contexto limpio e informe de entrega.** Criterio por criterio: pasa, no pasa, o no medido, con el comando y la salida.

## 4b. El primer entregable funcional

Pediste un entregable funcional en la primera entrega. **Falta la fecha**, y de ella depende cuál de estos tres es:

### E1 — Rebanada vertical, final del día 3

Un APK instalable en el A31 que, **sin servidor y sin bloqueo de llamadas**, hace la cadena completa de principio a fin:

> Llega un SMS real desde otro teléfono → la app lo clasifica sola, sin que nadie la abra → aparece la notificación "Posible extorsionador" con las señales que se encendieron, en lenguaje llano.

Son las tareas T2, T3, T4b, T6 y T7, que ya están en los días 2 y 3. **No hay que reordenar nada**: el plan, tal como está, produce este entregable al final del día 3.

Qué demuestra: que el clasificador funciona sobre mensajes reales y que la app opera sin interacción, que es el corazón del proyecto. Qué no incluye: servidor, veto, bloqueo de llamadas, correcciones y panel.

**Esta es la recomendación.** Es el entregable con más valor demostrado por día invertido, y es un APK que se instala y se enseña.

### E0 — Solo el clasificador, final del día 2

Si la primera entrega cae antes del día 3, lo único honesto es un APK con una pantalla donde se pega o se elige un mensaje y la app muestra su clasificación y las señales. **No es funcionamiento sin interacción**, y hay que decirlo así en la entrega en vez de presentarlo como la app terminada. Demuestra el motor de reglas, nada más.

### E2 — Con bloqueo de llamadas, final del día 5

Si la primera entrega cae el día 5 o después, entra lo que más impresiona y a la vez es lo más sólido técnicamente: el número vetado y la llamada que se silencia. Requiere además T9, T10, T11 y T12.

### Lo que necesito

Dime la fecha de la primera entrega y qué pide el curso en ella (¿código funcionando, documento, sustentación?). Mientras no lo sepa, trabajo hacia **E1**, porque es el que sale del plan sin tocarlo.

## 5. ADRs

**ADR-1. `core-rules` es un módulo Kotlin JVM puro, sin Android.** Porque el motor de reglas es lo único del proyecto que hay que iterar decenas de veces (ajustar léxico y umbrales contra datos reales), y cada iteración contra un emulador cuesta minutos en vez de segundos. Además hace que el evaluador de C1/C2 sea un comando de CI y no un procedimiento manual. Costo: un módulo más en Gradle.

**ADR-2. La tabla de reportes es un log append-only y el veto es una proyección sobre ese log.** Nada actualiza ni borra un reporte: solo se agregan. La lista de vetados es una vista que cuenta dispositivos distintos por número y aplica la caducidad, calculada cada vez que se consulta. Un estado mutable con un contador exige mantener invariantes a mano y es donde aparecerían los errores de doble conteo; una proyección no puede desincronizarse de los hechos que la producen. C5 ("misma secuencia, mismo estado") pasa a ser cierto por construcción, no por cuidado. Costo: la consulta recalcula, irrelevante con cientos de filas.

**ADR-10. Eventos de dominio explícitos, con despachador propio y sin broker.** Decidido por ti el 2026-11-24, opción B de [ARQUITECTURA.md](/mnt/project-files/spec/ARQUITECTURA.md). La cadena que va del SMS entrante a la llamada silenciada se modela como una jerarquía sellada de eventos en `core-rules`, y un despachador de unas 40 líneas los entrega a sus manejadores. Esto no agrega ceremonia: le pone nombre a lo que el SPEC ya obliga a construir, y permite probar cada manejador con un evento de entrada y un estado esperado de salida, sin levantar la app. **Sin broker**: ni Kafka, ni RabbitMQ, ni MQTT. Para 4 dispositivos un broker cuesta dos días y no compra nada.

**ADR-3. Postgres con migraciones SQL portables, sin SDK de Supabase.** La capa gratuita de Supabase pausa el proyecto tras una semana sin uso, y eso cae justo en el riesgo de la sustentación. Escribir solo SQL estándar y hablar por HTTP deja que el mismo servidor corra en Supabase, en Neon o en Postgres local en tu laptop cambiando una URL. Costo: no se usan funciones propias de Supabase, ninguna de las cuales el SPEC pide.

**ADR-4. Las pruebas instrumentadas no corren en CI.** Un emulador en GitHub Actions tarda 5 a 10 minutos y es intermitente; con 7 días, un CI que falla al azar hace que se deje de mirar el CI. Corren localmente contra el A31, que además es el dispositivo que hay que demostrar. Costo: C3, C4, C7 y C10 no tienen puerta automática en cada push, y por eso el informe registra el comando y la salida de la corrida final.

**ADR-11. El clasificador es un modelo fuera del teléfono, y las reglas quedan como línea base.** Decidido por ti el 2026-11-28. El motor de reglas solo reconoce el vocabulario que alguien escribió en su léxico, y la prueba de ello es que un SMS de extorsión real llegado al A31 el 2026-11-25 se clasificó como `OTRO`. Un modelo de lenguaje no tiene ese techo. El precio, asumido y no escondido: el texto de los mensajes sale del teléfono, y sin red no hay clasificación, solo alerta tardía. Las reglas no se borran: se quedan en `core-rules` para medir en el informe cuánto mejora el modelo sobre ellas en el mismo conjunto congelado. **El motivo del cambio no fue el conjunto de datos**: ese sigue haciendo falta para medir.

**ADR-12. La clave de la API nunca está en el APK; va en un proxy propio.** Cualquiera que tenga el APK puede extraer lo que haya dentro, así que una clave de API embebida es crédito ajeno gastándose. El proxy la guarda como variable de entorno, aplica un tope por dispositivo y día, y recibe solo `{ "texto": ... }`. Costo: una unidad de despliegue más, y un lenguaje más si el host es una Edge Function. Esto no resuelve que alguien con el APK pueda llamar al proxy con la clave anónima; para eso está el tope, igual que en ADR-8. **Marcado para tu revisión humana explícita.**

**ADR-13. Se anonimiza el texto y no se envía el remitente.** Lo que sale lleva tapados los teléfonos y las cuentas que aparezcan en el cuerpo, y no lleva el número de quien escribió ni el identificador de dispositivo. Así el proxy no puede ligar un mensaje con una persona ni queriendo. Lo que no se puede ocultar, porque es lo que hay que clasificar, son las amenazas, los montos y los plazos; eso está dicho en el SPEC sin adornos y es lo que hay que advertirle de palabra a cada participante. **Marcado para tu revisión humana explícita.**

**ADR-14. Las dos guardas que quedan miran datos, no texto.** El filtro de entrada se quitó por decisión tuya del 2026-11-28, porque la exclusión por agenda daba por supuesto que un contacto no extorsiona. Quedan dos comprobaciones, y ninguna clasifica: el **formato del remitente** (≤ 6 dígitos o alfanumérico no se envía, porque de ahí vienen los códigos de un solo uso del banco y además un código corto no se puede vetear) y la **huella SHA-256 del número más el texto** (una repetición exacta no se envía dos veces). La segunda no puede producir un falso negativo: cualquier cambio de número o de texto cambia la huella, y un repetido ya fue clasificado. Las dos tienen prueba automática, C9 y C14.

**ADR-5. El léxico vive en un recurso JSON, no en el código.** Lo pedía el SPEC (ajustable sin recompilar) y permitía que el ajuste del día 6 fuera editar un archivo. **Pierde su motivo con ADR-11**, porque ya no hay léxico que ajustar; el archivo se queda donde está porque moverlo al código no compra nada y rompería pruebas que funcionan. JSON y no YAML para no agregar dependencia.

**ADR-6. Normalizador telefónico propio para Perú, no libphonenumber.** El área de prueba es un salón de clase en Perú: el problema real es reducir `+51 987 654 321`, `0051987654321` y `987654321` a la misma clave, y detectar remitentes alfanuméricos y códigos cortos. Eso son unas 30 líneas con pruebas. libphonenumber resuelve 200 países que no existen en este proyecto. Costo: si el alcance se abre a otro país, hay que cambiarlo; está aislado en una clase.

**ADR-7. El conjunto de prueba se anonimiza siempre y, al ser el repositorio privado, entra en git.** Son mensajes reales de personas identificables, así que quitar nombres, números de cuenta y teléfonos es obligatorio aunque nadie de fuera pueda ver el repositorio: el consentimiento cubre usar los mensajes, no publicar los datos de quien los recibió. Versionarlo es lo que hace reproducible la medición de C1 y C2 para quien corrija el proyecto. Lo que **nunca** entra en git, ni en privado: la clave de servicio de Supabase.

**ADR-8. La clave anónima del servidor va incrustada en el APK.** Cualquiera que tenga el APK puede, en principio, enviar reportes y leer la lista de vetados. Las mitigaciones que sí implemento: la clave no da acceso directo a las tablas, solo a funciones que validan; y el tope de 50 reportes por dispositivo y día. Lo que esto no resuelve: alguien decidido puede inflar reportes con UUIDs nuevos. En un área cerrada de compañeros que saben lo que la app hace es aceptable, y queda declarado como limitación. **Marcado para tu revisión humana explícita.**

**ADR-9. UI con vistas de Android, no Compose.** (Revisado el 2026-11-24, al implementar la pantalla del detector.) La decisión original era Compose, por ser lo que genera la plantilla de Android Studio. La cambié por una razón práctica, no estética: **este contenedor no tiene el SDK de Android**, así que el módulo `app` solo lo compila GitHub Actions, nunca yo antes de subir el código. Compose añade un plugin del compilador y un BOM de versiones que, si quedan mal cableados, fallan en un sitio donde cada intento cuesta una corrida de CI completa. Las vistas de Android no añaden ninguna dependencia nueva y no tienen nada que cablear.

Las pantallas del SPEC son un cuadro de texto, una lista y una pantalla de permisos, así que lo que se pierde es comodidad al escribirlas, no capacidad. Si consigues el SDK en tu máquina y prefieres Compose, el cambio sigue afectando solo a `app` y a nada más del plan.

## 6. Correcciones que le propongo al SPEC

Tu regla es que un criterio que no se puede escribir como prueba automática está mal redactado. Encontré cuatro, y uno es un error de método que invalidaría la medición.

1. **C4 no es automatizable tal como está.** "Prueba instrumentada que inyecta el SMS": una app de prueba **no puede** emitir el broadcast de SMS entrante, porque es un broadcast protegido que exige permiso de sistema. Propongo C4 en tres capas: prueba instrumentada que invoca el punto de entrada del receptor con un intent construido (automática, en cada corrida local), `adb emu sms send` en emulador para el extremo a extremo, y un SMS real desde otro teléfono al A31 como verificación manual registrada. No lo he comprobado ejecutándolo; es lo que sé del modelo de permisos de Android y lo confirmo en T6.

2. **C1 y C2 no dicen contra qué se ajusta el léxico, y eso arruina la medición.** Si el día 6 ajusto el léxico mirando el mismo conjunto con el que después mido, los números del informe no valen nada. Propongo agregar al SPEC: conjunto de desarrollo para ajustar, conjunto de prueba congelado que se mide **una sola vez** al final, sin plantillas compartidas. Es la corrección más importante de esta lista.

3. **C3 ("p95 ≤ 300 ms en el A31") no puede ser puerta de CI.** Propongo partirlo: una puerta automática en la JVM (p95 ≤ 50 ms sobre 1000 mensajes, que sí corre en cada push y detecta una regresión grosera) más la medición registrada en el A31 con 200 mensajes para el criterio del SPEC.

4. **C7 dice "100 % de los casos de prueba" sin decir cuántos.** Propongo fijarlo: 10 llamadas desde un número vetado, que deben silenciarse las 10, más 3 desde un número vetado que además está en la agenda, que no deben silenciarse ninguna.

Y una precisión sobre F7: "cada 6 horas" es correcto como intervalo, pero el sistema puede retrasar el trabajo cuando el teléfono está en reposo profundo. El SPEC debería decir "al menos cada 6 horas, con el retraso que imponga el ahorro de energía", porque si no, una sincronización que llegó a las 7 horas parecería un fallo cuando es comportamiento normal de la plataforma.

**Qué pasó con estas cuatro tras la revisión del 2026-11-28:**

- La **1** (C4 no automatizable) sigue igual: es una limitación de la plataforma, no del clasificador.
- La **2** deja de aplicar en su forma original. Ya no hay léxico que ajustar, así que no hay conjunto de desarrollo del que separar el de prueba. Lo que sí queda, y es lo mismo con otro nombre, es que el conjunto de prueba se congela y se mide una sola vez, y que ninguna etiqueta puesta por el modelo entra sin tu revisión.
- La **3** se aplicó, pero partida en otro sitio: la puerta de CI es ahora C3a sobre el camino local, porque medir el camino remoto en CI significaría llamar a la API en cada push.
- La **4** sigue igual: el bloqueo de llamadas no lo toca esta revisión.

## 7. Riesgos

| Riesgo | Probabilidad | Respuesta |
| --- | --- | --- |
| El rol de filtrado de llamadas no se obtiene en One UI | Media | Spike S1 el día 1, antes de todo. Si falla, lo sabes el día 1 y no el día 6. |
| No llegan los 150 mensajes reales | Alta | T1 arranca el día 1. Si el día 5 hay menos de 100, se mide con lo que haya y el informe dice el tamaño de la muestra y su intervalo de confianza. |
| Las reglas no alcanzan recall 0,85 | Media | Se ajusta el léxico contra el conjunto de desarrollo. Si tras dos rondas no llega, se bajan los umbrales en el SPEC con los números a la vista. No se maquilla. |
| One UI mata el receptor en segundo plano | Media | Se detecta en S1. Mitigación conocida: excluir la app de la optimización de batería, documentado como paso de instalación. |
| Supabase pausa el proyecto antes de la sustentación | Media | Entrar al panel el día anterior, y tener Postgres local corriendo las mismas migraciones como respaldo. |
| El plan no cabe en 7 días | Alta | Orden de recorte ya acordado: panel de administrador, luego servidor en la nube (pasa a local), luego modelo entrenado (ya fuera de alcance). Nunca se recortan clasificación, bloqueo de llamadas ni medición. |
| **No hay wifi en el aula el día de la sustentación** | Media | Nueva con ADR-11, y es el riesgo que más cambia: sin red no hay clasificación. Respuesta: llevar datos móviles propios y probar la demo con datos móviles, no solo con wifi. Si ni eso, la demo cae a mostrar el motor de reglas de F2b, que sí funciona sin red, diciendo que es la línea base. |
| **El proxy o la API fallan durante la demo** | Baja | La cola no pierde mensajes, pero la alerta llega tarde. Respuesta: hacer una consulta de prueba desde el teléfono inmediatamente antes de la sustentación, igual que se entra al panel de Supabase. |
| **La clave de la API se filtra o se agota el crédito** | Baja | Clave solo en el proxy (ADR-12), tope por dispositivo y día, y el paso de CI de T25 que falla si la clave aparece en el APK. Si se agota el crédito, la app no clasifica: es el mismo modo de fallo que no tener red. |
| **El modelo clasifica peor que las reglas** | Baja | Se mide en T26 sobre el mismo conjunto congelado. Si pierde, se queda la línea base y el informe lo dice con los números delante. Esa posibilidad es parte del resultado, no un fracaso del proyecto. |

## 8. Qué necesito de ti para empezar

1. **Aprobar este PLAN**, o decirme qué cambiar. Es lo único que falta para arrancar con T0 y el spike S1.
2. ~~Darme escritura en el repositorio.~~ Resuelto.
3. ~~Confirmar el lenguaje.~~ Kotlin, confirmado. Queda sin confirmar si el curso obliga a alguna base de datos; avanzo con Postgres.
4. **Confirmar A1** cuando puedas: ¿la demo tiene que ser en 3 teléfonos físicos, o acepto A31 más 2 emuladores? No bloquea el arranque, pero sí condiciona el día 7.
5. **Añadido el 2026-11-28, y esto sí bloquea T23:** dónde vive el proxy, y una cuenta de API con crédito. Con pocos dólares sobra para todo el proyecto. Mientras no haya host, T21, T22, T24 y T25 se pueden hacer igual, porque ninguna necesita red: T21 y T22 son JVM pura y T24 se prueba contra un servidor simulado.

Las otras tres preguntas del SPEC (Supabase, panel de administrador, verificación manual) ya están resueltas por supuesto y no bloquean nada.

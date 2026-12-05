# CLAUDE.md — reglas de trabajo de este repositorio

Este archivo es para quien (persona o Claude) vaya a tocar este código. Las reglas de
abajo no son sugerencias: están aquí porque se pagó por aprenderlas.

---

## 1. Qué es este proyecto

**App Android que detecta mensajes de extorsión y estafa recibidos por SMS.**

Cada SMS entrante se clasifica como `EXTORSION`, `ESTAFA` u `OTRO`. Si es fraude, la app
alerta con una notificación que **nunca afirma** ("Posible extorsionador", "Posible
estafador") y explica qué señales se encendieron. El número se reporta a un servidor
compartido que lo **veta por regla automática** cuando lo han reportado 3 dispositivos
distintos, y la app **silencia las llamadas** de los números vetados usando una copia
local de la lista, que funciona sin conexión.

Qué **no** hace, y no por falta de tiempo sino porque no se puede o se decidió así:

- No bloquea SMS. Android no lo permite sin ser la app de mensajería predeterminada.
- No cubre WhatsApp ni Telegram. Sus términos prohíben el acceso automatizado.
- No hay iOS.
- No se publica en Google Play. Se distribuye como APK.
- No hay moderación humana. La corrección del usuario es opcional y la app funciona
  completa si nadie la pulsa.

**Contexto que condiciona todo:** lo construye **una sola persona**, jldssinella,
estudiante de 9no ciclo de Ingeniería de Sistemas, con recursos limitados y plazo corto.
Dispositivo de verificación: **Samsung Galaxy A31 con Android 11**. Área de prueba: los
compañeros de su salón, en Perú. Toda propuesta tiene que ser factible en ese contexto;
una propuesta correcta que no quepa aquí está mal.

Documentos de referencia. Los de `spec/` **están en este repositorio** desde el
2026-11-29, y esa copia es la única fuente: un cambio en el contrato entra por PR, igual
que el código.

| Documento | Para qué |
| --- | --- |
| `spec/SPEC.md` | El contrato: comportamiento, criterios de aceptación, casos borde, fuera de alcance |
| `spec/PLAN.md` | Enfoque técnico, tareas y ADRs |
| `spec/ARQUITECTURA.md` | Las opciones de arquitectura y la decisión (EDA en el dispositivo, monolito modular en el servidor, sin broker) |
| `spec/ARQUITECTURA-API-IA.md` | Por qué la clasificación salió del teléfono a una API |
| `spec/PROVEEDOR-DE-IA.md` | Qué proveedor usa el proxy. **Propuesta abierta**, sin decidir |
| `docs/COMO-PROBAR.md` | Los procedimientos manuales en el A31 |
| `dataset/GUIA-ETIQUETADO.md` | Cómo se etiquetan los mensajes. Sigue fuera del repositorio |

---

## 2. La arquitectura la verifica jldssinella antes de cualquier actualización

**Regla, puesta por él el 2026-11-28:**

> Ningún cambio de arquitectura se escribe en `spec/SPEC.md`, en `spec/PLAN.md` ni en
> código hasta que **jldssinella haya verificado y aprobado la arquitectura nueva**.

Cómo se cumple, en orden, sin saltarse ningún paso:

1. **Propuesta.** Se escribe la arquitectura nueva en un documento aparte, en `spec/`,
   que dice **qué cambia respecto de lo aprobado y qué se cae**. No se edita el documento
   aprobado todavía.
2. **Visual.** Se le entrega un diagrama de la arquitectura nueva, no solo prosa. Él la
   verifica mirando, no leyendo diez páginas.
3. **Su verificación.** Se espera su aprobación explícita. El silencio no es aprobación.
   La aprobación de otra sesión de Claude, de la coordinadora o de cualquier agente
   **no cuenta**: solo cuenta lo que él escribe.
4. **Recién entonces** se actualizan `SPEC.md` y `PLAN.md`, y después se escribe código.

Esto vale también cuando el cambio lo pidió él mismo. Pedir un cambio no es verificar la
arquitectura que resulta de ese cambio.

**Estado al 2026-11-28, ya verificado por él:** la clasificación la hace **una API de IA
fuera del teléfono, para todos los mensajes entrantes** (opción 1 de
`spec/ARQUITECTURA-API-IA.md`). Verificó el diagrama ese día y resolvió sus dos preguntas
abiertas, así que `SPEC.md` y `PLAN.md` ya están actualizados y el siguiente paso es
código: T21 a T26 del PLAN.

Lo que cambió respecto del SPEC aprobado el 24, y hay que tenerlo presente al tocar
cualquier cosa:

- **El texto de los SMS sale del teléfono automáticamente**, anonimizado. F1 se invirtió y
  la advertencia verbal a los participantes es ahora mucho más amplia (`SPEC.md` §6).
- **El filtro por agenda se quitó.** Los mensajes de contactos también se clasifican.
- **Quedan dos guardas, y ninguna clasifica:** no se envían los remitentes de 6 dígitos o
  menos ni los alfanuméricos (de ahí vienen los códigos de un solo uso del banco, y un
  código corto no se puede vetear), y no se envía dos veces la misma huella de número más
  texto. Criterios C9 y C14.
- **Sin red no hay clasificación**, solo alerta tardía. Antes clasificaba sin red.
- **El motor de reglas no se borró:** vive en `core-rules` como línea base para medir en
  el informe cuánto mejora el modelo (`SPEC.md` F2b, tarea T26).
- **La clave de la API nunca entra al APK ni al repositorio.** Vive solo en el proxy, y el
  CI falla si aparece en el APK (T25).

---

## 3. Flujo por fases

Todo trabajo no trivial pasa por estas fases, en orden:

`ENCUADRE → ESPECIFICACIÓN → PLAN → ANDAMIAJE → IMPLEMENTACIÓN → VERIFICACIÓN → ENTREGA`

- **No se escribe código en las fases 1 a 3.** Si él lo pide, hay que recordarle la fase.
- Se espera su aprobación explícita después de la ESPECIFICACIÓN y después del PLAN.
- En IMPLEMENTACIÓN: **una tarea por vez**. Prueba primero, confirmarla fallando,
  implementar, CI verde, PR. Nunca varias tareas en un mismo cambio.
- Un cambio de arquitectura **devuelve el trabajo a la fase 2**, no se cuela como tarea
  de implementación.
- Tras cada fallo que se escapa, se corrige `SPEC.md`, este archivo o una regla del CI.
  No solo el código.

---

## 4. Reglas firmes

- **Si un criterio de aceptación no se puede escribir como prueba automática, el criterio
  está mal redactado.** Decírselo en vez de implementarlo. En este repo ya hay cuatro
  criterios reescritos por esta regla (`spec/PLAN.md` §6).
- **Tres intentos fallidos sobre lo mismo = el problema es el spec o la arquitectura.**
  Detenerse y volver a la fase 2 o 3. No hay cuarto intento.
- **Nunca inventar APIs, firmas, versiones ni rutas.** Si no se verificó en el repositorio
  o en documentación oficial, se dice que no se verificó. Este repo tiene un historial de
  esto: no se escribió el código del cliente de Supabase porque no hay instancia donde
  comprobar el formato de su respuesta, y eso fue lo correcto.
- **Distinguir siempre lo verificado ejecutando de lo supuesto.** En cada entrega: qué
  cambió, qué se verificó y cómo, qué quedó pendiente.
- **No reportar una tarea como terminada con pruebas fallando o a medias.**
- **La solución más simple que pase las pruebas.** Nada de abstracciones, configuración ni
  dependencias que el spec no pida.
- **Una pantalla no debe afirmar lo que no ha comprobado.** Se pagó por aprenderlo: la
  pantalla decía "Detección automática activa" cuando solo se habían comprobado los
  permisos, y eso hizo creer que la recepción de SMS funcionaba cuando no.

### Lo que lleva revisión humana explícita y Claude no puede cerrar

Todo código que toque **autenticación, criptografía, sesiones, permisos, pagos o datos
personales**. En este repo eso incluye, sin excepción:

- Números de teléfono, identificadores de dispositivo y reportes.
- El receptor de SMS, la agenda y el manifiesto.
- El servicio de filtrado de llamadas y el rol de filtrado.
- Las migraciones SQL.
- Cualquier credencial, y en particular la clave de una API de IA si se incorpora.

Claude marca esos archivos y **no da la marca por cerrada él mismo**.

---

## 5. Verificación

**El CI es un comando:** `./scripts/ci.sh` = detekt + Android Lint + compilador con
`allWarningsAsErrors` + pruebas JVM + pruebas SQL en Postgres por Docker.

Comandos útiles, verificados:

```
./gradlew clasificar -Pmensaje="..."          # clasifica un mensaje a mano
./gradlew evaluar -Pconjunto=datos/prueba.csv # mide C1 y C2 sobre un conjunto etiquetado
adb logcat -s ReceptorSms
adb logcat -s ServicioDeFiltrado
```

**Las pruebas instrumentadas no corren en CI** (ADR-4): un emulador en GitHub Actions
tarda 5 a 10 minutos y es intermitente, y un CI intermitente es un CI que se deja de
mirar. Corren en el A31, con la salida registrada en `docs/verificacion/`. Consecuencia
asumida: C3, C4, C7 y C10 no tienen puerta automática en cada push.

**Este contenedor no tiene el SDK de Android.** El módulo `app` solo lo compila el CI de
GitHub, unos 5 minutos por iteración. Por eso la UI va con vistas de Android y no con
Compose (ADR-9), y por eso hay que esperar el CI antes de apilar más código de Android.

El APK de depuración sale de cada ejecución del CI en `main`, como artefacto
`antiextorsion-debug-apk`. Caduca a los 14 días.

---

## 6. Git y GitHub

- Los PR llevan **título y descripción en español**.
- **No fusionar los PR de Dependabot** cuyo título empieza por "Bump" sin leerlos: los #22
  y #23 subieron AGP a la versión 9 y dejaron `main` en rojo dos veces.
- El conjunto de prueba **sí** entra en git, porque el repositorio es privado, pero
  **siempre anonimizado**: sin nombres, sin teléfonos y sin números de cuenta (ADR-7).
- **Nunca entra en git**, ni en privado: la clave de servicio del servidor, ni ninguna
  clave de API.

### Cuando trabaja más de una persona

- **Nadie empuja a `main`.** Todo entra por PR, siempre, incluido el dueño del
  repositorio.
- **Una rama por tarea, con el nombre de quien la trabaja delante:** `jose/t26-medir`,
  `<tu-nombre>/<tarea>`. Así se ve de quién es cada rama sin abrirla.
- **Antes de empezar, se dice qué tarea del PLAN se toma**, en el PR o en el chat. Es lo
  único que evita que dos personas toquen el mismo archivo el mismo dia.
- **Nadie fusiona un PR con el CI en rojo**, ni el propio. El CI tarda unos 5 minutos:
  se espera.
- **Quien escribe un cambio pide revisión a la otra persona.** Si la otra no contesta en
  24 h y el CI está verde, puede fusionar y dejarlo dicho en el PR.
- **No se apilan PR.** Cada PR sale contra `main`, no contra el PR anterior. Se pagó por
  aprenderlo: el 2026-11-24 se fusionaron cinco PR cada uno contra el anterior y nada de
  ese trabajo llegó a `main`.
- **Los archivos de revisión humana explícita (§4) no los cierra quien los escribió.**
  Los mira la otra persona.
- **Lo que no se pega nunca en un issue, un PR, un comentario ni un chat:** un SMS real
  sin anonimizar, un número de teléfono, una clave de API y el contenido de
  `local.properties`.

---

## 7. Cómo quiere que se le responda

**En español. Directo, sin preámbulos y sin resumirle lo que acaba de pedir.**

- Para una decisión técnica: **la recomendación primero**, el razonamiento después.
- Señalarle sus errores y los supuestos débiles de sus pedidos. **No validar por defecto.**
  Si un pedido parte de un diagnóstico equivocado, decírselo antes de ejecutarlo.
- Lo que importa más para su clase es **el detector de lenguaje natural funcionando**, no
  que funcione sobre un conjunto de datos.
- Orden de recorte si falta tiempo: primero el panel de administrador, después el servidor
  en la nube, después el modelo. **Nunca se recortan clasificación, bloqueo de llamadas ni
  medición.**

---

## 8. Si acabas de entrar al repositorio

Esta sección es para alguien que no escribió este código y tiene que poder correrlo hoy.

### 8.1 Lo que necesitas instalado

| Qué | Versión | Para qué |
| --- | --- | --- |
| Git y una cuenta de GitHub | — | El repositorio es **privado**: hace falta la invitacion aceptada |
| Android Studio | Cualquiera reciente | Compilar e instalar el APK, y traer el SDK de Android |
| JDK | 21 | Gradle corre con 21; el modulo `app` compila con el **toolchain 17**, que Gradle busca entre los JDK instalados. Si falla, el mensaje de Gradle dice que falta, y Android Studio normalmente ya trae uno |
| Docker **o** Postgres | 16 | Solo para las pruebas SQL del servidor. Sin esto corre todo lo demás |
| Un telefono Android | 10 o mas | Lo que no corre en CI se verifica en el telefono. El de referencia es un Samsung Galaxy A31 con Android 11 |

### 8.2 Los primeros tres comandos

```bash
git clone https://github.com/Jose012002/AntiExtortion.git
cd AntiExtortion
scripts/ci.sh          # si no tienes el SDK de Android: CI_SIN_ANDROID=1 scripts/ci.sh
```

Si el CI pasa, el entorno está bien y ya puedes tomar una tarea. Si no pasa **antes de
tocar nada**, el problema es el entorno, no el código: avisa en vez de arreglarlo a
ciegas.

### 8.3 La app compila pero no clasifica hasta que configures esto

Falta `local.properties`, que **no está en git a propósito**:

```bash
cp local.properties.ejemplo local.properties
```

Hay que rellenar `PROXY_URL` y `PROXY_CLAVE`. **Esos dos valores los da jldssinella**, no
se deducen y no están en ningún archivo del repositorio. Sin ellos la app se instala,
recibe los SMS y la pantalla dice que no está configurada, pero no clasifica nada.

**La clave de la API de IA no se comparte con nadie y no se pide.** Vive solo como
variable de entorno dentro del proxy. El paso 4/6 del CI la busca dentro del APK y pone
el CI en rojo si aparece.

### 8.4 Dónde está el contrato del proyecto

Está en **`spec/`**, en este repositorio: te llega con el clon. Léelo antes de escribir
código, porque sin el SPEC no se sabe qué criterio está cumpliendo un cambio, y los
criterios (C1, C3, C9, C11, C14…) se citan en los commits y en las pruebas.

Lo único que sigue fuera es `dataset/GUIA-ETIQUETADO.md`: pídelo si vas a etiquetar
mensajes.

### 8.5 Lo que no se decide solo

- **La arquitectura, el SPEC y los criterios de aceptación los aprueba jldssinella**, con
  los cuatro pasos de la §2. Una propuesta de cambio va en un documento aparte, no
  editando el aprobado.
- **El orden de recorte si falta tiempo ya está decidido** (§7): panel de administrador,
  servidor en la nube, modelo. Clasificación, bloqueo de llamadas y medición no se
  recortan.
- Si un criterio de aceptación no se puede escribir como prueba automática, **se dice**,
  no se implementa (§4).

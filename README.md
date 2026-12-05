# AntiExtortion

App Android que detecta mensajes de extorsion y estafa recibidos por SMS, alerta
al usuario, alimenta una base compartida de numeros vetados y silencia las
llamadas de esos numeros.

Proyecto del curso de Desarrollo Adaptativo. Area de prueba cerrada, no se
publica en Google Play.

## Documentos

El contrato de comportamiento y el plan de trabajo viven en `spec/`, dentro de
este repositorio. Esa copia es la fuente: un cambio en el contrato entra por PR,
igual que el codigo.

- `spec/SPEC.md` — comportamiento, criterios de aceptacion, casos borde, alcance.
- `spec/PLAN.md` — enfoque tecnico, tareas y ADRs.
- `spec/ARQUITECTURA.md` — las opciones de arquitectura que se evaluaron y por
  que se eligio la que se eligio.
- `spec/ARQUITECTURA-API-IA.md` — por que la clasificacion salio del telefono a
  una API de IA.
- `spec/PROVEEDOR-DE-IA.md` — que proveedor usa el proxy. Propuesta abierta.

Los criterios de aceptacion (C1, C3, C9, C11, C14...) que se citan en los commits
y en las pruebas estan en `spec/SPEC.md`.

## Estructura

```
core-rules/   Kotlin JVM puro. Clasificar un mensaje es una funcion pura.
app/          Android. Eventos, almacenamiento, red y pantallas.
server/       Solo SQL: migraciones y pruebas de la regla de veto.
scripts/      ci.sh, el CI en un comando.
spec/         El contrato y el plan. Se leen antes de tocar codigo.
docs/         verificacion/: salidas de las corridas que no estan en CI.
```

La regla de dependencia: **`core-rules` no importa Android.** No es una
convencion, es una prueba (`ReglaDeDependenciaTest`): si alguien agrega una
dependencia de Android a ese modulo, el CI se pone rojo.

## Correr el CI

```bash
scripts/ci.sh
```

Hace, cortando al primer fallo: detekt, Android Lint, compilacion del APK de
depuracion, pruebas JVM y pruebas SQL del servidor.

Necesita el SDK de Android (por `ANDROID_HOME` o por `sdk.dir` en
`local.properties`), un JDK 21 y, para las pruebas del servidor, Docker o
Postgres instalado. Si no hay SDK de Android, `CI_SIN_ANDROID=1 scripts/ci.sh`
corre el resto y avisa de lo que omitio.

## Lo que NO corre en CI

Las pruebas instrumentadas, porque un emulador en GitHub Actions es lento e
intermitente (ADR-4 del PLAN). Corren contra el dispositivo:

```bash
./gradlew connectedCheck
```

Dispositivo de verificacion: Samsung Galaxy A31, Android 11. La salida de la
corrida final de cada criterio va en `docs/verificacion/`.

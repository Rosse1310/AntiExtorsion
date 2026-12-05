# T0 — Comprobacion de que el CI falla cuando debe

Fecha: 2026-11-24. Un CI que nunca se pone rojo no verifica nada, asi que antes
de usarlo hay que ver fallar cada uno de sus pasos a proposito.

Se introdujo un fallo deliberado en cada capa, se corrio el paso
correspondiente, se anoto el codigo de salida y se revirtio el cambio.

| Fallo introducido | Paso que lo detecta | Codigo de salida | Resultado |
| --- | --- | --- | --- |
| Prueba JUnit que afirma que `Clase` tiene 4 valores en vez de 3 | `./gradlew :core-rules:test` | 1 | rojo |
| Linea de 200 caracteres en `core-rules` | `./gradlew :core-rules:detekt` | 1 | rojo |
| Prueba SQL que lanza excepcion | `server/tests/run.sh` | 3 | rojo |
| `import android.telephony.SmsMessage` dentro de `core-rules` | `./gradlew :core-rules:compileKotlin` | 1 | rojo |

El cuarto caso es el que respalda la regla de arquitectura del PLAN. El mensaje
del compilador fue `Unresolved reference 'android'`: el modulo no tiene Android
en su classpath, asi que la regla la sostiene el compilador y no la disciplina
de quien edita el build.

## Lo que NO se ejecuto en este contenedor

Los pasos 2 y 3 de `scripts/ci.sh` (Android Lint y compilacion del APK)
necesitan el SDK de Android, que no se pudo instalar en el contenedor donde se
escribio esto. Se corrio `CI_SIN_ANDROID=1 scripts/ci.sh`, que pasa los pasos
1, 4 y 5 y termina diciendo "CI PARCIAL", nombrando los pasos omitidos en vez
de pasar en verde. Esos dos pasos los ejecuta GitHub Actions, que si instala el
SDK, y Android Studio en la maquina de desarrollo.

## Versiones usadas, verificadas en los repositorios de artefactos

| Herramienta | Version |
| --- | --- |
| Gradle (wrapper) | 8.14.8 |
| Android Gradle Plugin | 8.13.2 |
| Kotlin | 2.4.21 |
| detekt | 1.23.8 |
| JDK | Temurin 21 |
| compileSdk / targetSdk / minSdk | 35 / 35 / 29 |
| Postgres de las pruebas | 16 |

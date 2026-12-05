# Las mediciones del clasificador, en orden

**Una medicion no se sobrescribe nunca.** Cada una queda con su fecha, su conjunto, la
configuracion con la que se midio y sus numeros completos, y la siguiente va al lado para
poder comparar. Lo que sostiene el proyecto no es el ultimo numero: es poder enseñar que
el numero mejoro y por que.

| # | Fecha | Conjunto | Configuracion | Resultado | Informe |
| --- | --- | --- | --- | --- | --- |
| 1 | 2026-11-30 02:00 UTC | `datos/sintetico.csv` (90, sintetico) | Groq `gpt-oss-120b`, prompt inicial, funcion v1 | 11 fallos. Recall 90/90. C2 14 % | `c1-c2-sintetico-2026-11-30.md` |
| 2 | 2026-11-30 03:20 UTC | el mismo, sin tocar | el mismo modelo, **prompt del PR #36**, funcion v2 | 6 fallos. Recall 100/95. C2 10 % | `c1-c2-sintetico-2026-11-30-prompt-2.md` |
| 3 | 2026-11-30 04:00 UTC | **solo los 50 OTRO** del mismo archivo | el mismo modelo, **prompt maestro del PR #39**, **`temperature: 0`**, funcion v3 | **C2 0 % (0/50), PASA.** PARCIAL: C1 no se midio | `c2-sintetico-2026-11-30-prompt-maestro.md` |

Pendiente de medir: los **20 EXTORSION y 20 ESTAFA con la version 3** de la funcion, que
no caben en la cuota de hoy y son lo que falta para tener C1 con el prompt maestro; el
conjunto de prueba real cuando exista; y la columna del motor de reglas
(`./gradlew evaluar`), que corre en la laptop.

Una medicion puede ser parcial, y entonces lo dice en su primera pagina y en la columna
"Resultado" de esta tabla. Lo que no se mide no se escribe como medido.

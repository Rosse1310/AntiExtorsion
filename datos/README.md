# Conjuntos de mensajes

`ejemplo.csv` es **solo una plantilla del formato**, con mensajes inventados.
No sirve para medir nada: no son mensajes reales y el SPEC exige que el
conjunto de prueba sea 100 % real.

`sintetico.csv` son 90 mensajes **escritos por Claude** el 2026-11-30 (20
EXTORSION, 20 ESTAFA, 50 OTRO). Tampoco son reales, y por eso no es ni puede ser
`prueba.csv`. Existe para una sola cosa: ver si el modelo esta roto y encontrar
fallos del prompt **antes** de gastar los mensajes reales, que son escasos y se
miden una sola vez. Su medicion esta en
`docs/verificacion/c1-c2-sintetico-2026-11-30.md`, y ahi se dice en la primera
linea que no valida la fiabilidad del detector.

Los conjuntos de verdad son dos, y van aqui cuando existan:

- `desarrollo.csv` — con el que se ajusta el lexico, todas las veces que haga
  falta.
- `prueba.csv` — congelado, 100 % mensajes reales, se mide **una sola vez**.

Las reglas de etiquetado, de anonimizacion y el formato de las columnas estan
en la guia de etiquetado del proyecto. Antes de pegar un mensaje aqui hay que
quitarle el nombre, el telefono, la cuenta, el DNI y la direccion de quien lo
recibio, y dejar los montos, los enlaces y el nombre de la entidad que el
mensaje menciona, porque esas son las senales que el detector busca.

Para medir:

```bash
./gradlew evaluar -Pconjunto=datos/prueba.csv
```

Devuelve codigo distinto de cero si los umbrales C1 o C2 del SPEC no se
cumplen, asi que la medicion es una comprobacion y no una lectura.

Para ver el detector decidir sobre un mensaje cualquiera:

```bash
./gradlew clasificar -Pmensaje="paga hoy o te buscamos"
```

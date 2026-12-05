# Cómo probar la app en el teléfono

Todo lo de aquí se prueba en el Samsung Galaxy A31 con Android 11, que es el dispositivo de prueba del SPEC. Los resultados del paso 2 están verificados ejecutando el clasificador; lo demás son los pasos, y lo que pase en el teléfono es información nueva, porque **nada de esta app se ha ejecutado todavía en un teléfono**.

## 0. Antes de nada

Fusiona los PRs en este orden: **#15 → #16 → #17 → #18**. Sin el #16 no hay notificación, y sin el #15 el CI de `main` sigue rojo.

## 1. Conseguir el APK

### Camino A: descargarlo del CI, sin compilar nada

1. En GitHub, pestaña **Actions**.
2. Abre la última corrida de **CI** sobre `main` que esté en verde.
3. Abajo, en **Artifacts**, descarga `antiextorsion-debug-apk`.
4. Descomprime el zip. Dentro está `app-debug.apk`.
5. Pásalo al teléfono por cable, o súbelo a tu Drive y descárgalo desde el teléfono.
6. Ábrelo en el teléfono. Android va a pedirte permitir instalar desde la app con la que lo abriste (el explorador de archivos o Drive). Acéptalo.

Los artefactos se guardan 14 días.

### Camino B: desde Android Studio

1. `git pull` sobre `main`.
2. Abre la carpeta del proyecto y espera a que termine el sync de Gradle.
3. Activa la depuración por USB en el A31. En One UI está en Ajustes → Acerca del teléfono → Información de software → pulsar siete veces en "Número de compilación", y después en Ajustes → Opciones de desarrollo → Depuración por USB. **Esto no lo he verificado**, y la ruta exacta cambia entre versiones de One UI; si no coincide, búscalo por "depuración USB" en el buscador de Ajustes.
4. Conecta el teléfono, acepta el aviso de confianza, y pulsa Run.

## 2. Prueba 1: el detector, que es lo que vas a mostrar en clase

No necesita ningún permiso. Abre la app, pega el texto en el cuadro y pulsa **Analizar**.

Estos cinco mensajes están verificados con `./gradlew clasificar`, así que la pantalla tiene que dar exactamente esto:

| Pega esto | Tiene que salir |
| --- | --- |
| `tienes hasta hoy, sabemos donde vives, paga 500 soles a este yape y no le digas a nadie` | Posible extorsionador, 100%, cuatro motivos |
| `felicidades ganaste un premio, ingresa a bit.ly/abc123 antes de las 6pm para cobrarlo` | Posible estafador, 60%, tres motivos |
| `BCP: tu cuenta sera bloqueada hoy mismo, valida tus datos en bcp-seguro.com` | Posible estafador, 40%, dos motivos |
| `tu codigo de verificacion es 482913, no lo compartas con nadie` | Sin indicios de fraude, 100% |
| `hola amor, ya llegue a la casa, avisame cuando salgas` | Sin indicios de fraude, 100% |

Las dos últimas son la mitad del valor de la demo: enseñan que la app **no** marca los mensajes normales. Eso es el criterio C2, y es lo que demuestra que no molesta.

**Si algo de esta tabla no coincide, para y dímelo.** Significa que el léxico no se está leyendo dentro del APK, que es la única duda técnica que no se puede resolver sin un teléfono.

## 3. Prueba 2: la detección automática

1. Pulsa **Activar la detección automática**.
2. Concede los dos permisos, SMS y Contactos.
3. El texto de la pantalla tiene que cambiar a "Detección automática activa".
4. Pide a alguien que te mande por SMS el primer mensaje de la tabla.
5. Tiene que saltar una notificación con el título **Posible extorsionador**. Desplegándola se ven los cuatro motivos.

Si el estado no cambia, mira en Ajustes → Aplicaciones → AntiExtorsion → Permisos si Android los concedió de verdad.

## 4. Prueba 3: ver por dentro lo que decidió

Con el teléfono conectado por USB:

```
adb logcat -s ReceptorSms
```

Por cada SMS que llegue sale una línea. O la clase, la confianza y las señales, o el motivo por el que no se analizó.

**Fíjate en lo que no sale: el texto del mensaje.** Está así a propósito. Un registro con los SMS dentro sería una copia de tus mensajes legible por cualquiera con un cable.

## 5. Prueba 4: los cuatro casos que de verdad importan

| Qué hacer | Qué tiene que pasar |
| --- | --- |
| Mandar un SMS de más de 160 caracteres, con la amenaza partida por la mitad | Alerta igual. Se clasifica el mensaje completo, no cada parte |
| Guardar ese número en contactos y volver a mandar el mismo mensaje | **No** alerta. En logcat: "el numero esta en la agenda" |
| Reenviar el mismo mensaje otra vez | **No** alerta dos veces. En logcat: "este mensaje ya se habia recibido" |
| Un SMS de tu operadora, que llega de un código corto | No se analiza. En logcat: "el remitente es un codigo corto de servicio" |

Para el primero, un texto que pasa de 160 caracteres y corta la amenaza:

```
Buenas tardes, le escribimos por ultima vez respecto al asunto pendiente que ya conoce y que no ha querido atender, asi que le informamos que sabemos donde vives y que tienes hasta hoy para pagar 500 soles.
```

El tercero funciona también después de reiniciar el teléfono: las huellas de los mensajes ya vistos se guardan en disco. Lo que se guarda es un resumen del mensaje, nunca su texto.

## 6. Prueba 5: el silenciado de llamadas

Esto necesita **dos teléfonos**: el A31 con la app, y cualquier otro para llamar desde él.

1. En el A31, abre la app y baja hasta el bloque de llamadas. Pulsa **Activar el filtrado de llamadas**. Android abre una pantalla suya preguntando si quieres que AntiExtorsión filtre las llamadas: acepta. Al volver, el texto tiene que decir «Filtrado de llamadas activo».
2. Justo debajo verás «Lista local de vetados: 0 números». Con cero números no se va a silenciar nada, así que mete uno a mano: escribe en el campo el número del **otro** teléfono, 9 dígitos, y pulsa **Vetar este número en este teléfono**. El contador tiene que pasar a 1.
3. **Importante:** borra ese número de los contactos del A31 si lo tienes guardado. La agenda manda sobre la lista de vetados, a propósito, así que con el número en la agenda la llamada va a sonar y la prueba no prueba nada.
4. Llama desde el otro teléfono. El A31 **no debe sonar ni vibrar**, y la llamada sí debe aparecer después en el registro de llamadas como perdida. No la rechaza: la silencia, para que puedas devolverla si la app se equivocó.
5. Repítelo con un número que **no** hayas vetado. Ese tiene que sonar normal.

Lo que decidió, visto por dentro:

```
adb logcat -s ServicioDeFiltrado
```

Sale una línea por llamada, por ejemplo `llamada silenciada, porque el numero esta en la lista de vetados` o `llamada permitida, porque el numero no esta en la lista de vetados`.

El criterio C7 del SPEC pide **diez** llamadas de prueba. Esas diez las tienes que hacer tú: yo no tengo teléfono aquí.

Dos cosas que conviene que sepas:

- El campo para vetar a mano **solo existe en la versión de prueba** (el APK de depuración). En una versión de publicación no está. Es el único modo de comprobar el silenciado antes de que exista el servidor.
- Android solo deja que **una** app filtre llamadas a la vez. Si ya tenías otra con ese rol, al aceptar se lo quitas a esa.

## 7. Lo que todavía no se puede probar, y por qué

| Qué | Por qué no |
| --- | --- |
| El veto con 3 dispositivos | Falta levantar el servidor y el envío de reportes con su cola (segunda mitad de T10, y T11) |
| Que la lista de vetados llegue sola | Falta la sincronización con el servidor (T11); por eso el número se mete a mano en la prueba 5 |
| Los números de C1 y C2 | Faltan los mensajes reales etiquetados de la dinámica en clase |

## 8. Un hueco del léxico que vi al preparar esto

El mensaje del BCP de la tabla da 40% y solo dos señales. Le falta encender **ENLACE**, porque `bcp-seguro.com` es un dominio a secas, sin `http://` y sin acortador conocido, y el léxico no tiene un patrón para eso.

Es un hueco real y bastante típico del phishing peruano. **No lo he tapado**, y a propósito: el léxico se ajusta contra el conjunto de desarrollo, con mensajes reales, no contra ejemplos que me invento yo. Si lo ajustara con mis propios ejemplos, los números de C1 y C2 no valdrían nada. Queda apuntado para el día que lleguen los mensajes de tus compañeros.

## 9. Si la detección automática no se dispara

Pasó en el A31 el 25 de noviembre: permisos concedidos, el detector funcionando al pegar el texto a mano, y ni un solo SMS analizado.

Lo primero es mirar la propia pantalla. Debajo de los permisos pone **SMS recibidos por la app**, y ahí están los tres diagnósticos posibles:

| Lo que dice | Qué significa |
| --- | --- |
| `Ninguno todavía.` | El sistema no está despertando a la app. El problema está en el teléfono, no en el código |
| `N sin terminar de procesar.` | La app se despierta pero algo falla por el camino. Esto sí es un error mío: mándame la línea |
| `N en total. El último, hace…: clase=OTRO` | La app sí lo analizó y no le pareció fraude. Es cosa del léxico |

Si dice *Ninguno todavía*, por este orden:

1. **El candado de las apps instaladas a mano.** Android tiene un segundo permiso oculto además del normal, y en una app que pide SMS y no viene de la tienda lo deja cerrado. Con el cable:
   ```
   adb shell appops get pe.antiextorsion.app RECEIVE_SMS
   adb shell appops set pe.antiextorsion.app RECEIVE_SMS allow
   ```
   Sin cable, en Ajustes → Aplicaciones → AntiExtorsión, si aparece «Ajustes restringidos» hay que levantarlo desde el menú de los tres puntos.
2. **El ahorro de batería de Samsung.** Ajustes → Batería → Límites de uso en segundo plano. La app no puede estar en «Apps en reposo» ni en «Apps en reposo profundo».
3. **Que el mensaje no sea un SMS.** Un chat RCS no se lo entrega Android a ninguna app. En Mensajes, el globo del chat tiene que decir SMS, no «Chat».
4. **Que sea el mismo mensaje de antes.** La app ignora a propósito un texto que ya analizó. Cambia una palabra.

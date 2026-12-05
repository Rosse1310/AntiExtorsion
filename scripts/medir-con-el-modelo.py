#!/usr/bin/env python3
"""Mide el clasificador de verdad (el proxy con el modelo) sobre un conjunto etiquetado.

    PROXY_URL=... PROXY_CLAVE=... python3 scripts/medir-con-el-modelo.py datos/sintetico.csv salida.csv

La direccion del proxy y su clave NO estan en el repositorio: salen de
`local.properties`, igual que para la app. Sin las dos variables el script no
corre y lo dice.

Hace una llamada por mensaje, en serie, con una pausa entre llamadas. La pausa
existe porque la cuenta gratuita de Groq topa en 8000 tokens por minuto y un
mensaje gasta unos 600: sin pausa, la medicion se queda a medias con errores de
cuota y el numero que sale no significa nada. Con PAUSA se ajusta.

Imprime la matriz de confusion y devuelve codigo distinto de cero si los
umbrales C1 o C2 del SPEC no se cumplen, igual que `./gradlew evaluar`, para que
medir sea una comprobacion y no una lectura.

Una llamada que no devuelve clase se cuenta como SIN RESPUESTA y nunca como
acierto: una medicion que se traga los errores de red mide de mas.
"""
import csv
import json
import os
import subprocess
import sys
import time

CLASES = ["EXTORSION", "ESTAFA", "OTRO"]
SIN_RESPUESTA = "SIN RESPUESTA"
MIN_PRECISION = 0.90
MIN_RECALL = 0.85
MAX_FALSOS_POSITIVOS = 0.02


def clasificar(url, clave, texto, espera):
    cuerpo = json.dumps({"texto": texto}, ensure_ascii=False)
    inicio = time.time()
    hecho = subprocess.run(
        ["curl", "-sS", "-X", "POST", url,
         "-H", "Content-Type: application/json",
         "-H", f"apikey: {clave}",
         "-H", f"Authorization: Bearer {clave}",
         "-w", "\n%{http_code}",
         "--max-time", str(espera),
         "--data-binary", "@-"],
        input=cuerpo.encode("utf-8"), capture_output=True)
    ms = int((time.time() - inicio) * 1000)
    bruto = hecho.stdout.decode("utf-8", "replace").strip()
    if "\n" not in bruto:
        return "", "", ms, "sin-respuesta", bruto[:200]
    texto_respuesta, estado = bruto.rsplit("\n", 1)
    try:
        d = json.loads(texto_respuesta)
    except ValueError:
        return "", "", ms, estado, texto_respuesta[:200]
    return (d.get("clase", ""), d.get("confianza", ""), ms, estado,
            d.get("motivo", d.get("error", "")))


def informe(filas):
    columnas = CLASES + [SIN_RESPUESTA]
    matriz = {(a, b): 0 for a in CLASES for b in columnas}
    for fila in filas:
        matriz[(fila["etiqueta"], fila["obtenida"] or SIN_RESPUESTA)] += 1

    print(f"\nMensajes evaluados: {len(filas)}")
    print("\nMatriz de confusion (filas: etiqueta real, columnas: clasificacion)")
    print(" " * 14 + "".join(c.rjust(14) for c in columnas))
    for real in CLASES:
        print(real.ljust(14) + "".join(str(matriz[(real, b)]).rjust(14) for b in columnas))
    print()

    fallas = []
    for clase in CLASES:
        aciertos = matriz[(clase, clase)]
        predichos = sum(matriz[(a, clase)] for a in CLASES)
        reales = sum(matriz[(clase, b)] for b in columnas)
        precision = aciertos / predichos if predichos else None
        recall = aciertos / reales if reales else None
        print(f"{clase.ljust(14)} precision {texto(precision)}   recall {texto(recall)}")
        if clase == "OTRO":
            continue
        if precision is None:
            fallas.append(f"C1: no hubo ninguna prediccion de {clase}")
        elif precision < MIN_PRECISION:
            fallas.append(f"C1: precision de {clase} = {texto(precision)}, "
                          f"exigido {texto(MIN_PRECISION)}")
        if recall is None:
            fallas.append(f"C1: no hay ningun mensaje etiquetado {clase}")
        elif recall < MIN_RECALL:
            fallas.append(f"C1: recall de {clase} = {texto(recall)}, exigido {texto(MIN_RECALL)}")

    otros = sum(matriz[("OTRO", b)] for b in columnas)
    marcados = matriz[("OTRO", "EXTORSION")] + matriz[("OTRO", "ESTAFA")]
    fp = marcados / otros if otros else None
    print(f"\nFalsos positivos sobre OTRO (C2): {texto(fp)}  ({marcados}/{otros})")
    if fp is None:
        fallas.append("C2: no hay ningun mensaje etiquetado OTRO, no es evaluable")
    elif fp > MAX_FALSOS_POSITIVOS:
        fallas.append(f"C2: falsos positivos = {texto(fp)}, "
                      f"maximo {texto(MAX_FALSOS_POSITIVOS)}")
    if otros < 50:
        print(f"\nAVISO: con {otros} mensajes OTRO, un solo falso positivo ya pasa del 2 %.\n"
              "       C2 no es un umbral del 2 % por debajo de 50 OTRO, es un cero errores.")

    tiempos = sorted(int(f["ms"]) for f in filas)
    p95 = tiempos[int(0.95 * len(tiempos)) - 1]
    print(f"\nLatencia extremo a extremo: mediana {tiempos[len(tiempos) // 2]} ms, p95 {p95} ms, "
          f"maxima {tiempos[-1]} ms")

    errados = [f for f in filas if f["etiqueta"] != f["obtenida"]]
    if errados:
        print(f"\nMensajes mal clasificados ({len(errados)}):")
        for f in errados:
            print(f'  [{f["id"]}] esperada {f["etiqueta"]}, '
                  f'obtenida {f["obtenida"] or SIN_RESPUESTA + " (" + f["estado"] + ")"}')
            print(f'      {f["motivo"]}')

    print()
    if fallas:
        print("Umbrales del SPEC: NO SE CUMPLEN")
        for falla in fallas:
            print(f"  - {falla}")
    else:
        print("Umbrales del SPEC: SE CUMPLEN")
    return fallas


def texto(valor):
    return "no evaluable" if valor is None else f"{valor * 100:.1f} %"


def main():
    if len(sys.argv) != 3:
        print(__doc__)
        return 1
    url = os.environ.get("PROXY_URL", "")
    clave = os.environ.get("PROXY_CLAVE", "")
    if not url or not clave:
        print("faltan PROXY_URL y PROXY_CLAVE. Los dos valores estan en local.properties.")
        return 1

    pausa = float(os.environ.get("PAUSA", "5"))
    espera = int(os.environ.get("ESPERA", "30"))
    with open(sys.argv[1], encoding="utf-8") as f:
        mensajes = list(csv.DictReader(f))
    if not mensajes:
        print("el conjunto no tiene ningun mensaje")
        return 1

    filas = []
    with open(sys.argv[2], "w", encoding="utf-8", newline="") as f:
        escritor = csv.writer(f)
        escritor.writerow(["id", "etiqueta", "obtenida", "confianza", "ms", "estado", "motivo"])
        for numero, mensaje in enumerate(mensajes, 1):
            clase, confianza, ms, estado, motivo = clasificar(
                url, clave, mensaje["texto"], espera)
            fila = {"id": mensaje["id"], "etiqueta": mensaje["etiqueta"], "obtenida": clase,
                    "confianza": confianza, "ms": ms, "estado": estado, "motivo": motivo}
            filas.append(fila)
            escritor.writerow([fila[c] for c in
                               ("id", "etiqueta", "obtenida", "confianza", "ms", "estado",
                                "motivo")])
            f.flush()
            print(f'{numero}/{len(mensajes)} id={mensaje["id"]} {mensaje["etiqueta"]} -> '
                  f'{clase or estado} {ms} ms', flush=True)
            if numero < len(mensajes):
                time.sleep(pausa)

    return 1 if informe(filas) else 0


if __name__ == "__main__":
    sys.exit(main())

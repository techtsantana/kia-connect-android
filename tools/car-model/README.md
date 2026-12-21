# Modelo del coche de Inicio

`generate_car_glb.py` genera `app/src/main/res/raw/car_v1.glb`, el coche en 3D de la pestaña Inicio (#27).

## Origen y licencia

- **Obra original de este repositorio**, con la misma licencia MIT que el resto (ver `LICENSE`).
- Es un turismo genérico hecho con **cotas redondas inventadas**: largo 4,30 m, ancho 1,80 m, alto 1,50 m, batalla 2,60 m y
  ruedas de 0,33 m de radio. La forma sale de unas pocas funciones (una superficie paramétrica con esquinas redondeadas).
- No se ha usado ninguna referencia, plano, foto, escaneo ni modelo de ninguna marca o modelo de coche, y el resultado no lleva
  rasgos de marca: ni calandra, ni logotipo, ni firma de faros o pilotos.

## Qué contiene

- Un nodo y un material por pieza. Las 15 piezas con estado tienen el nombre de `CarPart` (`HOOD`, `TRUNK`, `SUNROOF`, las cuatro
  puertas, las cuatro ventanillas y las cuatro ruedas); las decorativas son `BODY`, `ROOF`, `WINDSHIELD`, `REAR_WINDOW`, las cuatro
  llantas (`RIM_*`), `LAMP_FRONT`, `LAMP_REAR` y `SHADOW`.
- Ejes glTF: +Y arriba, +Z delante, +X a la izquierda del conductor. Metros.
- Un único buffer embebido: sin `uri`, imágenes, texturas, cámaras ni animaciones. Extensiones solo en materiales:
  `KHR_materials_clearcoat` y `KHR_materials_unlit`. `asset.generator` = `kia-connect car-model v1`.
- Límites: 400 KB y 20 000 triángulos. Lo comprueba `CarModelGlbTest`.

## Regenerar y comprobar

Solo biblioteca estándar de Python 3 (`struct`, `json`, `math`, `hashlib`, `argparse`, `sys`): sin red, sin procesos y sin
`pip install`. La salida es determinista (mismos bytes en Windows y en Linux).

```
python -I tools/car-model/generate_car_glb.py --out app/src/main/res/raw/car_v1.glb
python -I tools/car-model/generate_car_glb.py --check app/src/main/res/raw/car_v1.glb
```

`--check` regenera en memoria y sale con código 1 si los bytes no coinciden. La CI (`APK Android`, paso «Modelo del coche
reproducible») lo ejecuta con `python3 -I`. Si se cambia el script, hay que regenerar el fichero en el mismo commit y revisar que
los anclajes de `CarSceneModel.anchors` siguen sobre su pieza (`CarModelGlbTest.anchorsOnTheirParts`).

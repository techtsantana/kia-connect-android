# Modelo del coche de Inicio

`generate_car_glb.py` genera `app/src/main/res/raw/car_v1.glb`, el coche en 3D de la pestaña Inicio (#27; modelo v2, #30).

## Origen y licencia

- **Obra original de este repositorio**, con la misma licencia MIT que el resto (ver `LICENSE`).
- Es un **SUV compacto genérico: no representa ningún modelo real**. Las cotas son **redondas e inventadas, dentro de lo normal en
  un SUV compacto**; no salen de la ficha de ningún coche.
- No se ha usado ninguna referencia, plano, foto, escaneo ni modelo 3D de ningún coche.

| Cota nominal | Metros |
|---|---|
| Largo y ancho (`LENGTH` y `WIDTH`) | 4,22 y 1,85 |
| Batalla | 2,65 |
| Vía | 1,58 |
| Altura libre | 0,18 |
| Radio de rueda y de llanta | 0,375 y 0,292 |
| **Resultado**, sin la sombra: largo, ancho con retrovisores y alto | 4,252, 2,044 y 1,614 |

`LENGTH` y `WIDTH` solo dan el tamaño de la sombra: cambiarlas no mueve la carrocería, que sale de sus propias funciones.

### Sin rasgos de marca

Al cambiar el modelo hay que comprobar que no aparece ninguno de estos rasgos, que identifican a marcas concretas:

- parrilla pinzada, hexagonal o de panal, o un panel negro que una la parrilla y los faros;
- luces diurnas en bumerán, ala, L o vertical; faros en cascada o verticales;
- pilotos en gancho o bumerán, verticales o unidos por una barra;
- moldura cromada del pilar C al alerón, techo flotante o ventanillas acabadas en punta hacia atrás;
- pliegues laterales en Z o en cuña; llantas triangulares o asimétricas;
- logotipos, texto o el nombre de ningún coche real, tampoco en el código ni en los comentarios. Las matrículas van lisas.

## Cómo se construye

- La carrocería es una función implícita (costados, frontal, zaga, capó y cabina unidos con transiciones suaves). Se poligoniza la
  mitad izquierda y se refleja, así que los dos lados son iguales.
- Los paneles (capó, puertas, portón, cristales, faros) se recortan de esa malla por otras funciones, con su junta. Un forro interior
  oscuro tapa lo que se vería a través de las juntas y los cristales.
- Las ruedas, los retrovisores, las molduras y el interior son piezas aparte.
- El seno y el coseno son propios y de `math` solo se usa la raíz cuadrada, para que salgan los mismos bytes en cualquier sistema.

## Qué contiene

- 30 nodos, con un material cada uno. Las 15 piezas con estado tienen el nombre de `CarPart` (`HOOD`, `TRUNK`, `SUNROOF`, las cuatro
  puertas, las cuatro ventanillas y las cuatro ruedas). Las decorativas son `BODY`, `ROOF`, `WINDSHIELD`, `REAR_WINDOW`, `TRIM`,
  `INTERIOR`, `MIRROR_LEFT`, `MIRROR_RIGHT`, las cuatro llantas (`RIM_*`), `LAMP_FRONT`, `LAMP_REAR` y `SHADOW`.
- Para no pasar de 30 nodos, las lentes de los faros van en `WINDSHIELD`, las ventanillas de custodia en `REAR_WINDOW` y las matrículas
  en `BODY`.
- `COLOR_0` (RGBA en bytes normalizados) lleva la oclusión y los matices de cada pieza; en `SHADOW`, su alfa es el perfil de la sombra:
  0,74 hasta el 70 % del óvalo y caída suave hasta el borde, con una mancha más oscura bajo cada rueda.
- Ejes glTF: +Y arriba, +Z delante, +X a la izquierda del conductor. Metros.
- Un único buffer embebido: sin `uri`, imágenes, texturas, cámaras ni animaciones. Extensiones solo en materiales:
  `KHR_materials_clearcoat` y `KHR_materials_unlit`. `asset.generator` = `kia-connect car-model v2`.
- Límites: 1 MiB (1 048 576 B), 40 000 triángulos y 30 nodos. Lo comprueba `CarModelGlbTest`.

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

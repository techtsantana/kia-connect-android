"""Genera app/src/main/res/raw/car_v1.glb: un SUV compacto genérico para la vista 3D de Inicio (#27, #30).

Obra original del repositorio (MIT). Las cotas son redondas e inventadas, dentro de lo normal en un SUV compacto; no
representa ningún modelo real ni sigue planos, fotos, escaneos ni modelos ajenos. Solo biblioteca estándar, sin red.

Determinista: solo se usan sumas, productos, divisiones y raíces cuadradas (exactas según IEEE 754 en cualquier
sistema; el seno y el coseno son propios), los números se redondean antes de empaquetarlos y el JSON va con claves en
orden fijo.

Cómo se hace la forma: la carrocería es una función implícita F(x, y, z) (negativa dentro), suma de curvas suaves y
mezclas redondeadas. Una caja de rayos la muestrea y cada panel (puertas, capó, cristales, faros...) se recorta de esa
piel con una curva propia, así que las juntas siguen la superficie. Solo se calcula la mitad izquierda; la derecha es
su reflejo.

Uso:
    python -I tools/car-model/generate_car_glb.py --out app/src/main/res/raw/car_v1.glb
    python -I tools/car-model/generate_car_glb.py --check app/src/main/res/raw/car_v1.glb

Ejes glTF: +Y arriba, +Z delante, +X a la izquierda del conductor. Metros.
"""

import argparse
import hashlib
import json
import math
import struct
import sys

GENERATOR = "kia-connect car-model v2"

# ---------------------------------------------------------------------------------------------------------------
# Cotas (m), redondas e inventadas.
# ---------------------------------------------------------------------------------------------------------------

LENGTH = 4.40
WIDTH = 1.85
HEIGHT = 1.62
WHEEL_BASE = 2.65
AXLE_FRONT = 1.35
AXLE_REAR = AXLE_FRONT - WHEEL_BASE
TRACK = 1.58
WHEEL_R = 0.355
TIRE_WIDTH = 0.225
RIM_R = 0.250
CLEARANCE = 0.18
ARCH_R = 0.405
CLADDING_R = 0.462
SEAM = 0.008
STEP = 0.012

NODE_ORDER = [
    "HOOD", "TRUNK", "SUNROOF",
    "DOOR_FRONT_LEFT", "DOOR_FRONT_RIGHT", "DOOR_REAR_LEFT", "DOOR_REAR_RIGHT",
    "WINDOW_FRONT_LEFT", "WINDOW_FRONT_RIGHT", "WINDOW_REAR_LEFT", "WINDOW_REAR_RIGHT",
    "TIRE_FRONT_LEFT", "TIRE_FRONT_RIGHT", "TIRE_REAR_LEFT", "TIRE_REAR_RIGHT",
    "BODY", "ROOF", "WINDSHIELD", "REAR_WINDOW",
    "RIM_FRONT_LEFT", "RIM_FRONT_RIGHT", "RIM_REAR_LEFT", "RIM_REAR_RIGHT",
    "LAMP_FRONT", "LAMP_REAR", "TRIM", "MIRROR_LEFT", "MIRROR_RIGHT", "INTERIOR", "SHADOW",
]
SIDED = ("DOOR_FRONT", "DOOR_REAR", "WINDOW_FRONT", "WINDOW_REAR", "TIRE_FRONT", "TIRE_REAR", "RIM_FRONT", "RIM_REAR",
         "MIRROR")


# ---------------------------------------------------------------------------------------------------------------
# Matemáticas deterministas.
# ---------------------------------------------------------------------------------------------------------------

PI = 3.141592653589793


def q(value, digits=5):
    v = round(value, digits)
    return 0.0 if v == 0 else v


def f32(value):
    return struct.unpack("<f", struct.pack("<f", value))[0]


def sincos(a):
    """Seno y coseno por serie de Taylor en [-pi, pi]; no dependen de la biblioteca del sistema."""
    while a > PI:
        a -= 2 * PI
    while a < -PI:
        a += 2 * PI
    a /= 8.0
    a2 = a * a
    s = a * (1 - a2 / 6 * (1 - a2 / 20 * (1 - a2 / 42 * (1 - a2 / 72))))
    c = 1 - a2 / 2 * (1 - a2 / 12 * (1 - a2 / 30 * (1 - a2 / 56 * (1 - a2 / 90))))
    for _ in range(3):
        s, c = 2 * s * c, c * c - s * s
    return s, c


def clamp(x, lo, hi):
    return lo if x < lo else hi if x > hi else x


def ease(t):
    """Escalón suave con primera y segunda derivadas nulas en los extremos."""
    if t <= 0.0:
        return 0.0
    if t >= 1.0:
        return 1.0
    return t * t * t * (t * (t * 6 - 15) + 10)


def smax(a, b, k):
    """Máximo con la arista redondeada (mezcla cúbica de anchura k)."""
    m = a if a > b else b
    h = k - abs(a - b)
    if h <= 0.0:
        return m
    h /= k
    return m + h * h * h * k / 6


def smin(a, b, k):
    return -smax(-a, -b, k)


def norm3(x, y, z):
    length = math.sqrt(x * x + y * y + z * z)
    if length < 1e-12:
        return (0.0, 1.0, 0.0)
    return (x / length, y / length, z / length)


def cross(a, b):
    return (a[1] * b[2] - a[2] * b[1], a[2] * b[0] - a[0] * b[2], a[0] * b[1] - a[1] * b[0])


def sub(a, b):
    return (a[0] - b[0], a[1] - b[1], a[2] - b[2])


def dot(a, b):
    return a[0] * b[0] + a[1] * b[1] + a[2] * b[2]


def spline(points):
    """Spline cúbica natural por los puntos (t, valor), con prolongación recta fuera del rango."""
    ts = [p[0] for p in points]
    vs = [p[1] for p in points]
    n = len(ts)
    h = [ts[i + 1] - ts[i] for i in range(n - 1)]
    m = [0.0] * n
    cp = [0.0] * n
    dp = [0.0] * n
    for i in range(1, n - 1):
        rhs = 6 * ((vs[i + 1] - vs[i]) / h[i] - (vs[i] - vs[i - 1]) / h[i - 1])
        den = 2 * (h[i - 1] + h[i]) - h[i - 1] * cp[i - 1]
        cp[i] = h[i] / den
        dp[i] = (rhs - h[i - 1] * dp[i - 1]) / den
    for i in range(n - 2, 0, -1):
        m[i] = dp[i] - cp[i] * m[i + 1]
    slope0 = (vs[1] - vs[0]) / h[0] - h[0] * (2 * m[0] + m[1]) / 6
    slope1 = (vs[-1] - vs[-2]) / h[-1] + h[-1] * (2 * m[-1] + m[-2]) / 6

    def value(t):
        if t <= ts[0]:
            return vs[0] + slope0 * (t - ts[0])
        if t >= ts[-1]:
            return vs[-1] + slope1 * (t - ts[-1])
        i = 0
        while t > ts[i + 1]:
            i += 1
        a = (ts[i + 1] - t) / h[i]
        b = 1 - a
        return a * vs[i] + b * vs[i + 1] + ((a * a * a - a) * m[i] + (b * b * b - b) * m[i + 1]) * h[i] * h[i] / 6

    return value


# ---------------------------------------------------------------------------------------------------------------
# Carrocería: curvas de forma y función implícita. x siempre >= 0 (mitad izquierda).
# ---------------------------------------------------------------------------------------------------------------

# Media anchura del lateral según la altura: bajos metidos, puerta algo cóncava y hombro marcado.
SIDE = spline([(0.10, 0.826), (0.22, 0.856), (0.34, 0.873), (0.50, 0.882), (0.66, 0.887), (0.82, 0.890),
               (0.92, 0.884), (1.02, 0.864), (1.12, 0.820), (1.22, 0.765)])
# Estrechamiento en planta hacia las puntas.
PLAN = spline([(-2.3, -0.075), (-1.9, -0.028), (-1.3, -0.002), (0.0, 0.0), (1.3, -0.004), (1.8, -0.035), (2.3, -0.10)])
# Perfil del frontal y de la trasera (z según la altura).
NOSE = spline([(0.10, 2.00), (0.22, 2.115), (0.36, 2.170), (0.54, 2.182), (0.70, 2.178), (0.86, 2.145), (0.98, 2.085),
               (1.12, 1.97)])
TAIL = spline([(0.10, 2.03), (0.22, 2.115), (0.38, 2.170), (0.52, 2.180), (0.66, 2.168), (0.84, 2.150), (1.02, 2.110),
               (1.18, 2.040), (1.36, 1.930), (1.55, 1.800), (1.70, 1.70)])
# Altura de la chapa superior en el eje: capó, y base de la cabina.
DECK = spline([(-2.3, 1.07), (-1.8, 1.09), (-1.0, 1.09), (0.0, 1.085), (1.0, 1.112), (1.4, 1.094), (1.8, 1.045),
               (2.1, 0.960), (2.3, 0.87)])
# Cabina: media anchura según la altura, línea del parabrisas (z según altura) y techo (altura según z).
CABIN = spline([(0.90, 0.800), (1.05, 0.782), (1.20, 0.742), (1.35, 0.694), (1.50, 0.640), (1.62, 0.590)])
SCREEN = spline([(0.95, 1.41), (1.11, 1.15), (1.24, 0.930), (1.37, 0.695), (1.51, 0.405), (1.62, 0.15)])
ROOFLINE = spline([(-2.1, 1.455), (-1.5, 1.545), (-0.9, 1.602), (-0.35, 1.618), (0.1, 1.602), (0.5, 1.548),
                   (1.0, 1.42)])
# Borde superior de la moldura negra de bajos.
SILL = spline([(-2.3, 0.415), (-1.9, 0.40), (-1.3, 0.345), (-0.6, 0.325), (0.6, 0.325), (1.3, 0.325), (1.9, 0.315),
               (2.3, 0.315)])


def wheel_distance(y, z):
    dz = z - (AXLE_FRONT if z > 0.025 else AXLE_REAR)
    dy = y - WHEEL_R
    return math.sqrt(dz * dz + dy * dy)


def cladding(y, z):
    """Negativa en la moldura negra (pasos de rueda y bajos)."""
    return smin(wheel_distance(y, z) - CLADDING_R, y - SILL(z), 0.09)


def body_field(x, y, z, raised=True):
    lift = 0.010 * (1 - ease(cladding(y, z) / STEP)) if raised and y < 0.95 else 0.0
    x2 = x * x
    x6 = x2 * x2 * x2
    side = x - SIDE(y) - PLAN(z) - lift
    if y < 1.15:
        side -= 0.024 * (1 - ease((wheel_distance(y, z) - 0.44) / 0.30))
        # Bajo de puerta metido entre las ruedas: una arista limpia que recoge la luz.
        if -0.95 < z < 1.0:
            scoop = ease((z + 0.95) / 0.45) * ease((1.0 - z) / 0.45)
            side += 0.012 * scoop * ease((0.625 - y) / 0.06) * ease((y - 0.34) / 0.26)
    shelf = 0.018 * (1 - ease((y - 0.610) / 0.055))
    front = z - NOSE(y) + 0.012 + 0.075 * x2 + 0.16 * x6 - lift - shelf
    rear = -z - TAIL(y) + 0.006 + 0.055 * x2 + 0.13 * x6 - lift - shelf
    bulge = 0.013 * (1 - ease((x - 0.40) / 0.16)) * ease((z - 0.8) / 0.4)
    top = y - DECK(z) + 0.095 * x2 - bulge
    lower = smax(smax(side, front, 0.26), rear, 0.22)
    lower = smax(lower, top, 0.11)
    lower = smax(lower, CLEARANCE - y, 0.05)
    if y < 0.90:
        return lower
    taper = 0.0
    if z > 0.1:
        taper = 0.050 * (z - 0.1) * (z - 0.1)
    elif z < -0.9:
        taper = 0.055 * (z + 0.9) * (z + 0.9)
    c_side = x - CABIN(y) + taper
    c_screen = 0.55 * (z - SCREEN(y) + 0.17 * x2)
    c_roof = y - ROOFLINE(z) + 0.085 * x2
    cabin = smax(c_side, c_roof, 0.13)
    cabin = smax(cabin, c_screen, 0.10)
    cabin = smax(cabin, 0.9 * rear, 0.13)
    return smin(lower, cabin, 0.045)


def body_normal(p):
    # Sin el escalón de la moldura, para que su canto no ensucie el sombreado.
    e = 0.0015
    x, y, z = p
    gx = body_field(x + e, y, z, False) - body_field(abs(x - e), y, z, False)
    gy = body_field(x, y + e, z, False) - body_field(x, y - e, z, False)
    gz = body_field(x, y, z + e, False) - body_field(x, y, z - e, False)
    if x < 1e-9:
        gx = 0.0
    return norm3(gx, gy, gz)


# Caja de rayos: cada rayo sale del núcleo (losa interior) hacia un punto de la caja exterior.
CORE_X, CORE_Y, CORE_Z = 0.36, 0.70, (-1.15, 1.45)
BOX_X, BOX_Y, BOX_Z = 1.15, (-0.75, 1.80), (-2.60, 2.60)


def cast(target):
    ox = clamp(target[0], 0.0, CORE_X)
    oz = clamp(target[2], CORE_Z[0], CORE_Z[1])
    dx, dy, dz = target[0] - ox, target[1] - CORE_Y, target[2] - oz

    def at(t):
        return body_field(ox + dx * t, CORE_Y + dy * t, oz + dz * t)

    hi, f_hi = 1.0, 1.0
    lo, f_lo = 0.0, -1.0
    t = 1.0
    while t > 0.0:
        t -= 0.0625
        f = at(t)
        if f < 0:
            lo, f_lo = t, f
            break
        hi, f_hi = t, f
    if f_hi == 1.0:
        f_hi = at(hi)
    side = 0
    for _ in range(40):
        t = (lo * f_hi - hi * f_lo) / (f_hi - f_lo)
        f = at(t)
        if abs(f) < 1e-9 or hi - lo < 1e-10:
            break
        if f < 0:
            lo, f_lo = t, f
            if side == -1:
                f_hi *= 0.5
            side = -1
        else:
            hi, f_hi = t, f
            if side == 1:
                f_lo *= 0.5
            side = 1
    return (ox + dx * t, CORE_Y + dy * t, oz + dz * t)


# ---------------------------------------------------------------------------------------------------------------
# Contornos de los paneles: funciones negativas dentro, en metros aproximados.
# ---------------------------------------------------------------------------------------------------------------

def polygon(points, k):
    """Polígono convexo con esquinas redondeadas; vértices en sentido antihorario."""
    edges = []
    for i, (ax, ay) in enumerate(points):
        bx, by = points[(i + 1) % len(points)]
        ex, ey = bx - ax, by - ay
        length = math.sqrt(ex * ex + ey * ey)
        nx, ny = ey / length, -ex / length
        edges.append((nx, ny, nx * ax + ny * ay))

    def value(u, v):
        nx, ny, d = edges[0]
        f = nx * u + ny * v - d
        for nx, ny, d in edges[1:]:
            f = smax(f, nx * u + ny * v - d, k)
        return f

    return value


def belt(z):
    return 1.062 - 0.016 * z


# Vista lateral (z, y).
GLASS_SIDE = polygon([(-1.58, 1.085), (0.93, 1.045), (0.25, 1.485), (-0.40, 1.505), (-1.36, 1.440)], 0.07)
DOOR_FRONT = polygon([(-0.272, 0.10), (0.800, 0.10), (0.925, 1.15), (-0.272, 1.15)], 0.03)
DOOR_REAR = polygon([(-1.10, 0.10), (-0.280, 0.10), (-0.280, 1.15), (-1.10, 1.15)], 0.03)


def f_daylight(p):
    return max(GLASS_SIDE(p[2], p[1]), belt(p[2]) - p[1])


def f_window_front(p):
    return smax(f_daylight(p) + 0.018, -0.235 - p[2], 0.02)


def f_window_rear(p):
    return smax(smax(f_daylight(p) + 0.018, p[2] + 0.300, 0.02), -1.115 - p[2], 0.02)


def f_window_quarter(p):
    return smax(f_daylight(p) + 0.018, p[2] + 1.150, 0.02)


def f_door_front(p):
    return max(DOOR_FRONT(p[2], p[1]), p[1] - belt(p[2]) + 0.002)


def f_door_rear(p):
    arch = 0.515 - wheel_distance(p[1], p[2])
    return max(smax(DOOR_REAR(p[2], p[1]), arch, 0.05), p[1] - belt(p[2]) + 0.002)


# Vista superior (x, z).
def f_hood(p):
    x, y, z = p
    f = smax(x - 0.735 + 0.05 * (z - 1.0), z - 2.045 + 0.20 * x * x, 0.10)
    f = smax(f, 1.180 - 0.21 * x * x - z, 0.05)
    return max(f, 0.75 - y)


def f_cowl(p):
    x, y, z = p
    f = max(x - 0.735, z - 1.180 + 0.21 * x * x)
    return max(f, y - 1.152 + 0.10 * x * x, 0.985 - z)


def f_roof(p):
    x, y, z = p
    f = smax(x - 0.520, z - 0.215 + 0.17 * x * x, 0.05)
    return max(smax(f, -1.585 - z, 0.05), 1.40 - y)


def f_sunroof(p):
    x, y, z = p
    f = smax(smax(x - 0.43, z - 0.06 + 0.12 * x * x, 0.12), -1.02 - z, 0.12)
    return max(f, 1.40 - y)


# Vistas delantera y trasera (x, y).
def f_windshield(p):
    x, y, z = p
    f = smax(x - 0.705 + 0.36 * (y - 1.12), y - 1.530 + 0.07 * x * x, 0.08)
    return max(smax(f, 1.152 - 0.10 * x * x - y, 0.04), -z)


def box(u, v, cu, cv, hu, hv, k):
    return smax(abs(u - cu) - hu, abs(v - cv) - hv, k)


def f_tailgate(p):
    x, y, z = p
    f = smax(x - 0.700, x - 0.700 + 0.34 * (y - 1.02), 0.05)
    f = smax(f, y - 1.60, 0.05)
    return max(smax(f, 0.635 - y, 0.10), z + 1.55)


def f_rear_glass(p):
    x, y, z = p
    f = smax(x - 0.610 + 0.34 * (y - 1.12), y - 1.462 + 0.05 * x * x, 0.09)
    return max(smax(f, 1.135 - y, 0.09), z + 1.55)


def f_lamp_rear(p):
    x, y, z = p
    f = smax(y - 1.012, 0.893 - y, 0.05)
    return smax(smax(f, 0.410 - x, 0.10), z + 1.880, 0.05)


def lamp_top(x):
    return 0.905 + 0.020 * x


def f_lamp_housing(p):
    x, y, z = p
    f = smax(y - lamp_top(x), 0.800 + 0.04 * (0.9 - x) - y, 0.045)
    return smax(smax(f, 0.440 - x, 0.045), 1.755 - z, 0.045)


def f_arch(p):
    return wheel_distance(p[1], p[2]) - ARCH_R


def f_cladding(p):
    return cladding(p[1], p[2])


def grown(f, d):
    return lambda p: f(p) - d


# (función, corte) en orden: todas las curvas por las que se parte la piel.
CUTS = [f_arch, f_cladding, grown(f_cladding, STEP), f_daylight, grown(f_daylight, 0.006), f_window_front,
        f_window_rear, f_window_quarter, f_door_front, grown(f_door_front, SEAM), f_door_rear,
        grown(f_door_rear, SEAM), f_hood, grown(f_hood, SEAM), f_cowl, f_windshield, grown(f_windshield, 0.012),
        f_roof, grown(f_roof, 0.007), f_sunroof, grown(f_sunroof, 0.010), f_tailgate, grown(f_tailgate, SEAM),
        f_rear_glass, grown(f_rear_glass, 0.012),
        f_lamp_rear, grown(f_lamp_rear, 0.007), f_lamp_housing, grown(f_lamp_housing, 0.007)]


def owner_of(p):
    """Pieza a la que pertenece un trozo de piel. None = se descarta (hueco de la rueda)."""
    if f_arch(p) < 0:
        return None
    if f_lamp_housing(p) < 0:
        return "HOUSING"
    if f_lamp_rear(p) < 0:
        return "LAMP_REAR"
    if f_lamp_housing(p) < 0.007 or f_lamp_rear(p) < 0.007:
        return "SEAM"
    if f_cladding(p) < STEP:
        return "TRIM"
    if f_window_front(p) < 0:
        return "WINDOW_FRONT"
    if f_window_rear(p) < 0:
        return "WINDOW_REAR"
    if f_window_quarter(p) < 0:
        return "REAR_WINDOW"
    if f_daylight(p) < 0.006:
        return "FRAME"
    if f_door_front(p) < 0:
        return "DOOR_FRONT"
    if f_door_rear(p) < 0:
        return "DOOR_REAR"
    if f_door_front(p) < SEAM or f_door_rear(p) < SEAM:
        return "SEAM"
    if f_windshield(p) < 0:
        return "WINDSHIELD"
    if f_windshield(p) < 0.012 or f_cowl(p) < 0:
        return "FRAME"
    if f_hood(p) < 0:
        return "HOOD"
    if f_hood(p) < SEAM:
        return "SEAM"
    if f_sunroof(p) < 0:
        return "SUNROOF"
    if f_sunroof(p) < 0.010:
        return "SEAM"
    if f_roof(p) < 0:
        return "ROOF"
    if f_roof(p) < 0.007:
        return "SEAM"
    if f_rear_glass(p) < 0:
        return "REAR_WINDOW"
    if f_rear_glass(p) < 0.012:
        return "FRAME"
    if f_tailgate(p) < 0:
        return "TRUNK"
    if f_tailgate(p) < SEAM:
        return "SEAM"
    return "BODY"


# ---------------------------------------------------------------------------------------------------------------
# Mallas.
# ---------------------------------------------------------------------------------------------------------------

def is_sliver(a, b, c, normal):
    """Triángulo casi sin área, o de canto respecto de la superficie."""
    n = cross(sub(b, a), sub(c, a))
    longest = max(dot(sub(b, a), sub(b, a)), dot(sub(c, b), sub(c, b)), dot(sub(a, c), sub(a, c)))
    facing = dot(n, normal)
    return dot(n, n) < 1e-4 * longest * longest or facing * facing < 0.03 * dot(n, n)


class Mesh:
    def __init__(self):
        self.positions = []
        self.normals = []
        self.colors = []
        self.indices = []
        self._index = {}

    def vertex(self, position, normal, shade=1.0, alpha=1.0):
        p = tuple(q(c) for c in position)
        n = tuple(q(c, 3) for c in normal)
        s = int(clamp(shade, 0.0, 1.0) * 255 + 0.5)
        key = (p, n, s, int(clamp(alpha, 0.0, 1.0) * 255 + 0.5))
        if key not in self._index:
            self._index[key] = len(self.positions)
            self.positions.append(p)
            self.normals.append(n)
            self.colors.append((s, s, s, key[3]))
        return self._index[key]

    def tri(self, a, b, c):
        """Añade el triángulo orientado según las normales de sus vértices; descarta los degenerados."""
        if a == b or b == c or a == c:
            return
        pa, pb, pc = self.positions[a], self.positions[b], self.positions[c]
        n = cross(sub(pb, pa), sub(pc, pa))
        if dot(n, n) < 1.6e-15:
            return
        na, nb, nc = self.normals[a], self.normals[b], self.normals[c]
        if dot(n, (na[0] + nb[0] + nc[0], na[1] + nb[1] + nc[1], na[2] + nb[2] + nc[2])) < 0:
            b, c = c, b
        self.indices.extend((a, b, c))

    def fan(self, ids):
        """Triangula un polígono convexo cortando por la diagonal más corta."""
        ids = list(ids)
        while len(ids) > 3:
            best, at = None, 0
            for i in range(len(ids)):
                a, b, c, e = (self.positions[ids[k % len(ids)]] for k in (i - 1, i, i + 1, i + 2))
                up = self.normals[ids[i]]
                d = sub(a, c)
                d = dot(d, d)
                # Un vértice casi alineado con sus vecinos no puede formar triángulo solo: saldría una esquirla de canto.
                if is_sliver(a, b, c, up) or (len(ids) == 4 and is_sliver(a, c, e, up)):
                    d += 1.0
                if best is None or d < best - 1e-9:
                    best, at = d, i
            if best >= 1.0:
                self.star(ids)
                return
            self.tri(ids[at - 1], ids[at], ids[(at + 1) % len(ids)])
            del ids[at]
        if len(ids) == 3:
            self.tri(ids[0], ids[1], ids[2])

    def star(self, ids):
        """Abanico desde el centro, para los polígonos que no se dejan partir sin esquirlas."""
        count = len(ids)
        center, normal = [0.0] * 3, [0.0] * 3
        shade = 0.0
        for i in ids:
            shade += self.colors[i][0] / 255 / count
            for k in range(3):
                center[k] += self.positions[i][k] / count
                normal[k] += self.normals[i][k] / count
        middle_id = self.vertex(center, norm3(*normal), shade)
        for k in range(count):
            self.tri(ids[k - 1], ids[k], middle_id)

    def grid(self, rows, closed=False):
        """Une filas de vértices ya creados."""
        for r0, r1 in zip(rows, rows[1:]):
            count = len(r0)
            for i in range(count if closed else count - 1):
                j = (i + 1) % count
                self.tri(r0[i], r0[j], r1[i])
                self.tri(r1[i], r0[j], r1[j])


def mirrored(p):
    return (-p[0], p[1], p[2])


class Half:
    """Pieza de la mitad izquierda; al terminar se reparte entre la izquierda y su reflejo."""

    def __init__(self, meshes):
        self.meshes = meshes

    def polygon(self, name, points):
        """points: lista de (posición, normal, sombreado)."""
        for mirror in (False, True):
            node = name
            if name in SIDED:
                node = name + ("_RIGHT" if mirror else "_LEFT")
            mesh = self.meshes[node]
            ids = []
            for p, n, shade in points:
                if mirror:
                    p, n = mirrored(p), mirrored(n)
                i = mesh.vertex(p, n, shade)
                if i not in ids:
                    ids.append(i)
            if len(ids) >= 3:
                mesh.fan(ids)


class Skin:
    """Vértices de la piel de la carrocería, con los cortes compartidos entre celdas vecinas."""

    def __init__(self):
        self.targets = []
        self.points = []
        self.normals = {}
        self.grid_index = {}
        self.cut_index = {}
        self.values = {}

    def add(self, target):
        self.targets.append(target)
        self.points.append(cast(target))
        return len(self.points) - 1

    def at(self, target):
        key = tuple(q(c, 6) for c in target)
        if key not in self.grid_index:
            self.grid_index[key] = self.add(key)
        return self.grid_index[key]

    def normal(self, i):
        if i not in self.normals:
            self.normals[i] = body_normal(self.points[i])
        return self.normals[i]

    def value(self, i, c):
        key = (i, c)
        if key not in self.values:
            v = CUTS[c](self.points[i])
            self.values[key] = 0.0 if abs(v) < 4e-4 else v
        return self.values[key]

    def cut(self, a, b, c):
        """Punto de la arista a-b donde el corte c vale cero, sobre la superficie."""
        if a > b:
            a, b = b, a
        key = (a, b, c)
        if key in self.cut_index:
            return self.cut_index[key]
        ta, tb = self.targets[a], self.targets[b]
        lo, hi = 0.0, 1.0
        f_lo, f_hi = self.value(a, c), self.value(b, c)
        s = 0.5
        for turn in range(24):
            s = clamp((lo * f_hi - hi * f_lo) / (f_hi - f_lo), lo + 0.03 * (hi - lo), hi - 0.03 * (hi - lo))
            if turn % 3 == 2:
                s = (lo + hi) / 2
            f = CUTS[c](cast(tuple(ta[k] + (tb[k] - ta[k]) * s for k in range(3))))
            if abs(f) < 2e-5:
                break
            if (f < 0) == (f_lo < 0):
                lo, f_lo = s, f
            else:
                hi, f_hi = s, f
        i = self.add(tuple(ta[k] + (tb[k] - ta[k]) * s for k in range(3)))
        self.values[(i, c)] = 0.0
        self.cut_index[key] = i
        return i

    def split(self, poly, c):
        vals = [self.value(i, c) for i in poly]
        if min(vals) >= 0 or max(vals) <= 0:
            return [poly]
        inside, outside = [], []
        for k in range(len(poly)):
            a, va = poly[k], vals[k]
            b, vb = poly[(k + 1) % len(poly)], vals[(k + 1) % len(poly)]
            if va <= 0:
                inside.append(a)
            if va >= 0:
                outside.append(a)
            if va * vb < 0:
                m = self.cut(a, b, c)
                inside.append(m)
                outside.append(m)
        return [p for p in (inside, outside) if len(p) >= 3]


def steps(points):
    """[(valor, tramos hasta el siguiente)...] -> lista de valores."""
    out = []
    for (a, n), (b, _) in zip(points, points[1:]):
        for i in range(n):
            out.append(a + (b - a) * i / n)
    out.append(points[-1][0])
    return out


GRID_X = steps([(0.0, 4), (0.50, 9), (BOX_X, 0)])
GRID_Y = steps([(BOX_Y[0], 4), (0.08, 2), (0.30, 5), (0.58, 12), (1.15, 7), (BOX_Y[1], 0)])
GRID_Z = steps([(BOX_Z[0], 6), (-1.95, 10), (-1.15, 16), (0.20, 15), (1.45, 7), (1.95, 6), (BOX_Z[1], 0)])


def occlusion(p, n):
    """Oclusión ambiental horneada: bajos, caras que miran al suelo y bordes de los pasos de rueda."""
    ao = 0.62 + 0.38 * ease((p[1] - 0.10) / 0.45)
    ao *= 1 - 0.40 * clamp(-n[1], 0.0, 1.0)
    if p[1] < 1.0 and p[0] > 0.6:
        ao *= 0.80 + 0.20 * ease((wheel_distance(p[1], p[2]) - ARCH_R) / 0.10)
    return ao


def middle(a, b):
    return tuple(q((a[k] + b[k]) / 2, 6) for k in range(3))


def quarter(face):
    a, b, c, d = face
    ab, bc, cd, da = middle(a, b), middle(b, c), middle(c, d), middle(d, a)
    m = middle(ab, cd)
    return [[a, ab, m, da], [ab, b, bc, m], [m, bc, c, cd], [da, m, cd, d]]


def pieces(skin, face):
    """Recorta una celda por todas las curvas: [(pieza, vértices, centro)...]."""
    polys = [[skin.at(t) for t in face]]
    for c in range(len(CUTS)):
        polys = [part for poly in polys for part in skin.split(poly, c)]
    out = []
    for poly in polys:
        center = [0.0, 0.0, 0.0]
        for i in poly:
            for k in range(3):
                center[k] += skin.points[i][k] / len(poly)
        out.append((owner_of(center), poly, center))
    return out


def delicate(p):
    """Zonas con curvas muy cerradas: esquinas de los paragolpes, pilotos y extremos de los montantes de las ventanillas."""
    x, y, z = p
    if x > 0.68 and 0.29 < y < 0.40 and (1.74 < z < 2.11 or -1.90 < z < -1.70):
        return True
    if 0.36 < x < 0.50 and 0.95 < y < 1.04 and z < -1.9:
        return True
    return x > 0.5 and y > 1.42 and abs(z + 1.13) < 0.05 and y < 1.52


def loses_corner(skin, face):
    """True si dentro de la celda asoma una pieza que los cortes de sus bordes no ven (la esquina de un panel)."""
    corners = [skin.points[skin.at(t)] for t in face]
    if any(delicate(p) for p in corners):
        return True
    seen = {}
    for i in range(1, 8):
        for j in range(1, 8):
            u, v = i / 8, j / 8
            w = ((1 - u) * (1 - v), u * (1 - v), u * v, (1 - u) * v)
            owner = owner_of([w[0] * corners[0][k] + w[1] * corners[1][k] + w[2] * corners[2][k]
                              + w[3] * corners[3][k] for k in range(3)])
            seen[owner] = seen.get(owner, 0) + 1
    if len(seen) == 1:
        return False
    found = {owner for owner, _, _ in pieces(skin, face)}
    return any(count >= 2 and owner not in found for owner, count in seen.items())


def build_skin(half):
    skin = Skin()
    faces = []
    for z0, z1 in zip(GRID_Z, GRID_Z[1:]):
        for y0, y1 in zip(GRID_Y, GRID_Y[1:]):
            faces.append([(BOX_X, y0, z0), (BOX_X, y1, z0), (BOX_X, y1, z1), (BOX_X, y0, z1)])
        for x0, x1 in zip(GRID_X, GRID_X[1:]):
            faces.append([(x0, BOX_Y[1], z0), (x0, BOX_Y[1], z1), (x1, BOX_Y[1], z1), (x1, BOX_Y[1], z0)])
    for z in BOX_Z:
        for y0, y1 in zip(GRID_Y, GRID_Y[1:]):
            for x0, x1 in zip(GRID_X, GRID_X[1:]):
                faces.append([(x0, y0, z), (x1, y0, z), (x1, y1, z), (x0, y1, z)])
    cells = []
    halves = set()
    for face in faces:
        if loses_corner(skin, face):
            cells.extend(quarter(face))
            for i in range(4):
                halves.add(middle(face[i], face[(i + 1) % 4]))
        else:
            cells.append(face)
    for face in cells:
        # Si la celda vecina está partida, su vértice de mitad de arista también entra aquí: sin grietas.
        whole = []
        for i in range(4):
            m = middle(face[i], face[(i + 1) % 4])
            whole += [face[i], m] if m in halves else [face[i]]
        for owner, poly, center in pieces(skin, whole):
            # La panza plana la pone build_underbody con cuatro caras.
            if owner is not None and center[1] > CLEARANCE + 0.006:
                emit_skin(half, owner, [(skin.points[i], skin.normal(i)) for i in poly], center)


def normal_up(verts):
    return max(n[1] for _, n in verts)


TRIM_SHADES = {"TRIM": 1.0, "SEAM": 0.10, "FRAME": 0.35}


def emit_skin(half, owner, verts, center):
    glass = owner in ("WINDSHIELD", "REAR_WINDOW", "SUNROOF", "WINDOW_FRONT", "WINDOW_REAR")
    if owner in TRIM_SHADES:
        shade = TRIM_SHADES[owner]
        half.polygon("TRIM", [(p, n, shade * occlusion(p, n)) for p, n in verts])
    elif owner == "HOUSING":
        # Tulipa oscura brillante sobre un fondo negro: el mismo cristal decorativo que el parabrisas.
        half.polygon("WINDSHIELD", [(p, n, 1.0) for p, n in verts])
        half.polygon("INTERIOR", [(offset(p, n, -0.012), n, 1.0) for p, n in verts])
    elif owner == "LAMP_REAR":
        half.polygon(owner, [(p, n, 0.38) for p, n in verts])
    elif glass:
        half.polygon(owner, [(p, n, 1.0) for p, n in verts])
    else:
        half.polygon(owner, [(p, n, occlusion(p, n)) for p, n in verts])
    if owner == "REAR_WINDOW":
        # Fondo oscuro tras la luneta y las ventanillas fijas traseras.
        half.polygon("INTERIOR", [(offset(p, n, -0.010), n, 0.6) for p, n in verts])
    if center[1] > 1.12 and owner in ("BODY", "TRUNK", "FRAME") and normal_up(verts) < 0.80:
        # Forro interior oscuro de montantes y techo.
        half.polygon("INTERIOR", [(offset(p, n, -0.022), (-n[0], -n[1], -n[2]), 0.8) for p, n in verts])


def offset(p, n, d):
    return (max(0.0, p[0] + n[0] * d), p[1] + n[1] * d, p[2] + n[2] * d)


# ---------------------------------------------------------------------------------------------------------------
# Piezas sueltas.
# ---------------------------------------------------------------------------------------------------------------

def rounded_block(half, name, center, size, shade=1.0, tilt=0.0, rows=8, columns=14, shade_of=None):
    """Bloque redondeado (superelipsoide de grado 4), entero en la mitad izquierda. tilt: giro alrededor de X."""
    st, ct = sincos(tilt)

    def point(i, j):
        sa, ca = sincos(PI * i / rows - PI / 2)
        sb, cb = sincos(2 * PI * (j % columns) / columns)
        d = (ca * cb, sa, ca * sb)
        if i in (0, rows):
            d = (0.0, sa, 0.0)
        x4, y4, z4 = (c * c * c * c for c in d)
        t = 1 / math.sqrt(math.sqrt(x4 + y4 + z4))
        u = [c * t for c in d]
        n = norm3(*(u[k] * u[k] * u[k] / size[k] for k in range(3)))
        p = [u[k] * size[k] for k in range(3)]
        p = (center[0] + p[0], center[1] + p[1] * ct - p[2] * st, center[2] + p[1] * st + p[2] * ct)
        n = (n[0], n[1] * ct - n[2] * st, n[1] * st + n[2] * ct)
        return p, n

    for i in range(rows):
        for j in range(columns):
            quad = [point(i, j), point(i, j + 1), point(i + 1, j + 1), point(i + 1, j)]
            dark = shade
            if shade_of is not None:
                dark = shade_of([p for p, _ in quad], [n for _, n in quad])
            half.polygon(name, [(p, n, dark) for p, n in quad])


def on_body(x, y, front):
    """Punto de la carrocería visto de frente (o por detrás) en (x, y), con su normal."""
    lo, hi = (1.5, 2.4) if front else (-1.5, -2.4)
    for _ in range(40):
        mid = (lo + hi) / 2
        if body_field(x, y, mid) < 0:
            lo = mid
        else:
            hi = mid
    p = (x, y, lo)
    return p, body_normal(p)


def patch(half, name, front, xs, low, high, lift, shade, rows=2, round_end=0.0):
    """Pieza fina pegada a la carrocería entre las alturas low(x) y high(x); round_end redondea el extremo exterior."""
    lines = []
    for x in xs:
        a, b = low(x), high(x)
        if round_end > 0:
            t = clamp((x - (xs[-1] - round_end)) / round_end, 0.0, 1.0)
            cut = (1 - math.sqrt(max(0.0, 1 - t * t))) * min(round_end, (b - a) / 2 * 0.98)
            a, b = a + cut, b - cut
        line = []
        for k in range(rows + 1):
            p, n = on_body(x, a + (b - a) * k / rows, front)
            line.append(((p[0] + (n[0] * lift if x > 0 else 0.0), p[1] + n[1] * lift, p[2] + n[2] * lift), n, shade))
        lines.append(line)
    for l0, l1 in zip(lines, lines[1:]):
        for k in range(rows):
            half.polygon(name, [l0[k], l0[k + 1], l1[k + 1], l1[k]])


def level(y):
    return lambda x: y


def span(a, b, n, tail=0.0):
    """n tramos de a a b, con estaciones extra en los últimos tail metros (extremo redondeado)."""
    out = [a + (b - tail - a) * i / n for i in range(n + 1)]
    if tail > 0:
        out += [b - tail + tail * t for t in (0.3, 0.55, 0.75, 0.88, 0.96, 1.0)]
    return out


def build_details(half):
    """Boca de aire con lamas, placas lisas sin texto, y luces de los faros."""
    patch(half, "TRIM", True, span(0.0, 0.62, 10, 0.06), level(0.340), level(0.482), 0.002, 0.16, 4, 0.06)
    for y in (0.376, 0.411, 0.446):
        patch(half, "TRIM", True, span(0.0, 0.575, 8), level(y - 0.006), level(y + 0.006), 0.010, 1.0, 1)
    patch(half, "TRIM", True, span(0.0, 0.272, 6, 0.012), level(0.500), level(0.606), 0.003, 0.5, 3)
    patch(half, "BODY", True, span(0.0, 0.260, 6, 0.010), level(0.509), level(0.597), 0.008, 0.95, 2, 0.010)
    patch(half, "TRIM", False, span(0.0, 0.335, 4, 0.04), level(0.690), level(0.862), 0.002, 0.30, 4, 0.04)
    patch(half, "BODY", False, span(0.0, 0.260, 3, 0.010), level(0.722), level(0.822), 0.006, 0.95, 2, 0.010)
    # Pilotos: dos tiras claras sobre la tulipa roja oscura.
    for y in (0.922, 0.966):
        patch(half, "LAMP_REAR", False, span(0.440, 0.800, 9), level(y), level(y + 0.020), 0.002, 1.0, 1)
    patch(half, "LAMP_FRONT", True, span(0.465, 0.835, 12), lambda x: lamp_top(x) - 0.026,
          lambda x: lamp_top(x) - 0.013, 0.003, 1.0, 1)
    for x in (0.525, 0.612, 0.699):
        patch(half, "LAMP_FRONT", True, span(x, x + 0.058, 2), lambda x: 0.829 + 0.010 * x, lambda x: 0.858 + 0.010 * x,
              0.003, 1.0, 1)


def build_mirrors(half):
    def shade_of(points, normals):
        rear = min(-n[2] for n in normals)
        return 0.03 if rear > 0.80 else 1.0

    rounded_block(half, "MIRROR", (0.925, 1.138, 0.660), (0.092, 0.060, 0.056), rows=10, columns=20,
                  shade_of=shade_of)
    rounded_block(half, "TRIM", (0.840, 1.078, 0.660), (0.070, 0.016, 0.030), shade=0.6, rows=6, columns=10)


def build_spoiler(half):
    """Alerón corto: un labio que prolonga el techo sobre la luneta."""
    xs = steps([(0.0, 6), (0.45, 6), (0.575, 0)])
    section = [(0.0, 0.010), (0.10, 0.010), (0.20, 0.003), (0.265, -0.006), (0.275, -0.016), (0.255, -0.026),
               (0.14, -0.034), (0.02, -0.040)]
    rows = []
    for x in xs:
        t = x / 0.575
        t4 = t * t * t * t
        shrink = 1 - 0.55 * t4 * t4
        back = -1.640 + 0.12 * x * x
        roof = ROOFLINE(back) - 0.085 * x * x
        slope = 0.135
        row = []
        for dz, dy in section:
            row.append((x, roof + (dy - 0.004) - slope * dz * shrink - 0.026 * t4 * t4, back - dz * shrink))
        rows.append(row)
    normals = []
    for i, row in enumerate(rows):
        line = []
        for j in range(len(row)):
            a, b = row[max(0, j - 1)], row[min(len(row) - 1, j + 1)]
            c, d = rows[max(0, i - 1)][j], rows[min(len(rows) - 1, i + 1)][j]
            n = norm3(*cross(sub(d, c), sub(b, a)))
            if i == 0:
                n = norm3(0.0, n[1], n[2])
            line.append(n)
        normals.append(line)
    if normals[2][1][1] < 0:
        normals = [[(-n[0], -n[1], -n[2]) for n in line] for line in normals]
    for i in range(len(rows) - 1):
        for j in range(len(section) - 1):
            quad = [(i, j), (i, j + 1), (i + 1, j + 1), (i + 1, j)]
            half.polygon("BODY", [(rows[a][b], normals[a][b], 0.55 if normals[a][b][1] < -0.3 else 1.0)
                                  for a, b in quad])
    end = [(p, (1.0, 0.0, 0.0), 0.9) for p in rows[-1]]
    half.polygon("BODY", end)


def build_rails(half):
    """Barras de techo lisas."""
    around = 8
    stations = steps([(0.02, 3), (-0.10, 8), (-1.50, 3), (-1.62, 0)])
    rows = []
    for z in stations:
        t = min((0.02 - z) / 0.12, (z + 1.62) / 0.12)
        rise = ease(clamp(t, 0.0, 1.0))
        x = 0.575 - 0.045 * ease((-0.9 - z) / 1.0) - 0.03 * ease((z + 0.5) / 0.8)
        lo, hi = 1.2, 1.7
        for _ in range(40):
            mid = (lo + hi) / 2
            if body_field(x, mid, z) < 0:
                lo = mid
            else:
                hi = mid
        cy = lo - 0.012 + 0.034 * rise
        row = []
        for k in range(around):
            s, c = sincos(2 * PI * k / around)
            row.append(((x + 0.014 * c, cy + 0.011 * s, z), (c, s, 0.0), 0.75))
        rows.append(row)
    for r0, r1 in zip(rows, rows[1:]):
        for k in range(around):
            j = (k + 1) % around
            half.polygon("TRIM", [r0[k], r0[j], r1[j], r1[k]])


def build_underbody(half):
    """Pasos de rueda cerrados, canto interior de la moldura y suelo."""
    inner = 0.60
    steps_arc = 20
    for zc in (AXLE_FRONT, AXLE_REAR):
        edge = []
        for k in range(steps_arc + 1):
            s, c = sincos(PI * (1.16 * k / steps_arc - 0.08))
            y, z = WHEEL_R + ARCH_R * s, zc + ARCH_R * c
            lo, hi = 0.5, 1.1
            for _ in range(40):
                mid = (lo + hi) / 2
                if body_field(mid, y, z) < 0:
                    lo = mid
                else:
                    hi = mid
            edge.append((lo, y, z, (0.0, -s, -c)))
        for a, b in zip(edge, edge[1:]):
            for x0, x1, s0, s1, name in ((None, 0.045, 0.7, 0.45, "TRIM"), (0.045, None, 0.25, 0.08, "TRIM")):
                quad = []
                for e, first in ((a, True), (b, False)):
                    xa = e[0] if x0 is None else e[0] - x0
                    xb = inner if x1 is None else e[0] - x1
                    pair = [((xa, e[1], e[2]), e[3], s0), ((xb, e[1], e[2]), e[3], s1)]
                    quad.extend(pair if first else pair[::-1])
                half.polygon(name, quad)
            hub = ((inner, WHEEL_R, zc), (1.0, 0.0, 0.0), 0.05)
            half.polygon("TRIM", [hub, ((inner, a[1], a[2]), (1.0, 0.0, 0.0), 0.05),
                                  ((inner, b[1], b[2]), (1.0, 0.0, 0.0), 0.05)])
    down, y = (0.0, -1.0, 0.0), CLEARANCE + 0.004
    for z0, z1 in ((-2.05, AXLE_REAR - 0.41), (AXLE_REAR - 0.41, AXLE_REAR + 0.41),
                   (AXLE_REAR + 0.41, AXLE_FRONT - 0.41), (AXLE_FRONT - 0.41, AXLE_FRONT + 0.41),
                   (AXLE_FRONT + 0.41, 2.05)):
        wide = inner if abs(z1 - z0 - 0.82) < 1e-6 else 0.80
        half.polygon("TRIM", [((0.0, y, z0), down, 0.1), ((wide, y, z0), down, 0.1), ((wide, y, z1), down, 0.1),
                              ((0.0, y, z1), down, 0.1)])


def build_interior(half):
    up = (0.0, 1.0, 0.0)
    deck = [(0.0, 1.00), (0.70, 0.80), (0.76, 0.40), (0.76, -1.50), (0.66, -1.95), (0.0, -2.02)]
    half.polygon("INTERIOR", [((x, 1.045, z), up, 0.5) for x, z in deck])
    # Techo interior (cortinilla cerrada): oscuro por las dos caras.
    zs, xs = (0.12, -0.35, -0.80, -1.20), (0.0, 0.25, 0.50)
    for z0, z1 in zip(zs, zs[1:]):
        for x0, x1 in zip(xs, xs[1:]):
            for side in (1.0, -1.0):
                half.polygon("INTERIOR", [((x, ROOFLINE(z) - 0.095 * x * x - 0.045, z), (0.0, side, 0.0), 0.7)
                                          for x, z in ((x0, z0), (x1, z0), (x1, z1), (x0, z1))])
    rounded_block(half, "INTERIOR", (0.355, 1.06, 0.74), (0.345, 0.070, 0.16), rows=6, columns=12)
    for z, h in ((-0.25, 0.19), (-1.12, 0.16)):
        rounded_block(half, "INTERIOR", (0.36, 1.09, z), (0.22, h - 0.02, 0.055), tilt=-0.22, rows=6, columns=12)
        rounded_block(half, "INTERIOR", (0.36, 1.08 + h + 0.035, z - 0.055), (0.125, 0.062, 0.045), tilt=-0.15,
                      rows=6, columns=10)


# ---------------------------------------------------------------------------------------------------------------
# Ruedas: neumático por revolución y llanta de cinco radios dobles, alrededor del eje X.
# ---------------------------------------------------------------------------------------------------------------

SEGMENTS = 48


def revolve(half, name, zc, profile, segments=SEGMENTS):
    """profile: [(radio, x, normal radial, normal axial, sombreado)...]; dos puntos iguales marcan una arista viva."""
    ring = [sincos(2 * PI * k / segments) for k in range(segments)]
    for k in range(segments):
        s0, c0 = ring[k]
        s1, c1 = ring[(k + 1) % segments]
        for a, b in zip(profile, profile[1:]):
            if a[0] == b[0] and a[1] == b[1]:
                continue
            quad = []
            for (r, x, nr, nx, sh), s, c in ((a, s0, c0), (b, s0, c0), (b, s1, c1), (a, s1, c1)):
                quad.append(((x, WHEEL_R + r * c, zc + r * s), norm3(nx, nr * c, nr * s), sh))
            half.polygon(name, quad)


def build_tire(half, name, zc):
    cx = TRACK / 2
    hw = TIRE_WIDTH / 2
    r = WHEEL_R
    profile = [(RIM_R - 0.004, hw - 0.022, -0.3, 1.0, 0.8), (0.285, hw - 0.001, 0.0, 1.0, 1.0), (0.310, hw - 0.002, 0.15, 1.0, 1.0),
               (0.332, hw - 0.012, 0.55, 0.85, 1.0), (0.347, hw - 0.028, 0.88, 0.45, 1.0),
               (r - 0.001, hw - 0.048, 1.0, 0.1, 1.0)]
    tread = []
    for g in (0.040, 0.0, -0.040):
        tread += [(r, g + 0.006, 1.0, 0.0, 1.0), (r - 0.007, g + 0.004, 1.0, 0.0, 0.25),
                  (r - 0.007, g - 0.004, 1.0, 0.0, 0.25), (r, g - 0.006, 1.0, 0.0, 1.0)]
    profile += tread
    profile += [(r - 0.001, -(hw - 0.048), 1.0, -0.1, 1.0), (0.332, -(hw - 0.012), 0.55, -0.85, 1.0),
                (RIM_R, -(hw - 0.015), 0.0, -1.0, 0.6)]
    revolve(half, name, zc, [(a, cx + b, c, d, e) for a, b, c, d, e in profile])


def build_rim(half, name, zc):
    face = TRACK / 2 + TIRE_WIDTH / 2 - 0.016
    # Aro: labio exterior y garganta.
    lip = [(RIM_R, face - 0.012, 1.0, 0.3, 0.9), (RIM_R + 0.001, face + 0.002, 0.5, 1.0, 1.0),
           (RIM_R - 0.006, face + 0.004, 0.0, 1.0, 1.0), (RIM_R - 0.013, face, -0.7, 0.7, 1.0),
           (RIM_R - 0.020, face - 0.018, -1.0, 0.25, 0.70),
           (RIM_R - 0.030, face - 0.115, -1.0, 0.0, 0.07)]
    revolve(half, name, zc, lip)
    # Fondo oscuro, disco de freno y buje.
    back = face - 0.115
    revolve(half, name, zc, [(RIM_R - 0.028, back, 0.0, 1.0, 0.03), (0.165, back, 0.0, 1.0, 0.03)], 24)
    revolve(half, name, zc, [(0.165, back + 0.022, 0.0, 1.0, 0.42),
                             (0.095, back + 0.022, 0.0, 1.0, 0.42), (0.090, back + 0.03, 0.4, 1.0, 0.10),
                             (0.040, back + 0.05, 0.0, 1.0, 0.10)], 24)
    hub_x = face - 0.020
    revolve(half, name, zc, [(0.060, hub_x - 0.030, 1.0, 0.1, 0.35), (0.058, hub_x - 0.004, 0.9, 0.5, 0.9),
                             (0.052, hub_x + 0.001, 0.2, 1.0, 1.0), (0.033, hub_x + 0.001, 0.0, 1.0, 1.0),
                             (0.031, hub_x - 0.003, 0.3, 1.0, 0.30), (0.028, hub_x + 0.002, 0.3, 1.0, 0.45),
                             (0.0001, hub_x + 0.004, 0.0, 1.0, 0.45)], 24)
    for spoke in range(5):
        base = PI / 2 + 2 * PI * spoke / 5
        for lean in (-1.0, 1.0):
            build_spoke(half, name, zc, base, lean, face, hub_x)


def build_spoke(half, name, zc, base, lean, face, hub_x):
    """Un radio de sección trapezoidal, del buje al aro, algo abierto respecto de su pareja."""
    sb, cb = sincos(base)
    rows = []
    for k in range(6):
        t = k / 5
        r = 0.045 + (RIM_R - 0.016 - 0.045) * t
        side = lean * (0.021 + 0.022 * t + 0.012 * t * t)
        half_w = 0.0165 - 0.002 * t + 0.006 * t * t
        x = hub_x - 0.002 + (face - 0.010 - hub_x + 0.002) * t + 0.007 * 4 * t * (1 - t)
        deep = 0.030 - 0.008 * t
        line = []
        for w, d in ((-1.25, deep), (-1.0, 0.004), (-0.72, 0.0), (0.72, 0.0), (1.0, 0.004), (1.25, deep)):
            off = side + w * half_w
            # Eje radial (cb, sb) y tangencial (-sb, cb) en el plano (y, z).
            y = WHEEL_R + r * cb - off * sb
            z = zc + r * sb + off * cb
            line.append((x - d, y, z))
        rows.append(line)
    for r0, r1 in zip(rows, rows[1:]):
        for j in range(5):
            quad = [r0[j], r0[j + 1], r1[j + 1], r1[j]]
            n = norm3(*cross(sub(quad[1], quad[0]), sub(quad[3], quad[0])))
            want = (0.15, -sb * (j - 2), cb * (j - 2))
            if dot(n, want) < 0:
                n = (-n[0], -n[1], -n[2])
            shade = (0.30, 0.9, 1.0, 0.9, 0.30)[j]
            top = (0.60, 0.95, 1.0, 0.95, 0.60)[j]
            order = (shade, top, top, shade) if j == 0 else (top, shade, shade, top) if j == 4 else (top,) * 4
            half.polygon(name, [(p, n, s) for p, s in zip(quad, order)])


# ---------------------------------------------------------------------------------------------------------------
# Sombra de contacto.
# ---------------------------------------------------------------------------------------------------------------

def shadow_alpha(x, z):
    rx, rz = WIDTH / 2 * 1.12, LENGTH / 2 * 1.12
    u, v = x / rx, z / rz
    u2, v2 = u * u, v * v
    t = math.sqrt(math.sqrt(u2 * u2 + v2 * v2))
    alpha = 0.62 * (1 - ease((t - 0.62) / 0.38))
    for zc in (AXLE_FRONT, AXLE_REAR):
        dx, dz = (x - TRACK / 2) / 0.21, (z - zc) / 0.33
        d = math.sqrt(dx * dx + dz * dz)
        alpha = 1 - (1 - alpha) * (1 - 0.65 * (1 - ease(d)))
    return alpha


def build_shadow(mesh):
    rx, rz = WIDTH / 2 * 1.12, LENGTH / 2 * 1.12
    nx, nz = 14, 36
    rows = []
    for i in range(nz + 1):
        z = -rz + 2 * rz * i / nz
        rows.append([mesh.vertex((x, 0.004, z), (0.0, 1.0, 0.0), 0.0, shadow_alpha(abs(x), z))
                     for x in (-rx + 2 * rx * j / nx for j in range(nx + 1))])
    mesh.grid(rows)


# ---------------------------------------------------------------------------------------------------------------
# Materiales: uno por nodo. Los colores reales los pone la app según el tema y el estado.
# ---------------------------------------------------------------------------------------------------------------

PAINT = [0.775, 0.791, 0.775, 1.0]
GLASS = [0.012, 0.016, 0.020, 0.78]
TIRE = [0.020, 0.021, 0.023, 1.0]
RIM = [0.62, 0.64, 0.66, 1.0]
PAINTED = ("BODY", "ROOF", "HOOD", "TRUNK")


def material_for(name):
    def pbr(color, metallic, roughness):
        return {"baseColorFactor": color, "metallicFactor": metallic, "roughnessFactor": roughness}

    if name in PAINTED or name.startswith("DOOR_") or name.startswith("MIRROR_"):
        return {"pbrMetallicRoughness": pbr(PAINT, 0.0, 0.30), "alphaMode": "OPAQUE",
                "extensions": {"KHR_materials_clearcoat": {"clearcoatFactor": 1.0, "clearcoatRoughnessFactor": 0.04}}}
    if name in ("SUNROOF", "WINDSHIELD", "REAR_WINDOW") or name.startswith("WINDOW_"):
        return {"pbrMetallicRoughness": pbr(GLASS, 0.0, 0.03), "alphaMode": "BLEND", "doubleSided": True}
    if name.startswith("TIRE_"):
        return {"pbrMetallicRoughness": pbr(TIRE, 0.0, 0.9), "alphaMode": "OPAQUE"}
    if name.startswith("RIM_"):
        return {"pbrMetallicRoughness": pbr(RIM, 1.0, 0.22), "alphaMode": "OPAQUE"}
    if name == "TRIM":
        return {"pbrMetallicRoughness": pbr([0.035, 0.037, 0.04, 1.0], 0.0, 0.7), "alphaMode": "OPAQUE"}
    if name == "INTERIOR":
        return {"pbrMetallicRoughness": pbr([0.02, 0.021, 0.023, 1.0], 0.0, 0.9), "alphaMode": "OPAQUE"}
    if name == "LAMP_FRONT":
        return {"pbrMetallicRoughness": pbr([0.9, 0.92, 0.95, 1.0], 0.0, 0.2), "emissiveFactor": [0.9, 0.93, 1.0]}
    if name == "LAMP_REAR":
        return {"pbrMetallicRoughness": pbr([0.5, 0.04, 0.04, 1.0], 0.0, 0.3), "emissiveFactor": [0.8, 0.05, 0.04]}
    if name == "SHADOW":
        return {"pbrMetallicRoughness": pbr([1.0, 1.0, 1.0, 1.0], 0.0, 1.0), "alphaMode": "BLEND",
                "extensions": {"KHR_materials_unlit": {}}}
    raise ValueError(name)


def build_meshes():
    meshes = {name: Mesh() for name in NODE_ORDER}
    half = Half(meshes)
    build_skin(half)
    build_details(half)
    build_mirrors(half)
    build_spoiler(half)
    build_rails(half)
    build_underbody(half)
    build_interior(half)
    for zc, axle in ((AXLE_FRONT, "FRONT"), (AXLE_REAR, "REAR")):
        build_tire(half, "TIRE_" + axle, zc)
        build_rim(half, "RIM_" + axle, zc)
    build_shadow(meshes["SHADOW"])
    for name, mesh in meshes.items():
        if not mesh.indices:
            raise ValueError("pieza vacía: " + name)
    return meshes


def pad4(data, fill=b"\x00"):
    return data + fill * ((4 - len(data) % 4) % 4)


def build_glb():
    meshes = build_meshes()
    binary = bytearray()
    buffer_views = []
    accessors = []
    gltf_meshes = []
    materials = []
    nodes = []

    def add_view(data, target):
        offset_bytes = len(binary)
        binary.extend(pad4(data))
        buffer_views.append({"buffer": 0, "byteOffset": offset_bytes, "byteLength": len(data), "target": target})
        return len(buffer_views) - 1

    def add_accessor(view, component, count, kind, minimum=None, maximum=None, normalized=False):
        acc = {"bufferView": view, "componentType": component, "count": count, "type": kind}
        if normalized:
            acc["normalized"] = True
        if minimum is not None:
            acc["min"] = minimum
            acc["max"] = maximum
        accessors.append(acc)
        return len(accessors) - 1

    for index, name in enumerate(NODE_ORDER):
        mesh = meshes[name]
        count = len(mesh.positions)
        if count > 65535:
            raise ValueError("demasiados vértices: " + name)
        pos = b"".join(struct.pack("<3f", *p) for p in mesh.positions)
        mins = [f32(min(p[k] for p in mesh.positions)) for k in range(3)]
        maxs = [f32(max(p[k] for p in mesh.positions)) for k in range(3)]
        attributes = {"POSITION": add_accessor(add_view(pos, 34962), 5126, count, "VEC3", mins, maxs)}
        nrm = b"".join(struct.pack("<3f", *n) for n in mesh.normals)
        attributes["NORMAL"] = add_accessor(add_view(nrm, 34962), 5126, count, "VEC3")
        col = b"".join(struct.pack("<4B", *c) for c in mesh.colors)
        attributes["COLOR_0"] = add_accessor(add_view(col, 34962), 5121, count, "VEC4", normalized=True)
        idx = b"".join(struct.pack("<H", i) for i in mesh.indices)
        indices = add_accessor(add_view(idx, 34963), 5123, len(mesh.indices), "SCALAR")
        materials.append(material_for(name))
        gltf_meshes.append({"primitives": [{"attributes": attributes, "indices": indices, "material": index}]})
        nodes.append({"name": name, "mesh": index})

    binary = pad4(bytes(binary))
    doc = {
        "asset": {"version": "2.0", "generator": GENERATOR},
        "extensionsUsed": ["KHR_materials_clearcoat", "KHR_materials_unlit"],
        "scene": 0,
        "scenes": [{"nodes": list(range(len(nodes)))}],
        "nodes": nodes,
        "meshes": gltf_meshes,
        "materials": materials,
        "accessors": accessors,
        "bufferViews": buffer_views,
        "buffers": [{"byteLength": len(binary)}],
    }
    text = json.dumps(doc, separators=(",", ":"), ensure_ascii=True, allow_nan=False).encode("ascii")
    text = pad4(text, b" ")
    total = 12 + 8 + len(text) + 8 + len(binary)
    out = bytearray()
    out += struct.pack("<4sII", b"glTF", 2, total)
    out += struct.pack("<I4s", len(text), b"JSON") + text
    out += struct.pack("<I4s", len(binary), b"BIN\x00") + binary
    return bytes(out)


def main(argv):
    parser = argparse.ArgumentParser(description="Genera el modelo del coche de Inicio (#27, #30).")
    group = parser.add_mutually_exclusive_group(required=True)
    group.add_argument("--out", help="ruta del .glb que se escribe")
    group.add_argument("--check", help="ruta del .glb que se compara con el generado")
    args = parser.parse_args(argv)
    data = build_glb()
    digest = hashlib.sha256(data).hexdigest()
    if args.out:
        with open(args.out, "wb") as handle:
            handle.write(data)
        print("Escrito %d bytes, SHA-256 %s" % (len(data), digest))
        return 0
    with open(args.check, "rb") as handle:
        current = handle.read()
    if current != data:
        print("El modelo no coincide con el script: %d bytes en el fichero, %d generados (SHA-256 %s)"
              % (len(current), len(data), digest))
        return 1
    print("Modelo reproducible: %d bytes, SHA-256 %s" % (len(data), digest))
    return 0


if __name__ == "__main__":
    sys.exit(main(sys.argv[1:]))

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

# LENGTH y WIDTH solo dan el tamaño de la sombra: cambiarlas no mueve la carrocería, que sale de sus funciones.
LENGTH = 4.22
WIDTH = 1.85
WHEEL_BASE = 2.65
AXLE_FRONT = 1.35
AXLE_REAR = AXLE_FRONT - WHEEL_BASE
TRACK = 1.58
WHEEL_R = 0.375
TIRE_WIDTH = 0.225
RIM_R = 0.292
CLEARANCE = 0.18
ARCH_R = 0.422
CLADDING_R = 0.476
SEAM = 0.006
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

# Estrechamiento en planta hacia las puntas.
PLAN = spline([(-2.3, -0.095), (-1.9, -0.034), (-1.3, -0.002), (0.0, 0.0), (1.3, -0.003), (1.8, -0.035), (2.2, -0.095)])
# Perfil del frontal y de la trasera (z según la altura).
NOSE = spline([(0.1, 1.99), (0.22, 2.06), (0.34, 2.095), (0.5, 2.108), (0.72, 2.11), (0.88, 2.098), (0.97, 2.062),
               (1.07, 1.97)])
TAIL = spline([(0.1, 1.97), (0.22, 2.04), (0.36, 2.085), (0.55, 2.1), (0.8, 2.104), (0.98, 2.095), (1.12, 2.055),
               (1.26, 1.995), (1.4, 1.925), (1.52, 1.86), (1.7, 1.755)])
# Altura de la chapa superior en el eje: capó, y base de la cabina.
DECK = spline([(-2.3, 1.145), (-1.8, 1.172), (-1.0, 1.188), (0.0, 1.188), (1.0, 1.17), (1.4, 1.135), (1.8, 1.08),
               (2.0, 1.03), (2.2, 0.96)])
# Cabina: media anchura según la altura, línea del parabrisas (z según altura) y techo (altura según z).
CABIN = spline([(0.9, 0.866), (1.13, 0.842), (1.25, 0.812), (1.38, 0.765), (1.52, 0.704), (1.62, 0.655)])
SCREEN = spline([(1.0, 1.47), (1.13, 1.21), (1.24, 0.985), (1.35, 0.745), (1.45, 0.51), (1.54, 0.28), (1.62, 0.06)])
ROOFLINE = spline([(-2.1, 1.485), (-1.6, 1.547), (-1.1, 1.585), (-0.6, 1.602), (-0.15, 1.607), (0.2, 1.598),
               (0.55, 1.56), (1.0, 1.47)])
# Borde superior de la moldura negra de bajos.
SILL = spline([(-2.3, 0.525), (-1.9, 0.51), (-1.55, 0.425), (-1.0, 0.352), (0.0, 0.345), (1.0, 0.352), (1.6, 0.385),
               (1.9, 0.4), (2.3, 0.4)])


def crease(z):
    """Altura de la única línea de carácter, de la esquina del faro a la del piloto."""
    return 0.975 - 0.015 * z


def wheel_distance(y, z):
    dz = z - (AXLE_FRONT if z > 0.025 else AXLE_REAR)
    dy = y - WHEEL_R
    return math.sqrt(dz * dz + dy * dy)


def cladding(y, z):
    """Negativa en la moldura negra (pasos de rueda y bajos)."""
    return smin(wheel_distance(y, z) - CLADDING_R, y - SILL(z), 0.05)


def rounded(u, v, cu, cv, hu, hv, r):
    """Distancia a un rectángulo de esquinas redondeadas."""
    a, b = abs(u - cu) - hu + r, abs(v - cv) - hv + r
    c, d = max(a, 0.0), max(b, 0.0)
    return math.sqrt(c * c + d * d) + min(max(a, b), 0.0) - r


def lamp_top(x):
    return 0.928 + 0.008 * x


def f_lamp_housing(p):
    x, y, z = p
    f = smax(y - lamp_top(x), 0.858 - 0.015 * (x - 0.5) - y, 0.03)
    f = smax(f, 0.480 - x + 0.35 * (0.93 - y), 0.03)
    return smax(f, 1.765 - z, 0.03)


def f_lamp_rear(p):
    x, y, z = p
    f = smax(y - 1.012, 0.944 - y, 0.03)
    return smax(smax(f, 0.360 - x, 0.05), z + 1.800, 0.03)


def f_slot(p):
    """Pliegue de la chapa que enlaza los dos faros."""
    return max(rounded(p[0], p[1], 0.0, 0.893, 0.430, 0.026, 0.016), 1.5 - p[2])


def f_grille(p):
    return max(rounded(p[0], p[1], 0.0, 0.585, 0.565, 0.116, 0.036), 1.5 - p[2])


def f_intake(p):
    return max(rounded(p[0], p[1], 0.728, 0.585, 0.062, 0.066, 0.020), 1.5 - p[2])


def f_rib(p):
    """Nervio del capó: converge hacia el morro."""
    x, y, z = p
    return max(x - 0.42 - 0.190 * (2.0 - z), 1.10 - z, 0.95 - y)


def f_ledge(p):
    """Escalón de los paragolpes, delante y detrás."""
    return p[1] - (0.796 if p[2] > 0 else 0.640)


# Relieves: (contorno, ancho de la pared, altura hacia fuera). La pared queda por dentro del contorno.
RELIEFS = [(f_lamp_housing, 0.010, -0.024), (f_slot, 0.012, -0.010), (f_grille, 0.012, -0.030),
           (f_intake, 0.014, -0.020), (f_lamp_rear, 0.012, 0.012)]
RIB_WIDTH, RIB_HEIGHT = 0.028, 0.008
LEDGE_WIDTH, LEDGE_DEPTH = 0.012, 0.015


def relief(x, y, z):
    """Lo que sobresale la chapa en los detalles con paredes propias."""
    p = (x, y, z)
    out = 0.0
    if y < 0.95:
        out += 0.010 * (1 - clamp(cladding(y, z) / STEP, 0.0, 1.0))
    if abs(z) > 1.5:
        for f, width, height in RELIEFS:
            v = f(p)
            if v < 0:
                out += height * min(1.0, -v / width)
        ledge = 1 - clamp(f_ledge(p) / LEDGE_WIDTH, 0.0, 1.0)
        out += LEDGE_DEPTH * ledge * ease((abs(z) - 1.70) / 0.20)
    if y > 0.95 and z > 1.12:
        out += RIB_HEIGHT * (1 - clamp(f_rib(p) / RIB_WIDTH, 0.0, 1.0)) * ease((2.00 - z) / 0.08) * ease((z - 1.13) / 0.06)
    return out


# Media anchura en la línea de carácter, anchura de la mezcla que la redondea y alto de la banda que se gira.
CREASE_K = 0.034
CREST = 0.9043 + CREASE_K / 6
CREASE = 0.040


def side_width(y, z):
    c = crease(z)
    low = CREST + 0.045 * (y - c) + 0.018 * ease((0.72 - y) / 0.36)
    return smin(low, CREST - 0.38 * (y - c), CREASE_K)


def cabin_sides(x, y, z, rear):
    """Los cuatro planos de la cabina: costado, techo, parabrisas y luneta."""
    x2 = x * x
    taper = 0.0
    if z > 0.1:
        taper = 0.050 * (z - 0.1) * (z - 0.1)
    elif z < -0.9:
        taper = 0.065 * (z + 0.9) * (z + 0.9)
    return (x - CABIN(y) + taper, y - ROOFLINE(z) + 0.075 * x2, 0.55 * (z - SCREEN(y) + 0.20 * x2),
            0.9 * rear + 0.018)


def rear_field(x, y, z):
    x2 = x * x
    return -z - TAIL(y) + 0.055 * x2 + 0.15 * x2 * x2 * x2


def f_crest(p):
    """Arista del costado de la cabina con el techo, el parabrisas y la luneta."""
    x, y, z = p
    if y < 1.10:
        return 1.0
    side, roof, screen, back = cabin_sides(x, y, z, rear_field(x, y, z))
    return side - max(roof, screen, back)


def body_parts(x, y, z):
    """Las dos masas, carrocería baja y cabina."""
    x2 = x * x
    x6 = x2 * x2 * x2
    side = x - side_width(y, z) - PLAN(z)
    front = z - NOSE(y) + 0.085 * x2 + 0.21 * x6
    rear = rear_field(x, y, z)
    top = y - DECK(z) + 0.052 * x2
    lower = smax(smax(side, front, 0.11), rear, 0.09)
    lower = smax(lower, top, 0.045)
    lower = smax(lower, CLEARANCE - y, 0.04)
    if y < 0.90:
        return lower, 1.0
    c_side, c_roof, c_screen, c_back = cabin_sides(x, y, z, rear)
    cabin = smax(c_side, c_roof, 0.075)
    cabin = smax(cabin, c_screen, 0.05)
    cabin = smax(cabin, c_back, 0.06)
    return lower, cabin


def body_field(x, y, z, raised=True):
    lower, cabin = body_parts(x, y, z)
    return smin(lower, cabin, 0.018) - (relief(x, y, z) if raised else 0.0)


def f_join(p):
    """Encuentro de la cabina con la carrocería baja."""
    lower, cabin = body_parts(*p)
    return lower - cabin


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
CORE_X, CORE_Y, CORE_Z = 0.36, (0.40, 0.90), (-1.72, 1.62)
BOX_X, BOX_Y, BOX_Z = 1.15, (-0.50, 1.80), (-2.60, 2.60)


def cast(target):
    # Hacia el frontal y la zaga el núcleo se ensancha: los rayos llegan casi rectos a las tomas de las esquinas.
    wide = CORE_X + 0.26 * ease((abs(target[2]) - 1.90) / 0.50) * ease((1.25 - target[1]) / 0.35)
    ox = clamp(target[0], 0.0, wide)
    oy = clamp(target[1], CORE_Y[0], CORE_Y[1])
    oz = clamp(target[2], CORE_Z[0], CORE_Z[1])
    dx, dy, dz = target[0] - ox, target[1] - oy, target[2] - oz

    def at(t):
        return body_field(ox + dx * t, oy + dy * t, oz + dz * t)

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
    return (ox + dx * t, oy + dy * t, oz + dz * t)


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
    return 1.135 - 0.012 * z


# Vista lateral (z, y).
GLASS_SIDE = polygon([(-1.68, 1.14), (0.960, 1.115), (0.29, 1.480), (-0.40, 1.512), (-1.45, 1.480)], 0.05)
DOOR_FRONT = polygon([(-0.273, 0.10), (0.832, 0.10), (0.832, 1.20), (-0.273, 1.20)], 0.02)
DOOR_REAR = polygon([(-1.12, 0.10), (-0.279, 0.10), (-0.279, 1.20), (-1.12, 1.20)], 0.02)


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
    arch = 0.532 - wheel_distance(max(p[1], WHEEL_R + 0.10), p[2])
    return max(smax(DOOR_REAR(p[2], p[1]), arch, 0.10), p[1] - belt(p[2]) + 0.002)


def valley_at(x):
    lo, hi = 0.9, 1.5
    for _ in range(40):
        z = (lo + hi) / 2
        if z - SCREEN(DECK(z) - 0.052 * x * x) + 0.20 * x * x < 0:
            lo = z
        else:
            hi = z
    return lo


# z del encuentro entre el capó y el parabrisas, según x.
valley = spline([(0.2 * i, valley_at(0.2 * i)) for i in range(6)])


# Vista superior (x, z).
def f_hood(p):
    x, y, z = p
    f = smax(x - 0.752 + 0.06 * (z - 1.0), z - 2.005 + 0.16 * x * x, 0.06)
    return max(f, valley(x) + 0.018 - z, 0.90 - y)


def f_cowl(p):
    x, y, z = p
    return max(x - 0.750, abs(z - valley(x) - 0.001) - 0.017, 0.95 - y)


def f_roof(p):
    x, y, z = p
    f = smax(x - 0.575, z - 0.285 + 0.19 * x * x, 0.05)
    return max(smax(f, -1.660 - z, 0.05), 1.38 - y)


def f_sunroof(p):
    x, y, z = p
    f = smax(smax(x - 0.46, z - 0.13 + 0.15 * x * x, 0.07), -0.98 - z, 0.07)
    return max(f, 1.40 - y)


# Vistas delantera y trasera (x, y).
def f_windshield(p):
    x, y, z = p
    f = smax(x - 0.766 + 0.36 * (y - 1.13), y - 1.520 + 0.09 * x * x, 0.05)
    return max(f, 0.45 * (z - valley(x) + 0.014), -z, 0.95 - y)


def f_tailgate(p):
    x, y, z = p
    f = smax(x - 0.720, x - 0.720 + 0.30 * (y - 1.08), 0.05)
    f = smax(f, y - 1.60, 0.05)
    return max(smax(f, 0.656 - y, 0.06), z + 1.50)


def f_rear_glass(p):
    x, y, z = p
    f = smax(x - 0.665 + 0.36 * (y - 1.17), y - 1.488 + 0.10 * x * x, 0.05)
    return max(smax(f, 1.168 - y, 0.05), z + 1.50)


def f_arch(p):
    return wheel_distance(p[1], p[2]) - ARCH_R


def f_cladding(p):
    return cladding(p[1], p[2])


def f_crease(p):
    return p[1] - crease(p[2])


def f_shoulder(p):
    """Arista del costado y el frontal con la chapa superior, de la aleta delantera al faro."""
    x, y, z = p
    x2 = x * x
    side = x - side_width(y, z) - PLAN(z)
    front = z - NOSE(y) + 0.085 * x2 + 0.21 * x2 * x2 * x2
    # Los topes en z y en y son continuos: un salto dentro de una celda dejaría una grieta.
    return max(smax(side, front, 0.11) - (y - DECK(z) + 0.052 * x2), 0.90 - z, 0.95 - y)


def f_floor(p):
    return p[1] - CLEARANCE - 0.006


def grown(f, d):
    return lambda p: f(p) - d


# Todas las curvas por las que se parte la piel, en orden. Las primeras solo afilan aristas.
CUTS = [f_floor, f_join, f_crest, f_shoulder, grown(f_shoulder, -0.030), grown(f_shoulder, 0.030),
        grown(f_crease, -CREASE), f_crease, grown(f_crease, CREASE),
        f_arch, f_cladding, grown(f_cladding, STEP), f_daylight,
        grown(f_daylight, 0.006), f_window_front, f_window_rear, f_window_quarter, f_door_front,
        grown(f_door_front, SEAM), f_door_rear, grown(f_door_rear, SEAM), f_hood, grown(f_hood, SEAM), f_cowl,
        f_windshield, grown(f_windshield, 0.012), f_roof, grown(f_roof, 0.005), f_sunroof, grown(f_sunroof, 0.010),
        f_tailgate, grown(f_tailgate, SEAM), f_rear_glass, grown(f_rear_glass, 0.012),
        f_rib, grown(f_rib, RIB_WIDTH), f_ledge, grown(f_ledge, LEDGE_WIDTH)]
for contour, wall, _ in RELIEFS:
    CUTS += [contour, grown(contour, -wall)]


def is_wall(p):
    """Trozos con pared propia: llevan la normal de su cara para que el canto quede vivo."""
    if 0 < f_cladding(p) < STEP:
        return True
    if abs(p[2]) > 1.70 and 0 < f_ledge(p) < LEDGE_WIDTH:
        return True
    if p[1] > 0.95 and p[2] > 1.12 and 0 < f_rib(p) < RIB_WIDTH:
        return True
    return any(-wall < contour(p) < 0 for contour, wall, _ in RELIEFS)


def owner_of(p):
    """Pieza a la que pertenece un trozo de piel. None = se descarta (hueco de la rueda)."""
    if f_arch(p) < 0:
        return None
    if f_lamp_housing(p) < 0:
        return "HOUSING" if f_lamp_housing(p) < -0.010 else "POCKET"
    if f_lamp_rear(p) < 0:
        return "LAMP_REAR"
    if min(f_grille(p), f_intake(p)) < 0:
        return "POCKET"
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


GRID_X = steps([(0.0, 3), (0.412, 1), (0.470, 1), (0.532, 1), (0.620, 1), (0.790, 1), (0.890, 1), (0.990, 2), (BOX_X, 0)])
GRID_Y = steps([(BOX_Y[0], 3), (0.08, 2), (0.30, 1), (0.375, 1), (0.494, 1), (0.538, 1), (0.632, 1), (0.677, 1), (0.780, 1), (0.880, 1), (0.906, 5),
                (1.15, 9), (BOX_Y[1], 0)])
GRID_Z = steps([(BOX_Z[0], 7), (-1.90, 5), (AXLE_REAR, 1), (-1.170, 1), (-1.096, 2), (-0.85, 2), (-0.320, 1), (-0.216, 3),
                (0.85, 5), (AXLE_FRONT, 5), (1.90, 7), (BOX_Z[1], 0)])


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


def inner_point(skin, poly):
    """Punto del polígono que cae al mismo lado de todos los cortes que sus vértices (el centro puede no hacerlo)."""
    center = [sum_of([skin.points[i][k] for i in poly]) / len(poly) for k in range(3)]
    sides = []
    for c in range(len(CUTS)):
        vals = [skin.value(i, c) for i in poly]
        top, low = max(vals), min(vals)
        if top > 0 or low < 0:
            sides.append((c, 1.0 if top > -low else -1.0))
    best, best_miss = center, None
    for t in (0.0, 0.5, 0.85):
        for i in poly[:1] if t == 0.0 else poly:
            p = [center[k] + (skin.points[i][k] - center[k]) * t for k in range(3)]
            miss = sum(1 for c, side in sides if CUTS[c](p) * side < 0)
            if miss == 0:
                return p
            if best_miss is None or miss < best_miss:
                best, best_miss = p, miss
    return best


def sum_of(values):
    total = 0.0
    for v in values:
        total += v
    return total


def pieces(skin, face):
    """Recorta una celda por todas las curvas: [(pieza, vértices, centro)...]."""
    polys = [[skin.at(t) for t in face]]
    for c in range(len(CUTS)):
        polys = [part for poly in polys for part in skin.split(poly, c)]
    out = []
    for poly in polys:
        center = inner_point(skin, poly)
        out.append((owner_of(center), poly, center))
    return out


def delicate(p):
    """Esquinas de ventanilla y extremos de faro y piloto en el lateral: curvas cerradas que piden celdas menores."""
    x, y, z = p
    if x > 0.55 and 1.40 < y < 1.54 and min(abs(z - 0.28), abs(z + 1.44)) < 0.05:
        return True
    if x > 0.6 and 1.08 < y < 1.16 and 0.90 < z < 1.00:
        return True
    if 0.62 < x < 0.76 and 0.61 < y < 0.72 and z < -1.95:
        return True
    if z > 1.9 and min(abs(y - 0.480), abs(y - 0.690)) < 0.02 and 0.52 < x < 0.58:
        return True
    ring = wheel_distance(y, z)
    if x > 0.78 and y < 0.90 and abs(ring - CLADDING_R) < 0.028:
        return True
    if x > 0.78 and 0.42 < y < 0.60 and -0.86 < z < -0.72:
        return True
    return x > 0.80 and 0.91 < y < 1.04 and -1.91 < z < -1.74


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
            p = [w[0] * corners[0][k] + w[1] * corners[1][k] + w[2] * corners[2][k] + w[3] * corners[3][k]
                 for k in range(3)]
            if (p[1] > 1.40 or p[2] > 1.9) and delicate(p):
                return True
            owner = owner_of(p)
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
        lined = False
        for owner, poly, center in pieces(skin, whole):
            # La panza plana la pone build_underbody con cuatro caras.
            if owner is not None and center[1] > CLEARANCE + 0.006:
                verts = [(skin.points[i], skin.normal(i)) for i in poly]
                emit_skin(half, owner, verts, center)
                lined = lined or needs_lining(owner, verts, center)
        if lined:
            # Forro oscuro que solo se ve desde dentro: a través de dos cristales no asoman ni el fondo ni el capó.
            inside = [(skin.points[i], skin.normal(i)) for i in (skin.at(t) for t in whole)]
            half.polygon("INTERIOR", [(offset(p, n, -0.008), (-n[0], -n[1], -n[2]), 0.7) for p, n in inside])


def flat(verts):
    """Los mismos vértices con la normal de la cara (Newell)."""
    n = [0.0, 0.0, 0.0]
    for (a, _), (b, _) in zip(verts, verts[1:] + verts[:1]):
        for k in range(3):
            u, v = (k + 1) % 3, (k + 2) % 3
            n[k] += (a[u] - b[u]) * (a[v] + b[v])
    n = norm3(*n)
    if dot(n, verts[0][1]) < 0:
        n = (-n[0], -n[1], -n[2])
    return [(p, n) for p, _ in verts]


def normal_up(verts):
    return max(n[1] for _, n in verts)


TRIM_SHADES = {"TRIM": 1.0, "SEAM": 0.10, "FRAME": 0.35, "POCKET": 0.22}


def emit_skin(half, owner, verts, center):
    if is_wall(center):
        verts = flat(verts)
    glass = owner in ("WINDSHIELD", "REAR_WINDOW", "SUNROOF", "WINDOW_FRONT", "WINDOW_REAR")
    if owner in TRIM_SHADES:
        shade = TRIM_SHADES[owner]
        half.polygon("TRIM", [(p, n, shade * occlusion(p, n)) for p, n in verts])
    elif owner == "HOUSING":
        # Tulipa oscura brillante sobre un fondo negro: el mismo cristal decorativo que el parabrisas.
        half.polygon("WINDSHIELD", [(p, n, 1.0) for p, n in verts])
        half.polygon("INTERIOR", [(offset(p, n, -0.012), n, 1.0) for p, n in verts])
    elif owner == "LAMP_REAR":
        half.polygon(owner, [(p, n, 0.15) for p, n in verts])
    elif glass:
        half.polygon(owner, [(p, n, 1.0) for p, n in verts])
    else:
        ao = 0.60 if owner == "HOOD" and 0 < f_rib(center) < RIB_WIDTH else 1.0
        half.polygon(owner, [(p, n, ao * occlusion(p, n)) for p, n in verts])
    if owner == "REAR_WINDOW":
        # Fondo oscuro tras la luneta y las ventanillas fijas traseras.
        half.polygon("INTERIOR", [(offset(p, n, -0.010), n, 0.6) for p, n in verts])


def needs_lining(owner, verts, center):
    """Cristales (salvo el techo solar), montantes y chapa de la cabina, que se verían por dentro."""
    if owner in ("WINDSHIELD", "REAR_WINDOW", "WINDOW_FRONT", "WINDOW_REAR"):
        return True
    if not (center[1] > 1.06 and -2.3 < center[2] < 1.25):
        return False
    if owner == "FRAME":
        return True
    return normal_up(verts) < 0.92 and (owner in ("BODY", "TRUNK", "SEAM") or owner.startswith("DOOR"))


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


def strip(half, name, front, xs, y, height, lift, shade, back=0.6, slope=0.0):
    """Listón horizontal con volumen: cara frontal y cantos de arriba y abajo hasta la chapa."""
    rows = []
    for x in xs:
        cy = y + slope * x
        line = []
        for dy, out in ((height / 2, 0.0), (height / 2, lift), (-height / 2, lift), (-height / 2, 0.0)):
            p, n = on_body(x, cy + dy, front)
            line.append((p[0] + (n[0] * out if x > 0 else 0.0), p[1] + n[1] * out, p[2] + n[2] * out))
        rows.append((line, body_normal(on_body(x, cy, front)[0])))
    for (a, na), (b, nb) in zip(rows, rows[1:]):
        for k, normal, tone in ((0, (0.0, 1.0, 0.0), back), (1, None, shade), (2, (0.0, -1.0, 0.0), back * 0.6)):
            half.polygon(name, [(a[k], normal or na, tone), (a[k + 1], normal or na, tone),
                                (b[k + 1], normal or nb, tone), (b[k], normal or nb, tone)])


def on_side(y, z):
    lo, hi = 0.5, 1.1
    for _ in range(40):
        mid = (lo + hi) / 2
        if body_field(mid, y, z) < 0:
            lo = mid
        else:
            hi = mid
    p = (lo, y, z)
    return p, body_normal(p)


def side_plate(half, name, cz, cy, hz, hy, lift, shade, tilt=0.0):
    """Placa fina de extremos redondeados pegada al lateral."""
    around = [(hz, -hy * 0.45), (hz, hy * 0.45), (hz - hy * 0.55, hy), (-hz + hy * 0.55, hy), (-hz, hy * 0.45),
              (-hz, -hy * 0.45), (-hz + hy * 0.55, -hy), (hz - hy * 0.55, -hy)]
    ring = []
    for dz, dy in around:
        p, n = on_side(cy + dy + tilt * dz, cz + dz)
        ring.append((offset(p, n, lift), n, shade))
    half.polygon(name, ring)


def build_details(half):
    """Lamas, matrículas lisas sin texto, luces, protectores y manillas."""
    for y in (0.503, 0.544, 0.585, 0.626, 0.667):
        strip(half, "TRIM", True, span(0.0, 0.540, 8), y, 0.007, 0.012, 0.8)
    for y in (0.562, 0.608):
        strip(half, "TRIM", True, span(0.694, 0.768, 3), y, 0.007, 0.008, 0.8)
    # Matrícula delantera sobre soporte.
    strip(half, "TRIM", True, span(0.0, 0.268, 3), 0.570, 0.110, 0.022, 0.5)
    patch(half, "BODY", True, span(0.0, 0.260, 3), level(0.520), level(0.620), 0.026, 0.90, 1)
    patch(half, "BODY", False, span(0.0, 0.260, 3), level(0.752), level(0.852), 0.006, 0.90, 1)
    patch(half, "TRIM", False, span(0.0, 0.266, 3), level(0.746), level(0.858), 0.003, 0.4, 1)
    # Protectores de bajos, en gris satinado.
    for front, low, high in ((True, 0.232, 0.335), (False, 0.280, 0.400)):
        patch(half, "BODY", front, span(0.0, 0.50, 5, 0.05), level(low), level(high), 0.006, 0.40, 2, 0.05)
    # Firma diurna: una línea fina y horizontal; debajo, tres lentes bajas.
    strip(half, "LAMP_FRONT", True, span(0.492, 0.838, 12), 0.915, 0.010, 0.012, 1.0, 1.0, 0.008)
    for x in (0.535, 0.622, 0.709):
        strip(half, "LAMP_FRONT", True, span(x, x + 0.056, 2), 0.882, 0.015, 0.006, 0.8, 0.5)
    # Pilotos: línea de luz sobre la tulipa oscura.
    strip(half, "LAMP_REAR", False, span(0.385, 0.800, 9), 0.992, 0.013, 0.003, 1.0, 1.0)
    strip(half, "LAMP_REAR", False, span(0.385, 0.800, 9), 0.963, 0.007, 0.003, 0.8, 0.8)
    strip(half, "LAMP_REAR", False, span(0.60, 0.76, 4), 0.578, 0.018, 0.004, 0.5, 0.4)
    for name, z in (("DOOR_FRONT", -0.145), ("DOOR_REAR", -0.935)):
        y = crease(z) - 0.062
        side_plate(half, "TRIM", z, y, 0.098, 0.0175, 0.0015, 0.12, -0.022)
        side_plate(half, name, z, y, 0.094, 0.0135, 0.0050, 1.0, -0.022)


def build_mirrors(half):
    """Carcasa en gota: morro afilado delante, luna plana detrás, mitad inferior negra y pie fino."""
    rows, columns = 9, 12
    cx, cy, cz = 0.940, 1.205, 0.780

    def point(i, j):
        """i: de la raíz (0) a la punta; j: del canto trasero de arriba, por delante, al de abajo."""
        u = sincos(PI * i / rows - PI / 2)[0]
        u4 = u * u * u * u
        size = math.sqrt(math.sqrt(max(0.0, 1 - u4 * 0.995)))
        slim = size * (1 - 0.13 * u - 0.05 * u * u)
        if j in (0, columns):
            v, w = (1.0 if j == 0 else -1.0), -0.35
        else:
            v, w = sincos(PI / 2 - PI * (j - 1) / (columns - 2))
            v = v * (1.12 - 0.12 * v * v)
        return (cx + 0.082 * u, cy + 0.058 * v * slim + 0.012 * u,
                cz + 0.088 * w * slim * (1 - 0.12 * u) - 0.026 * u * u - 0.020 * u)

    grid = [[point(i, j) for j in range(columns + 1)] for i in range(rows + 1)]

    def normal(i, j):
        a, b = grid[i][max(0, j - 1)], grid[i][min(columns, j + 1)]
        c, d = grid[max(0, i - 1)][j], grid[min(rows, i + 1)][j]
        n = norm3(*cross(sub(b, a), sub(d, c)))
        middle_back = (grid[i][0][1] + grid[i][columns][1]) / 2
        out = (0.0, grid[i][j][1] - middle_back, grid[i][j][2] - cz + 0.03)
        return (-n[0], -n[1], -n[2]) if dot(n, out) < 0 else n

    normals = [[normal(i, j) for j in range(columns + 1)] for i in range(rows + 1)]
    split = 7
    for i in range(rows):
        for j in range(columns):
            ids = [(i, j), (i, j + 1), (i + 1, j + 1), (i + 1, j)]
            dark = j >= split
            half.polygon("TRIM" if dark else "MIRROR",
                         [(grid[a][b], normals[a][b], 0.7 if dark else 1.0) for a, b in ids])
        back = [grid[i][0], grid[i][columns], grid[i + 1][columns], grid[i + 1][0]]
        half.polygon("MIRROR", flat_face(back, (0.0, 0.0, -1.0), 0.04))
    for i, side in ((0, -1.0), (rows, 1.0)):
        half.polygon("TRIM", [(p, (side, 0.0, 0.0), 0.6) for p in grid[i]])
    rounded_block(half, "TRIM", (0.855, 1.147, 0.765), (0.045, 0.011, 0.028), shade=0.7, rows=6, columns=10)


def build_spoiler(half):
    """Alerón corto: un labio que prolonga el techo sobre la luneta."""
    xs = steps([(0.0, 6), (0.45, 6), (0.600, 0)])
    section = [(0.0, 0.010), (0.10, 0.010), (0.20, 0.003), (0.265, -0.006), (0.275, -0.016), (0.255, -0.026),
               (0.14, -0.034), (0.02, -0.040)]
    rows = []
    for x in xs:
        t = x / 0.600
        t4 = t * t * t * t
        shrink = 1 - 0.55 * t4 * t4
        back = -1.705 + 0.12 * x * x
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
        x = 0.600 - 0.045 * ease((-0.9 - z) / 1.0) - 0.03 * ease((z + 0.5) / 0.8)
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
    steps_arc = 24
    for zc in (AXLE_FRONT, AXLE_REAR):
        edge = []
        for k in range(steps_arc + 1):
            s, c = sincos(PI * (1.30 * k / steps_arc - 0.15))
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
    for z0, z1 in ((-2.03, AXLE_REAR - 0.43), (AXLE_REAR - 0.43, AXLE_REAR + 0.43),
                   (AXLE_REAR + 0.43, AXLE_FRONT - 0.43), (AXLE_FRONT - 0.43, AXLE_FRONT + 0.43),
                   (AXLE_FRONT + 0.43, 2.03)):
        wide = inner if abs(z1 - z0 - 0.86) < 1e-6 else 0.80
        half.polygon("TRIM", [((0.0, y, z0), down, 0.1), ((wide, y, z0), down, 0.1), ((wide, y, z1), down, 0.1),
                              ((0.0, y, z1), down, 0.1)])


def build_interior(half):
    up = (0.0, 1.0, 0.0)
    deck = [(0.0, 1.18), (0.83, 1.18), (0.84, 0.80), (0.83, -1.40), (0.79, -1.60), (0.74, -1.90), (0.60, -1.99),
            (0.0, -2.04)]
    half.polygon("INTERIOR", [((x, 1.092, z), up, 0.5) for x, z in deck])
    # Mampara: tapa el vano del motor visto desde dentro.
    half.polygon("INTERIOR", [((x, y, 1.19), (0.0, 0.0, -1.0), 0.5)
                              for x, y in ((0.0, 0.70), (0.80, 0.70), (0.80, 1.105), (0.40, 1.140), (0.0, 1.148))])
    # Techo interior (cortinilla cerrada): oscuro por las dos caras.
    zs, xs = (0.155, -0.10, -0.45, -0.75, -1.02), (0.0, 0.25, 0.50)
    for z0, z1 in zip(zs, zs[1:]):
        for x0, x1 in zip(xs, xs[1:]):
            for side in (1.0, -1.0):
                half.polygon("INTERIOR", [((x, ROOFLINE(z) - 0.075 * x * x - 0.012, z), (0.0, side, 0.0), 0.7)
                                          for x, z in ((x0, z0), (x1, z0), (x1, z1), (x0, z1))])
    rounded_block(half, "INTERIOR", (0.355, 1.10, 0.70), (0.345, 0.070, 0.16), rows=6, columns=12)
    for z, h in ((-0.25, 0.19), (-1.12, 0.16)):
        rounded_block(half, "INTERIOR", (0.36, 1.12, z), (0.22, h - 0.02, 0.055), tilt=-0.22, rows=6, columns=12)
        rounded_block(half, "INTERIOR", (0.36, 1.10 + h + 0.035, z - 0.055), (0.125, 0.062, 0.045), tilt=-0.15,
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
    profile = [(RIM_R - 0.003, hw - 0.016, -0.3, 1.0, 0.7), (RIM_R + 0.010, hw - 0.003, 0.0, 1.0, 1.0),
               (0.330, hw, 0.10, 1.0, 1.0), (0.352, hw - 0.007, 0.50, 0.85, 1.0), (0.367, hw - 0.020, 0.85, 0.50, 1.0),
               (r - 0.001, hw - 0.036, 1.0, 0.1, 1.0)]
    for g in (0.034, -0.034):
        profile += [(r, g + 0.006, 1.0, 0.0, 1.0), (r - 0.007, g + 0.004, 1.0, 0.0, 0.25),
                    (r - 0.007, g - 0.004, 1.0, 0.0, 0.25), (r, g - 0.006, 1.0, 0.0, 1.0)]
    profile += [(r - 0.001, -(hw - 0.036), 1.0, -0.1, 1.0), (RIM_R, -(hw - 0.015), 0.0, -1.0, 0.6)]
    revolve(half, name, zc, [(a, cx + b, c, d, e) for a, b, c, d, e in profile])


def build_rim(half, name, zc):
    face = TRACK / 2 + TIRE_WIDTH / 2 - 0.010
    # Aro: labio pulido y garganta oscura.
    lip = [(RIM_R, face - 0.012, 1.0, 0.3, 0.9), (RIM_R + 0.001, face, 0.4, 1.0, 1.0),
           (RIM_R - 0.011, face, 0.0, 1.0, 1.0), (RIM_R - 0.011, face, -1.0, 0.3, 0.22),
           (RIM_R - 0.022, face - 0.028, -1.0, 0.3, 0.12)]
    revolve(half, name, zc, lip)
    revolve(half, name, zc, [(RIM_R - 0.020, face - 0.026, -1.0, 0.1, 0.10), (RIM_R - 0.032, face - 0.130, -1.0, 0.0, 0.03)], 24)
    # Fondo negro, disco de freno con su campana y pinza.
    back = face - 0.130
    revolve(half, name, zc, [(RIM_R - 0.030, back, 0.0, 1.0, 0.02), (0.195, back, 0.0, 1.0, 0.02)], 24)
    revolve(half, name, zc, [(0.198, back + 0.020, 1.0, 0.2, 0.25), (0.197, back + 0.028, 0.0, 1.0, 0.50),
                             (0.115, back + 0.028, 0.0, 1.0, 0.50), (0.112, back + 0.028, 0.3, 1.0, 0.10),
                             (0.080, back + 0.045, 0.3, 1.0, 0.16)], 32)
    build_caliper(half, name, zc, back + 0.030)
    hub_x = face - 0.046
    revolve(half, name, zc, [(0.064, hub_x - 0.040, 1.0, 0.1, 0.10), (0.060, hub_x - 0.002, 0.9, 0.5, 0.25),
                             (0.056, hub_x + 0.002, 0.2, 1.0, 1.0), (0.036, hub_x + 0.002, 0.0, 1.0, 1.0),
                             (0.036, hub_x + 0.002, 0.3, 1.0, 0.12), (0.030, hub_x + 0.005, 0.2, 1.0, 0.16),
                             (0.0001, hub_x + 0.006, 0.0, 1.0, 0.16)], 20)
    for spoke in range(5):
        base = PI / 2 + 2 * PI * spoke / 5
        for lean in (-1.0, 1.0):
            build_spoke(half, name, zc, base, lean, face, hub_x)


def build_caliper(half, name, zc, x):
    rows = []
    for k in range(5):
        s, c = sincos(PI * (0.10 + 0.075 * k))
        rows.append([(x + dx, WHEEL_R + r * s, zc - r * c)
                     for r, dx in ((0.208, 0.0), (0.206, 0.026), (0.140, 0.026), (0.136, 0.0))])
    for a, b in zip(rows, rows[1:]):
        for j in range(3):
            quad = [a[j], a[j + 1], b[j + 1], b[j]]
            guide = ((0.1, quad[0][1] - WHEEL_R, quad[0][2] - zc), (1.0, 0.0, 0.0),
                     (0.1, WHEEL_R - quad[0][1], zc - quad[0][2]))[j]
            half.polygon(name, flat_face(quad, guide, 0.10 if j == 1 else 0.05))


def flat_face(quad, guide, shade):
    n = norm3(*cross(sub(quad[1], quad[0]), sub(quad[3], quad[0])))
    if dot(n, guide) < 0:
        n = (-n[0], -n[1], -n[2])
    return [(p, n, shade) for p in quad]


def build_spoke(half, name, zc, base, lean, face, hub_x):
    """Radio en uve con su pareja: cara pulida plana, cantos negros y caída cóncava hacia el buje."""
    sb, cb = sincos(base)
    rows = []
    for k in range(5):
        t = k / 4
        r = 0.050 + (RIM_R - 0.014 - 0.050) * t
        side = lean * (0.019 + 0.010 * t + 0.018 * t * t)
        half_w = 0.0170 - 0.004 * t + 0.007 * t * t
        x = hub_x + (face - 0.004 - hub_x) * (0.30 * t + 0.70 * t * t)
        line = []
        for w, d in ((-1.35, 0.040 - 0.012 * t), (-1.0, 0.0), (1.0, 0.0), (1.35, 0.040 - 0.012 * t)):
            off = side + w * half_w
            # Eje radial (cb, sb) y tangencial (-sb, cb) en el plano (y, z).
            line.append((x - d, WHEEL_R + r * cb - off * sb, zc + r * sb + off * cb))
        rows.append(line)
    for r0, r1 in zip(rows, rows[1:]):
        for j in range(3):
            quad = [r0[j], r0[j + 1], r1[j + 1], r1[j]]
            side = (j - 1) * 1.0
            half.polygon(name, flat_face(quad, (0.15, -sb * side, cb * side), 1.0 if j == 1 else 0.07))


# ---------------------------------------------------------------------------------------------------------------
# Sombra de contacto.
# ---------------------------------------------------------------------------------------------------------------

def shadow_alpha(x, z):
    rx, rz = WIDTH / 2 * 1.12, LENGTH / 2 * 1.12
    u, v = x / rx, z / rz
    u2, v2 = u * u, v * v
    t = math.sqrt(math.sqrt(u2 * u2 + v2 * v2))
    alpha = 0.74 * (1 - ease((t - 0.70) / 0.30))
    for zc in (AXLE_FRONT, AXLE_REAR):
        dx, dz = (x - TRACK / 2) / 0.21, (z - zc) / 0.33
        d = math.sqrt(dx * dx + dz * dz)
        alpha = 1 - (1 - alpha) * (1 - 0.65 * (1 - ease(d)))
    return alpha


def build_shadow(mesh):
    rx, rz = WIDTH / 2 * 1.12, LENGTH / 2 * 1.12
    nx, nz = 12, 30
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
        return {"pbrMetallicRoughness": pbr(TIRE, 0.0, 0.55), "alphaMode": "OPAQUE"}
    if name.startswith("RIM_"):
        return {"pbrMetallicRoughness": pbr(RIM, 0.60, 0.24), "alphaMode": "OPAQUE"}
    if name == "TRIM":
        return {"pbrMetallicRoughness": pbr([0.075, 0.079, 0.084, 1.0], 0.0, 0.55), "alphaMode": "OPAQUE"}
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

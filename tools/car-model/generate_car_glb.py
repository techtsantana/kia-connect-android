"""Genera app/src/main/res/raw/car_v1.glb: un turismo genérico para la vista 3D de Inicio (#27).

Obra original del repositorio (MIT). Las cotas son redondas e inventadas; no sigue planos, fotos ni modelos de
ninguna marca. Solo biblioteca estándar, sin red. Determinista: los mismos bytes en cualquier sistema (los números
se redondean antes de empaquetarlos en float32 y el JSON va con claves en orden fijo).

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

GENERATOR = "kia-connect car-model v1"

# Cotas (m).
LENGTH = 4.30
WIDTH = 1.80
HALF_L = LENGTH / 2
HALF_W = WIDTH / 2
WHEEL_R = 0.33
WHEEL_BASE = 2.60
AXLE_Z = WHEEL_BASE / 2
TIRE_WIDTH = 0.22
TIRE_X = 0.76
RIM_R = 0.22
ARCH_R = 0.44
ARCH_Y = 0.27
SILL_Y = 0.24
BELT_Y = 0.92
NOSE_R = 0.38

# Zonas a lo largo de Z (delante = +Z).
HOOD = (0.95, 2.00)
WINDSHIELD = (0.30, 0.95)
ROOF = (-0.90, 0.30)
REAR_GLASS = (-1.45, -0.90)
TRUNK = (-2.00, -1.45)
SUNROOF = (-0.50, 0.15)
DOOR_FRONT = (-0.04, 0.90)
DOOR_REAR = (-0.92, -0.06)
WINDOW_FRONT = (0.00, 0.60)
WINDOW_REAR = (-0.86, -0.08)
LAMP_FRONT = (2.03, HALF_L)
LAMP_REAR = (-HALF_L, -2.04)

# Reparto del parámetro v de media sección (de 0 en el bajo del lateral a 0,5 en el centro del techo).
SEG_SIDE = (0.0, 0.20)
SEG_SHOULDER = (0.20, 0.27)
SEG_GREEN = (0.27, 0.37)
SEG_TOP = (0.37, 0.50)

NODE_ORDER = [
    "HOOD", "TRUNK", "SUNROOF",
    "DOOR_FRONT_LEFT", "DOOR_FRONT_RIGHT", "DOOR_REAR_LEFT", "DOOR_REAR_RIGHT",
    "WINDOW_FRONT_LEFT", "WINDOW_FRONT_RIGHT", "WINDOW_REAR_LEFT", "WINDOW_REAR_RIGHT",
    "TIRE_FRONT_LEFT", "TIRE_FRONT_RIGHT", "TIRE_REAR_LEFT", "TIRE_REAR_RIGHT",
    "BODY", "ROOF", "WINDSHIELD", "REAR_WINDOW",
    "RIM_FRONT_LEFT", "RIM_FRONT_RIGHT", "RIM_REAR_LEFT", "RIM_REAR_RIGHT",
    "LAMP_FRONT", "LAMP_REAR", "SHADOW",
]


def q(value, digits=5):
    """Redondeo previo a float32: absorbe diferencias de último bit entre bibliotecas matemáticas."""
    v = round(value, digits)
    return 0.0 if v == 0 else v


def f32(value):
    return struct.unpack("<f", struct.pack("<f", value))[0]


def clamp(x, lo, hi):
    return lo if x < lo else hi if x > hi else x


def smooth(t):
    t = clamp(t, 0.0, 1.0)
    return t * t * (3 - 2 * t)


def lerp(a, b, t):
    return a + (b - a) * t


# ---------------------------------------------------------------------------------------------------------------
# Carrocería: una superficie paramétrica S(z, v). Cada pieza es una región rectangular de (z, v).
# ---------------------------------------------------------------------------------------------------------------

def nose(z):
    """0 en el centro del coche, 1 en el extremo: redondeo en planta de delante y de detrás."""
    t = (abs(z) - (HALF_L - NOSE_R)) / NOSE_R
    return clamp(t, 0.0, 1.0)


def plan_width(z):
    """Factor de anchura en planta (superelipse en las puntas)."""
    t = nose(z)
    return (1 - t ** 3.5) ** (1 / 3.5)


def top_height(z):
    """Altura del techo o de la tapa (capó, maletero) en cada Z."""
    if z >= HOOD[0]:
        return lerp(1.04, 0.80, smooth((z - HOOD[0]) / (HALF_L - HOOD[0])))
    if z >= WINDSHIELD[0]:
        t = (WINDSHIELD[1] - z) / (WINDSHIELD[1] - WINDSHIELD[0])
        return lerp(1.04, 1.46, math.sin(t * math.pi / 2) ** 1.3)
    if z >= ROOF[0]:
        return 1.46
    if z >= REAR_GLASS[0]:
        t = (ROOF[0] - z) / (ROOF[0] - REAR_GLASS[0])
        return lerp(1.46, 1.10, smooth(t))
    return lerp(1.10, 0.96, smooth((REAR_GLASS[0] - z) / (REAR_GLASS[0] + HALF_L)))


def belt_height(z):
    return min(BELT_Y, top_height(z) - 0.13)


def bottom_height(z):
    y = SILL_Y + 0.12 * nose(z) ** 2
    for zc in (AXLE_Z, -AXLE_Z):
        d = z - zc
        if abs(d) < ARCH_R:
            y = max(y, ARCH_Y + math.sqrt(ARCH_R * ARCH_R - d * d))
    return y


def section_point(z, v):
    """Punto de la superficie. v en [0, 1]: 0 bajo el lateral izquierdo, 0,5 centro del techo, 1 bajo el derecho."""
    side = 1.0
    if v > 0.5:
        side = -1.0
        v = 1.0 - v
    g = plan_width(z)
    hw = HALF_W * g
    top = top_height(z)
    belt = belt_height(z)
    bottom = min(bottom_height(z), belt - 0.02)
    green_h = max(0.0, top - 0.07 - (belt + 0.06))
    cabin = clamp(green_h / 0.41, 0.0, 1.0)
    gw = max(0.0, hw - (0.05 + 0.05 * cabin) * g)
    tumble = 0.13 * cabin * g
    edge_r = 0.07

    # Vertical de las puntas: la sección se estrecha también en altura hacia el centro del morro.
    yc = 0.58
    squash = 0.80 + 0.20 * g

    if v <= SEG_SIDE[1]:
        s = v / SEG_SIDE[1]
        y = lerp(bottom, belt, s)
        x = hw * (0.965 + 0.035 * math.sin(math.pi * s))
    elif v <= SEG_SHOULDER[1]:
        s = (v - SEG_SHOULDER[0]) / (SEG_SHOULDER[1] - SEG_SHOULDER[0])
        a = s * math.pi / 2
        x = gw + (hw * 0.965 - gw) * math.cos(a)
        y = belt + 0.06 * math.sin(a)
    elif v <= SEG_GREEN[1]:
        s = (v - SEG_GREEN[0]) / (SEG_GREEN[1] - SEG_GREEN[0])
        y = belt + 0.06 + green_h * s
        x = gw - tumble * s
    else:
        s = (v - SEG_TOP[0]) / (SEG_TOP[1] - SEG_TOP[0])
        xe = max(0.0, gw - tumble)
        if s < 0.3:
            a = (s / 0.3) * math.pi / 2
            x = xe - edge_r * (1 - math.cos(a)) * g
            y = top - edge_r + edge_r * math.sin(a)
        else:
            u = (s - 0.3) / 0.7
            x0 = xe - edge_r * g
            x = x0 * (1 - u)
            y = top + 0.02 * (1 - (1 - u) ** 2)
    y = yc + (y - yc) * squash if g < 1 else y
    return (side * max(0.0, x), y, z)


def body_normal(z, v):
    e = 1e-4
    p = section_point
    dz = [a - b for a, b in zip(p(z + e, v), p(z - e, v))]
    vv0 = clamp(v - e, 0.0, 1.0)
    vv1 = clamp(v + e, 0.0, 1.0)
    if 0.5 - e < v < 0.5 + e:
        vv0, vv1 = 0.5 - 2 * e, 0.5 + 2 * e
    dv = [a - b for a, b in zip(p(z, vv1), p(z, vv0))]
    n = cross(dv, dz)
    length = math.sqrt(sum(c * c for c in n))
    if length < 1e-12:
        pt = section_point(z, v)
        n = [pt[0], pt[1] - 0.6, pt[2]]
        length = math.sqrt(sum(c * c for c in n)) or 1.0
    return [c / length for c in n]


def cross(a, b):
    return [a[1] * b[2] - a[2] * b[1], a[2] * b[0] - a[0] * b[2], a[0] * b[1] - a[1] * b[0]]


def stations(breaks, lo, hi, step):
    """Lista ordenada de valores en [lo, hi] que incluye los cortes y no deja huecos mayores que step."""
    points = sorted(set([lo, hi] + [b for b in breaks if lo <= b <= hi]))
    out = []
    for a, b in zip(points, points[1:]):
        n = max(1, int(math.ceil((b - a) / step - 1e-9)))
        for i in range(n):
            out.append(q(a + (b - a) * i / n, 6))
    out.append(q(points[-1], 6))
    return out


Z_BREAKS = [
    HOOD[0], HOOD[1], WINDSHIELD[0], ROOF[0], REAR_GLASS[0], TRUNK[0], SUNROOF[0], SUNROOF[1],
    DOOR_FRONT[0], DOOR_FRONT[1], DOOR_REAR[0], DOOR_REAR[1], WINDOW_FRONT[0], WINDOW_FRONT[1],
    WINDOW_REAR[0], WINDOW_REAR[1], LAMP_FRONT[0], LAMP_REAR[1],
    AXLE_Z - ARCH_R, AXLE_Z + ARCH_R, -AXLE_Z - ARCH_R, -AXLE_Z + ARCH_R,
    HALF_L - NOSE_R, -(HALF_L - NOSE_R),
]


def z_stations():
    zs = stations(Z_BREAKS, -HALF_L, HALF_L, 0.08)
    # Más finas en las puntas y en los pasos de rueda.
    fine = []
    for a, b in zip(zs, zs[1:]):
        fine.append(a)
        mid = (a + b) / 2
        if nose(mid) > 0:
            fine.append(q(mid, 6))
    fine.append(zs[-1])
    return fine


def half_v():
    vs = []
    for (a, b), n in ((SEG_SIDE, 7), (SEG_SHOULDER, 4), (SEG_GREEN, 4), (SEG_TOP, 9)):
        for i in range(n):
            vs.append(a + (b - a) * i / n)
    vs.append(0.5)
    return vs


def v_stations():
    left = half_v()
    right = [1.0 - v for v in reversed(left[:-1])]
    return [q(v, 6) for v in left + right]


ZS = z_stations()
VS = v_stations()
V_SIDE_TOP = SEG_SIDE[1]
V_GREEN = SEG_GREEN
V_TOP = SEG_TOP[0]
SUNROOF_V = (0.452, 0.548)
LAMP_V = (0.105, 0.155)


def in_range(x, r):
    return r[0] - 1e-9 <= x <= r[1] + 1e-9


def cell_owner(z0, z1, v0, v1):
    zm = (z0 + z1) / 2
    vm = (v0 + v1) / 2
    left = vm < 0.5
    hv = vm if left else 1.0 - vm
    side = "LEFT" if left else "RIGHT"

    if hv < V_SIDE_TOP:
        if in_range(zm, LAMP_FRONT) and in_range(hv, LAMP_V):
            return "LAMP_FRONT"
        if in_range(zm, LAMP_REAR) and in_range(hv, LAMP_V):
            return "LAMP_REAR"
        if in_range(zm, DOOR_FRONT):
            return "DOOR_FRONT_" + side
        if in_range(zm, DOOR_REAR):
            return "DOOR_REAR_" + side
        return "BODY"
    if V_GREEN[0] <= hv < V_GREEN[1]:
        if in_range(zm, WINDOW_FRONT):
            return "WINDOW_FRONT_" + side
        if in_range(zm, WINDOW_REAR):
            return "WINDOW_REAR_" + side
        return "BODY"
    if hv >= V_TOP:
        if in_range(zm, HOOD):
            return "HOOD"
        if in_range(zm, WINDSHIELD):
            return "WINDSHIELD"
        if in_range(zm, ROOF):
            if in_range(zm, SUNROOF) and SUNROOF_V[0] <= vm <= SUNROOF_V[1]:
                return "SUNROOF"
            return "ROOF"
        if in_range(zm, REAR_GLASS):
            return "REAR_WINDOW"
        if in_range(zm, TRUNK):
            return "TRUNK"
    return "BODY"


class Mesh:
    def __init__(self):
        self.positions = []
        self.normals = []
        self.colors = None
        self.indices = []
        self._index = {}

    def vertex(self, key, position, normal, color=None):
        if key is not None and key in self._index:
            return self._index[key]
        self.positions.append(tuple(q(c) for c in position))
        self.normals.append(tuple(q(c, 4) for c in normal))
        if color is not None:
            if self.colors is None:
                self.colors = []
            self.colors.append(tuple(q(c, 4) for c in color))
        idx = len(self.positions) - 1
        if key is not None:
            self._index[key] = idx
        return idx

    def tri(self, a, b, c):
        if a != b and b != c and a != c:
            self.indices.extend((a, b, c))


def build_body(meshes):
    for i in range(len(ZS) - 1):
        for j in range(len(VS) - 1):
            owner = cell_owner(ZS[i], ZS[i + 1], VS[j], VS[j + 1])
            mesh = meshes[owner]
            ids = {}
            for di in (0, 1):
                for dj in (0, 1):
                    z, v = ZS[i + di], VS[j + dj]
                    ids[(di, dj)] = mesh.vertex(("s", i + di, j + dj), section_point(z, v), body_normal(z, v))
            # Normal de la cara = dS/dv × dS/dz: hacia fuera.
            mesh.tri(ids[(0, 0)], ids[(0, 1)], ids[(1, 0)])
            mesh.tri(ids[(1, 0)], ids[(0, 1)], ids[(1, 1)])
    build_underbody(meshes["BODY"])


def build_underbody(mesh):
    """Suelo y pasos de rueda cerrados, para que no se vea el fondo a través de los arcos."""
    inner = TIRE_X - TIRE_WIDTH / 2 - 0.02
    floor_y = SILL_Y + 0.01
    end = HALF_L - NOSE_R
    corners = [(inner, floor_y, -end), (-inner, floor_y, -end), (inner, floor_y, end), (-inner, floor_y, end)]
    ids = [mesh.vertex(None, c, (0.0, -1.0, 0.0)) for c in corners]
    mesh.tri(ids[0], ids[2], ids[1])
    mesh.tri(ids[1], ids[2], ids[3])
    steps = 16
    radius = ARCH_R - 0.005
    for side in (1.0, -1.0):
        for zc in (AXLE_Z, -AXLE_Z):
            outer = side * (HALF_W - 0.03)
            wall = side * inner
            arc = []
            for k in range(steps + 1):
                a = math.pi * k / steps
                y, z = ARCH_Y + radius * math.sin(a), zc + radius * math.cos(a)
                n = (0.0, -math.sin(a), -math.cos(a))
                arc.append((mesh.vertex(None, (outer, y, z), n), mesh.vertex(None, (wall, y, z), n)))
            for k in range(steps):
                (o0, w0), (o1, w1) = arc[k], arc[k + 1]
                mesh.tri(o0, w0, o1)
                mesh.tri(o1, w0, w1)
            hub = mesh.vertex(None, (wall, ARCH_Y, zc), (side, 0.0, 0.0))
            rim = [mesh.vertex(None, (wall, ARCH_Y + radius * math.sin(math.pi * k / steps),
                                      zc + radius * math.cos(math.pi * k / steps)), (side, 0.0, 0.0))
                   for k in range(steps + 1)]
            for k in range(steps):
                mesh.tri(hub, rim[k], rim[k + 1])


# ---------------------------------------------------------------------------------------------------------------
# Ruedas: neumático por revolución de un perfil y llanta en disco, alrededor del eje X.
# ---------------------------------------------------------------------------------------------------------------

SEGMENTS = 32


def tire_profile():
    """(radio, desplazamiento axial hacia fuera) del flanco exterior al interior, con su normal en (r, a)."""
    hw = TIRE_WIDTH / 2
    pts = []
    pts.append((RIM_R, hw - 0.01, 0.0, 1.0))
    pts.append((0.27, hw, 0.0, 1.0))
    for k in range(5):
        a = (k + 1) / 5 * math.pi / 2
        r = WHEEL_R - 0.03 + 0.03 * math.sin(a)
        ax = hw - 0.03 + 0.03 * math.cos(a)
        pts.append((r, ax, math.sin(a), math.cos(a)))
    pts.append((WHEEL_R, 0.0, 1.0, 0.0))
    for k in range(5):
        a = (k + 1) / 5 * math.pi / 2
        r = WHEEL_R - 0.03 + 0.03 * math.cos(a)
        ax = -(hw - 0.03) - 0.03 * math.sin(a)
        pts.append((r, ax, math.cos(a), -math.sin(a)))
    pts.append((0.27, -hw, 0.0, -1.0))
    pts.append((RIM_R, -(hw - 0.01), 0.0, -1.0))
    return pts


def build_tire(mesh, side, zc):
    profile = tire_profile()
    cx = side * TIRE_X
    for k in range(SEGMENTS + 1):
        angle = 2 * math.pi * (k % SEGMENTS) / SEGMENTS
        ca, sa = math.cos(angle), math.sin(angle)
        for m, (r, ax, nr, na) in enumerate(profile):
            pos = (cx + side * ax, WHEEL_R + r * ca, zc + r * sa)
            nrm = (side * na, nr * ca, nr * sa)
            mesh.vertex(("t", k, m), pos, nrm)
    for k in range(SEGMENTS):
        for m in range(len(profile) - 1):
            a = mesh._index[("t", k, m)]
            b = mesh._index[("t", k, m + 1)]
            c = mesh._index[("t", k + 1, m)]
            d = mesh._index[("t", k + 1, m + 1)]
            if side > 0:
                mesh.tri(a, c, b)
                mesh.tri(b, c, d)
            else:
                mesh.tri(a, b, c)
                mesh.tri(b, d, c)


def build_rim(mesh, side, zc):
    cx = side * (TIRE_X + TIRE_WIDTH / 2 - 0.018)
    rings = [0.0, 0.05, 0.08, 0.17, RIM_R + 0.004]
    depth = [0.004, 0.004, -0.014, -0.022, -0.006]
    center = mesh.vertex(None, (cx + side * depth[0], WHEEL_R, zc), (side, 0.0, 0.0))
    for k in range(SEGMENTS + 1):
        angle = 2 * math.pi * (k % SEGMENTS) / SEGMENTS
        ca, sa = math.cos(angle), math.sin(angle)
        for m in range(1, len(rings)):
            r = rings[m]
            slope = (depth[m] - depth[m - 1]) / (rings[m] - rings[m - 1])
            nrm_r = -slope
            length = math.sqrt(1 + nrm_r * nrm_r)
            nrm = (side / length, nrm_r * ca / length, nrm_r * sa / length)
            mesh.vertex(("r", k, m), (cx + side * depth[m], WHEEL_R + r * ca, zc + r * sa), nrm)
    for k in range(SEGMENTS):
        a = mesh._index[("r", k, 1)]
        b = mesh._index[("r", k + 1, 1)]
        if side > 0:
            mesh.tri(center, a, b)
        else:
            mesh.tri(center, b, a)
        for m in range(1, len(rings) - 1):
            p0 = mesh._index[("r", k, m)]
            p1 = mesh._index[("r", k, m + 1)]
            p2 = mesh._index[("r", k + 1, m)]
            p3 = mesh._index[("r", k + 1, m + 1)]
            if side > 0:
                mesh.tri(p0, p1, p2)
                mesh.tri(p2, p1, p3)
            else:
                mesh.tri(p0, p2, p1)
                mesh.tri(p2, p3, p1)


def build_shadow(mesh):
    rings = 6
    rx, rz = HALF_W - 0.005, HALF_L - 0.005
    y = 0.004
    center = mesh.vertex(None, (0.0, y, 0.0), (0.0, 1.0, 0.0), (0.0, 0.0, 0.0, 0.55))
    for k in range(SEGMENTS + 1):
        angle = 2 * math.pi * (k % SEGMENTS) / SEGMENTS
        for m in range(1, rings + 1):
            t = m / rings
            alpha = 0.55 * (1 - t) ** 1.6
            mesh.vertex(("d", k, m), (rx * t * math.cos(angle), y, rz * t * math.sin(angle)), (0.0, 1.0, 0.0),
                        (0.0, 0.0, 0.0, alpha))
    for k in range(SEGMENTS):
        mesh.tri(center, mesh._index[("d", k + 1, 1)], mesh._index[("d", k, 1)])
        for m in range(1, rings):
            a = mesh._index[("d", k, m)]
            b = mesh._index[("d", k, m + 1)]
            c = mesh._index[("d", k + 1, m)]
            d = mesh._index[("d", k + 1, m + 1)]
            mesh.tri(a, c, b)
            mesh.tri(b, c, d)


# ---------------------------------------------------------------------------------------------------------------
# Materiales: uno por nodo. Los colores reales los pone la app según el tema y el estado.
# ---------------------------------------------------------------------------------------------------------------

PAINT = [0.18, 0.40, 0.55, 1.0]
GLASS = [0.03, 0.06, 0.09, 0.55]
TIRE = [0.02, 0.02, 0.025, 1.0]
RIM = [0.62, 0.66, 0.70, 1.0]


def material_for(name):
    def pbr(color, metallic, roughness):
        return {"baseColorFactor": color, "metallicFactor": metallic, "roughnessFactor": roughness}

    if name in ("BODY", "ROOF", "HOOD", "TRUNK") or name.startswith("DOOR_"):
        m = {"pbrMetallicRoughness": pbr(PAINT, 0.6, 0.35), "alphaMode": "BLEND", "doubleSided": True,
             "extensions": {"KHR_materials_clearcoat": {"clearcoatFactor": 1.0, "clearcoatRoughnessFactor": 0.08}}}
        if name in ("BODY", "ROOF"):
            m["alphaMode"] = "OPAQUE"
        return m
    if name in ("SUNROOF", "WINDSHIELD", "REAR_WINDOW") or name.startswith("WINDOW_"):
        return {"pbrMetallicRoughness": pbr(GLASS, 0.0, 0.05), "alphaMode": "BLEND", "doubleSided": True}
    if name.startswith("TIRE_"):
        return {"pbrMetallicRoughness": pbr(TIRE, 0.0, 0.85), "alphaMode": "BLEND"}
    if name.startswith("RIM_"):
        return {"pbrMetallicRoughness": pbr(RIM, 1.0, 0.3)}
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
    build_body(meshes)
    for side, label in ((1.0, "LEFT"), (-1.0, "RIGHT")):
        for zc, axle in ((AXLE_Z, "FRONT"), (-AXLE_Z, "REAR")):
            build_tire(meshes["TIRE_%s_%s" % (axle, label)], side, zc)
            build_rim(meshes["RIM_%s_%s" % (axle, label)], side, zc)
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
        offset = len(binary)
        binary.extend(pad4(data))
        buffer_views.append({"buffer": 0, "byteOffset": offset, "byteLength": len(data), "target": target})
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
        pos = b"".join(struct.pack("<3f", *p) for p in mesh.positions)
        mins = [f32(min(p[k] for p in mesh.positions)) for k in range(3)]
        maxs = [f32(max(p[k] for p in mesh.positions)) for k in range(3)]
        attributes = {"POSITION": add_accessor(add_view(pos, 34962), 5126, count, "VEC3", mins, maxs)}
        nrm = b"".join(struct.pack("<3f", *n) for n in mesh.normals)
        attributes["NORMAL"] = add_accessor(add_view(nrm, 34962), 5126, count, "VEC3")
        if mesh.colors is not None:
            col = b"".join(struct.pack("<4f", *c) for c in mesh.colors)
            attributes["COLOR_0"] = add_accessor(add_view(col, 34962), 5126, count, "VEC4")
        if count > 65535:
            raise ValueError("demasiados vértices: " + name)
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
    parser = argparse.ArgumentParser(description="Genera el modelo del coche de Inicio (#27).")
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

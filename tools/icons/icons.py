"""
Artikelbilder für Einkaufszettel – eine Quelle für Website (SVG) und Android (VectorDrawable).

Eigener, flacher Stil: Raster 64×64, runde Formen, kräftige Farben, keine Umrisse,
leichte Schattenflächen für Tiefe. Jedes Bild besteht nur aus Pfaden, damit es sich
verlustfrei in Android-Vektorgrafiken umwandeln lässt.

Aufruf: python3 tools/icons/build.py
"""

# ---------------------------------------------------------------- Formen-Helfer

def f(v):
    """Zahl kompakt formatieren."""
    return ('%.2f' % v).rstrip('0').rstrip('.')


def C(cx, cy, r):
    return f"M{f(cx - r)},{f(cy)}a{f(r)},{f(r)} 0 1,0 {f(2 * r)},0a{f(r)},{f(r)} 0 1,0 {f(-2 * r)},0Z"


def E(cx, cy, rx, ry):
    return f"M{f(cx - rx)},{f(cy)}a{f(rx)},{f(ry)} 0 1,0 {f(2 * rx)},0a{f(rx)},{f(ry)} 0 1,0 {f(-2 * rx)},0Z"


def R(x, y, w, h, r=0):
    if r <= 0:
        return f"M{f(x)},{f(y)}h{f(w)}v{f(h)}h{f(-w)}Z"
    r = min(r, w / 2, h / 2)
    return (f"M{f(x + r)},{f(y)}h{f(w - 2 * r)}a{f(r)},{f(r)} 0 0,1 {f(r)},{f(r)}v{f(h - 2 * r)}"
            f"a{f(r)},{f(r)} 0 0,1 {f(-r)},{f(r)}h{f(-(w - 2 * r))}a{f(r)},{f(r)} 0 0,1 {f(-r)},{f(-r)}"
            f"v{f(-(h - 2 * r))}a{f(r)},{f(r)} 0 0,1 {f(r)},{f(-r)}Z")


def P(*pts):
    return 'M' + 'L'.join(f"{f(x)},{f(y)}" for x, y in pts) + 'Z'


def fill(d, color, op=1.0):
    return {'d': d, 'fill': color, 'op': op}


def line(d, color, w=3, op=1.0):
    return {'d': d, 'stroke': color, 'sw': w, 'op': op}


SHADE = '#000000'
SHINE = '#FFFFFF'


def shade(d, op=0.12):
    return fill(d, SHADE, op)


def shine(d, op=0.35):
    return fill(d, SHINE, op)


# ---------------------------------------------------------------- Vorlagen

def carton(body, top, label=None):
    """Getränkekarton mit Giebel (Milch, Saft, Sahne)."""
    s = [
        fill(P((20, 20), (32, 10), (44, 20)), top),
        fill(R(28, 6, 8, 6, 1.5), top),
        fill(R(20, 20, 24, 38, 3), body),
        shade(R(36, 20, 8, 38, 0)),
        fill(R(20, 20, 24, 4, 0), top),
    ]
    if label:
        s.append(fill(C(30, 40, 7), label))
    return s


def bottle(body, cap, label=None, glass=False):
    """Flasche (Wasser, Öl, Bier, Wein, Soßen)."""
    s = [
        fill(R(28, 6, 8, 6, 1.5), cap),
        fill('M27,12h10v6c0,3 7,5 7,11v25a4,4 0 0,1 -4,4h-16a4,4 0 0,1 -4,-4v-25c0,-6 7,-8 7,-11Z', body),
        shade('M37,12v6c0,3 7,5 7,11v25a4,4 0 0,1 -4,4h-4v-46Z', 0.14),
    ]
    if label:
        s.append(fill(R(20, 34, 24, 13, 0), label))
    if glass:
        s.append(shine(R(23, 30, 3, 22, 1.5), 0.35))
    return s


def jar(body, lid, label=None):
    """Glas mit Deckel (Marmelade, Honig, Pesto)."""
    s = [
        fill(R(17, 20, 30, 38, 7), body),
        shade(R(36, 20, 11, 38, 0), 0.12),
        fill(R(15, 11, 34, 11, 3), lid),
        shade(R(15, 18, 34, 4, 0), 0.15),
    ]
    if label:
        s.append(fill(R(17, 32, 30, 14, 0), label))
    s.append(shine(R(21, 25, 3, 26, 1.5), 0.3))
    return s


def bag(body, accent, window=None):
    """Tüte (Mehl, Zucker, Reis, Chips, Kaffee)."""
    s = [
        fill('M17,14h30l4,40a4,4 0 0,1 -4,4h-30a4,4 0 0,1 -4,-4Z', body),
        shade('M40,14h7l4,40a4,4 0 0,1 -4,4h-6Z', 0.12),
        fill(R(16, 8, 32, 8, 2), accent),
        line('M20,12h24', SHADE, 1.5, 0.15),
    ]
    if window:
        s.append(fill(C(32, 38, 9), window))
    return s


def box(body, accent, emblem=None):
    """Schachtel (Müsli, Cornflakes, Waschmittel, Taschentücher)."""
    s = [
        fill(R(16, 8, 30, 50, 3), body),
        fill(P((46, 10), (52, 14), (52, 58), (46, 58)), body),
        shade(P((46, 10), (52, 14), (52, 58), (46, 58)), 0.2),
        fill(R(16, 8, 30, 8, 0), accent),
    ]
    if emblem:
        s.append(fill(C(31, 36, 9), emblem))
    return s


def cup(body, lid, band=None):
    """Becher (Joghurt, Quark)."""
    s = [
        fill(P((14, 24), (50, 24), (45, 56), (19, 56)), body),
        shade(P((38, 24), (50, 24), (45, 56), (37, 56)), 0.12),
        fill(R(12, 18, 40, 8, 3), lid),
    ]
    if band:
        s.append(fill(P((15.5, 34), (48.5, 34), (47.3, 43), (16.7, 43)), band))
    return s


def can(body, top, label=None):
    """Dose (Tierfutter, Kakao)."""
    s = [
        fill(R(16, 16, 32, 40, 4), body),
        shade(R(38, 16, 10, 40, 0), 0.15),
        fill(E(32, 16, 16, 5), top),
        fill(E(32, 16, 12, 3), SHADE, 0.12),
    ]
    if label:
        s.append(fill(R(16, 28, 32, 16, 0), label))
    return s


def pump(body, cap, label=None):
    """Spender-/Spülflasche (Shampoo, Duschgel, Spülmittel)."""
    s = [
        fill(R(26, 6, 12, 6, 2), cap),
        fill(R(29, 11, 6, 5, 1), cap),
        fill(R(20, 16, 24, 42, 8), body),
        shade(R(36, 16, 8, 42, 0), 0.12),
    ]
    if label:
        s.append(fill(R(20, 30, 24, 14, 0), label))
    s.append(shine(R(23, 21, 3, 30, 1.5), 0.3))
    return s


def tube(body, cap, stripe=None):
    """Tube (Zahnpasta, Senf)."""
    s = [
        fill(P((8, 22), (14, 20), (44, 26), (44, 38), (14, 44), (8, 42)), body),
        shade(P((14, 33), (44, 32), (44, 38), (14, 44)), 0.12),
        fill(R(44, 26, 6, 12, 1), cap),
        fill(R(50, 28, 6, 8, 2), cap),
    ]
    if stripe:
        s.append(fill(P((22, 23.5), (30, 25), (30, 39), (22, 40.5)), stripe))
    return s


def roll(paper, core):
    """Rolle (Toilettenpapier, Küchenrolle)."""
    return [
        fill(R(12, 14, 34, 38, 4), paper),
        shade(R(12, 40, 34, 12, 0), 0.08),
        fill(E(46, 33, 8, 19), paper),
        fill(E(46, 33, 8, 19), SHADE, 0.08),
        fill(E(46, 33, 3.5, 8), core),
        line('M20,14v38', SHADE, 1, 0.1),
    ]


def shaker(body, cap):
    return [
        fill(R(19, 22, 26, 36, 8), body),
        shade(R(36, 22, 9, 36, 0), 0.1),
        fill('M21,22c0,-8 4,-14 11,-14s11,6 11,14Z', cap),
        fill(C(27, 15, 1.4), SHADE, 0.35), fill(C(32, 13, 1.4), SHADE, 0.35), fill(C(37, 15, 1.4), SHADE, 0.35),
    ]


# ---------------------------------------------------------------- Bilder

ICONS = {}


def icon(key, keywords, shapes):
    ICONS[key] = {'keywords': keywords, 'shapes': shapes}


# Obst
icon('apfel', ['apfel', 'äpfel'], [
    fill('M32,20c-6,-5 -20,-4 -20,12c0,14 9,24 15,24c3,0 3,-1.5 5,-1.5s2,1.5 5,1.5c6,0 15,-10 15,-24c0,-16 -14,-17 -20,-12Z', '#E5484D'),
    shade('M38,18c6,0 14,3 14,14c0,14 -9,24 -15,24c-1,0 -2,0 -3,-.3c8,-4 12,-14 12,-24c0,-8 -3,-12 -8,-13.7Z', 0.12),
    line('M32,20c0,-5 1,-9 3,-12', '#6B4226', 3),
    fill('M34,13c4,-6 11,-6 13,-5c-2,5 -8,8 -13,5Z', '#3BA55C'),
    shine(E(21, 30, 3, 5), 0.4),
])
icon('banane', ['banane'], [
    fill('M12,22c2,18 18,30 40,24c2,-1 2,-3 0,-4c-18,3 -30,-6 -34,-22c-1,-3 -6,-2 -6,2Z', '#F5C84B'),
    shade('M14,30c6,10 18,17 36,15c2,0 3,1 2,2c-20,6 -34,-4 -38,-17Z', 0.12),
    fill(R(10, 15, 6, 8, 2), '#6B4226'),
    fill(C(52, 44, 2), '#6B4226'),
])
icon('birne', ['birne'], [
    fill('M32,14c-5,0 -6,6 -6,12c0,4 -10,8 -10,18c0,9 7,14 16,14s16,-5 16,-14c0,-10 -10,-14 -10,-18c0,-6 -1,-12 -6,-12Z', '#B5CC4A'),
    shade('M38,26c0,4 10,8 10,18c0,9 -7,14 -16,14c8,-3 11,-8 11,-14c0,-9 -6,-13 -6,-18Z', 0.12),
    line('M32,14c0,-3 1,-6 3,-8', '#6B4226', 3),
    fill('M34,10c3,-4 8,-4 10,-3c-2,4 -6,5 -10,3Z', '#3BA55C'),
    shine(E(24, 42, 2.5, 5), 0.4),
])
icon('orange', ['orange', 'mandarine', 'clementine'], [
    fill(C(32, 35, 20), '#F59E2B'),
    shade('M44,19c6,4 8,10 8,16c0,11 -9,20 -20,20c-4,0 -7,-1 -10,-3c13,2 24,-6 24,-18c0,-6 -1,-11 -2,-15Z', 0.12),
    fill(C(32, 16, 2.5), '#6B4226'),
    fill('M33,15c3,-6 10,-7 13,-5c-3,5 -9,7 -13,5Z', '#3BA55C'),
    shine(E(23, 30, 3, 5), 0.35),
])
icon('zitrone', ['zitrone', 'limette'], [
    fill('M10,34c0,-10 10,-18 22,-18s22,8 22,18s-10,18 -22,18s-22,-8 -22,-18Z', '#F7D74A'),
    fill(E(8, 34, 3, 3.5), '#F7D74A'), fill(E(56, 34, 3, 3.5), '#F7D74A'),
    shade('M32,52c12,0 22,-8 22,-18c0,-3 -1,-6 -2,-8c0,11 -9,22 -24,25Z', 0.12),
    shine(E(22, 28, 6, 3), 0.4),
])
icon('trauben', ['traube', 'weintraube'], [
    line('M32,16c0,-4 2,-7 5,-9', '#6B4226', 3),
    fill('M34,14c4,-5 11,-4 13,-2c-3,5 -9,6 -13,2Z', '#3BA55C'),
    fill(C(24, 22, 7), '#8B5CC7'), fill(C(38, 22, 7), '#8B5CC7'), fill(C(31, 21, 7), '#9D6FD6'),
    fill(C(20, 33, 7), '#8B5CC7'), fill(C(33, 33, 7), '#9D6FD6'), fill(C(44, 32, 6), '#7A4DB3'),
    fill(C(26, 44, 7), '#7A4DB3'), fill(C(39, 44, 7), '#8B5CC7'), fill(C(32, 55, 6), '#7A4DB3'),
    shine(C(29, 19, 2), 0.4), shine(C(31, 31, 2), 0.35),
])
icon('erdbeere', ['erdbeere'], [
    fill('M32,58c-10,-6 -20,-18 -20,-30c0,-6 5,-9 10,-9c4,0 7,2 10,2s6,-2 10,-2c5,0 10,3 10,9c0,12 -10,24 -20,30Z', '#E5484D'),
    shade('M44,19c5,1 8,4 8,9c0,12 -10,24 -20,30c6,-8 14,-20 14,-30c0,-4 -1,-7 -2,-9Z', 0.12),
    fill('M20,20c4,-6 8,-4 12,-8c4,4 8,2 12,8c-5,2 -8,0 -12,4c-4,-4 -7,-2 -12,-4Z', '#3BA55C'),
    fill(E(24, 30, 1, 1.6), '#FBE7A1'), fill(E(32, 34, 1, 1.6), '#FBE7A1'), fill(E(40, 30, 1, 1.6), '#FBE7A1'),
    fill(E(27, 41, 1, 1.6), '#FBE7A1'), fill(E(37, 41, 1, 1.6), '#FBE7A1'), fill(E(32, 49, 1, 1.6), '#FBE7A1'),
])
icon('kirschen', ['kirsche'], [
    line('M22,40c2,-14 8,-24 18,-30', '#3E7D3A', 3),
    line('M42,42c-2,-14 -2,-24 -2,-32', '#3E7D3A', 3),
    fill('M40,10c6,-4 12,-2 14,0c-4,5 -10,5 -14,0Z', '#3BA55C'),
    fill(C(21, 45, 10), '#C93545'), fill(C(43, 47, 10), '#D93F4E'),
    shine(E(17, 41, 2.5, 3.5), 0.4), shine(E(39, 43, 2.5, 3.5), 0.4),
])
icon('pfirsich', ['pfirsich', 'nektarine', 'aprikose'], [
    fill(C(32, 36, 20), '#F7A26B'),
    fill('M32,16c-4,6 -4,30 0,40c-14,-2 -20,-10 -20,-20c0,-11 9,-20 20,-20Z', '#F08C5A'),
    shade('M46,22c4,4 6,9 6,14c0,11 -9,20 -20,20c11,-4 17,-14 14,-34Z', 0.1),
    fill('M33,16c3,-6 10,-7 13,-5c-3,5 -9,7 -13,5Z', '#3BA55C'),
])
icon('ananas', ['ananas'], [
    fill('M32,22l-8,-14l6,6l2,-10l2,10l6,-6Z', '#3BA55C'),
    fill(E(32, 40, 14, 18), '#F2B33D'),
    line('M22,30l20,20M20,40l14,14M26,24l20,20M32,24l-14,14M42,28l-20,20M46,38l-14,14', '#C98A1E', 1.6, 0.8),
    shade('M38,24c6,3 8,9 8,16c0,10 -6,18 -14,18c7,-5 10,-12 10,-18c0,-7 -1,-12 -4,-16Z', 0.1),
])
icon('melone', ['melone', 'wassermelone'], [
    fill('M6,26h52c0,16 -12,28 -26,28s-26,-12 -26,-28Z', '#2F8F46'),
    fill('M10,26h44c0,13 -10,24 -22,24s-22,-11 -22,-24Z', '#F1F5D8'),
    fill('M12,26h40c0,11 -9,21 -20,21s-20,-10 -20,-21Z', '#EF5B5B'),
    fill(E(22, 32, 1.2, 2), '#2B2B2B'), fill(E(32, 36, 1.2, 2), '#2B2B2B'), fill(E(42, 32, 1.2, 2), '#2B2B2B'),
    fill(E(27, 41, 1.2, 2), '#2B2B2B'), fill(E(37, 41, 1.2, 2), '#2B2B2B'),
])
icon('kiwi', ['kiwi'], [
    fill(C(32, 32, 22), '#8A6A3F'),
    fill(C(32, 32, 18), '#8CC63F'),
    fill(C(32, 32, 7), '#F4F1C9'),
    fill(C(32, 21, 1.3), '#2B2B2B'), fill(C(41, 26, 1.3), '#2B2B2B'), fill(C(43, 35, 1.3), '#2B2B2B'),
    fill(C(36, 42, 1.3), '#2B2B2B'), fill(C(26, 42, 1.3), '#2B2B2B'), fill(C(21, 34, 1.3), '#2B2B2B'), fill(C(23, 25, 1.3), '#2B2B2B'),
])
icon('avocado', ['avocado'], [
    fill('M32,6c-8,0 -10,12 -14,20c-4,8 -6,12 -6,18c0,8 8,14 20,14s20,-6 20,-14c0,-6 -2,-10 -6,-18c-4,-8 -6,-20 -14,-20Z', '#3E7D3A'),
    fill('M32,10c-6,0 -8,10 -11,17c-4,8 -5,11 -5,16c0,7 7,11 16,11s16,-4 16,-11c0,-5 -1,-8 -5,-16c-3,-7 -5,-17 -11,-17Z', '#CFE38A'),
    fill(C(32, 40, 8), '#8A5A32'),
    shine(E(29, 37, 2, 3), 0.3),
])

# Gemüse
icon('tomate', ['tomate', 'cherrytomate'], [
    fill(E(32, 37, 21, 18), '#E5484D'),
    shade('M44,22c6,3 9,9 9,15c0,10 -9,18 -21,18c-3,0 -6,-1 -8,-2c14,0 24,-8 24,-18c0,-5 -2,-10 -4,-13Z', 0.12),
    fill('M32,22l-10,-4l7,-2l-5,-6l8,4l2,-8l2,8l8,-4l-5,6l7,2l-10,4Z', '#3BA55C'),
    shine(E(21, 33, 3, 5), 0.35),
])
icon('gurke', ['gurke', 'zucchini'], [
    fill('M10,48c-2,-2 -2,-6 1,-9l26,-26c5,-5 13,-3 15,2c2,4 0,7 -3,10l-26,26c-3,3 -9,3 -13,-3Z', '#3E8E41'),
    shade('M11,51c3,2 7,2 10,-1l26,-26c3,-3 5,-6 3,-10c1,4 -1,7 -4,10l-26,26c-3,3 -6,3 -9,1Z', 0.15),
    fill(C(24, 38, 1.2), '#A7D58C'), fill(C(32, 30, 1.2), '#A7D58C'), fill(C(40, 22, 1.2), '#A7D58C'),
    fill(C(20, 46, 1.2), '#A7D58C'), fill(C(36, 36, 1.2), '#A7D58C'),
])
icon('karotte', ['karotte', 'möhre', 'moehre', 'rüebli'], [
    fill('M44,20c-4,-4 -10,-4 -14,0l-20,30c-2,3 1,6 4,4l30,-20c4,-4 4,-10 0,-14Z', '#F08A24'),
    shade('M46,24c1,3 0,7 -2,10l-30,20c-2,1 -4,0 -4,-2l32,-22c2,-2 4,-4 4,-6Z', 0.12),
    line('M28,30l4,3M22,38l4,3M18,45l3,2', '#C96A10', 2),
    fill('M42,22c0,-8 2,-14 6,-16c0,6 -2,11 -4,15Z', '#3BA55C'),
    fill('M42,22c6,-3 12,-3 16,0c-5,3 -11,3 -16,0Z', '#3BA55C'),
    fill('M42,22c2,-6 6,-10 12,-11c-2,6 -6,10 -12,11Z', '#55B96E'),
])
icon('kartoffel', ['kartoffel'], [
    fill('M14,30c0,-10 10,-16 20,-15c12,1 18,8 18,18c0,12 -10,20 -22,19c-10,-1 -16,-9 -16,-22Z', '#C99A5B'),
    shade('M46,20c4,3 6,8 6,13c0,12 -10,20 -22,19c-4,0 -7,-2 -10,-4c16,3 28,-6 26,-28Z', 0.14),
    fill(E(24, 28, 1.5, 1.2), '#8A6532'), fill(E(36, 26, 1.5, 1.2), '#8A6532'),
    fill(E(30, 40, 1.5, 1.2), '#8A6532'), fill(E(42, 38, 1.5, 1.2), '#8A6532'),
])
icon('zwiebel', ['zwiebel', 'schalotte'], [
    fill('M32,14c-4,6 -20,12 -20,26c0,10 9,17 20,17s20,-7 20,-17c0,-14 -16,-20 -20,-26Z', '#D9934A'),
    line('M32,18c-6,8 -10,16 -10,22c0,8 4,14 10,17M32,18c6,8 10,16 10,22c0,8 -4,14 -10,17', '#B06E2C', 1.6),
    fill('M30,14c0,-4 1,-8 2,-10c1,2 2,6 2,10Z', '#B06E2C'),
    line('M26,57l-2,4M32,57v4M38,57l2,4', '#8A5A32', 1.6),
])
icon('knoblauch', ['knoblauch'], [
    fill('M32,10c-3,6 -18,14 -18,28c0,10 8,16 18,16s18,-6 18,-16c0,-14 -15,-22 -18,-28Z', '#F2EDE3'),
    line('M32,14c-6,8 -9,16 -9,24c0,8 4,14 9,16M32,14c6,8 9,16 9,24c0,8 -4,14 -9,16', '#D8CDBA', 1.6),
    fill('M30,12c0,-4 1,-6 2,-8c1,2 2,4 2,8Z', '#D8CDBA'),
    shade('M40,22c6,5 10,10 10,16c0,10 -8,16 -18,16c8,-4 12,-12 8,-32Z', 0.06),
])
icon('paprika', ['paprika', 'peperoni'], [
    fill('M18,22c-6,4 -6,16 -4,24c2,8 8,10 12,8c3,2 9,2 12,0c4,2 10,0 12,-8c2,-8 2,-20 -4,-24c-4,-3 -8,0 -14,0s-10,-3 -14,0Z', '#E5484D'),
    line('M30,24c-2,10 -2,22 -2,30M36,24c2,10 2,22 2,30', '#B92F36', 1.6),
    fill(R(29, 14, 6, 10, 2), '#3BA55C'),
    fill('M24,22c4,-3 12,-3 16,0c-5,2 -11,2 -16,0Z', '#3E8E41'),
    shine(E(20, 34, 2, 6), 0.35),
])
icon('salat', ['salat', 'kopfsalat', 'eisberg', 'spinat', 'rucola', 'mangold'], [
    fill(C(32, 36, 22), '#4FAF5A'),
    fill('M14,30c4,-14 18,-18 28,-12c-10,0 -18,6 -22,18Z', '#7BC86C'),
    fill('M50,30c-4,-14 -18,-18 -28,-12c10,0 18,6 22,18Z', '#7BC86C'),
    fill(C(32, 38, 12), '#9AD77E'),
    line('M32,30v22M24,40l8,6M40,40l-8,6', '#E9F7D8', 2),
])
icon('brokkoli', ['brokkoli', 'blumenkohl'], [
    fill('M28,38l-4,18h16l-4,-18Z', '#8CC63F'),
    fill(C(22, 30, 10), '#3E8E41'), fill(C(42, 30, 10), '#3E8E41'), fill(C(32, 22, 11), '#4FAF5A'),
    fill(C(32, 34, 9), '#4FAF5A'),
    shine(C(29, 18, 3), 0.2),
])
icon('mais', ['mais'], [
    fill('M32,6c-6,0 -10,10 -10,24s4,24 10,24s10,-10 10,-24s-4,-24 -10,-24Z', '#F5C84B'),
    line('M26,16h12M24,24h16M24,32h16M24,40h16M26,48h12M32,8v44', '#D9A520', 1.4),
    fill('M22,30c-8,6 -10,16 -6,28c6,-4 12,-8 16,-6c-6,-6 -10,-14 -10,-22Z', '#3E8E41'),
    fill('M42,30c8,6 10,16 6,28c-6,-4 -12,-8 -16,-6c6,-6 10,-14 10,-22Z', '#55B96E'),
])
icon('pilze', ['pilz', 'champignon'], [
    fill(R(26, 32, 12, 22, 5), '#F2E6D3'),
    shade(R(33, 32, 5, 22, 0), 0.08),
    fill('M8,34c0,-14 11,-24 24,-24s24,10 24,24Z', '#B9845A'),
    shade('M40,12c9,4 16,12 16,22h-10c0,-10 -2,-16 -6,-22Z', 0.12),
    shine(E(22, 22, 4, 2.5), 0.3),
])
icon('chili', ['chili', 'pfefferoni'], [
    fill('M44,18c4,2 6,6 4,12c-4,14 -18,24 -36,26c-2,0 -3,-2 -1,-3c14,-4 24,-14 26,-28c1,-5 4,-8 7,-7Z', '#E23B3B'),
    shade('M48,26c0,2 0,3 -1,5c-4,13 -17,22 -34,25c16,-6 30,-14 35,-30Z', 0.15),
    fill('M42,18c0,-4 2,-8 6,-10c1,4 0,7 -2,10Z', '#3BA55C'),
    fill('M40,20c3,-3 7,-3 10,-1c-3,3 -7,3 -10,1Z', '#3E8E41'),
])

# Backwaren
icon('brot', ['brot', 'vollkornbrot', 'mischbrot'], [
    fill('M8,36c0,-12 10,-20 24,-20s24,8 24,20v12a6,6 0 0,1 -6,6h-36a6,6 0 0,1 -6,-6Z', '#C98A4B'),
    shade('M8,44h48v4a6,6 0 0,1 -6,6h-36a6,6 0 0,1 -6,-6Z', 0.14),
    line('M20,24l6,8M30,21l6,8M40,23l6,8', '#F3D2A2', 3),
])
icon('broetchen', ['brötchen', 'broetchen', 'semmel', 'weckle'], [
    fill(E(32, 38, 22, 15), '#D9984F'),
    shade('M10,40c2,8 11,13 22,13s20,-5 22,-13c-6,6 -14,8 -22,8s-16,-2 -22,-8Z', 0.14),
    line('M32,24c-2,10 -2,18 0,28', '#F3D2A2', 3),
    shine(E(22, 32, 4, 2), 0.25),
])
icon('baguette', ['baguette', 'stangenbrot'], [
    fill('M8,48c-3,-3 -2,-7 2,-10l30,-26c5,-4 11,-4 14,0s2,9 -2,13l-28,26c-5,4 -12,1 -16,-3Z', '#D99A55'),
    shade('M10,52c4,3 9,4 14,0l28,-26c2,-2 3,-4 3,-6c0,3 -2,6 -4,8l-28,26c-4,3 -9,2 -13,-2Z', 0.14),
    line('M16,40l6,4M26,32l6,4M36,23l6,4', '#F3D2A2', 2.6),
])
icon('toast', ['toast', 'toastbrot', 'sandwich'], [
    fill('M12,26c-4,-10 4,-18 20,-18s24,8 20,18v26a4,4 0 0,1 -4,4h-32a4,4 0 0,1 -4,-4Z', '#C98A4B'),
    fill('M16,26c-3,-7 3,-14 16,-14s19,7 16,14v24a2,2 0 0,1 -2,2h-28a2,2 0 0,1 -2,-2Z', '#F6DDB0'),
])
icon('croissant', ['croissant', 'hörnchen'], [
    fill('M6,40c2,-6 8,-8 12,-6l-2,-8c4,-2 8,-2 10,0l2,-6c4,-2 8,-2 12,0l2,6c2,-2 6,-2 10,0l-2,8c4,-2 10,0 12,6c-6,4 -14,6 -20,4c-4,4 -12,4 -16,0c-6,2 -14,0 -20,-4Z', '#E0A04F'),
    line('M18,34c1,4 2,7 4,10M26,26c0,6 1,12 3,18M38,26c0,6 -1,12 -3,18M46,34c-1,4 -2,7 -4,10', '#B97528', 2),
])
icon('brezel', ['brezel', 'breze', 'laugen'], [
    line('M32,30c-10,-14 -24,-10 -24,2c0,12 14,16 24,4c10,12 24,8 24,-4c0,-12 -14,-16 -24,-2c-6,9 -10,18 -14,22M32,30c6,9 10,18 14,22', '#8A4E1E', 7),
    fill(C(20, 26, 1), '#FFFFFF'), fill(C(44, 26, 1), '#FFFFFF'), fill(C(26, 38, 1), '#FFFFFF'), fill(C(40, 38, 1), '#FFFFFF'),
])
icon('kuchen', ['kuchen', 'torte', 'muffin'], [
    fill(P((8, 34), (56, 34), (56, 54), (8, 54)), '#F2C78A'),
    fill(R(8, 28, 48, 8, 0), '#F5F0E6'),
    fill('M8,28c4,6 8,6 12,0c4,6 8,6 12,0c4,6 8,6 12,0c4,6 8,6 12,0v-4h-48Z', '#F5F0E6'),
    fill(R(8, 42, 48, 4, 0), '#E5484D'),
    fill(C(32, 18, 5), '#E5484D'), line('M32,13c0,-3 2,-5 4,-6', '#3E8E41', 1.6),
])

# Milchprodukte & Eier
icon('milch', ['milch', 'h-milch', 'hafermilch', 'sojamilch', 'mandelmilch'], carton('#F7FAFC', '#3B82C4', '#D6E8F7'))
icon('sahne', ['sahne', 'schlagsahne', 'schmand', 'saure sahne', 'creme fraiche'], carton('#FFF7E8', '#7C5CC7', '#E9E0FA'))
icon('butter', ['butter', 'margarine'], [
    fill(P((8, 34), (40, 34), (56, 26), (24, 26)), '#FBE7A1'),
    fill(R(8, 34, 32, 16, 1), '#F7D96B'),
    fill(P((40, 34), (56, 26), (56, 42), (40, 50)), '#E9C24A'),
    fill(R(8, 40, 32, 5, 0), '#3B82C4'),
    fill(P((40, 40), (56, 32), (56, 37), (40, 45)), '#2F6CA8'),
])
icon('kaese', ['käse', 'kaese', 'gouda', 'emmentaler', 'mozzarella', 'parmesan', 'feta'], [
    fill(P((6, 30), (50, 14), (58, 30)), '#FCE38A'),
    fill(R(6, 30, 52, 22, 2), '#F7C948'),
    fill(C(18, 40, 4), '#E3A92C'), fill(C(34, 46, 3), '#E3A92C'), fill(C(46, 37, 3.5), '#E3A92C'),
    fill(E(28, 24, 3, 1.5), '#E3A92C'),
])
icon('joghurt', ['joghurt', 'jogurt', 'skyr'], cup('#FFFFFF', '#E5484D', '#F7B2B4'))
icon('quark', ['quark', 'frischkäse', 'hüttenkäse'], cup('#FFFFFF', '#3B82C4', '#BBD7F0'))
icon('eier', ['ei', 'eier'], [
    fill(R(6, 34, 52, 18, 4), '#C9A27A'),
    fill(E(20, 30, 9, 12), '#F4E4CF'), fill(E(44, 30, 9, 12), '#EBD3B5'), fill(E(32, 28, 9, 13), '#FAF1E4'),
    fill(R(6, 38, 52, 14, 4), '#C9A27A'),
    shade(R(6, 46, 52, 6, 0), 0.1),
])

# Fleisch & Fisch
icon('fleisch', ['fleisch', 'steak', 'schnitzel', 'braten', 'rind', 'schwein', 'gulasch'], [
    fill('M14,24c6,-10 24,-14 36,-6c10,7 8,22 -2,28c-10,6 -22,8 -30,4c-8,-4 -10,-16 -4,-26Z', '#D94B4B'),
    fill('M18,26c5,-7 19,-10 29,-4c7,5 6,16 -1,21c-8,5 -18,6 -24,3c-6,-3 -8,-12 -4,-20Z', '#E86A6A'),
    fill(C(40, 32, 6), '#F7E3D3'), fill(C(40, 32, 3), '#D94B4B'),
])
icon('hackfleisch', ['hackfleisch', 'hack', 'gehacktes'], [
    fill(R(8, 30, 48, 22, 4), '#3B82C4'),
    fill('M12,32c0,-8 8,-12 20,-12s20,4 20,12Z', '#D94B4B'),
    line('M18,28c2,-2 4,-2 6,0M28,25c2,-2 4,-2 6,0M38,28c2,-2 4,-2 6,0M22,32c2,-2 4,-2 6,0M34,32c2,-2 4,-2 6,0', '#F28B8B', 1.6),
    fill(R(8, 36, 48, 4, 0), SHINE, 0.3),
])
icon('haehnchen', ['hähnchen', 'haehnchen', 'huhn', 'hühnchen', 'pute', 'chicken', 'schenkel', 'flügeli'], [
    fill('M30,36c-8,-8 -6,-22 6,-26c12,-4 20,6 18,16c-2,10 -12,16 -20,14Z', '#D9984F'),
    shade('M50,18c4,8 0,18 -8,20c-4,1 -8,0 -12,-2c10,2 20,-6 20,-18Z', 0.14),
    fill(R(16, 38, 6, 16, 3), '#F7EBDC'),
    fill('M22,44l8,-8l4,4l-8,8Z', '#F7EBDC'),
    fill(C(14, 54, 4), '#F7EBDC'), fill(C(19, 57, 4), '#F7EBDC'),
])
icon('wurst', ['wurst', 'würstchen', 'salami', 'bratwurst', 'wiener'], [
    fill('M10,40c-2,-6 2,-10 8,-10h28c6,0 10,4 8,10c-2,6 -6,8 -12,8h-20c-6,0 -10,-2 -12,-8Z', '#C2563A'),
    shade('M10,42c2,4 6,6 12,6h20c6,0 10,-2 12,-6c-2,2 -6,3 -12,3h-20c-6,0 -10,-1 -12,-3Z', 0.15),
    line('M8,36l-3,-3M56,36l3,-3', '#8A3A24', 2.5),
    shine(R(18, 33, 22, 3, 1.5), 0.3),
])
icon('schinken', ['schinken', 'speck', 'bacon', 'aufschnitt'], [
    fill('M8,40c4,-10 10,-4 14,-12c4,-8 10,-6 14,-14c4,8 10,4 14,12c4,8 8,4 10,12c-4,8 -10,4 -14,10c-4,6 -10,6 -14,0c-4,-6 -10,0 -14,-8c-4,-6 -8,2 -10,0Z', '#EB8A8A'),
    line('M12,40c6,-6 10,0 14,-8c4,-8 10,-4 14,-12M30,44c4,-6 10,-2 14,-8c4,-6 8,-2 12,-4', '#FFFFFF', 2.5, 0.8),
])
icon('fisch', ['fisch', 'lachs', 'thunfisch', 'forelle', 'garnelen', 'shrimps'], [
    fill('M6,32c8,-12 22,-16 34,-12c6,2 10,6 12,12c-2,6 -6,10 -12,12c-12,4 -26,0 -34,-12Z', '#4C9BD6'),
    fill('M50,32l10,-10v20Z', '#3B82C4'),
    shade('M6,32c8,10 22,14 34,12c6,-2 10,-6 12,-12Z', 0.12),
    line('M26,22c4,6 4,14 0,20', '#FFFFFF', 1.6, 0.6),
    fill(C(16, 29, 2.5), '#FFFFFF'), fill(C(16, 29, 1.2), '#1F2933'),
])
icon('tofu', ['tofu', 'tempeh', 'seitan'], [
    fill(P((10, 28), (34, 18), (54, 26), (30, 36)), '#FFF8E7'),
    fill(P((10, 28), (30, 36), (30, 54), (10, 46)), '#F2E6C9'),
    fill(P((30, 36), (54, 26), (54, 44), (30, 54)), '#E6D6AE'),
])

# Vorrat
icon('nudeln', ['nudeln', 'pasta', 'spaghetti', 'penne', 'spirelli', 'lasagne'], [
    fill(R(14, 14, 36, 44, 4), '#F2D06B'),
    fill(P((14, 22), (50, 22), (50, 26), (14, 26)), '#E5484D'),
    line('M22,30l4,22M30,30l2,22M38,30l-2,22M44,32l-4,20', '#D9A520', 3),
    fill(R(20, 8, 24, 8, 2), '#E5484D'),
])
icon('reis', ['reis', 'basmati', 'risotto', 'couscous', 'bulgur', 'quinoa'], bag('#F7F7F2', '#3B82C4', '#E3EEF8'))
icon('mehl', ['mehl', 'stärke', 'backpulver', 'hefe'], bag('#F5EBDD', '#C98A4B', '#FFFFFF'))
icon('zucker', ['zucker', 'puderzucker', 'süßstoff'], bag('#FFFFFF', '#E5484D', '#FCE3E4'))
icon('salz', ['salz'], shaker('#FFFFFF', '#9AA5B1'))
icon('pfeffer', ['pfeffer', 'gewürz', 'gewürze', 'paprikapulver', 'zimt', 'oregano'], shaker('#5B4636', '#9AA5B1'))
icon('oel', ['öl', 'oel', 'rapsöl', 'sonnenblumenöl', 'speiseöl'], bottle('#F5C84B', '#3E8E41', '#FFF7D6', glass=True))
icon('olivenoel', ['olivenöl', 'olivenoel', 'oliven'], bottle('#7C9A2E', '#3E5F1A', '#E8F0C8', glass=True))
icon('essig', ['essig', 'balsamico'], bottle('#7A3B2E', '#2B2B2B', '#F2E6D3', glass=True))
icon('honig', ['honig', 'sirup', 'ahornsirup'], jar('#F2A922', '#8A5A32', '#FFF2CC'))
icon('marmelade', ['marmelade', 'konfitüre', 'aufstrich', 'nutella', 'erdnussbutter'], jar('#C93545', '#F2F2F2', '#FFF7E8'))
icon('pesto', ['pesto', 'tomatenmark'], jar('#5E9C3C', '#E5484D', '#FFF7E8'))
icon('tomatensosse', ['tomatensoße', 'tomatensosse', 'passata', 'soße', 'sosse', 'sauce', 'dosentomaten'], jar('#D63B30', '#3E8E41', '#FFF7E8'))
icon('ketchup', ['ketchup', 'bbq'], [
    fill(R(26, 4, 12, 8, 2), '#F2F2F2'),
    fill('M24,12h16l4,10v32a4,4 0 0,1 -4,4h-16a4,4 0 0,1 -4,-4v-32Z', '#D63B30'),
    shade('M36,12h4l4,10v32a4,4 0 0,1 -4,4h-4Z', 0.14),
    fill(R(20, 30, 24, 14, 0), '#FFFFFF'),
    fill(C(32, 37, 4), '#D63B30'),
])
icon('senf', ['senf', 'mayonnaise', 'mayo', 'remoulade'], tube('#F2C230', '#3B82C4', '#FFFFFF'))
icon('muesli', ['müsli', 'muesli', 'granola'], box('#8AB65A', '#5A8A30', '#F2D06B'))
icon('cornflakes', ['cornflakes', 'flakes', 'cerealien'], box('#F59E2B', '#E5484D', '#FCE38A'))
icon('haferflocken', ['haferflocken', 'porridge', 'hafer'], bag('#E9D9B8', '#8A6A3F', '#FFF7E8'))
icon('kaffee', ['kaffee', 'espresso', 'kaffeebohnen', 'kaffeepads', 'kapseln'], [
    fill('M12,24h32v18c0,8 -6,14 -14,14h-4c-8,0 -14,-6 -14,-14Z', '#FFFFFF'),
    line('M44,28h4c4,0 6,3 6,6s-2,6 -6,6h-4', '#FFFFFF', 4),
    fill(R(12, 24, 32, 5, 0), '#6B4226'),
    fill(R(8, 56, 40, 4, 2), '#FFFFFF'),
    line('M22,8c-3,4 3,6 0,10M32,8c-3,4 3,6 0,10', '#9AA5B1', 2.4),
    shade('M36,24h8v18c0,8 -6,14 -14,14h-4c10,-2 10,-10 10,-14Z', 0.1),
])
icon('tee', ['tee', 'teebeutel', 'kräutertee', 'früchtetee'], [
    fill('M10,26h36v14c0,10 -8,16 -18,16s-18,-6 -18,-16Z', '#E8F3EA'),
    line('M46,30h3c4,0 6,3 6,6s-2,6 -6,6h-4', '#E8F3EA', 4),
    fill(R(10, 26, 36, 5, 0), '#B5742F'),
    line('M30,26v-12', '#9AA5B1', 1.4),
    fill(R(26, 8, 8, 8, 1), '#3BA55C'),
    shade('M38,26h8v14c0,10 -8,16 -18,16c8,-3 10,-8 10,-16Z', 0.1),
])
icon('kakao', ['kakao', 'trinkschokolade'], can('#6B4226', '#9AA5B1', '#F2D06B'))
icon('schokolade', ['schokolade', 'schoko', 'süßigkeiten', 'riegel'], [
    fill(R(14, 6, 36, 52, 3), '#6B3E23'),
    line('M26,6v52M38,6v52M14,19h36M14,32h36M14,45h36', '#4E2B16', 2),
    fill('M14,36l36,-12v34a3,3 0 0,1 -3,3h-30a3,3 0 0,1 -3,-3Z', '#3B82C4'),
    fill('M14,36l36,-12v6l-36,12Z', '#C9D6E3'),
])
icon('kekse', ['kekse', 'keks', 'plätzchen', 'cookies', 'zwieback'], [
    fill(C(32, 32, 22), '#D9A15B'),
    shade('M46,15c6,4 8,10 8,17c0,12 -10,22 -22,22c-5,0 -9,-1 -12,-4c16,2 30,-14 26,-35Z', 0.12),
    fill(C(24, 24, 3), '#5B3A1E'), fill(C(38, 22, 2.5), '#5B3A1E'), fill(C(30, 36, 3), '#5B3A1E'),
    fill(C(42, 38, 2.5), '#5B3A1E'), fill(C(22, 42, 2.5), '#5B3A1E'), fill(C(34, 48, 2), '#5B3A1E'),
])
icon('chips', ['chips', 'flips', 'snacks', 'cracker', 'salzstangen'], [
    fill('M14,10h36l-2,8l4,4l-4,30l2,6h-36l2,-6l-4,-30l4,-4Z', '#E5484D'),
    fill(R(14, 8, 36, 5, 1), '#B92F36'), fill(R(14, 55, 36, 5, 1), '#B92F36'),
    fill(E(32, 34, 10, 7), '#F5C84B'), fill(E(30, 33, 6, 4), '#FBE08A'),
])
icon('nuesse', ['nüsse', 'nuesse', 'erdnüsse', 'mandeln', 'cashews', 'walnüsse', 'haselnüsse'], [
    fill(E(22, 36, 11, 14), '#C98A4B'), line('M22,24v24M16,28c2,6 2,12 0,18M28,28c-2,6 -2,12 0,18', '#8A5A32', 1.4),
    fill('M44,22c6,0 10,6 10,14c0,10 -6,18 -10,18s-10,-8 -10,-18c0,-8 4,-14 10,-14Z', '#E0B07A'),
    fill('M44,22c-2,8 -2,24 0,32', '#C98A4B'),
    line('M44,22c-2,8 -2,24 0,32', '#B0763A', 1.4),
])

# Tiefkühl & Fertig
icon('pizza', ['pizza'], [
    fill('M32,58l-24,-42c14,-8 34,-8 48,0Z', '#F2C14E'),
    fill('M8,16c14,-8 34,-8 48,0l-3,5c-12,-7 -30,-7 -42,0Z', '#C98A4B'),
    fill(C(26, 26, 4), '#D63B30'), fill(C(38, 28, 4), '#D63B30'), fill(C(32, 40, 3.5), '#D63B30'),
    fill(C(31, 20, 1.6), '#3E8E41'), fill(C(36, 36, 1.6), '#3E8E41'),
])
icon('eis', ['eis', 'speiseeis', 'eiscreme'], [
    fill('M20,32h24l-12,28Z', '#E0A04F'),
    line('M24,36l12,10M28,46l10,-10M22,32l18,16', '#B97528', 1.4, 0.7),
    fill(C(26, 26, 9), '#F7B2C4'), fill(C(38, 26, 9), '#FBE7A1'), fill(C(32, 17, 9), '#9C6B4E'),
    shine(C(29, 13, 2.5), 0.3),
])
icon('tiefkuehl', ['tiefkühl', 'tiefkuehl', 'tk', 'pommes', 'fischstäbchen'], [
    fill(R(12, 10, 40, 46, 4), '#5DADE2'),
    fill(R(12, 10, 40, 10, 0), '#2E86C1'),
    line('M32,28v20M23,33l18,10M41,33l-18,10', '#FFFFFF', 2.6),
    line('M32,28l-3,-3M32,28l3,-3M32,48l-3,3M32,48l3,3', '#FFFFFF', 2),
])

# Getränke
icon('wasser', ['wasser', 'mineralwasser', 'sprudel', 'stilles wasser'], bottle('#8ECAE6', '#1F6FB2', '#FFFFFF', glass=True))
icon('saft', ['saft', 'orangensaft', 'apfelsaft', 'multivitamin', 'smoothie'], carton('#F59E2B', '#3BA55C', '#FFE0B2'))
icon('cola', ['cola', 'spezi', 'limo', 'limonade', 'eistee', 'fanta', 'sprite'], bottle('#5B2E1E', '#D63B30', '#D63B30', glass=True))
icon('bier', ['bier', 'pils', 'radler', 'weizen'], bottle('#8A5A1E', '#F2C230', '#F2C230', glass=True))
icon('wein', ['wein', 'rotwein', 'weißwein', 'rosé'], [
    fill(R(28, 4, 8, 6, 1), '#7A1F2B'),
    fill('M28,10h8v12c0,3 6,5 6,10v22a4,4 0 0,1 -4,4h-12a4,4 0 0,1 -4,-4v-22c0,-5 6,-7 6,-10Z', '#5C1A26'),
    fill(R(22, 36, 20, 12, 0), '#F5EBDD'),
    shine(R(25, 30, 2.5, 22, 1.2), 0.3),
])
icon('sekt', ['sekt', 'champagner', 'prosecco'], [
    fill(R(27, 2, 10, 12, 2), '#D9B04A'),
    fill('M28,14h8v8c0,3 6,5 6,10v22a4,4 0 0,1 -4,4h-12a4,4 0 0,1 -4,-4v-22c0,-5 6,-7 6,-10Z', '#2F5D3A'),
    fill(R(22, 36, 20, 12, 0), '#F5EBDD'),
    shine(R(25, 30, 2.5, 22, 1.2), 0.3),
])

# Haushalt & Drogerie
icon('toilettenpapier', ['toilettenpapier', 'klopapier', 'wc-papier'], roll('#FFFFFF', '#C9A27A'))
icon('kuechenrolle', ['küchenrolle', 'kuechenrolle', 'küchenpapier', 'servietten'], [
    fill(R(10, 8, 30, 48, 4), '#FFFFFF'),
    shade(R(30, 8, 10, 48, 0), 0.06),
    fill(E(40, 32, 7, 24), '#F4F4F4'),
    fill(E(40, 32, 3, 8), '#C9A27A'),
    line('M10,20h30M10,32h30M10,44h30', '#B5D3EA', 1.4, 0.9),
])
icon('taschentuecher', ['taschentücher', 'taschentuecher', 'tempo', 'kosmetiktücher'], [
    fill(R(8, 28, 48, 26, 4), '#5DADE2'),
    fill(R(8, 28, 48, 8, 0), '#2E86C1'),
    fill('M22,30c0,-10 4,-18 10,-20c6,2 10,10 10,20Z', '#FFFFFF'),
    line('M32,12c-2,6 -2,12 0,18', '#D9E6F2', 1.4),
])
icon('spuelmittel', ['spülmittel', 'spuelmittel', 'reiniger', 'putzmittel', 'spülmaschinentabs', 'tabs'], pump('#7BC86C', '#2F8F46', '#FFFFFF'))
icon('schwamm', ['schwamm', 'schwämme', 'lappen', 'spültuch'], [
    fill(R(8, 30, 48, 20, 4), '#F7D96B'),
    fill(R(8, 24, 48, 9, 3), '#3BA55C'),
    fill(C(18, 40, 2), '#E3B93C'), fill(C(30, 44, 2), '#E3B93C'), fill(C(44, 38, 2), '#E3B93C'), fill(C(50, 45, 1.5), '#E3B93C'),
])
icon('waschmittel', ['waschmittel', 'weichspüler', 'colorwaschmittel', 'waschpulver'], box('#3B82C4', '#E5484D', '#FFFFFF'))
icon('muellbeutel', ['müllbeutel', 'muellbeutel', 'müllsäcke', 'mülltüten'], [
    fill('M14,30c0,-8 8,-14 18,-14s18,6 18,14l2,22a6,6 0 0,1 -6,6h-28a6,6 0 0,1 -6,-6Z', '#3D4852'),
    fill('M26,16l-4,-8c4,-2 6,2 10,4c4,-2 6,-6 10,-4l-4,8Z', '#3D4852'),
    line('M22,30c4,4 6,12 6,22M40,30c-2,6 -2,14 0,22', '#5A6773', 1.6),
    shine(E(22, 36, 2, 6), 0.15),
])
icon('zahnpasta', ['zahnpasta', 'zahncreme'], tube('#FFFFFF', '#3B82C4', '#5DADE2'))
icon('zahnbuerste', ['zahnbürste', 'zahnbuerste', 'zahnseide'], [
    line('M10,54l34,-34', '#5DADE2', 6),
    fill(R(40, 8, 8, 14, 2), '#FFFFFF'),
    fill(R(48, 8, 6, 14, 2), '#E0F2FE'),
    fill(P((38, 22), (48, 22), (48, 26), (42, 26)), '#5DADE2'),
])
icon('shampoo', ['shampoo', 'spülung', 'conditioner', 'haarspülung'], pump('#9B6BD6', '#4E2E86', '#FFFFFF'))
icon('duschgel', ['duschgel', 'duschbad', 'badezusatz'], pump('#4CB8C4', '#1F7A86', '#FFFFFF'))
icon('seife', ['seife', 'handseife', 'flüssigseife'], [
    fill(R(10, 28, 44, 24, 10), '#F7B2C4'),
    shade(R(10, 42, 44, 10, 5), 0.1),
    shine(E(26, 34, 8, 3), 0.35),
    fill(C(20, 20, 5), '#FFFFFF', 0.9), fill(C(30, 14, 3.5), '#FFFFFF', 0.9), fill(C(42, 20, 4), '#FFFFFF', 0.9),
])
icon('deo', ['deo', 'deodorant', 'deospray'], [
    fill(R(22, 4, 20, 10, 3), '#2E86C1'),
    fill(R(20, 14, 24, 44, 5), '#9AA5B1'),
    shade(R(36, 14, 8, 44, 0), 0.15),
    fill(R(20, 26, 24, 18, 0), '#2E86C1'),
    shine(R(23, 16, 3, 38, 1.5), 0.35),
])
icon('windeln', ['windeln', 'windel', 'feuchttücher'], [
    fill('M8,20h48v8c0,14 -10,26 -24,26s-24,-12 -24,-26Z', '#FFFFFF'),
    fill(R(8, 18, 48, 6, 2), '#BBD7F0'),
    fill(R(6, 22, 8, 8, 2), '#5DADE2'), fill(R(50, 22, 8, 8, 2), '#5DADE2'),
    fill(C(32, 38, 4), '#F7D96B'),
])
icon('batterien', ['batterien', 'batterie', 'akku'], [
    fill(R(14, 14, 16, 40, 3), '#2B2B2B'), fill(R(14, 14, 16, 12, 0), '#E9A23B'), fill(R(19, 10, 6, 5, 1), '#9AA5B1'),
    fill(R(34, 14, 16, 40, 3), '#2B2B2B'), fill(R(34, 14, 16, 12, 0), '#E9A23B'), fill(R(39, 10, 6, 5, 1), '#9AA5B1'),
    line('M22,34v8M18,38h8', '#FFFFFF', 2), line('M38,38h8', '#FFFFFF', 2),
])
icon('katzenfutter', ['katzenfutter', 'katze', 'katzenstreu'], can('#F59E2B', '#9AA5B1', '#FFFFFF') + [
    fill('M24,40l2,-8l4,4h4l4,-4l2,8c0,4 -4,4 -8,4s-8,0 -8,-4Z', '#F59E2B'),
])
icon('hundefutter', ['hundefutter', 'hund', 'leckerli'], can('#8A5A32', '#9AA5B1', '#FFFFFF') + [
    fill('M22,36a3,3 0 1,1 4,-3h12a3,3 0 1,1 4,3a3,3 0 1,1 -4,3h-12a3,3 0 1,1 -4,-3Z', '#C98A4B'),
])
icon('blumen', ['blumen', 'blume', 'strauß', 'tulpen', 'rosen'], [
    fill(P((20, 34), (44, 34), (38, 58), (26, 58)), '#3B82C4'),
    line('M32,34v-12M26,34l-6,-10M38,34l6,-10', '#3E8E41', 2.4),
    fill(C(32, 16, 7), '#E5484D'), fill(C(18, 22, 6), '#F7B2C4'), fill(C(46, 22, 6), '#F5C84B'),
    fill(C(32, 16, 2.5), '#F5C84B'), fill(C(18, 22, 2), '#FFFFFF'), fill(C(46, 22, 2), '#FFFFFF'),
])

# Schweizer Spezialitäten
icon('zopf', ['zopf', 'butterzopf', 'züpfe', 'zuepfe'], [
    fill('M6,40c0,-8 6,-12 12,-12c2,-6 8,-8 14,-8s12,2 14,8c6,0 12,4 12,12c0,6 -4,10 -10,10h-32c-6,0 -10,-4 -10,-10Z', '#D9984F'),
    fill(E(18, 38, 8, 7), '#E3A85E'), fill(E(32, 34, 9, 8), '#E8B46C'), fill(E(46, 38, 8, 7), '#E3A85E'),
    line('M12,34c4,4 8,6 12,4M26,30c4,4 8,6 12,4M40,34c4,4 8,6 12,4', '#B97528', 2),
    shade('M6,42c2,5 6,8 10,8h32c4,0 8,-3 10,-8Z', 0.14),
    shine(E(30, 30, 4, 1.6), 0.35),
])
icon('cervelat', ['cervelat', 'servela', 'klöpfer', 'schüblig', 'schueblig', 'landjäger', 'landjaeger'], [
    fill('M8,44c-3,-8 4,-18 14,-20l20,-2c10,0 16,6 14,14c-2,6 -8,10 -16,10h-20c-6,0 -10,2 -12,-2Z', '#B5442E'),
    shade('M10,46c2,2 6,1 12,1h18c8,0 14,-4 16,-10c-2,8 -8,12 -16,12h-20c-6,0 -9,0 -10,-3Z', 0.15),
    line('M48,24l6,-6M51,27l6,-6', '#F2D6C9', 2.6),
    shine(R(20, 28, 18, 3, 1.5), 0.3),
    line('M6,46l-3,3', '#7A2E1E', 2.4),
])
icon('fondue', ['fondue', 'caquelon', 'raclette', 'raclettekäse', 'fonduemischung'], [
    fill('M10,32h44c0,12 -8,20 -22,20s-22,-8 -22,-20Z', '#C93545'),
    fill(E(32, 32, 22, 6), '#F7D96B'),
    fill(R(52, 28, 10, 5, 2), '#8A5A32'),
    line('M24,32l-4,-20M38,30l6,-18', '#9AA5B1', 2),
    fill(C(19, 10, 3.5), '#F2E6D3'), fill(C(45, 10, 3.5), '#F2E6D3'),
    fill(P((14, 56), (50, 56), (46, 52), (18, 52)), '#3D4852'),
    shade('M42,32h12c0,12 -8,20 -22,20c8,-4 10,-12 10,-20Z', 0.14),
])
icon('randen', ['randen', 'rande', 'rote bete', 'randensalat'], [
    fill(C(32, 38, 18), '#8E2049'),
    shade('M44,25c4,4 6,8 6,13c0,10 -8,18 -18,18c-4,0 -7,-1 -10,-3c14,2 26,-10 22,-28Z', 0.14),
    fill('M30,20c-2,-8 -8,-14 -14,-14c2,6 6,12 14,14Z', '#3E8E41'),
    fill('M34,20c2,-8 8,-14 14,-14c-2,6 -6,12 -14,14Z', '#55B96E'),
    line('M32,56v6', '#8E2049', 2),
    shine(E(24, 32, 3, 5), 0.25),
])
icon('lauch', ['lauch', 'porree', 'frühlingszwiebel', 'fenchel', 'sellerie', 'stangensellerie'], [
    fill('M8,52l26,-26l6,6l-26,26c-2,2 -6,0 -6,-6Z', '#F2F5E6'),
    fill('M34,26l12,-18c3,-3 7,0 6,3l-8,17l-4,4Z', '#3E8E41'),
    fill('M34,26l18,-6c4,-1 6,3 3,6l-15,6Z', '#55B96E'),
    fill('M34,26l6,6l-4,4l-6,-6Z', '#A7D58C'),
    line('M6,58l-2,2M9,59l-1,3M5,55l-3,1', '#C9A27A', 1.4),
])
icon('gipfeli', ['gipfeli', 'gipfel', 'buttergipfeli', 'laugengipfeli'], ICONS['croissant']['shapes'])

# ---------------------------------------------------------------- Varianten

PASTA = '#F2C14E'
PASTA_D = '#D49A1F'

# Teigwaren
icon('spaghetti', ['spaghetti', 'spaghettini', 'linguine', 'tagliatelle', 'nudeln lang'], [
    fill(R(12, 26, 40, 12, 6), '#3B82C4'),
    line('M14,58l26,-52M19,58l26,-52M24,58l26,-52M29,58l24,-48M18,52l24,-48M23,54l25,-50', PASTA, 2.4),
    fill(R(12, 26, 40, 12, 6), '#3B82C4'),
    fill(R(12, 30, 40, 4, 0), SHINE, 0.25),
])
icon('fusilli', ['fusilli', 'spirelli', 'spiralen', 'girandole'], [
    line('M14,18c6,-4 10,4 16,0s10,4 16,0', PASTA_D, 6), line('M14,18c6,-4 10,4 16,0s10,4 16,0', PASTA, 4),
    line('M16,32c6,-4 10,4 16,0s10,4 16,0', PASTA_D, 6), line('M16,32c6,-4 10,4 16,0s10,4 16,0', PASTA, 4),
    line('M18,46c6,-4 10,4 16,0s10,4 16,0', PASTA_D, 6), line('M18,46c6,-4 10,4 16,0s10,4 16,0', PASTA, 4),
    line('M18,14l4,8M26,14l4,8M34,14l4,8M20,28l4,8M28,28l4,8M36,28l4,8M22,42l4,8M30,42l4,8M38,42l4,8', PASTA_D, 1.4),
])
icon('hoernli', ['hörnli', 'hoernli', 'magronen', 'älplermagronen', 'maccheroni', 'makkaroni', 'cornetti'], [
    line('M12,28c0,-10 14,-12 18,-4', PASTA, 7), fill(E(12, 30, 3.5, 2.5), PASTA_D),
    line('M34,22c0,-10 14,-12 18,-4', PASTA, 7), fill(E(34, 24, 3.5, 2.5), PASTA_D),
    line('M20,48c0,-10 14,-12 18,-4', PASTA, 7), fill(E(20, 50, 3.5, 2.5), PASTA_D),
    line('M40,52c2,-10 14,-10 16,-2', PASTA, 7), fill(E(40, 53, 3.5, 2.5), PASTA_D),
])
icon('penne', ['penne', 'rigatoni', 'tortiglioni'], [
    fill(P((10, 26), (34, 14), (40, 24), (16, 36)), PASTA), fill(E(13, 31, 3, 5.5), PASTA_D),
    fill(P((26, 40), (50, 28), (56, 38), (32, 50)), PASTA), fill(E(29, 45, 3, 5.5), PASTA_D),
    fill(P((8, 48), (26, 40), (30, 48), (12, 56)), PASTA), fill(E(10, 52, 2.5, 4.5), PASTA_D),
    line('M18,26l14,-7M34,40l14,-7', PASTA_D, 1.2, 0.7),
])
icon('farfalle', ['farfalle', 'schmetterling'], [
    fill('M8,18c8,-2 16,6 24,14c-8,8 -16,16 -24,14c-4,-8 -4,-20 0,-28Z', PASTA),
    fill('M56,18c-8,-2 -16,6 -24,14c8,8 16,16 24,14c4,-8 4,-20 0,-28Z', PASTA),
    fill(E(32, 32, 5, 7), PASTA_D),
    line('M12,24l6,4M12,40l6,-4M52,24l-6,4M52,40l-6,-4', PASTA_D, 1.4),
])
icon('lasagne', ['lasagne', 'lasagneblätter', 'cannelloni'], [
    fill(R(10, 14, 40, 14, 2), PASTA), line('M10,14c4,2 8,-2 12,0s8,-2 12,0s8,-2 12,0s4,0 4,0', PASTA_D, 1.6),
    fill(R(14, 26, 40, 14, 2), '#F5CE68'), line('M14,26c4,2 8,-2 12,0s8,-2 12,0s8,-2 12,0s4,0 4,0', PASTA_D, 1.6),
    fill(R(10, 38, 40, 14, 2), PASTA), line('M10,38c4,2 8,-2 12,0s8,-2 12,0s8,-2 12,0s4,0 4,0', PASTA_D, 1.6),
    shade(R(10, 48, 40, 4, 0), 0.08),
])
icon('spaetzli', ['spätzli', 'spaetzli', 'knöpfli', 'knoepfli', 'spätzle'], [
    fill(E(32, 46, 24, 10), '#3B82C4'), fill(E(32, 42, 22, 7), '#E3EEF8'),
    line('M16,38c3,-4 5,2 8,-2M26,34c3,-4 5,2 8,-2M36,38c3,-4 5,2 8,-2M20,30c3,-4 5,2 8,-2M32,28c3,-4 5,2 8,-2M24,42c3,-4 5,2 8,-2M38,44c3,-3 4,1 6,-1', PASTA, 4),
])
icon('ravioli', ['ravioli', 'tortellini', 'tortelloni', 'agnolotti', 'teigtaschen'], [
    fill(R(8, 12, 22, 22, 3), PASTA), fill(R(12, 16, 14, 14, 3), '#F7D87C'),
    fill(R(34, 12, 22, 22, 3), PASTA), fill(R(38, 16, 14, 14, 3), '#F7D87C'),
    fill('M14,54c-4,-6 0,-14 8,-14c6,0 10,4 10,8c4,-4 10,-4 12,0c2,4 -2,8 -6,8c-2,4 -8,6 -14,4c-4,2 -8,0 -10,-6Z', PASTA),
    line('M8,12v22M30,12v22M8,12h22M8,34h22M34,12v22M56,12v22M34,12h22M34,34h22', PASTA_D, 1.2, 0.6),
])
icon('gnocchi', ['gnocchi', 'gnocchetti'], [
    fill(E(18, 24, 9, 7), '#F2DFAE'), fill(E(40, 22, 9, 7), '#F2DFAE'), fill(E(28, 40, 9, 7), '#F2DFAE'), fill(E(48, 42, 9, 7), '#F2DFAE'),
    line('M12,22h12M14,26h8M34,20h12M36,24h8M22,38h12M24,42h8M42,40h12M44,44h8', '#D4B676', 1.4),
])

# Brot
icon('ruchbrot', ['ruchbrot', 'bauernbrot', 'pfünderli', 'roggenbrot', 'sauerteigbrot', 'brot dunkel'], [
    fill(E(32, 38, 26, 18), '#8A5A2B'),
    shade('M6,40c2,9 12,16 26,16s24,-7 26,-16c-4,6 -14,10 -26,10s-22,-4 -26,-10Z', 0.15),
    line('M18,28l28,12M18,40l28,-12', '#D9B37A', 2.6),
    fill(C(20, 34, 1), '#F2E6D3'), fill(C(30, 30, 1), '#F2E6D3'), fill(C(42, 36, 1), '#F2E6D3'), fill(C(34, 44, 1), '#F2E6D3'),
])
icon('vollkornbrot', ['vollkornbrot', 'körnerbrot', 'kornbrot', 'dinkelbrot', 'mehrkornbrot'], [
    fill('M8,34c0,-10 10,-18 24,-18s24,8 24,18v14a6,6 0 0,1 -6,6h-36a6,6 0 0,1 -6,-6Z', '#7A4E2B'),
    shade('M8,44h48v4a6,6 0 0,1 -6,6h-36a6,6 0 0,1 -6,-6Z', 0.15),
    fill(E(18, 26, 1.8, 1), '#E9D9B8'), fill(E(26, 22, 1.8, 1), '#E9D9B8'), fill(E(34, 24, 1.8, 1), '#E9D9B8'),
    fill(E(42, 22, 1.8, 1), '#E9D9B8'), fill(E(48, 28, 1.8, 1), '#E9D9B8'), fill(E(22, 32, 1.8, 1), '#E9D9B8'),
    fill(E(30, 30, 1.8, 1), '#E9D9B8'), fill(E(38, 31, 1.8, 1), '#E9D9B8'), fill(E(14, 34, 1.8, 1), '#E9D9B8'),
])
icon('buerli', ['bürli', 'buerli', 'pariserbürli', 'silserli', 'mutschli brot'], [
    fill(E(20, 42, 13, 11), '#B97A3E'), fill(E(44, 42, 13, 11), '#B97A3E'), fill(E(32, 26, 13, 11), '#C98A4B'),
    fill(E(20, 40, 8, 4), '#E9C79A', 0.8), fill(E(44, 40, 8, 4), '#E9C79A', 0.8), fill(E(32, 24, 8, 4), '#F0D5AE', 0.8),
])
icon('tessinerbrot', ['tessinerbrot', 'tessiner', 'pain paillasse', 'paillasse'], [
    fill(E(12, 34, 8, 12), '#D9984F'), fill(E(24, 34, 8, 13), '#E0A55E'), fill(E(36, 34, 8, 13), '#D9984F'),
    fill(E(48, 34, 8, 12), '#E0A55E'),
    shade('M4,38c2,8 6,12 8,12h40c4,0 6,-4 8,-12c-2,6 -6,9 -8,9h-40c-3,0 -6,-3 -8,-9Z', 0.12),
    shine(E(24, 28, 3, 1.5), 0.35), shine(E(48, 28, 3, 1.5), 0.35),
])
icon('laugengipfeli', ['laugengipfeli', 'laugenbrötchen', 'laugenweggli', 'laugenbrezel'], [
    fill('M6,40c2,-6 8,-8 12,-6l-2,-8c4,-2 8,-2 10,0l2,-6c4,-2 8,-2 12,0l2,6c2,-2 6,-2 10,0l-2,8c4,-2 10,0 12,6c-6,4 -14,6 -20,4c-4,4 -12,4 -16,0c-6,2 -14,0 -20,-4Z', '#7A4012'),
    line('M18,34c1,4 2,7 4,10M26,26c0,6 1,12 3,18M38,26c0,6 -1,12 -3,18M46,34c-1,4 -2,7 -4,10', '#4E280A', 2),
    fill(C(24, 32, 1), '#FFFFFF'), fill(C(34, 28, 1), '#FFFFFF'), fill(C(40, 36, 1), '#FFFFFF'), fill(C(30, 40, 1), '#FFFFFF'),
])

# Käse
icon('mozzarella', ['mozzarella', 'burrata', 'mozzarelline', 'büffelmozzarella'], [
    fill(E(32, 48, 24, 8), '#3B82C4'),
    fill(C(32, 34, 16), '#FFFFFF'),
    shade('M44,24c4,3 6,7 6,12c0,9 -8,16 -18,16c-4,0 -7,-1 -10,-3c14,2 26,-10 22,-25Z', 0.08),
    fill('M26,20c2,-4 10,-4 12,0c-2,2 -10,2 -12,0Z', '#EDEDED'),
    fill(C(46, 20, 3), '#3E8E41'),
])
icon('raclette', ['raclette', 'raclettekäse', 'raclettescheiben'], [
    fill(R(8, 38, 48, 12, 2), '#E9A23B'),
    fill(P((8, 38), (14, 30), (50, 30), (56, 38)), '#F7D96B'),
    fill(P((10, 30), (16, 22), (48, 22), (54, 30)), '#F9E08C'),
    fill(P((12, 22), (18, 14), (46, 14), (52, 22)), '#FBE7A1'),
    fill(C(20, 44, 2), '#C98A1E'), fill(C(34, 46, 2), '#C98A1E'), fill(C(46, 43, 2), '#C98A1E'),
])
icon('kaeselaib', ['vacherin', 'tête de moine', 'tete de moine', 'mutschli', 'tomme', 'camembert', 'brie', 'weichkäse', 'tilsiter'], [
    fill(E(32, 42, 24, 10), '#D9A520'),
    fill(R(8, 30, 48, 12, 0), '#D9A520'),
    fill(E(32, 30, 24, 10), '#F7D96B'),
    fill(P((32, 30), (56, 30), (54, 36)), '#FBE7A1'),
    line('M32,30l24,0', '#C98A1E', 1.2),
    shade(R(8, 36, 48, 6, 0), 0.08),
])
icon('reibkaese', ['reibkäse', 'reibkaese', 'parmesan', 'sbrinz', 'gerieben', 'hobelkäse'], [
    fill('M14,12h36l2,42a4,4 0 0,1 -4,4h-32a4,4 0 0,1 -4,-4Z', '#3E8E41'),
    fill(R(14, 8, 36, 6, 2), '#2F6E33'),
    fill(C(32, 38, 11), '#FFFFFF'),
    line('M26,34l4,-2M32,40l4,-3M28,42l3,-1M34,33l3,0M25,39l2,2', '#F2C230', 2.2),
])

# Fleisch & Wurst
icon('bratwurst', ['bratwurst', 'kalbsbratwurst', 'olma', 'st. galler', 'grillwurst'], [
    fill('M8,38c-2,-5 2,-9 8,-9h32c6,0 10,4 8,9c-2,5 -6,7 -12,7h-24c-6,0 -10,-2 -12,-7Z', '#F0DCC4'),
    shade('M8,40c2,3 6,5 12,5h24c6,0 10,-2 12,-5c-2,1 -6,2 -12,2h-24c-6,0 -10,-1 -12,-2Z', 0.12),
    line('M18,34l6,6M28,33l6,6M38,34l6,6', '#C9A27A', 1.6),
    line('M6,35l-3,-3M58,35l3,-3', '#B08A64', 2),
])
icon('wienerli', ['wienerli', 'wiener', 'frankfurter', 'würstchen', 'wuerstchen', 'hotdog'], [
    fill('M6,26c-2,-3 1,-6 5,-6h42c4,0 7,3 5,6c-1,3 -4,4 -8,4h-36c-4,0 -7,-1 -8,-4Z', '#E08A6E'),
    fill('M6,40c-2,-3 1,-6 5,-6h42c4,0 7,3 5,6c-1,3 -4,4 -8,4h-36c-4,0 -7,-1 -8,-4Z', '#D9775A'),
    shine(R(14, 22, 30, 2, 1), 0.3), shine(R(14, 36, 30, 2, 1), 0.3),
    line('M32,44v8', '#9AA5B1', 2), line('M28,52h8', '#9AA5B1', 2),
])
icon('salami', ['salami', 'salsiz', 'chorizo', 'aufschnitt'], [
    fill('M8,34c0,-6 4,-10 10,-10h22v20h-22c-6,0 -10,-4 -10,-10Z', '#8A2E2E'),
    fill(E(40, 34, 5, 10), '#C94A4A'),
    fill(C(50, 40, 11), '#C94A4A'), fill(C(50, 40, 9), '#D95F5F'),
    fill(C(46, 36, 1.5), '#F7E3D3'), fill(C(53, 37, 1.5), '#F7E3D3'), fill(C(49, 44, 1.5), '#F7E3D3'), fill(C(55, 44, 1.2), '#F7E3D3'),
    line('M14,26c2,4 2,12 0,16M22,24c2,4 2,16 0,20M30,24c2,4 2,16 0,20', '#6B2020', 1.2),
])
icon('landjaeger', ['landjäger', 'landjaeger', 'pantli', 'trockenwurst'], [
    fill(R(10, 14, 12, 40, 3), '#5B2A1E'), fill(R(26, 12, 12, 42, 3), '#6B3324'), fill(R(42, 14, 12, 40, 3), '#5B2A1E'),
    shine(R(13, 18, 2, 30, 1), 0.2), shine(R(29, 16, 2, 32, 1), 0.2), shine(R(45, 18, 2, 30, 1), 0.2),
    line('M16,14v-4M32,12v-4M48,14v-4', '#C9A27A', 1.6),
])
icon('geschnetzeltes', ['geschnetzeltes', 'zürcher geschnetzeltes', 'geschnetzeltes poulet', 'streifen', 'fondue chinoise'], [
    fill(E(32, 44, 26, 10), '#E9E2D6'),
    fill(R(12, 30, 18, 6, 3), '#C9845A'), fill(R(28, 26, 20, 6, 3), '#B97248'), fill(R(20, 38, 22, 6, 3), '#C9845A'),
    fill(R(36, 36, 16, 6, 3), '#B97248'), fill(R(16, 22, 14, 5, 2.5), '#D99A70'),
])
icon('schnitzel', ['schnitzel', 'plätzli', 'plaetzli', 'cordon bleu', 'paniert', 'piccata'], [
    fill('M8,34c0,-12 12,-20 26,-18c14,2 22,12 20,22c-2,10 -14,16 -26,14c-12,-2 -20,-8 -20,-18Z', '#D9984F'),
    fill(C(14, 30, 1), '#B97528'), fill(C(24, 24, 1), '#B97528'), fill(C(36, 22, 1), '#B97528'), fill(C(46, 30, 1), '#B97528'),
    fill(C(28, 38, 1), '#B97528'), fill(C(40, 42, 1), '#B97528'), fill(C(20, 44, 1), '#B97528'),
    fill('M44,40l12,-6c2,4 0,10 -6,10Z', '#F7D74A'),
])
icon('lachs', ['lachs', 'räucherlachs', 'lachsfilet', 'forelle', 'saibling'], [
    fill('M6,30c6,-10 20,-14 34,-12c10,2 16,6 18,12c-2,8 -8,12 -18,14c-14,2 -28,-2 -34,-14Z', '#F28C6B'),
    line('M16,22c4,6 4,14 0,20M26,19c4,6 4,18 0,24M36,19c4,6 4,18 0,24M46,22c3,6 3,12 0,18', '#FFFFFF', 1.8, 0.7),
    fill(E(32, 50, 20, 3), '#9AA5B1', 0.4),
])
icon('crevetten', ['crevetten', 'garnelen', 'scampi', 'shrimps', 'meeresfrüchte'], [
    fill('M44,14c-14,-2 -28,8 -28,22c0,10 8,16 16,16c6,0 10,-4 10,-8c-6,2 -14,0 -14,-8c0,-8 8,-14 18,-12Z', '#F28C6B'),
    line('M22,26l6,4M20,34l7,2M22,42l6,0M28,48l4,-3', '#E06A4A', 1.8),
    fill('M42,44l10,6l-4,6l-8,-6Z', '#F28C6B'),
    fill(C(40, 18, 1.5), '#1F2933'),
    line('M44,14c4,-4 10,-6 14,-4M44,16c4,0 8,2 10,6', '#E06A4A', 1.2),
])

# Gemüse
icon('zucchetti', ['zucchetti', 'zucchini', 'zucchino'], [
    fill('M8,46c-3,-3 -2,-8 2,-11l28,-22c5,-4 13,-3 15,2c2,4 0,8 -4,11l-28,22c-4,3 -10,2 -13,-2Z', '#2F6E33'),
    line('M14,42l30,-24M18,46l28,-22', '#4E9A4E', 1.6, 0.8),
    fill(R(48, 8, 6, 8, 2), '#8A6A3F'),
    fill(C(9, 45, 3), '#E5D27A'),
])
icon('aubergine', ['aubergine', 'melanzane'], [
    fill('M40,20c8,4 10,14 4,24c-6,10 -18,14 -26,10c-8,-4 -6,-14 2,-20c6,-4 8,-10 10,-14c2,-2 6,-2 10,0Z', '#5B2C6F'),
    shade('M46,30c0,4 -1,9 -3,14c-6,10 -18,14 -26,10c10,0 24,-8 29,-24Z', 0.15),
    fill('M32,20c2,-4 8,-6 12,-4c2,4 0,8 -4,8c-2,0 -6,-2 -8,-4Z', '#3E8E41'),
    fill(R(42, 10, 4, 8, 2), '#3E8E41'),
    shine(E(26, 38, 2, 6), 0.25),
])
icon('blumenkohl', ['blumenkohl', 'romanesco'], [
    fill('M10,36c-4,6 2,16 10,16l-4,-12Z', '#4FAF5A'), fill('M54,36c4,6 -2,16 -10,16l4,-12Z', '#4FAF5A'),
    fill(C(22, 30, 9), '#F7F1DC'), fill(C(42, 30, 9), '#F7F1DC'), fill(C(32, 22, 10), '#FBF6E6'), fill(C(32, 36, 10), '#F7F1DC'),
    fill('M18,40c4,10 24,10 28,0l-2,12h-24Z', '#3E8E41'),
    line('M26,22c2,-2 4,-2 6,0M36,28c2,-2 4,-2 6,0M22,32c2,-2 4,-2 6,0', '#E5DBB8', 1.4),
])
icon('spargel', ['spargel', 'spargeln', 'grünspargel', 'bleichspargel'], [
    line('M18,58l6,-46M26,58l4,-48M34,58l2,-48M42,58l0,-46', '#7BC86C', 5),
    fill(E(24, 12, 3, 5), '#4E9A4E'), fill(E(30, 10, 3, 5), '#4E9A4E'), fill(E(36, 10, 3, 5), '#4E9A4E'), fill(E(42, 12, 3, 5), '#4E9A4E'),
    fill(R(14, 40, 34, 6, 2), '#D63B30'),
])
icon('kuerbis', ['kürbis', 'kuerbis', 'butternuss', 'hokkaido'], [
    fill(E(20, 38, 12, 16), '#E9852A'), fill(E(44, 38, 12, 16), '#E9852A'), fill(E(32, 38, 12, 17), '#F59E2B'),
    fill(R(30, 16, 5, 8, 2), '#6B4226'),
    fill('M35,18c4,-4 10,-4 12,-2c-3,4 -8,5 -12,2Z', '#3BA55C'),
    shade('M44,22c7,2 12,9 12,16c0,9 -5,16 -12,16c4,-4 6,-10 6,-16s-2,-12 -6,-16Z', 0.1),
])
icon('nuesslisalat', ['nüsslisalat', 'nuesslisalat', 'nüssler', 'feldsalat', 'rapunzel'], [
    fill(E(22, 24, 7, 10), '#3E8E41'), fill(E(42, 24, 7, 10), '#4FAF5A'), fill(E(14, 40, 7, 10), '#4FAF5A'),
    fill(E(32, 40, 8, 11), '#3E8E41'), fill(E(50, 40, 7, 10), '#3E8E41'),
    line('M22,18v12M42,18v12M14,34v12M32,34v12M50,34v12', '#7BC86C', 1.2),
])

# Früchte
icon('zwetschgen', ['zwetschgen', 'zwetschge', 'pflaumen', 'pflaume'], [
    fill(E(22, 38, 13, 16), '#4B2E83'), fill(E(42, 36, 13, 16), '#5E3A9E'),
    line('M42,20c0,4 -2,30 0,32', '#3B2366', 1.4, 0.7),
    shine(E(37, 28, 2, 5), 0.3),
    line('M42,20c0,-4 2,-8 4,-10', '#6B4226', 2.4),
    fill('M44,14c4,-4 9,-4 11,-2c-3,4 -8,5 -11,2Z', '#3BA55C'),
])
icon('heidelbeeren', ['heidelbeeren', 'blaubeeren', 'heidelbeere', 'beeren'], [
    fill(C(20, 26, 8), '#3B5BA5'), fill(C(38, 22, 8), '#4A6CC0'), fill(C(28, 40, 9), '#3B5BA5'), fill(C(46, 38, 8), '#2E4A8F'),
    fill(C(20, 54, 6), '#4A6CC0'),
    fill(C(20, 24, 2), '#1F2F5C'), fill(C(38, 20, 2), '#1F2F5C'), fill(C(28, 38, 2), '#1F2F5C'), fill(C(46, 36, 2), '#1F2F5C'),
])
icon('himbeeren', ['himbeeren', 'himbeere', 'brombeeren'], [
    fill('M32,18c-10,0 -16,8 -16,18c0,10 8,20 16,20s16,-10 16,-20c0,-10 -6,-18 -16,-18Z', '#D6335A'),
    fill(C(24, 30, 3.5), '#E8557A'), fill(C(32, 28, 3.5), '#E8557A'), fill(C(40, 30, 3.5), '#E8557A'),
    fill(C(22, 38, 3.5), '#E8557A'), fill(C(30, 38, 3.5), '#E8557A'), fill(C(38, 38, 3.5), '#E8557A'), fill(C(44, 38, 3), '#E8557A'),
    fill(C(26, 46, 3.5), '#E8557A'), fill(C(34, 46, 3.5), '#E8557A'), fill(C(30, 53, 3), '#E8557A'),
    fill('M22,20c4,-6 8,-4 10,-8c2,4 6,2 10,8c-6,2 -14,2 -20,0Z', '#3BA55C'),
])
icon('mango', ['mango', 'papaya'], [
    fill('M16,42c-6,-14 6,-30 22,-30c10,0 16,8 14,18c-2,14 -14,26 -26,24c-4,0 -8,-4 -10,-12Z', '#F5A623'),
    fill('M38,12c10,0 16,8 14,18c-2,8 -6,14 -12,18c6,-8 8,-18 4,-26c-2,-4 -4,-8 -6,-10Z', '#E5484D', 0.55),
    fill('M36,12c2,-4 8,-6 12,-4c-2,4 -8,6 -12,4Z', '#3BA55C'),
])

# Kaffee
icon('kaffeebohnen', ['kaffeebohnen', 'bohnen kaffee', 'espressobohnen', 'kaffee bohnen'], [
    fill(E(22, 22, 9, 12), '#6B3E23'), line('M22,10c-4,8 4,16 0,24', '#3E2213', 2),
    fill(E(42, 28, 9, 12), '#7A4A2B'), line('M42,16c-4,8 4,16 0,24', '#3E2213', 2),
    fill(E(28, 46, 9, 12), '#5B331C'), line('M28,34c-4,8 4,16 0,24', '#3E2213', 2),
])
icon('kaffeekapseln', ['kaffeekapseln', 'kapseln', 'kaffeepads', 'pads'], [
    fill(P((10, 24), (26, 24), (23, 40), (13, 40)), '#C93545'), fill(R(8, 20, 20, 5, 2), '#D9D9D9'),
    fill(P((38, 24), (54, 24), (51, 40), (41, 40)), '#3B82C4'), fill(R(36, 20, 20, 5, 2), '#D9D9D9'),
    fill(P((24, 42), (40, 42), (37, 58), (27, 58)), '#2F2F2F'), fill(R(22, 38, 20, 5, 2), '#D9D9D9'),
    shine(R(14, 27, 2, 10, 1), 0.3), shine(R(42, 27, 2, 10, 1), 0.3), shine(R(28, 45, 2, 10, 1), 0.3),
])

# Milchalternativen & Getränke
icon('hafermilch', ['hafermilch', 'haferdrink', 'sojamilch', 'sojadrink', 'mandelmilch', 'mandeldrink', 'pflanzendrink'], carton('#E9D9B8', '#8A6A3F', '#FFF7E8'))
icon('kaffeerahm', ['kaffeerahm', 'rahmportionen', 'kaffeerähmli', 'portionen'], [
    fill(P((10, 30), (26, 30), (24, 46), (12, 46)), '#FFFFFF'), fill(R(9, 27, 18, 4, 1.5), '#3B82C4'),
    fill(P((38, 30), (54, 30), (52, 46), (40, 46)), '#FFFFFF'), fill(R(37, 27, 18, 4, 1.5), '#3B82C4'),
    fill(P((24, 18), (40, 18), (38, 34), (26, 34)), '#FFFFFF'), fill(R(23, 15, 18, 4, 1.5), '#E5484D'),
    shade(P((20, 30), (26, 30), (24, 46), (19, 46)), 0.08), shade(P((48, 30), (54, 30), (52, 46), (47, 46)), 0.08),
])

# Fleischsorten
BEEF, BEEF_L, FAT = '#B8323A', '#D2484F', '#F0C2AA'
PORK, PORK_L = '#E88A8A', '#F4A7A3'
VEAL, VEAL_L = '#EDB0A0', '#F6C9BC'

icon('rindsteak', ['rindsteak', 'rindfleisch', 'rind', 'rinds', 'steak', 'rumpsteak', 'huft', 'hohrücken', 't-bone', 'beef'], [
    fill('M10,30c2,-12 16,-18 30,-16c12,2 18,10 16,20c-2,12 -14,18 -28,16c-12,-2 -20,-8 -18,-20Z', FAT),
    fill('M14,30c2,-9 14,-14 26,-12c9,2 14,8 12,16c-2,9 -12,14 -24,12c-10,-1 -16,-7 -14,-16Z', BEEF),
    line('M20,26c6,2 12,-2 18,2M18,36c8,2 14,-2 22,2M26,44c6,0 10,-2 14,0', BEEF_L, 1.6, 0.9),
])
icon('entrecote', ['entrecôte', 'entrecote', 'filet', 'rindsfilet', 'medaillons', 'filet mignon', 'tournedos'], [
    fill(E(20, 38, 12, 9), BEEF), fill(E(20, 34, 12, 9), BEEF_L), fill(E(20, 34, 8, 5.5), BEEF),
    fill(E(44, 38, 12, 9), BEEF), fill(E(44, 34, 12, 9), BEEF_L), fill(E(44, 34, 8, 5.5), BEEF),
    fill('M48,14c2,-2 6,-2 6,2c0,4 -6,6 -8,4Z', '#3E8E41'),
    line('M50,16l-8,8', '#3E8E41', 1.4),
])
icon('kotelett', ['kotelett', 'koteletts', 'schweinskotelett', 'schweinefleisch', 'schwein', 'schweins', 'schweinssteak', 'nierstück'], [
    fill('M14,26c4,-10 18,-14 30,-10c10,3 14,12 10,20c-4,8 -14,12 -24,12h-6c-8,0 -14,-12 -10,-22Z', FAT),
    fill('M18,27c3,-7 15,-11 25,-8c8,2 11,9 8,15c-3,6 -11,10 -19,10h-6c-6,0 -11,-9 -8,-17Z', PORK),
    line('M44,22l8,-4', '#B8A48E', 7), line('M44,22l8,-4', '#FFFFFF', 4.5),
    fill(C(55, 14, 4.2), '#B8A48E'), fill(C(57, 21, 4.2), '#B8A48E'),
    fill(C(55, 14, 3), '#FFFFFF'), fill(C(57, 21, 3), '#FFFFFF'),
    line('M22,34c6,-2 12,2 18,-2', PORK_L, 1.6),
])
icon('kalbfleisch', ['kalbfleisch', 'kalb', 'kalbs', 'kalbsplätzli', 'kalbsschnitzel', 'kalbsbraten', 'kalbsgeschnetzeltes', 'saltimbocca'], [
    fill('M8,36c2,-10 12,-16 24,-16c14,0 24,6 24,16c0,8 -10,14 -24,14s-26,-6 -24,-14Z', VEAL),
    fill('M14,34c2,-6 10,-10 18,-10c10,0 18,4 18,10c0,5 -8,9 -18,9s-19,-4 -18,-9Z', VEAL_L),
    line('M18,32c6,2 12,-2 18,2c4,2 8,0 10,-2', VEAL, 1.6),
    fill('M44,18c2,-6 8,-8 12,-6c-2,6 -8,8 -12,6Z', '#5E9C3C'),
])
icon('lamm', ['lamm', 'lammfleisch', 'lammkoteletts', 'lammrack', 'lammgigot', 'gigot', 'lammhuft'], [
    line('M14,22l6,-12M24,20l4,-12M34,20l2,-12M44,22l0,-12', '#B8A48E', 6),
    line('M14,22l6,-12M24,20l4,-12M34,20l2,-12M44,22l0,-12', '#FFFFFF', 3.5),
    fill('M8,30c0,-6 6,-10 12,-10h28c6,0 10,4 10,10v10c0,8 -8,14 -18,14h-14c-10,0 -18,-8 -18,-14Z', '#B5534A'),
    fill('M8,30c0,-6 6,-10 12,-10h28c6,0 10,4 10,10c-4,-3 -10,-4 -14,-4h-22c-6,0 -12,2 -14,4Z', '#8A3A32'),
    line('M20,28v20M30,28v22M40,28v22', '#8A3A32', 1.4, 0.7),
])
icon('pouletbrust', ['pouletbrust', 'pouletbrüstli', 'hähnchenbrust', 'pouletfilet', 'trutenbrust', 'putenbrust', 'pouletgeschnetzeltes'], [
    fill('M8,40c0,-14 14,-24 30,-22c12,2 18,10 18,18c0,10 -10,18 -24,18c-14,0 -24,-4 -24,-14Z', '#F6D1C1'),
    shade('M40,20c10,3 16,10 16,16c0,10 -10,18 -24,18c-6,0 -11,-1 -15,-3c18,1 32,-12 23,-31Z', 0.06),
    line('M16,40c10,-8 22,-10 34,-6', '#E9B8A3', 1.8),
    shine(E(24, 32, 6, 2.5), 0.35),
])
icon('poulet', ['poulet', 'ganzes poulet', 'brathähnchen', 'güggeli', 'gueggeli', 'mistkratzerli', 'grillpoulet'], [
    fill(E(32, 40, 22, 14), '#D9984F'),
    shade('M46,30c6,3 8,7 8,10c0,8 -10,14 -22,14c-6,0 -11,-1 -15,-3c18,0 32,-8 29,-21Z', 0.14),
    fill('M10,32c-4,-4 -6,-10 -2,-14c4,-2 8,2 10,6Z', '#C9843E'),
    fill('M54,32c4,-4 6,-10 2,-14c-4,-2 -8,2 -10,6Z', '#C9843E'),
    fill(C(7, 16, 3), '#F7EBDC'), fill(C(57, 16, 3), '#F7EBDC'),
    shine(E(26, 34, 8, 3), 0.25),
    fill(E(32, 56, 26, 3), '#9AA5B1', 0.35),
])
icon('voressen', ['voressen', 'ragout', 'gulasch', 'ragoût', 'siedfleisch', 'suppenfleisch', 'hirschragout', 'rehragout', 'wild', 'pfeffer ragout'], [
    fill(P((10, 26), (22, 22), (26, 34), (14, 38)), BEEF), fill(P((10, 26), (22, 22), (24, 26), (12, 30)), BEEF_L),
    fill(P((30, 20), (42, 18), (44, 30), (32, 32)), '#9E2A31'), fill(P((30, 20), (42, 18), (43, 22), (31, 24)), BEEF_L),
    fill(P((40, 34), (52, 32), (54, 44), (42, 46)), BEEF), fill(P((40, 34), (52, 32), (53, 36), (41, 38)), BEEF_L),
    fill(P((18, 42), (30, 38), (34, 50), (22, 54)), '#9E2A31'), fill(P((18, 42), (30, 38), (31, 42), (19, 46)), BEEF_L),
    line('M14,32l6,-2M34,26l6,-2M44,40l6,-2M22,48l6,-2', FAT, 1.4, 0.8),
])
icon('braten', ['braten', 'rindsbraten', 'schweinsbraten', 'rollbraten', 'schmorbraten', 'sonntagsbraten', 'hohrückenbraten'], [
    fill(E(32, 38, 24, 16), '#8A3A24'),
    fill(E(32, 36, 24, 14), '#A8492D'),
    shade('M48,26c5,3 8,7 8,12c0,9 -11,16 -24,16c-6,0 -11,-1 -15,-3c19,0 34,-10 31,-25Z', 0.14),
    line('M16,26c-2,8 -2,16 0,24M26,22c-2,10 -2,20 0,30M38,22c2,10 2,20 0,30M48,26c2,8 2,16 0,24', '#F2E6D3', 2),
])
icon('spareribs', ['spareribs', 'ribs', 'rippli', 'schweinsrippli', 'rippchen', 'grillrippli'], [
    fill(R(8, 18, 48, 30, 8), '#8A3A24'),
    fill(R(8, 18, 48, 22, 8), '#A8492D'),
    line('M16,14v38M26,14v38M36,14v38M46,14v38', '#F2EBE0', 3.2),
    fill(R(8, 18, 48, 6, 3), '#B85A34', 0.7),
])
icon('burger', ['burger', 'hamburger', 'burgerfleisch', 'hamburgerfleisch', 'patty', 'patties', 'tätschli', 'hacktätschli'], [
    fill(E(32, 24, 22, 10), '#8A3A24'), fill(E(32, 22, 22, 9), '#A8492D'),
    line('M16,20l4,2M26,18l4,2M36,20l4,2M44,24l4,1', '#7A2E1E', 1.6),
    fill(E(32, 44, 22, 10), '#8A3A24'), fill(E(32, 42, 22, 9), '#A8492D'),
    line('M16,40l4,2M26,38l4,2M36,40l4,2M44,44l4,1', '#7A2E1E', 1.6),
])
icon('hackbaellchen', ['hackbällchen', 'hackbaellchen', 'fleischbällchen', 'köttbullar', 'chügeli', 'fleischkügeli', 'polpette'], [
    fill(E(32, 50, 26, 7), '#E9E2D6'),
    fill(C(18, 40, 9), '#8A4A2E'), fill(C(36, 42, 9), '#9A5636'), fill(C(48, 32, 8), '#8A4A2E'), fill(C(28, 28, 8), '#9A5636'),
    shine(C(15, 37, 2), 0.3), shine(C(33, 39, 2), 0.3), shine(C(45, 29, 2), 0.3), shine(C(25, 25, 2), 0.3),
])
icon('speckwuerfeli', ['speckwürfeli', 'speckwuerfeli', 'speckwürfel', 'lardons', 'speckstreifen', 'pancetta'], [
    fill(R(10, 14, 14, 14, 2), '#E88A8A'), fill(R(10, 19, 14, 3, 0), FAT),
    fill(R(30, 12, 14, 14, 2), '#D9775A'), fill(R(30, 17, 14, 3, 0), FAT),
    fill(R(44, 30, 12, 12, 2), '#E88A8A'), fill(R(44, 34, 12, 3, 0), FAT),
    fill(R(16, 34, 14, 14, 2), '#D9775A'), fill(R(16, 39, 14, 3, 0), FAT),
    fill(R(32, 44, 14, 14, 2), '#E88A8A'), fill(R(32, 49, 14, 3, 0), FAT),
])
icon('fleischkaese', ['fleischkäse', 'fleischkaese', 'leberkäse', 'leberkaese', 'fleischkäsebrot'], [
    fill(P((8, 30), (20, 18), (56, 18), (44, 30)), '#B5642E'),
    fill(R(8, 30, 36, 20, 2), '#E99A86'),
    fill(P((44, 30), (56, 18), (56, 38), (44, 50)), '#D9846E'),
    fill(R(8, 30, 36, 4, 0), '#B5642E'),
    fill(C(18, 40, 1.2), '#C96E58'), fill(C(30, 44, 1.2), '#C96E58'), fill(C(36, 38, 1.2), '#C96E58'),
])

# Ergänzungen (Vorratsschrank, Kräuter, Haushalt, Drogerie)
icon('konserve', ['konserve', 'dose', 'büchse', 'kichererbsen', 'kidneybohnen', 'kokosmilch', 'sardinen'],
     can('#B8C2CC', '#DDE3E9', '#E5484D'))
icon('thon', ['thon', 'thunfisch'], can('#B8C2CC', '#DDE3E9', '#2F6FB2'))
icon('sauce', ['sojasauce', 'sojasosse', 'worcestersauce', 'chilisauce', 'sweet chili', 'teriyaki'],
     bottle('#3B2418', '#D63B30', '#F5EBDD', glass=True))
icon('sirup', ['sirup', 'holundersirup', 'himbeersirup', 'ahornsirup'], bottle('#C93545', '#F2F2F2', '#FFF0F0', glass=True))
icon('schnaps', ['schnaps', 'vodka', 'wodka', 'whisky', 'grappa', 'likör', 'pflümli', 'williams'], [
    fill(R(28, 4, 8, 8, 1.5), '#2B2B2B'),
    fill('M28,12h8v8c0,2 10,4 10,10v24a4,4 0 0,1 -4,4h-20a4,4 0 0,1 -4,-4v-24c0,-6 10,-8 10,-10Z', '#D9E8EF'),
    fill('M18,34h28v20a4,4 0 0,1 -4,4h-20a4,4 0 0,1 -4,-4Z', '#BFD8E2'),
    fill(R(22, 38, 20, 10, 1), '#F5EBDD'),
    shine(R(22, 26, 2.5, 26, 1.2), 0.4),
])
icon('creme', ['bodylotion', 'lotion', 'handcreme', 'sonnencreme', 'sonnenschutz', 'gesichtscreme'],
     tube('#F7F3EA', '#3B82C4', '#9CC9EE'))
icon('reiniger', ['reiniger', 'putzmittel', 'allzweckreiniger', 'wc-reiniger', 'glasreiniger', 'entkalker', 'bad-reiniger', 'scheuermilch'], [
    fill('M24,6h14l6,6h-6v6h-14Z', '#2F6FB2'),
    fill(R(22, 18, 18, 6, 1), '#2F6FB2'),
    fill(R(18, 24, 26, 34, 6), '#5BC0EB'),
    shade(R(36, 24, 8, 34, 0), 0.14),
    fill(R(18, 34, 26, 12, 0), '#FFFFFF'),
    shine(R(21, 28, 3, 24, 1.5), 0.3),
])
icon('tabs', ['tabs', 'geschirrtabs', 'spülmaschinentabs', 'klarspüler', 'regeneriersalz'], [
    *box('#3B82C4', '#F2C230'),
    fill(R(20, 22, 10, 7, 1.5), '#FFFFFF'), fill(R(32, 22, 10, 7, 1.5), '#9CC9EE'),
    fill(R(20, 32, 10, 7, 1.5), '#9CC9EE'), fill(R(32, 32, 10, 7, 1.5), '#FFFFFF'),
])
icon('folie', ['folie', 'alufolie', 'frischhaltefolie', 'backpapier', 'gefrierbeutel', 'klarsichtfolie'], roll('#C9D3DC', '#8A96A3'))
icon('kraeuter', ['kräuter', 'peterli', 'petersilie', 'basilikum', 'schnittlauch', 'koriander', 'minze', 'rosmarin',
                  'thymian', 'dill', 'salbei', 'bärlauch'], [
    line('M32,58v-28M32,44l-10,-10M32,38l10,-10M32,50l9,-7', '#3E8E41', 2.5),
    fill(E(32, 20, 7, 11), '#4FAF5A'),
    fill('M22,34c-10,-2 -12,-10 -10,-16c8,0 12,6 10,16Z', '#7BC86C'),
    fill('M42,28c10,-2 12,-10 10,-16c-8,0 -12,6 -10,16Z', '#7BC86C'),
    fill('M41,43c8,2 12,-2 13,-8c-7,-2 -12,2 -13,8Z', '#4FAF5A'),
    line('M32,12v16', '#E9F7D8', 1.5),
])
icon('kohl', ['kohl', 'kabis', 'weisskabis', 'rotkabis', 'rotkohl', 'kohlrabi', 'rosenkohl', 'wirz', 'chinakohl', 'federkohl'], [
    fill(C(32, 34, 22), '#8CC63F'),
    fill('M12,34c0,-12 10,-20 20,-20c-8,4 -12,12 -12,20s4,16 12,20c-10,0 -20,-8 -20,-20Z', '#6FAF3A'),
    fill('M52,34c0,-12 -10,-20 -20,-20c8,4 12,12 12,20s-4,16 -12,20c10,0 20,-8 20,-20Z', '#A6D65F'),
    line('M32,16v36M24,24c4,6 4,14 0,22M40,24c-4,6 -4,14 0,22', '#E9F7D8', 1.8),
])
icon('huelsen', ['erbsen', 'bohnen', 'grüne bohnen', 'kefen', 'zuckerschoten', 'linsen', 'edamame'], [
    fill('M8,40c8,-16 30,-26 48,-24c-4,14 -28,30 -48,24Z', '#5FA83A'),
    fill('M14,38c8,-10 24,-18 36,-18c-6,10 -22,20 -36,18Z', '#8CC63F'),
    fill(C(22, 34, 4), '#B6E07A'), fill(C(31, 29, 4), '#B6E07A'), fill(C(40, 24, 4), '#B6E07A'),
    line('M56,16c2,-4 4,-6 6,-6', '#3E8E41', 2.5),
])
icon('bonbon', ['bonbons', 'bonbon', 'gummibärli', 'gummibärchen', 'kaugummi', 'süssigkeiten', 'täfeli', 'lakritz'], [
    fill(P((6, 22), (20, 30), (20, 34), (6, 42)), '#F2C230'),
    fill(P((58, 22), (44, 30), (44, 34), (58, 42)), '#F2C230'),
    fill(E(32, 32, 14, 11), '#E5484D'),
    line('M24,26c4,6 4,10 0,14M32,22c4,6 4,14 0,20M40,26c4,6 4,10 0,14', '#FFFFFF', 2, 0.7),
])
icon('drogerie', ['wattestäbchen', 'wattepads', 'watte', 'binden', 'tampons', 'slipeinlagen', 'damenhygiene', 'pflaster',
                  'zahnseide', 'rasierer', 'rasierklingen', 'feuchttücher'],
     box('#F7F3EA', '#E87EA1', '#F9C6D6'))
icon('kerze', ['kerzen', 'kerze', 'teelichter', 'zündhölzer', 'feuerzeug', 'anzünder'], [
    fill(R(22, 24, 20, 34, 3), '#F7F3EA'),
    shade(R(34, 24, 8, 34, 0), 0.1),
    line('M32,24v-6', '#2B2B2B', 2),
    fill('M32,4c5,6 6,10 0,14c-6,-4 -5,-8 0,-14Z', '#F2A922'),
    fill('M32,9c2,3 2,5 0,7c-2,-2 -2,-4 0,-7Z', '#FFE08A'),
])
icon('teig', ['teig', 'kuchenteig', 'blätterteig', 'pizzateig', 'mürbeteig', 'strudelteig', 'wähenteig'], [
    fill(R(8, 24, 40, 22, 11), '#F2DFB8'),
    shade(R(8, 36, 40, 10, 0), 0.08),
    fill(E(48, 35, 8, 11), '#E9CE98'),
    line('M48,26c-4,3 -4,15 0,18M48,30c-2,2 -2,8 0,10', '#C9A66A', 1.8),
    fill(R(4, 46, 50, 4, 2), '#7A8A99', 0.5),
])
icon('wraps', ['wraps', 'tortilla', 'tortillas', 'tacos', 'fladenbrot', 'pita', 'naan', 'knäckebrot'], [
    fill(E(32, 36, 24, 16), '#EBCB8B'),
    fill(E(32, 32, 24, 16), '#F5DFAE'),
    fill(C(22, 28, 1.6), '#C99A4B'), fill(C(36, 26, 1.4), '#C99A4B'), fill(C(42, 36, 1.6), '#C99A4B'), fill(C(28, 38, 1.4), '#C99A4B'),
])
icon('getreide', ['couscous', 'bulgur', 'quinoa', 'polenta', 'griess', 'grieß', 'hirse', 'risotto', 'risottoreis', 'basmati'],
     bag('#F2C230', '#8A5A32', '#FFF2CC'))

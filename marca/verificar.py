"""Confere os tokens da marca: contraste WCAG AA, daltonismo nas cores de pessoa e igualdade entre Cores.kt e rolou.css.
Uso: python3 marca/verificar.py"""
import math, pathlib, re

AQUI = pathlib.Path(__file__).parent
KT = (AQUI.parent / "compartilhado/src/commonMain/kotlin/rolou/tema/Cores.kt").read_text(encoding="utf-8")
HEX = r"Color\(0xFF([0-9A-F]{6})\)"

def bloco(nome):
    corpo = KT.split(f"val {nome} = ")[1].split("\n)\n")[0]
    papeis = {k: "#" + v for k, v in re.findall(rf"(\w+) = {HEX}", corpo)}
    if "pessoas" in corpo:
        for i, v in enumerate(re.findall(HEX, corpo.split("listOf(")[1]), 1):
            papeis[f"pessoa{i}"] = "#" + v
    return papeis

claro = bloco("EsquemaClaro") | bloco("ExtrasClaro")
escuro = bloco("EsquemaEscuro") | bloco("ExtrasEscuro")

def linear(h):
    return [c / 12.92 if c <= .04045 else ((c + .055) / 1.055) ** 2.4 for c in (int(h[i:i + 2], 16) / 255 for i in (1, 3, 5))]

def contraste(a, b):
    x, y = sorted((.2126 * r + .7152 * g + .0722 * b_ for r, g, b_ in (linear(a), linear(b))), reverse=True)
    return (x + .05) / (y + .05)

FUNDOS = ("background", "surfaceContainer")
PARES = [(t, f, 4.5) for t in ("onSurface", "onSurfaceVariant", "primary", "tertiary", "error", *(f"pessoa{i}" for i in range(1, 9))) for f in FUNDOS]
PARES += [(t, f, 3.0) for t in ("som", "outline") for f in FUNDOS]
PARES += [("on" + c[0].upper() + c[1:], c, 4.5) for c in ("primary", "secondary", "tertiary", "error", "primaryContainer", "secondaryContainer", "tertiaryContainer", "errorContainer")]
PARES += [("inverseOnSurface", "inverseSurface", 4.5), ("inversePrimary", "inverseSurface", 4.5), ("onSurface", "secondaryContainer", 4.5)]
PARES += [(f"on{c}Fixed{v}", f"{c.lower()}Fixed{d}", 4.5) for c in ("Primary", "Secondary", "Tertiary") for v in ("", "Variant") for d in ("", "Dim")]
PARES += [("background", f"pessoa{i}", 4.5) for i in range(1, 9)]  # número dentro do marcador

# Machado, Oliveira e Fernandes (2009), severidade 1, em RGB linear
VISOES = {
    "normal": ((1, 0, 0), (0, 1, 0), (0, 0, 1)),
    "protanopia": ((.152286, 1.052583, -.204868), (.114503, .786281, .099216), (-.003882, -.048116, 1.051998)),
    "deuteranopia": ((.367322, .860646, -.227968), (.280085, .672501, .047413), (-.011820, .042940, .968881)),
    "tritanopia": ((1.255528, -.076749, -.178779), (-.078411, .930809, .147602), (.004733, .691367, .303900)),
}
def aplicar(m, v):
    return [sum(a * b for a, b in zip(linha, v)) for linha in m]

def oklab(h, visao):
    rgb = [min(1, max(0, c)) for c in aplicar(VISOES[visao], linear(h))]
    lms = [math.cbrt(c) for c in aplicar(((.4122214708, .5363325363, .0514459929), (.2119034982, .6806995451, .1073969566), (.0883024619, .2817188376, .6299787005)), rgb)]
    return aplicar(((.2104542553, .7936177850, -.0040720468), (1.9779984951, -2.4285922050, .4505937099), (.0259040371, .7827717662, -.8086757660)), lms)

def menor_distancia(tema):
    p = [tema[f"pessoa{i}"] for i in range(1, 9)]
    return min((100 * math.dist(oklab(a, v), oklab(b, v)), v, i + 1, j + 1) for v in VISOES for i, a in enumerate(p) for j, b in enumerate(p) if j > i)

falhas = []
for nome, tema in (("claro", claro), ("escuro", escuro)):
    pior = min((contraste(tema[a], tema[b]) / m, contraste(tema[a], tema[b]), a, b) for a, b, m in PARES)
    falhas += [f"{nome}: {a} sobre {b} = {contraste(tema[a], tema[b]):.2f}, mínimo {m}" for a, b, m in PARES if contraste(tema[a], tema[b]) < m]
    d, visao, i, j = menor_distancia(tema)
    if d < 7:
        falhas.append(f"{nome}: pessoas {i} e {j} a {d:.1f} em {visao}")
    print(f"{nome}: {len(PARES)} pares, o mais justo é {pior[2]} sobre {pior[3]} com {pior[1]:.2f}:1; pessoas mais próximas: {i} e {j}, distância {d:.1f} ({visao})")

css = {k: (a.upper(), b.upper()) for k, a, b in re.findall(r"--(\w+):\s*light-dark\((#\w{6}),\s*(#\w{6})\)", (AQUI / "rolou.css").read_text(encoding="utf-8"))}
falhas += [f"rolou.css sem o token {k}" for k in claro if k not in css]
falhas += [f"rolou.css: {k} = {v}, Cores.kt = {(claro[k], escuro[k])}" for k, v in css.items() if v != (claro.get(k), escuro.get(k))]

assert not falhas, "\n".join(falhas)
print("tudo certo")

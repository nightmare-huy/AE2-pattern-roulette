#!/usr/bin/env python3
"""Builds the documentation illustrations from real game textures + real CI dump data.

This is NOT a screenshot. The build sandbox has no GPU, no JDK and no display, so
a Minecraft frame cannot be rendered here. Instead:

  * every icon is the genuine 16x16 texture taken from this mod, AE2 or Minecraft;
  * every recipe shown is copied verbatim from docs/PATTERN-DUMP.txt, which is
    printed by the dedicated-server self-test running in GitHub Actions.

So the contents are real game data, the presentation is a diagram, not a frame.
"""
import os
import subprocess

HERE = os.path.dirname(os.path.abspath(__file__))
GEN = os.path.join(HERE, "gen")

BG = "#1d1d1f"
PANEL = "#2a2a2e"
SLOT_BG = "#8b8b8b"
SLOT_DARK = "#373737"
TEXT = "#e9e9ec"
MUTED = "#a3a3ab"
GREEN = "#79d268"
BLUE = "#8ab4f8"
ORANGE = "#f0b45a"
GREY = "#7a7a82"

ICON = 64
SLOT = 72
GAP = 8


def run(args):
    subprocess.run(["convert"] + args, check=True)


def ensure_upscaled():
    """gen/ holds the 4x upscaled textures; rebuild them from tex/ if absent."""
    os.makedirs(GEN, exist_ok=True)
    for name in os.listdir(os.path.join(HERE, "tex")):
        if not name.endswith(".png"):
            continue
        big = os.path.join(GEN, "big_" + name)
        if not os.path.exists(big):
            run([os.path.join(HERE, "tex", name), "-filter", "point", "-resize", "400%", big])


def tex(name):
    path = os.path.join(GEN, f"big_{name}.png")
    if not os.path.exists(path):
        raise SystemExit(f"missing texture: {path}")
    return path


def new(w, h, color=BG):
    out = "/tmp/_canvas.png"
    run(["-size", f"{w}x{h}", f"xc:{color}", out])
    return out


def blit(base, img, x, y):
    run([base, img, "-geometry", f"+{x}+{y}", "-composite", base])


def panel(base, w, h, x, y, color=PANEL, radius=8):
    run([base, "-fill", color, "-stroke", "none",
         "-draw", f"roundrectangle {x},{y} {x + w},{y + h} {radius},{radius}", base])


def label(base, x, y, s, size=18, color=TEXT, bold=False):
    font = "DejaVu-Sans-Bold" if bold else "DejaVu-Sans"
    run([base, "-font", font, "-pointsize", str(size), "-fill", color,
         "-annotate", f"+{x}+{y}", s, base])


def slot(base, x, y, item=None, count=None):
    """One Minecraft inventory slot (22x22, upscaled) with an optional item."""
    run([base, "-fill", SLOT_DARK, "-stroke", "none",
         "-draw", f"rectangle {x},{y} {x + SLOT - 1},{y + SLOT - 1}", base])
    run([base, "-fill", SLOT_BG, "-stroke", "none",
         "-draw", f"rectangle {x + 3},{y + 3} {x + SLOT - 4},{y + SLOT - 4}", base])
    run([base, "-fill", "#a9a9a9", "-stroke", "none",
         "-draw", f"rectangle {x + 3},{y + 3} {x + SLOT - 4},{y + 4}", base])
    if item:
        blit(base, tex(item), x + 4, y + 4)
    if count:
        label(base, x + SLOT - 16, y + SLOT - 6, count, 17, "white", True)


def arrow(base, x, y):
    label(base, x, y, "→", 26, GREY)


def grid3(base, x, y, cells, out=None, out_count=None):
    """3x3 crafting grid (cells: 9 entries, None = empty) + arrow + result."""
    for i, cell in enumerate(cells):
        cx = x + (i % 3) * (SLOT + GAP)
        cy = y + (i // 3) * (SLOT + GAP)
        slot(base, cx, cy, cell)
    ax = x + 3 * (SLOT + GAP) + 6
    arrow(base, ax + 4, y + SLOT + 4)
    slot(base, ax + 60, y + SLOT - 4, out, out_count)


def save(base, name):
    dest = os.path.join(HERE, name)
    run([base, "-strip", dest])
    print("wrote", dest)


# ---------------------------------------------------------------------------
def img_pack_tooltip():
    w, h = 900, 240
    c = new(w, h)
    panel(c, 820, 168, 40, 32)
    slot(c, 68, 76, "universal_pattern_pack")
    label(c, 160, 96, "Универсальный пак шаблонов", 22, "white", True)
    label(c, 160, 126, "Right-click to open", 18, ORANGE)
    label(c, 160, 154, "Выбрасывает 20–50 случайных закодированных шаблонов AE2", 17, MUTED)
    label(c, 160, 178, "Смешанный пак: печи, верстак, Высекатель, дробление, плавильня,", 16, GREY)
    label(c, 160, 198, "коптильня и камнерез", 16, GREY)
    label(c, 40, 226, "Тултип собран из реальных ключей локализации мода; иконка — настоящая текстура предмета", 14, "#61616a")
    save(c, "01-pack-tooltip.png")


def img_furnace():
    rows = [("mc_iron_ore", "mc_iron_ingot", "1"),
            ("mc_deepslate_iron_ore", "mc_iron_ingot", "1"),
            ("mc_raw_iron", "mc_iron_ingot", "1"),
            ("mc_sand", "mc_glass", "1")]
    w, h = 900, 150 + len(rows) * (SLOT + 14)
    c = new(w, h)
    panel(c, 820, h - 70, 40, 28)
    slot(c, 68, 56, "furnace_pattern_pack")
    label(c, 68, 152, "Печной пак", 17, "white", True)
    label(c, 68, 172, "furnace_pattern_pack", 13, GREY)
    label(c, 68, 190, "20–50 шт.", 13, BLUE)

    y = 56
    for src, dst, cnt in rows:
        slot(c, 300, y, src)
        arrow(c, 380, y + 44)
        slot(c, 420, y, dst, cnt)
        label(c, 500, y + 44, "ae2:processing_pattern", 15, BLUE)
        y += SLOT + 14

    label(c, 40, h - 26, "Печной пак: реальные шаблоны из дампа self-теста на живом сервере", 14, "#61616a")
    save(c, "02-furnace-pack.png")


def img_molecular():
    w, h = 900, 480
    c = new(w, h)
    panel(c, 820, 380, 40, 28)
    slot(c, 68, 60, "molecular_pattern_pack")
    label(c, 160, 92, "Молекулярный пак", 18, "white", True)
    label(c, 160, 118, "molecular_pattern_pack", 13, GREY)
    label(c, 160, 142, "ae2:crafting_pattern", 14, GREEN)
    label(c, 160, 166, "20–50 шт.", 14, BLUE)

    # Real pattern from the dump:
    # inputs=ae2:quartz_fiber, ae2:fluix_crystal -> ae2:fluix_glass_cable x4
    grid3(c, 280, 150,
          ["quartz_fiber", None, None,
           "fluix_crystal", None, None,
           None, None, None],
          out="fluix_glass_cable", out_count="4")
    label(c, 280, 420, "ae2:quartz_fiber + ae2:fluix_crystal → ae2:fluix_glass_cable ×4", 15, MUTED)
    label(c, 40, h - 22, "Молекулярный пак: шаблон для Молекулярного сборщика; сетка 3×3 как её видит AE2", 14, "#61616a")
    save(c, "03-molecular-pack.png")


def img_molecular_cell():
    w, h = 900, 500
    c = new(w, h)
    panel(c, 820, 404, 40, 28)
    slot(c, 68, 60, "molecular_pattern_pack")
    label(c, 160, 92, "Молекулярный пак", 18, "white", True)
    label(c, 160, 118, "molecular_pattern_pack", 13, GREY)
    label(c, 160, 142, "ae2:crafting_pattern", 14, GREEN)
    label(c, 160, 166, "шаблон из того же пака", 14, MUTED)

    grid3(c, 300, 176,
          ["chest", "cell_component_4k", None,
           "energy_cell", "item_cell_housing", None,
           None, None, None],
          out="portable_item_cell_4k")
    label(c, 300, 440, "chest + cell_component_4k + energy_cell + item_cell_housing", 14, MUTED)
    label(c, 300, 456, "→ ae2:portable_item_cell_4k", 14, MUTED)
    label(c, 40, h - 22, "Все входы/выходы скопированы из дампа: pattern=MOLECULAR index=9", 14, "#61616a")
    save(c, "04-molecular-cell.png")


def img_inscriber():
    w, h = 900, 300
    c = new(w, h)
    panel(c, 820, 216, 40, 28)
    slot(c, 68, 56, "inscriber_pattern_pack")
    label(c, 68, 152, "Пак Высекателя", 17, "white", True)
    label(c, 68, 172, "inscriber_pattern_pack", 13, GREY)
    label(c, 68, 190, "20–50 шт.", 13, BLUE)

    # real: printed_logic_processor + redstone + printed_silicon -> logic_processor
    for i, s in enumerate(["printed_logic_processor", "mc_redstone", "printed_silicon"]):
        slot(c, 270 + i * (SLOT + 6), 60, s)
    arrow(c, 270 + 3 * (SLOT + 6) + 2, 104)
    slot(c, 270 + 3 * (SLOT + 6) + 56, 60, "logic_processor")

    label(c, 270, 210, "printed_logic_processor + redstone + printed_silicon → logic_processor", 15, MUTED)
    label(c, 40, h - 26, "Пак Высекателя: прессы, кремний, процессоры и измельчение кристаллов", 14, "#61616a")
    save(c, "05-inscriber-pack.png")


def img_opening():
    """What opening a pack looks like: 20-50 patterns popping up around the player."""
    import math
    import random
    random.seed(11)

    w, h = 900, 470
    c = new(w, h)
    # ground plane
    run([c, "-fill", "#3b4038", "-stroke", "none", "-draw", f"rectangle 0,300 {w},470", c])

    label(c, 40, 56, "ПКМ по паку", 21, "white", True)
    label(c, 40, 84, "1 предмет тратится → 20–50 шаблонов появляются рядом", 16, MUTED)
    label(c, 40, 108, "синий круг = игрок", 14, GREY)

    # player
    run([c, "-fill", "#5a6a8c", "-stroke", "#8fa6c9", "-draw", "circle 450,300 450,258", c])

    # jittered grid so nothing overlaps the text areas
    pool = ["processing_pattern", "crafting_pattern"]
    cols, rows = 6, 4
    idx = 0
    for r in range(rows):
        for col in range(cols):
            cx = 78 + col * 128 + random.randint(-10, 10)
            cy = 150 + r * 66 + random.randint(-8, 8)
            item = pool[idx % len(pool)]
            idx += 1
            # upscale randomly a nuance of size to feel organic
            blit(c, tex(item), cx, cy)

    label(c, 40, h - 20, "Схема: 20–50 ItemEntity с нулевой скоростью; спавн только на сервере, без анимации взмаха", 14, "#61616a")
    save(c, "06-opening.png")


def img_categories():
    cats = [
        ("Печной", "furnace_pattern_pack", "SMELTING", "28"),
        ("Молекулярный", "molecular_pattern_pack", "CRAFTING", "1220"),
        ("Высекатель", "inscriber_pattern_pack", "ae2:inscriber", "15"),
        ("Дробитель", "crusher_pattern_pack", "mekanism:crushing…", "0"),
        ("Плавильня", "universal_pattern_pack", "BLASTING", "23"),
        ("Коптильня", "universal_pattern_pack", "SMOKING", "9"),
        ("Камнерез", "universal_pattern_pack", "STONECUTTING", "289"),
    ]
    w, h = 900, 120 + len(cats) * 52
    c = new(w, h)
    label(c, 40, 46, "Пулы рецептов на живом сервере", 20, "white", True)
    label(c, 40, 72, "данные из анотации CI: runSelfTest", 14, GREY)
    y = 100
    for name, pack, left, right in cats:
        blit(c, tex(pack), 40, y)
        label(c, 110, y + 34, name, 16, TEXT, True)
        label(c, 320, y + 34, left, 15, BLUE)
        if right == "0":
            label(c, 700, y + 34, "0 — нужен мод-дробилка", 15, ORANGE, True)
        else:
            label(c, 700, y + 34, right + " рецептов", 15, GREEN, True)
        y += 52
    save(c, "07-pools.png")


def img_universal():
    w, h = 900, 510
    c = new(w, h)
    panel(c, 820, 408, 40, 28)
    slot(c, 60, 48, "universal_pattern_pack")
    label(c, 60, 140, "Универсальный пак", 17, "white", True)
    label(c, 60, 160, "universal_pattern_pack", 13, GREY)
    label(c, 60, 178, "смешанные шаблоны", 14, GREEN)
    label(c, 60, 196, "20–50 шт.", 14, BLUE)

    # real rows from PATTERN-DUMP.txt (UNIVERSAL)
    rows = [
        ("печь", ["mc_deepslate_iron_ore"], "mc_iron_ingot", "processing"),
        ("высекатель", ["certus_quartz_crystal"], "certus_quartz_dust", "processing"),
        ("верстак", ["wireless_receiver", "terminal", "dense_energy_cell"], "wireless_terminal", "crafting"),
    ]
    y = 44
    for name, srcs, dst, kind in rows:
        label(c, 300, y + 34, name, 14, GREY)
        x = 300
        for src in srcs:
            slot(c, x, y + 44, src)
            x += SLOT + 6
        arrow(c, x + 2, y + 88)
        slot(c, x + 56, y + 44, dst)
        y += 124

    label(c, 40, h - 22, "Категория выбирается случайно на каждый шаблон — верстак не задавливает остальные пулы", 14, "#61616a")
    save(c, "08-universal-pack.png")


def img_ci():
    w, h = 900, 430
    c = new(w, h)
    panel(c, 820, 340, 40, 26, "#212124")
    label(c, 60, 66, "GitHub Actions → runSelfTest", 20, "white", True)
    label(c, 60, 92, "настоящий выделенный сервер NeoForge 21.1.268 + AE2 19.2.5-beta", 15, MUTED)

    lines = [
        ("[SelfTest] recipe pools: ...", GREY),
        ("FURNACE[28]  CRAFTING[1220]  INSCRIBER[15]", TEXT),
        ("CRUSHER[0]  BLASTING[23]  SMOKING[9]  STONECUTTING[289]", TEXT),
        ("[SelfTest] FURNACE ok: 20 patterns, all decodable (0 crafting / 20 processing)", GREEN),
        ("[SelfTest] MOLECULAR ok: 20 patterns, all decodable (20 crafting / 0 processing)", GREEN),
        ("[SelfTest] INSCRIBER ok: 20 patterns, all decodable (0 crafting / 20 processing)", GREEN),
        ("[SelfTest] UNIVERSAL ok: 20 patterns, all decodable (4 crafting / 16 processing)", GREEN),
        ("[SelfTest] === AE2 Pattern Roulette self-test PASSED ===", "#ffffff"),
    ]
    y = 130
    for line, color in lines:
        label(c, 60, y, line, 14, color)
        y += 26

    label(c, 40, h - 22, "Это не макет: строки выше скопированы из реального прогона CI (аннотация джобы)", 14, "#61616a")
    save(c, "09-ci-selftest.png")


if __name__ == "__main__":
    ensure_upscaled()
    img_pack_tooltip()
    img_furnace()
    img_molecular()
    img_molecular_cell()
    img_inscriber()
    img_opening()
    img_categories()
    img_universal()
    img_ci()

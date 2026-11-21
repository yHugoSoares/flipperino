#!/usr/bin/env python3
"""Render Flipperino UI previews from the same palette and layout as the mod.

Run: python3 docs/ui/render.py
"""
from pathlib import Path

from PIL import Image, ImageDraw, ImageFont

OUT = Path(__file__).parent
SANS = "/System/Library/Fonts/Supplemental/Andale Mono.ttf"

C = {
    "bg": "#070A0F",
    "panel": "#0E131A",
    "alt": "#151C26",
    "header": "#0A0F15",
    "rowa": "#111823",
    "rowb": "#0D141D",
    "border": "#243040",
    "border_light": "#3A4C63",
    "text": "#E8EEF6",
    "muted": "#8A99AD",
    "faint": "#5A6879",
    "gold": "#FFC857",
    "green": "#3FD07A",
    "green_dark": "#14361F",
    "orange": "#FFA23A",
    "orange_dark": "#3A2410",
    "red": "#FF5C6C",
    "red_dark": "#3A151B",
    "blue": "#58A6FF",
    "blue_dark": "#12263F",
    "purple": "#BC8CFF",
    "btn": "#1B2431",
    "btn_blue": "#1D3B5C",
    "btn_green": "#1B4A31",
    "btn_red": "#4A1F27",
    "btn_gold": "#4A3A14",
}


def font(size):
    return ImageFont.truetype(SANS, size)


F = font(12)
FS = font(11)


def canvas(width=1280, height=720):
    image = Image.new("RGB", (width, height), C["bg"])
    return image, ImageDraw.Draw(image)


def panel(draw, x, y, w, h):
    draw.rectangle([x, y, x + w - 1, y + h - 1], fill=C["panel"], outline=C["border"])


def text(draw, xy, value, color="text", f=F):
    draw.text(xy, value, font=f, fill=C[color])


def center(draw, cx, y, value, color="text", f=F):
    box = draw.textbbox((0, 0), value, font=f)
    draw.text((cx - (box[2] - box[0]) // 2, y), value, font=f, fill=C[color])


def pill(draw, x, y, value, fg, bg, f=FS):
    box = draw.textbbox((0, 0), value, font=f)
    w = box[2] - box[0] + 10
    draw.rectangle([x, y, x + w, y + 13], fill=C[bg], outline=C[fg])
    draw.text((x + 5, y + 1), value, font=f, fill=C[fg])
    return w


def button(draw, x, y, w, h, label, bg, fg, accent, f=F):
    draw.rectangle([x, y, x + w - 1, y + h - 1], fill=C[bg], outline=C["border"])
    draw.rectangle([x + 2, y + 3, x + 4, y + h - 4], fill=C[accent])
    center(draw, x + w // 2, y + (h - 12) // 2, label, fg, f)


def header(draw, x, y, w, title, subtitle):
    draw.rectangle([x + 1, y + 1, x + w - 2, y + 30], fill=C["header"])
    draw.rectangle([x + 1, y + 29, x + w - 2, y + 30], fill=C["gold"])
    text(draw, (x + 12, y + 7), title, "gold")
    text(draw, (x + 12, y + 18), subtitle, "faint", FS)


DEALS = [
    ("[Lvl 151] Rose Dragon", "402.5M", "+54.5M", "13%", "med", "2h 14m", True),
    ("Fleet Titanium Drill", "24.0M", "+3.10M", "13%", "med", "3h 05m", False),
    ("Accretion Talisman", "8.20M", "+1.15M", "14%", "high", "41m", False),
    ("Jaded Helmet of Divan", "18.9M", "+2.40M", "13%", "med", "18m", True),
    ("Wolf Talisman", "4.70M", "+480.0K", "10%", "high", "2h 28m", False),
    ("Pickonimbus 2000", "32.0K", "+9.0K", "28%", "high", "5h 12m", False),
    ("Glossy Mineral Boots", "5.10M", "+720.0K", "14%", "med", "27m", False),
    ("Catacombs Expert Ring", "14.2M", "+1.80M", "13%", "med", "1h 02m", False),
    ("Treecapitator Axe", "8.60M", "+1.10M", "13%", "med", "4h 40m", False),
    ("Lucky Rod of the Sea", "12.4M", "+1.60M", "13%", "high", "2h 28m", True),
    ("Mastiff Chestplate", "2.10M", "+310.0K", "15%", "med", "6h 10m", False),
    ("Shadow Fury", "11.2M", "+1.48M", "13%", "med", "1h 55m", False),
    ("Shark Scale Helmet", "3.40M", "+430.0K", "13%", "med", "52m", False),
    ("[Lvl 100] Giraffe", "28.5M", "+4.20M", "14%", "high", "3h 31m", False),
    ("Pitchin' Magma Rod", "6.20M", "+820.0K", "13%", "med", "7h 05m", False),
    ("Mineral Talisman", "1.40M", "+210.0K", "15%", "med", "1h 18m", False),
    ("Gemstone Gauntlet", "21.8M", "+2.60M", "12%", "high", "2h 47m", False),
    ("Speedster Chestplate", "1.20M", "+180.0K", "15%", "med", "4h 22m", False),
    ("Prime Huntaxe", "6.90M", "+900.0K", "13%", "low", "8h 14m", False),
    ("Terminator", "420.0M", "+48.0M", "11%", "med", "2h 02m", False),
    ("Juju Shortbow", "16.8M", "+2.42M", "14%", "high", "36m", False),
    ("Dark Claymore", "38.0M", "+5.20M", "14%", "high", "1h 44m", False),
    ("[Lvl 100] Scatha", "419.0M", "+22.0M", "5%", "low", "5h 30m", False),
    ("Titanium Gauntlet", "9.80M", "+1.10M", "11%", "med", "9h 12m", False),
    ("Glacite Leggings", "850.0K", "+120.0K", "14%", "high", "3h 58m", False),
    ("Dwarven Metal Talisman", "2.40M", "+330.0K", "14%", "med", "1h 31m", False),
]


def flip_list():
    image, draw = canvas()
    pw = 760
    px = (1280 - pw) // 2
    py, ph = 10, 700
    right = px + pw
    sidebar = 124
    cx = px + sidebar
    cw = pw - sidebar
    panel(draw, px, py, pw, ph)
    header(draw, px, py, pw, "FLIPPERINO", "menu")
    pill(draw, right - 96, py + 9, "connected", "green", "green_dark")

    draw.rectangle([px + 1, py + 30, px + sidebar, py + ph - 2], fill=C["alt"])
    draw.rectangle([px + sidebar - 1, py + 30, px + sidebar, py + ph - 2], fill=C["border"])

    nav = [("Flips", True), ("Watched", False), ("Journal", False),
           ("Settings", False), ("Help", False)]
    for i, (label, active) in enumerate(nav):
        button(draw, px + 10, py + 42 + i * 24, sidebar - 20, 20, label,
               "btn_blue" if active else "btn",
               "blue" if active else "muted",
               "blue" if active else "faint", FS)

    text(draw, (px + 12, py + ph - 34), "4 watched", "gold", FS)
    text(draw, (px + 12, py + ph - 22), "26 deals", "faint", FS)

    chip_y = py + 35
    x = cx + 12
    for label, color in (("26 deals", "text"), ("best +54.5M", "green")):
        w = draw.textbbox((0, 0), label, font=FS)[2] + 12
        draw.rectangle([x, chip_y, x + w, chip_y + 14], fill=C["alt"], outline=C["border"])
        text(draw, (x + 6, chip_y + 2), label, color, FS)
        x += w + 4
    text(draw, (right - 118, chip_y + 3), "sort: profit", "faint", FS)

    labels = ["Sort: Profit", "Filter: All", "Rescan", "Close"]
    styles = [("btn_blue", "blue", "blue"), ("btn", "muted", "faint"),
              ("btn_green", "green", "green"), ("btn_red", "red", "red")]
    gap, bw = 6, (cw - 24 - 18) // 4
    for i, (label, (bg, fg, accent)) in enumerate(zip(labels, styles)):
        button(draw, cx + 12 + (bw + gap) * i, py + 56, bw, 18, label, bg, fg, accent)

    col_y = py + 84
    draw.rectangle([cx + 1, col_y - 2, right - 2, col_y + 10], fill="#141C26")
    watch_x = right - 32
    open_x = watch_x - 46
    ends_x = open_x - 58
    conf_x = ends_x - 60
    margin_x = conf_x - 52
    profit_x = margin_x - 84
    buy_x = profit_x - 84
    name_x = cx + 12
    for x, label in ((name_x, "ITEM"), (buy_x, "BUY"), (profit_x, "PROFIT"),
                     (margin_x, "MARGIN"), (conf_x, "CONF"), (ends_x, "ENDS"),
                     (open_x + 21, "OPEN")):
        text(draw, (x, col_y), label, "faint", FS)

    top = col_y + 12
    row_h = 23
    visible = (py + ph - 24 - top) // row_h
    for i, (name, buy, profit, margin, conf, ends, watched) in enumerate(DEALS[:visible]):
        y = top + i * row_h
        draw.rectangle([cx + 1, y, right - 2, y + row_h - 2],
                       fill=C["rowa"] if i % 2 == 0 else C["rowb"])
        conf_color = {"high": "green", "med": "orange"}.get(conf, "red")
        draw.rectangle([cx + 1, y, cx + 4, y + row_h - 2], fill=C[conf_color])
        text(draw, (name_x, y + 6), name, "text", FS)
        text(draw, (buy_x, y + 6), buy, "muted", FS)
        text(draw, (profit_x, y + 6), profit, "green" if profit.startswith("+") else "red", FS)
        text(draw, (margin_x, y + 6), margin,
             "green" if int(margin[:-1]) >= 20 else "orange", FS)
        cwid = draw.textbbox((0, 0), conf, font=FS)[2] + 10
        draw.rectangle([conf_x - 3, y + 5, conf_x - 3 + cwid, y + 18],
                       fill=C[conf_color + "_dark"], outline=C[conf_color])
        text(draw, (conf_x + 2, y + 7), conf, conf_color, FS)
        text(draw, (ends_x, y + 6), ends, "muted", FS)
        draw.rectangle([open_x, y + 4, open_x + 42, y + 20],
                       fill=C["btn_green"], outline=C["green"])
        center(draw, open_x + 21, y + 7, "OPEN", "green", FS)
        draw.rectangle([watch_x, y + 4, watch_x + 18, y + 20],
                       fill=C["btn_gold"] if watched else C["btn"],
                       outline=C["gold"] if watched else C["border"])
        if watched:
            center(draw, watch_x + 9, y + 7, "*", "gold", FS)

    draw.rectangle([cx + 1, py + ph - 21, right - 2, py + ph - 20], fill=C["border"])
    text(draw, (cx + 12, py + ph - 18), "Click a row for reasoning and actions", "faint", FS)
    counted = f"{min(visible, len(DEALS))} shown / {len(DEALS)} total"
    text(draw, (right - 12 - draw.textbbox((0, 0), counted, font=FS)[2], py + ph - 18),
         counted, "faint", FS)
    image.save(OUT / "flip-list.png")


def deal_detail():
    image, draw = canvas()
    pw = 560
    px = (1280 - pw) // 2
    ph = 470
    py = (720 - ph) // 2
    right = px + pw
    panel(draw, px, py, pw, ph)
    draw.rectangle([px + 1, py + 1, right - 2, py + 40], fill=C["header"])
    draw.rectangle([px + 1, py + 39, right - 2, py + 40], fill=C["border"])
    text(draw, (px + 14, py + 8), "Jaded Helmet of Divan", "gold")
    text(draw, (px + 14, py + 21), "DIVAN_HELMET  |  LEGENDARY  |  MINING_ARMOR", "faint", FS)
    pill(draw, right - 60, py + 14, "MED", "orange", "orange_dark")

    card_y = py + 50
    card_w = (pw - 28 - 12) // 3
    for i, (label, value, color) in enumerate((
            ("BUY", "18.9M", "text"),
            ("RESALE", "21.4M", "blue"),
            ("PROFIT", "+2.40M", "green"))):
        x = px + 14 + i * (card_w + 6)
        draw.rectangle([x, card_y, x + card_w, card_y + 30], fill=C["alt"], outline=C["border"])
        text(draw, (x + 6, card_y + 4), label, "faint", FS)
        text(draw, (x + 6, card_y + 15), value, color)
    draw.rectangle([px + 14, card_y + 34, right - 15, card_y + 35], fill=C["border"])

    body_y = py + 92
    for label, value, color in (
            ("Resale range", "19.4M  /  21.4M  /  23.2M", "text"),
            ("Fees", "428K listing + 214K tax = 642K", "orange"),
            ("Comparables", "9 sold in 168h (weighted)", "text"),
            ("Expected hold", "36h", "text")):
        text(draw, (px + 14, body_y), label, "faint", FS)
        text(draw, (px + 118, body_y), value, color, FS)
        body_y += 15

    body_y += 4
    draw.rectangle([px + 14, body_y, right - 15, body_y + 1], fill=C["border"])
    body_y += 9
    text(draw, (px + 14, body_y), "WHY THIS FLIP", "gold", FS)
    body_y += 15

    bullets = [
        "Active depth: 4; next-cheapest identical BIN: 21.6M coins",
        "6 exact-variant sold BIN sales in the last 168h",
        "Family active listings: 41",
        "Recency-weighted sold range: 19.4M / 21.4M / 23.2M coins",
        "Resale estimate: 21.4M coins, after a 1% undercut",
        "Fees: 428K listing + 214K collection = 642K",
        "Net profit: 2.40M coins",
        "Risk flags: WEAK_COMPARABLES",
    ]
    for line in bullets:
        draw.rectangle([px + 14, body_y + 3, px + 17, body_y + 6], fill=C["green"])
        text(draw, (px + 23, body_y), line, "muted", FS)
        body_y += 13

    body_y += 4
    draw.rectangle([px + 14, body_y, right - 15, body_y + 1], fill=C["border"])
    body_y += 9
    text(draw, (px + 14, body_y), "PLAN", "gold", FS)
    body_y += 14
    text(draw, (px + 14, body_y), "Buy at 18.9M, relist near 21.4M (13% margin).", "text", FS)
    body_y += 13
    text(draw, (px + 14, body_y), "Expected hold ~36h. You confirm every purchase in game.", "muted", FS)
    body_y += 18
    pill(draw, px + 14, body_y, "THIN_COMPETITORS", "orange", "orange_dark")
    pill(draw, px + 160, body_y, "PRICE_SPIKE", "orange", "orange_dark")

    labels = ["Back", "Watch", "Log buy", "Reload", "Open"]
    styles = [("btn", "text", "faint"), ("btn_gold", "gold", "gold"), ("btn_blue", "blue", "blue"),
              ("btn", "muted", "faint"), ("btn_green", "green", "green")]
    gap = 6
    bw = (pw - 24 - gap * 4) // 5
    for i, (label, (bg, fg, accent)) in enumerate(zip(labels, styles)):
        button(draw, px + 12 + (bw + gap) * i, py + ph - 26, bw, 18, label, bg, fg, accent)
    image.save(OUT / "deal-detail.png")


def settings():
    image, draw = canvas()
    pw = 560
    px = (1280 - pw) // 2
    ph = 320
    py = (720 - ph) // 2
    right = px + pw
    sidebar = 112
    cx = px + sidebar + 14
    cw = pw - sidebar - 28
    column = (cw - 16) // 2
    panel(draw, px, py, pw, ph)
    draw.rectangle([px + 1, py + 1, right - 2, py + 28], fill=C["header"])
    draw.rectangle([px + 1, py + 27, right - 2, py + 28], fill=C["gold"])
    text(draw, (px + 12, py + 7), "SETTINGS", "gold")
    text(draw, (px + 82, py + 8), "apply on save", "faint", FS)

    draw.rectangle([px + 1, py + 28, px + sidebar, py + ph - 2], fill=C["alt"])
    draw.rectangle([px + sidebar - 1, py + 28, px + sidebar, py + ph - 2], fill=C["border"])
    for i, (label, active) in enumerate((("General", True), ("Filters", False),
                                          ("Alerts", False), ("Display", False))):
        button(draw, px + 10, py + 44 + i * 24, sidebar - 20, 20, label,
               "btn_blue" if active else "btn",
               "blue" if active else "muted",
               "blue" if active else "faint", FS)


    def field(col, row, label, value):
        x = cx + col * (column + 16)
        y = py + 64 + row * 38
        text(draw, (x + 2, y - 14), label, "faint", FS)
        draw.rectangle([x, y, x + column, y + 18], fill=C["header"], outline=C["border"])
        text(draw, (x + 5, y + 3), value, "text", FS)

    field(0, 0, "Full scan (seconds)", "60")
    field(1, 0, "Max price", "100000000")
    field(0, 1, "Min profit", "500000")
    field(1, 1, "Purse (0 = no cap)", "0")
    text(draw, (cx, py + ph - 46), "Scans the whole auction house on this interval.", "faint", FS)

    bw = max(64, min(104, (cw - 12) // 3))
    bx = cx + (cw - (bw * 3 + 12)) // 2
    button(draw, bx, py + ph - 26, bw, 18, "Save", "btn_green", "green", "green")
    button(draw, bx + bw + 6, py + ph - 26, bw, 18, "Cancel", "btn", "muted", "faint")
    button(draw, bx + (bw + 6) * 2, py + ph - 26, bw, 18, "Reset", "btn_red", "red", "red")
    image.save(OUT / "settings.png")


def settings_filters():
    image, draw = canvas()
    pw = 560
    px = (1280 - pw) // 2
    ph = 320
    py = (720 - ph) // 2
    right = px + pw
    sidebar = 112
    cx = px + sidebar + 14
    cw = pw - sidebar - 28
    column = (cw - 16) // 2
    panel(draw, px, py, pw, ph)
    draw.rectangle([px + 1, py + 1, right - 2, py + 28], fill=C["header"])
    draw.rectangle([px + 1, py + 27, right - 2, py + 28], fill=C["gold"])
    text(draw, (px + 12, py + 7), "SETTINGS", "gold")
    text(draw, (px + 82, py + 8), "apply on save", "faint", FS)
    draw.rectangle([px + 1, py + 28, px + sidebar, py + ph - 2], fill=C["alt"])
    draw.rectangle([px + sidebar - 1, py + 28, px + sidebar, py + ph - 2], fill=C["border"])
    for i, (label, active) in enumerate((("General", False), ("Filters", True),
                                          ("Alerts", False), ("Display", False))):
        button(draw, px + 10, py + 44 + i * 24, sidebar - 20, 20, label,
               "btn_blue" if active else "btn",
               "blue" if active else "muted",
               "blue" if active else "faint", FS)

    text(draw, (cx + 2, py + 50), "Min confidence", "faint", FS)
    button(draw, cx, py + 64, column, 18, "Confidence: MED", "btn_blue", "blue", "blue", FS)
    text(draw, (cx + column + 18, py + 50), "Min margin (0.10 = 10%)", "faint", FS)
    draw.rectangle([cx + column + 16, py + 64, cx + column * 2 + 16, py + 82],
                   fill=C["header"], outline=C["border"])
    text(draw, (cx + column + 21, py + 67), "0.1", "text", FS)
    text(draw, (cx + 2, py + 88), "Min profit", "faint", FS)
    draw.rectangle([cx, py + 102, cx + column, py + 120], fill=C["header"], outline=C["border"])
    text(draw, (cx + 5, py + 105), "500000", "text", FS)
    text(draw, (cx, py + 136), "CATEGORIES", "faint", FS)
    gap = 6
    w = (cw - gap * 2) // 3
    for i, (label, on) in enumerate((("Pet", True), ("Weapon", True), ("Armor", False))):
        button(draw, cx + (w + gap) * i, py + 152, w, 18, label,
               "btn_green" if on else "btn", "green" if on else "muted",
               "green" if on else "faint", FS)
    text(draw, (cx, py + ph - 46), "Filters hide deals; they never change the valuation.", "faint", FS)
    bw = max(64, min(104, (cw - 12) // 3))
    bx = cx + (cw - (bw * 3 + 12)) // 2
    button(draw, bx, py + ph - 26, bw, 18, "Save", "btn_green", "green", "green")
    button(draw, bx + bw + 6, py + ph - 26, bw, 18, "Cancel", "btn", "muted", "faint")
    button(draw, bx + (bw + 6) * 2, py + ph - 26, bw, 18, "Reset", "btn_red", "red", "red")
    image.save(OUT / "settings-filters.png")


def settings_alerts():
    image, draw = canvas()
    pw = 560
    px = (1280 - pw) // 2
    ph = 320
    py = (720 - ph) // 2
    right = px + pw
    sidebar = 112
    cx = px + sidebar + 14
    cw = pw - sidebar - 28
    column = (cw - 16) // 2
    panel(draw, px, py, pw, ph)
    draw.rectangle([px + 1, py + 1, right - 2, py + 28], fill=C["header"])
    draw.rectangle([px + 1, py + 27, right - 2, py + 28], fill=C["gold"])
    text(draw, (px + 12, py + 7), "SETTINGS", "gold")
    text(draw, (px + 82, py + 8), "apply on save", "faint", FS)
    draw.rectangle([px + 1, py + 28, px + sidebar, py + ph - 2], fill=C["alt"])
    draw.rectangle([px + sidebar - 1, py + 28, px + sidebar, py + ph - 2], fill=C["border"])
    for i, (label, active) in enumerate((("General", False), ("Filters", False),
                                          ("Alerts", True), ("Display", False))):
        button(draw, px + 10, py + 44 + i * 24, sidebar - 20, 20, label,
               "btn_blue" if active else "btn",
               "blue" if active else "muted",
               "blue" if active else "faint", FS)

    text(draw, (cx + 2, py + 50), "Cooldown (seconds)", "faint", FS)
    draw.rectangle([cx, py + 64, cx + column, py + 82], fill=C["header"], outline=C["border"])
    text(draw, (cx + 5, py + 67), "15", "text", FS)
    text(draw, (cx + column + 18, py + 50), "Alerts / minute", "faint", FS)
    draw.rectangle([cx + column + 16, py + 64, cx + column * 2 + 16, py + 82],
                   fill=C["header"], outline=C["border"])
    text(draw, (cx + column + 21, py + 67), "6", "text", FS)

    text(draw, (cx + 2, py + 88), "Chat alert style", "faint", FS)
    button(draw, cx, py + 102, column, 18, "Chat: Normal", "btn_blue", "blue", "blue", FS)

    text(draw, (cx, py + 136), "TOGGLES", "faint", FS)
    gap = 6
    w = (cw - gap * 2) // 3
    for i, (label, on) in enumerate((("Alerts ON", True), ("Sound ON", True), ("DND OFF", False))):
        button(draw, cx + (w + gap) * i, py + 152, w, 18, label,
               "btn_green" if on else "btn", "green" if on else "muted",
               "green" if on else "faint", FS)
    text(draw, (cx, py + ph - 46), "DND silences chat and sound without stopping scans.", "faint", FS)
    bw = max(64, min(104, (cw - 12) // 3))
    bx = cx + (cw - (bw * 3 + 12)) // 2
    button(draw, bx, py + ph - 26, bw, 18, "Save", "btn_green", "green", "green")
    button(draw, bx + bw + 6, py + ph - 26, bw, 18, "Cancel", "btn", "muted", "faint")
    button(draw, bx + (bw + 6) * 2, py + ph - 26, bw, 18, "Reset", "btn_red", "red", "red")
    image.save(OUT / "settings-alerts.png")


def chat():
    image, draw = canvas(1280, 560)
    draw.rectangle([0, 0, 1280, 560], fill="#0B1620")
    draw.rectangle([30, 30, 1250, 530], fill="#0E1A26", outline="#1E3040")
    text(draw, (56, 48), "CHAT ALERT STYLES", "gold")
    text(draw, (56, 66), "switch in Settings > Alerts > Chat alert style", "faint", FS)

    def label(x, y, value):
        text(draw, (x, y), value, "faint", FS)

    y = 104
    label(56, y, "DETAILED")
    text(draw, (56, y + 16), "» FLIP ", "gold")
    text(draw, (122, y + 16), "[Lvl 151] Rose Dragon", "text")
    text(draw, (330, y + 16), "+54.5M", "green")
    text(draw, (402, y + 16), "13%", "green")
    y += 34
    text(draw, (68, y), "buy ", "faint")
    text(draw, (108, y), "402.5M", "muted")
    text(draw, (170, y), " -> ", "gold")
    text(draw, (206, y), "sell ", "faint")
    text(draw, (246, y), "466.0M", "blue")
    y += 18
    text(draw, (68, y), "med", "orange")
    text(draw, (98, y), " · ends ", "muted")
    text(draw, (150, y), "2h 14m", "muted")
    text(draw, (214, y), " · WEAK_COMPARABLES", "orange")
    text(draw, (360, y), "[Open]", "green")
    text(draw, (422, y), "[Why]", "blue")
    text(draw, (478, y), "[Watch]", "gold")

    y += 50
    draw.rectangle([56, y - 8, 1224, y - 7], fill=C["border"])
    label(56, y + 4, "NORMAL")
    text(draw, (56, y + 20), "» FLIP ", "gold")
    text(draw, (122, y + 20), "[Lvl 151] Rose Dragon", "text")
    text(draw, (330, y + 20), "+54.5M", "green")
    text(draw, (402, y + 20), "13%", "green")
    text(draw, (452, y + 20), "[Open]", "green")
    y += 38
    text(draw, (68, y), "buy ", "faint")
    text(draw, (108, y), "402.5M", "muted")
    text(draw, (170, y), " -> ", "gold")
    text(draw, (206, y), "sell ", "faint")
    text(draw, (246, y), "466.0M", "blue")
    text(draw, (316, y), " · ", "faint")
    text(draw, (334, y), "med", "orange")
    text(draw, (364, y), " · ends 2h 14m", "muted")

    y += 50
    draw.rectangle([56, y - 8, 1224, y - 7], fill=C["border"])
    label(56, y + 4, "SIMPLIFIED")
    text(draw, (56, y + 20), "» ", "gold")
    text(draw, (76, y + 20), "[Lvl 151] Rose Dragon", "text")
    text(draw, (284, y + 20), "  +54.5M", "green")
    text(draw, (356, y + 20), "[Open]", "green")

    y += 56
    text(draw, (56, y), "Normal is the default: two lines, profit plus buy/sell.", "faint", FS)
    text(draw, (56, y + 16), "Simplified is one line. Detailed adds confidence, flags and three actions.", "faint", FS)
    image.save(OUT / "chat.png")


if __name__ == "__main__":
    OUT.mkdir(parents=True, exist_ok=True)
    flip_list()
    deal_detail()
    settings()
    settings_filters()
    settings_alerts()
    chat()
    print("wrote", sorted(p.name for p in OUT.glob("*.png")))

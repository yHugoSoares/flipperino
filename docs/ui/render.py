#!/usr/bin/env python3
"""Render Flipperino UI previews from the same palette and layout as the mod.

Run: python3 docs/ui/render.py
"""
from pathlib import Path

from PIL import Image, ImageDraw, ImageFont

OUT = Path(__file__).parent
SANS = "/System/Library/Fonts/Supplemental/Andale Mono.ttf"

C = {
    "bg": "#070A0F", "panel": "#0E131A", "alt": "#151C26", "header": "#0A0F15",
    "rowa": "#111823", "rowb": "#0D141D", "border": "#243040", "border_light": "#3A4C63",
    "text": "#E8EEF6", "muted": "#8A99AD", "faint": "#5A6879",
    "gold": "#FFC857", "green": "#3FD07A", "green_dark": "#14361F",
    "orange": "#FFA23A", "orange_dark": "#3A2410", "red": "#FF5C6C", "red_dark": "#3A151B",
    "blue": "#58A6FF", "blue_dark": "#12263F", "cyan": "#4DD8FF", "cyan_dark": "#0F2E3A",
    "magenta": "#FF6FB5", "magenta_dark": "#3A1526",
    "btn": "#232F3F", "btn_active": "#2A4A6E", "btn_blue": "#1D3B5C", "btn_green": "#1B4A31",
    "btn_red": "#4A1F27", "btn_gold": "#4A3A14",
}
CB = {"high": "cyan", "med": "gold", "low": "magenta"}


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


def button(draw, x, y, w, h, label, bg, fg, accent, f=FS):
    draw.rectangle([x, y, x + w - 1, y + h - 1], fill=C[bg], outline=C["border"])
    draw.rectangle([x + 2, y + 3, x + 4, y + h - 4], fill=C[accent])
    center(draw, x + w // 2, y + (h - 12) // 2, label, fg, f)


def tabs(draw, active):
    names = ["Flips", "Watchlist", "Journal", "Settings", "Status"]
    width = 760
    left = (1280 - width) // 2
    gap = 4
    each = (width - gap * 4) // 5
    for i, name in enumerate(names):
        on = i == active
        x = left + (each + gap) * i
        button(draw, x, 6, each, 20, name,
               "btn_active" if on else "btn", "text" if on else "muted",
               "gold" if on else "faint")
        if on:
            draw.rectangle([x, 24, x + each - 1, 25], fill=C["gold"])


def conf_color(confidence, colorblind):
    return CB[confidence] if colorblind else {
        "high": "green", "med": "orange", "low": "red"}[confidence]


def conf_bg(confidence, colorblind):
    if colorblind:
        return {"high": "cyan_dark", "med": "btn_gold", "low": "magenta_dark"}[confidence]
    return {"high": "green_dark", "med": "orange_dark", "low": "red_dark"}[confidence]


DEALS = [
    ("[Lvl 151] Rose Dragon", "402.5M", "+54.5M", "13%", "med", "2h", True),
    ("Fleet Titanium Drill", "24.0M", "+3.10M", "13%", "med", "3h", False),
    ("Accretion Talisman", "8.20M", "+1.15M", "14%", "high", "41m", False),
    ("Jaded Helmet of Divan", "18.9M", "+2.40M", "13%", "med", "18m", True),
    ("Wolf Talisman", "4.70M", "+480.0K", "10%", "high", "2h", False),
    ("Pickonimbus 2000", "32.0K", "+9.0K", "28%", "high", "5h", False),
    ("Glossy Mineral Boots", "5.10M", "+720.0K", "14%", "med", "27m", False),
    ("Catacombs Expert Ring", "14.2M", "+1.80M", "13%", "med", "1h", False),
    ("Treecapitator Axe", "8.60M", "+1.10M", "13%", "med", "4h", False),
    ("Lucky Rod of the Sea", "12.4M", "+1.60M", "13%", "high", "2h", True),
    ("Mastiff Chestplate", "2.10M", "+310.0K", "15%", "med", "6h", False),
    ("Shadow Fury", "11.2M", "+1.48M", "13%", "med", "1h", False),
    ("Shark Scale Helmet", "3.40M", "+430.0K", "13%", "med", "52m", False),
    ("[Lvl 100] Giraffe", "28.5M", "+4.20M", "14%", "high", "3h", False),
    ("Pitchin' Magma Rod", "6.20M", "+820.0K", "13%", "med", "7h", False),
    ("Mineral Talisman", "1.40M", "+210.0K", "15%", "med", "1h", False),
    ("Gemstone Gauntlet", "21.8M", "+2.60M", "12%", "high", "2h", False),
    ("Speedster Chestplate", "1.20M", "+180.0K", "15%", "med", "4h", False),
]


def main_screen(colorblind=False, filename="flip-list.png"):
    image, draw = canvas()
    tabs(draw, 0)
    px, py, pw, ph = 12, 36, 1256, 676
    right = px + pw
    panel(draw, px, py, pw, ph)
    draw.rectangle([px + 1, py + 1, right - 2, py + 34], fill=C["header"])
    draw.rectangle([px + 1, py + 33, right - 2, py + 34], fill=C["gold"])
    text(draw, (px + 10, py + 7), "FLIPS", "gold")
    text(draw, (px + 10, py + 19), f"{len(DEALS)} shown · 26 total · 4 watched", "faint", FS)
    pill(draw, right - 104, py + 7, "connected · 12s", "green", "green_dark")

    list_w = int(pw * 0.56)
    list_right = px + list_w
    filter_y = py + ph - 26
    rows_top = py + 34 + 13

    open_x = list_right - 46
    age_x = open_x - 46
    conf_x = age_x - 44
    margin_x = conf_x - 56
    profit_x = margin_x - 72
    price_x = profit_x - 64
    name_x = px + 8
    name_w = price_x - name_x - 8

    draw.rectangle([px + 1, py + 34, list_right - 1, py + 46], fill="#141C26")
    for x, label in ((name_x, "ITEM"), (price_x, "PRICE"), (profit_x, "PROFIT"),
                     (margin_x, "MARGIN"), (conf_x, "CONF"), (age_x, "AGE")):
        text(draw, (x, py + 36), label, "gold" if label == "PROFIT" else "faint", FS)
    draw.rectangle([profit_x, py + 46, profit_x + 40, py + 47], fill=C["gold"])

    for i, (item, price, profit, margin, conf, age, watched) in enumerate(DEALS):
        y = rows_top + i * 20
        if y + 20 > filter_y:
            break
        base = "btn_blue" if i == 3 else ("rowa" if i % 2 == 0 else "rowb")
        draw.rectangle([px + 1, y, list_right - 1, y + 18], fill=C[base])
        draw.rectangle([px + 1, y, px + 4, y + 18], fill=C[conf_color(conf, colorblind)])
        text(draw, (name_x, y + 4), item, "text", FS)
        text(draw, (price_x, y + 4), price, "muted", FS)
        text(draw, (profit_x, y + 4), profit, "green", FS)
        text(draw, (margin_x, y + 4), margin, "orange", FS)
        cc = conf_color(conf, colorblind)
        cwid = draw.textbbox((0, 0), conf, font=FS)[2] + 10
        draw.rectangle([conf_x - 3, y + 3, conf_x - 3 + cwid, y + 16],
                       fill=C[conf_bg(conf, colorblind)], outline=C[cc])
        text(draw, (conf_x + 2, y + 5), conf, cc, FS)
        text(draw, (age_x, y + 4), age, "faint", FS)
        draw.rectangle([open_x, y + 2, open_x + 40, y + 16], fill=C["btn_green"],
                       outline=C["green"])
        center(draw, open_x + 20, y + 5, "OPEN", "green", FS)

    draw.rectangle([list_right, py + 34, list_right + 1, filter_y - 2], fill=C["border"])

    # detail panel
    dx = list_right + 1
    dw = right - dx
    left = dx + 10
    dright = dx + dw - 10
    line = py + 40
    text(draw, (left, line), "Jaded Helmet of Divan", "gold")
    line += 12
    text(draw, (left, line), "DIVAN_HELMET · LEGENDARY · MINING_ARMOR", "faint", FS)
    line += 16
    text(draw, (left, line), "+2.40M", "green")
    text(draw, (left + 78, line), "Margin 13%", "muted", FS)
    pill(draw, dright - 44, line - 1, "MED", conf_color("med", colorblind),
         conf_bg("med", colorblind))
    line += 16

    def drow(label, value, color):
        nonlocal line
        text(draw, (left, line), label, "faint", FS)
        text(draw, (left + 74, line), value, color, FS)
        line += 12

    drow("Buy", "18,900,000", "text")
    drow("Resale", "19.4M / 21.4M / 23.2M", "blue")
    drow("Net range", "-73.9M to +28.3M", "green")
    drow("Fees", "642K", "orange")
    drow("Data", "12s ago · 2h 14m", "muted")

    line += 4
    draw.rectangle([left, line, dright, line + 1], fill=C["border"])
    line += 8
    text(draw, (left, line), "Comparables", "faint", FS)
    line += 11
    text(draw, (left, line), "6 in 168h", "text", FS)
    line += 18
    text(draw, (left, line), "Risk flags", "faint", FS)
    line += 13
    x = left
    for flag in ("THIN_COMPETITORS", "WEAK_COMPARABLES"):
        x += pill(draw, x, line, flag, "orange", "orange_dark") + 4

    action_gap = 4
    action_w = (dw - 20 - action_gap * 3) // 4
    for i, (label, bg, fg, accent) in enumerate((
            ("View", "btn_green", "green", "green"),
            ("Watch", "btn_gold", "gold", "gold"),
            ("Log buy", "btn_blue", "blue", "blue"),
            ("Full", "btn", "text", "faint"))):
        button(draw, dx + 10 + (action_w + action_gap) * i, filter_y, action_w, 18,
               label, bg, fg, accent)

    gap = 4
    bw = (pw - 24 - gap * 3) // 4
    for i, (label, value) in enumerate((("Min profit", "500.0K"), ("Confidence", "MED"),
                                         ("Cap", "none"), ("Category", "All"))):
        button(draw, px + 12 + (bw + gap) * i, filter_y, bw, 18,
               f"{label}: {value}", "btn", "muted", "faint")

    image.save(OUT / filename)


def settings_general():
    image, draw = canvas()
    tabs(draw, 3)
    pw, ph = 620, 430
    px = (1280 - pw) // 2
    py = 36
    right = px + pw
    sidebar = 110
    cx = px + sidebar + 14
    cw = pw - sidebar - 28
    col = (cw - 16) // 2
    panel(draw, px, py, pw, ph)
    draw.rectangle([px + 1, py + 1, right - 2, py + 26], fill=C["header"])
    draw.rectangle([px + 1, py + 25, right - 2, py + 26], fill=C["gold"])
    text(draw, (px + 10, py + 7), "SETTINGS", "gold")
    text(draw, (px + 82, py + 8), "apply on save", "faint", FS)
    draw.rectangle([px + 1, py + 26, px + sidebar, py + ph - 2], fill=C["alt"])
    draw.rectangle([px + sidebar - 1, py + 26, px + sidebar, py + ph - 2], fill=C["border"])
    for i, (name, on) in enumerate((("General", True), ("Filters", False),
                                     ("Alerts", False), ("Display", False))):
        button(draw, px + 8, py + 34 + i * 22, sidebar - 16, 18, name,
               "btn_active" if on else "btn", "text" if on else "muted",
               "gold" if on else "faint")
        if on:
            draw.rectangle([px + 8, py + 34 + i * 22 + 18, px + sidebar - 9,
                            py + 34 + i * 22 + 19], fill=C["gold"])

    def field(x, y, label, value, w=col):
        text(draw, (x + 2, y - 14), label, "faint", FS)
        draw.rectangle([x, y, x + w, y + 18], fill=C["header"], outline=C["border"])
        text(draw, (x + 5, y + 3), value, "text", FS)

    field(cx, py + 42, "Full scan (seconds)", "60")
    field(cx + col + 16, py + 42, "Max price", "100000000")
    field(cx, py + 80, "Min profit", "500000")
    field(cx + col + 16, py + 80, "Purse (0 = no cap)", "0")
    field(cx, py + 118, "Backend URL", "ws://127.0.0.1:8000/ws/opportunities", cw)
    text(draw, (cx + 2, py + 142), "Auto journal", "faint", FS)
    button(draw, cx, py + 156, col, 18, "Auto journal ON", "btn_green", "green", "green")

    bw = 104
    bx = cx + (cw - (bw * 3 + 12)) // 2
    for i, (name, bg, fg, accent) in enumerate((("Save", "btn_green", "green", "green"),
                                                 ("Cancel", "btn", "muted", "faint"),
                                                 ("Reset", "btn_red", "red", "red"))):
        button(draw, bx + (bw + 6) * i, py + ph - 26, bw, 18, name, bg, fg, accent)
    image.save(OUT / "settings-general.png")


def settings_alerts():
    image, draw = canvas()
    tabs(draw, 3)
    pw, ph = 620, 430
    px = (1280 - pw) // 2
    py = 36
    right = px + pw
    sidebar = 110
    cx = px + sidebar + 14
    cw = pw - sidebar - 28
    col = (cw - 16) // 2
    panel(draw, px, py, pw, ph)
    draw.rectangle([px + 1, py + 1, right - 2, py + 26], fill=C["header"])
    draw.rectangle([px + 1, py + 25, right - 2, py + 26], fill=C["gold"])
    text(draw, (px + 10, py + 7), "SETTINGS", "gold")
    text(draw, (px + 82, py + 8), "apply on save", "faint", FS)
    draw.rectangle([px + 1, py + 26, px + sidebar, py + ph - 2], fill=C["alt"])
    draw.rectangle([px + sidebar - 1, py + 26, px + sidebar, py + ph - 2], fill=C["border"])
    for i, (name, on) in enumerate((("General", False), ("Filters", False),
                                     ("Alerts", True), ("Display", False))):
        button(draw, px + 8, py + 34 + i * 22, sidebar - 16, 18, name,
               "btn_blue" if on else "btn", "blue" if on else "muted",
               "blue" if on else "faint")

    def field(x, y, label, value, w=col):
        text(draw, (x + 2, y - 14), label, "faint", FS)
        draw.rectangle([x, y, x + w, y + 18], fill=C["header"], outline=C["border"])
        text(draw, (x + 5, y + 3), value, "text", FS)

    field(cx, py + 42, "Cooldown (seconds)", "15")
    field(cx + col + 16, py + 42, "Alerts / minute", "6")
    field(cx, py + 80, "Toast seconds", "12")
    text(draw, (cx + col + 16, py + 66), "Chat style", "faint", FS)
    button(draw, cx + col + 16, py + 80, col, 18, "Chat: Normal", "btn_blue", "blue", "blue")
    text(draw, (cx, py + 104), "CHANNELS", "faint", FS)
    gap = 6
    w = (cw - gap * 3) // 4
    for i, (name, on) in enumerate((("Toast ON", True), ("Chat ON", True),
                                     ("Sound ON", True), ("DND OFF", False))):
        button(draw, cx + (w + gap) * i, py + 118, w, 18, name,
               "btn_green" if on else "btn", "green" if on else "muted",
               "green" if on else "faint")
    button(draw, cx, py + 142, w, 18, "Alerts ON", "btn_green", "green", "green")

    bw = 104
    bx = cx + (cw - (bw * 3 + 12)) // 2
    for i, (name, bg, fg, accent) in enumerate((("Save", "btn_green", "green", "green"),
                                                 ("Cancel", "btn", "muted", "faint"),
                                                 ("Reset", "btn_red", "red", "red"))):
        button(draw, bx + (bw + 6) * i, py + ph - 26, bw, 18, name, bg, fg, accent)
    image.save(OUT / "settings-alerts.png")


def settings_display():
    image, draw = canvas()
    tabs(draw, 3)
    pw, ph = 620, 430
    px = (1280 - pw) // 2
    py = 36
    right = px + pw
    sidebar = 110
    cx = px + sidebar + 14
    cw = pw - sidebar - 28
    col = (cw - 16) // 2
    panel(draw, px, py, pw, ph)
    draw.rectangle([px + 1, py + 1, right - 2, py + 26], fill=C["header"])
    draw.rectangle([px + 1, py + 25, right - 2, py + 26], fill=C["gold"])
    text(draw, (px + 10, py + 7), "SETTINGS", "gold")
    text(draw, (px + 82, py + 8), "apply on save", "faint", FS)
    draw.rectangle([px + 1, py + 26, px + sidebar, py + ph - 2], fill=C["alt"])
    draw.rectangle([px + sidebar - 1, py + 26, px + sidebar, py + ph - 2], fill=C["border"])
    for i, (name, on) in enumerate((("General", False), ("Filters", False),
                                     ("Alerts", False), ("Display", True))):
        button(draw, px + 8, py + 34 + i * 22, sidebar - 16, 18, name,
               "btn_blue" if on else "btn", "blue" if on else "muted",
               "blue" if on else "faint")

    button(draw, cx, py + 42, col, 18, "HUD ON", "btn_green", "green", "green")
    button(draw, cx + col + 16, py + 42, col, 18, "Colorblind ON", "btn_green",
           "green", "green")
    button(draw, cx, py + 80, col, 18, "HUD scale: 100%", "btn_blue", "blue", "blue")

    preview_x, preview_y, preview_w = cx, py + 124, cw
    draw.rectangle([preview_x, preview_y, preview_x + preview_w, preview_y + 40],
                   fill=C["header"], outline=C["border"])
    box_x = preview_x + preview_w - 4 - 8 - 70
    draw.rectangle([box_x, preview_y + 8, box_x + 70, preview_y + 22],
                   fill=C["btn_gold"], outline=C["gold"])
    center(draw, box_x + 35, preview_y + 11, "HUD", "gold", FS)
    text(draw, (cx, preview_y + 46), "Drag the sample box to move the HUD.", "faint", FS)

    bw = 104
    bx = cx + (cw - (bw * 3 + 12)) // 2
    for i, (name, bg, fg, accent) in enumerate((("Save", "btn_green", "green", "green"),
                                                 ("Cancel", "btn", "muted", "faint"),
                                                 ("Reset", "btn_red", "red", "red"))):
        button(draw, bx + (bw + 6) * i, py + ph - 26, bw, 18, name, bg, fg, accent)
    image.save(OUT / "settings-display.png")


def journal():
    image, draw = canvas()
    tabs(draw, 2)
    px, py, pw, ph = 12, 36, 1256, 676
    right = px + pw
    panel(draw, px, py, pw, ph)
    draw.rectangle([px + 1, py + 1, right - 2, py + 26], fill=C["header"])
    draw.rectangle([px + 1, py + 25, right - 2, py + 26], fill=C["gold"])
    text(draw, (px + 10, py + 7), "JOURNAL", "gold")
    pill(draw, right - 70, py + 7, "AUTO ON", "green", "green_dark")
    text(draw, (px + 10, py + 32), "Open 3 · invested 21.0M · estimated +4.90M", "muted", FS)
    text(draw, (px + 10, py + 44),
         "Sold 12 · realized +18.6M · ROI 22% · win 75% · hold 31.2h · MAE 480.0K",
         "muted", FS)
    x = px + 10
    for name, value in (("ACCESSORY +7.10M", "green"), ("MINING_ARMOR +4.80M", "green"),
                        ("PET +3.20M", "green"), ("DRILL +2.10M", "green")):
        x += pill(draw, x, py + 58, name, value, "alt") + 4

    top = py + 96
    hold_x = right - 54
    error_x = hold_x - 76
    realized_x = error_x - 84
    sold_x = realized_x - 80
    est_x = sold_x - 80
    buy_x = est_x - 76
    status_x = buy_x - 58
    name_x = px + 10
    for x, label in ((name_x, "ITEM"), (status_x, "STATE"), (buy_x, "BUY"), (est_x, "EST"),
                     (sold_x, "SOLD"), (realized_x, "REALIZED"), (error_x, "ERROR"),
                     (hold_x, "HOLD")):
        text(draw, (x, top - 12), label, "faint", FS)

    rows = [
        ("Jaded Helmet of Divan", "SOLD", "18.9M", "+2.40M", "21.4M", "+1.86M", "+540K", "30.0h"),
        ("[Lvl 151] Rose Dragon", "OPEN", "402.5M", "+54.5M", "-", "-", "-", "-"),
        ("Accretion Talisman", "SOLD", "8.20M", "+1.15M", "9.60M", "+1.02M", "+130K", "12.4h"),
        ("Wolf Talisman", "SOLD", "4.70M", "+480.0K", "5.30M", "+402.0K", "+78.0K", "8.1h"),
        ("Fleet Titanium Drill", "OPEN", "24.0M", "+3.10M", "-", "-", "-", "-"),
        ("Treecapitator Axe", "SOLD", "8.60M", "+1.10M", "9.90M", "+1.04M", "+60.0K", "22.0h"),
        ("Pickonimbus 2000", "SOLD", "32.0K", "+9.0K", "42.0K", "+8.4K", "-600", "2.0h"),
    ]
    for i, row in enumerate(rows):
        y = top + i * 20
        draw.rectangle([px + 1, y, right - 2, y + 18], fill=C["rowa" if i % 2 == 0 else "rowb"])
        text(draw, (name_x, y + 4), row[0], "text", FS)
        text(draw, (status_x, y + 4), row[1], "green" if row[1] == "SOLD" else "orange", FS)
        for x, value, color in ((buy_x, row[2], "muted"), (est_x, row[3], "muted"),
                                 (sold_x, row[4], "muted"), (realized_x, row[5], "green"),
                                 (error_x, row[6], "green" if not row[6].startswith("-") else "red"),
                                 (hold_x, row[7], "muted")):
            text(draw, (x, y + 4), value, color, FS)

    button(draw, px + 10, py + ph - 26, 96, 18, "Filter: All", "btn_blue", "blue", "blue")
    button(draw, px + 112, py + ph - 26, 110, 18, "Export CSV", "btn_green", "green", "green")
    image.save(OUT / "journal.png")


def status():
    image, draw = canvas()
    tabs(draw, 4)
    pw, ph = 680, 400
    px = (1280 - pw) // 2
    py = 36
    right = px + pw
    panel(draw, px, py, pw, ph)
    draw.rectangle([px + 1, py + 1, right - 2, py + 28], fill=C["header"])
    draw.rectangle([px + 1, py + 27, right - 2, py + 28], fill=C["gold"])
    text(draw, (px + 10, py + 8), "STATUS", "gold")
    pill(draw, px + 14, py + 38, "connected", "green", "green_dark")
    text(draw, (px + 92, py + 41), "Last update 12s ago", "muted", FS)

    rows = [
        ("Active BINs", "7,023", "text"),
        ("Local sales", "218", "text"),
        ("Opportunities", "23", "text"),
        ("Watchlist", "4", "gold"),
        ("Journal entries", "12", "text"),
        ("Scan cadence", "60s / 5s", "muted"),
        ("Backend URL", "ws://127.0.0.1:8000/ws/opportunities", "faint"),
        ("HUD frame cost", "0.21 ms avg / 0.34 ms p99 (600)", "green"),
    ]
    y = py + 60
    for label, value, color in rows:
        text(draw, (px + 14, y), label, "faint", FS)
        text(draw, (px + 170, y), value, color, FS)
        y += 15

    button(draw, px + 14, py + ph - 26, 110, 18, "Rescan", "btn_green", "green", "green")
    button(draw, px + 130, py + ph - 26, 110, 18, "Settings", "btn_blue", "blue", "blue")
    button(draw, px + 246, py + ph - 26, 110, 18, "Help", "btn", "muted", "faint")
    image.save(OUT / "status.png")


def hud():
    image, draw = canvas(1280, 460)
    draw.rectangle([0, 0, 1280, 460], fill="#0B1620")
    draw.rectangle([30, 30, 900, 430], fill="#0E1A26", outline="#1E3040")
    text(draw, (56, 48), "HUD TOASTS", "gold")
    text(draw, (56, 66), "top-right · max 3 · click a toast to dismiss", "faint", FS)

    right = 1210
    text(draw, (right - 92, 44), "connected · 12s", "green", FS)
    draw.rectangle([right - 100, 47, right - 96, 51], fill=C["green"])

    toasts = [
        ("[Lvl 151] Rose Dragon", "402.5M", "466.0M", "+54.5M 13%", "MED", "med", "12s ago"),
        ("Accretion Talisman", "8.20M", "9.60M", "+1.15M 14%", "HIGH", "high", "2m ago"),
        ("Pickonimbus 2000", "32.0K", "42.0K", "+9.0K 28%", "HIGH", "high", "4m ago"),
    ]
    y = 66
    for name, buy, sell, profit, conf, level, age in toasts:
        x = right - 250
        draw.rectangle([x, y, right, y + 46], fill=C["panel"], outline=C["border_light"])
        draw.rectangle([x, y, x + 3, y + 46], fill=C[conf_color(level, False)])
        text(draw, (x + 8, y + 5), name, "text", FS)
        text(draw, (right - 8 - draw.textbbox((0, 0), conf, font=FS)[2], y + 5),
             conf, conf_color(level, False), FS)
        text(draw, (x + 8, y + 17), f"buy {buy}", "muted", FS)
        text(draw, (x + 92, y + 17), f"→ {sell}", "blue", FS)
        text(draw, (x + 8, y + 29), profit, "green", FS)
        text(draw, (right - 8 - draw.textbbox((0, 0), age, font=FS)[2], y + 29),
             age, "faint", FS)
        y += 50

    text(draw, (56, 120), "1. Status pill: connected · 12s.", "muted", FS)
    text(draw, (56, 138), "2. Toast shows item, price, resale, net profit, confidence.", "muted", FS)
    text(draw, (56, 156), "3. Click any toast to dismiss it; it also expires on its timer.", "muted", FS)
    text(draw, (56, 174), "4. The stack is capped at three and newest is on top.", "muted", FS)
    text(draw, (56, 192), "5. Scale and colorblind palette follow Settings → Display.", "muted", FS)
    image.save(OUT / "hud.png")


def empty_state():
    image, draw = canvas(1280, 420)
    tabs(draw, 0)
    px, py, pw, ph = 12, 36, 1256, 376
    panel(draw, px, py, pw, ph)
    draw.rectangle([px + 1, py + 1, px + pw - 2, py + 26], fill=C["header"])
    draw.rectangle([px + 1, py + 25, px + pw - 2, py + 26], fill=C["gold"])
    text(draw, (px + 10, py + 7), "FLIPS", "gold")
    center(draw, 1280 // 2, py + 140, "NO FLIPS YET", "gold")
    center(draw, 1280 // 2, py + 160, "Adjust the filters or rescan from Status.", "muted", FS)
    center(draw, 1280 // 2, py + 178, "Alerts are paused while the data is stale.", "faint", FS)
    image.save(OUT / "empty.png")


def chat():
    image, draw = canvas(1280, 560)
    draw.rectangle([0, 0, 1280, 560], fill="#0B1620")
    draw.rectangle([30, 30, 1250, 530], fill="#0E1A26", outline="#1E3040")
    text(draw, (56, 48), "CHAT ALERT STYLES", "gold")
    text(draw, (56, 66), "Settings → Alerts → Chat style", "faint", FS)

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
    text(draw, (170, y), " → ", "gold")
    text(draw, (206, y), "sell ", "faint")
    text(draw, (246, y), "466.0M", "blue")
    y += 18
    text(draw, (68, y), "MED", "orange")
    text(draw, (104, y), " · ends ", "muted")
    text(draw, (156, y), "2h 14m", "muted")
    text(draw, (224, y), " · Few recent sales", "orange")
    text(draw, (378, y), "[View]", "green")
    text(draw, (438, y), "[Why]", "blue")
    text(draw, (494, y), "[Watch]", "gold")

    y += 50
    draw.rectangle([56, y - 8, 1224, y - 7], fill=C["border"])
    label(56, y + 4, "NORMAL")
    text(draw, (56, y + 20), "» FLIP ", "gold")
    text(draw, (122, y + 20), "[Lvl 151] Rose Dragon", "text")
    text(draw, (330, y + 20), "+54.5M", "green")
    text(draw, (402, y + 20), "13%", "green")
    text(draw, (452, y + 20), "[View]", "green")
    y += 38
    text(draw, (68, y), "buy ", "faint")
    text(draw, (108, y), "402.5M", "muted")
    text(draw, (170, y), " → ", "gold")
    text(draw, (206, y), "sell ", "faint")
    text(draw, (246, y), "466.0M", "blue")
    text(draw, (316, y), " · MED · ends 2h 14m", "muted")

    y += 50
    draw.rectangle([56, y - 8, 1224, y - 7], fill=C["border"])
    label(56, y + 4, "SIMPLIFIED")
    text(draw, (56, y + 20), "» ", "gold")
    text(draw, (76, y + 20), "[Lvl 151] Rose Dragon", "text")
    text(draw, (284, y + 20), "  +54.5M", "green")
    text(draw, (356, y + 20), "[View]", "green")

    y += 56
    text(draw, (56, y), "Hover any line for the full breakdown. [View] runs /flipperino open <id>.", "faint", FS)
    image.save(OUT / "chat.png")


if __name__ == "__main__":
    OUT.mkdir(parents=True, exist_ok=True)
    main_screen(False, "flip-list.png")
    main_screen(True, "flip-list-colorblind.png")
    settings_general()
    settings_alerts()
    settings_display()
    journal()
    status()
    hud()
    empty_state()
    chat()
    print("wrote", sorted(p.name for p in OUT.glob("*.png")))

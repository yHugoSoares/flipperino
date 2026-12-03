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
    names = ["Journal", "Settings", "Status"]
    width = 760
    left = (1280 - width) // 2
    gap = 4
    each = (width - gap * (len(names) - 1)) // len(names)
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


def settings_general():
    image, draw = canvas()
    tabs(draw, 1)
    pw, ph = 620, 620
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

    text(draw, (cx, py + 198), "SCANNER NOTES", "gold", FS)
    notes = (
        "Full scan refreshes every page; fast poll only page 0.",
        "The public API is cached; scanning faster cannot beat it.",
        "Purse and max price both cap the buy price; the lower wins.",
        "Auto journal only reads chat. It never buys or sells.",
    )
    ny = py + 218
    for note in notes:
        text(draw, (cx, ny), "• " + note, "muted", FS)
        ny += 18

    ny += 10
    draw.rectangle([cx, ny, cx + cw, ny + 96], fill=C["alt"], outline=C["border"])
    text(draw, (cx + 12, ny + 10), "CURRENT BASELINE", "gold", FS)
    for i, (label, value) in enumerate((("Local sales recorded", "218"),
                                         ("Active BINs", "7,023"),
                                         ("Opportunities", "23"))):
        text(draw, (cx + 12, ny + 32 + i * 18), label, "faint", FS)
        text(draw, (cx + 210, ny + 32 + i * 18), value, "text", FS)

    ny2 = ny + 122
    text(draw, (cx, ny2), "DATA & PRIVACY", "gold", FS)
    text(draw, (cx, ny2 + 20), "• All state lives under config/.", "faint", FS)
    text(draw, (cx, ny2 + 36), "• Delete flipperino-sales.json to reset the baseline.", "faint", FS)
    text(draw, (cx, ny2 + 52), "• No account, no telemetry, no API key.", "faint", FS)

    bw = 104
    bx = cx + (cw - (bw * 3 + 12)) // 2
    for i, (name, bg, fg, accent) in enumerate((("Save", "btn_green", "green", "green"),
                                                 ("Cancel", "btn", "muted", "faint"),
                                                 ("Reset", "btn_red", "red", "red"))):
        button(draw, bx + (bw + 6) * i, py + ph - 26, bw, 18, name, bg, fg, accent)
    image.save(OUT / "settings-general.png")


def settings_alerts():
    image, draw = canvas()
    tabs(draw, 1)
    pw, ph = 620, 620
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

    text(draw, (cx, py + 186), "ALERT PREVIEW", "gold", FS)
    draw.rectangle([cx, py + 204, cx + cw, py + 306], fill=C["alt"], outline=C["border"])
    text(draw, (cx + 12, py + 216), "» FLIP ", "gold")
    text(draw, (cx + 76, py + 216), "[Lvl 151] Rose Dragon", "text")
    text(draw, (cx + 262, py + 216), "+54.5M", "green")
    text(draw, (cx + 330, py + 216), "13%", "green")
    text(draw, (cx + 12, py + 238), "buy 402.5M  →  sell 466.0M", "muted")
    text(draw, (cx + 12, py + 256), "MED · ends 2h 14m · Few recent sales", "orange")
    text(draw, (cx + 12, py + 276), "[View]   [Why]   [Watch]", "green")
    text(draw, (cx, py + 326), "Deduped for 30 minutes · cooldown applies between alerts.", "faint", FS)
    text(draw, (cx, py + 342), "DND drops alerts instead of queueing them.", "faint", FS)

    text(draw, (cx, py + 386), "CHAT STYLES", "gold", FS)
    for i, (name, desc) in enumerate((("Detailed", "3 lines · warnings · [View] [Why] [Watch]"),
                                       ("Normal", "2 lines · [View]"),
                                       ("Simplified", "1 line · [View]"))):
        yy = py + 408 + i * 20
        text(draw, (cx, yy), name, "text", FS)
        text(draw, (cx + 110, yy), desc, "faint", FS)

    text(draw, (cx, py + 480), "RATE LIMITS", "gold", FS)
    text(draw, (cx, py + 500), "15s cooldown · 6 alerts/minute · 30m dedupe window", "faint", FS)

    bw = 104
    bx = cx + (cw - (bw * 3 + 12)) // 2
    for i, (name, bg, fg, accent) in enumerate((("Save", "btn_green", "green", "green"),
                                                 ("Cancel", "btn", "muted", "faint"),
                                                 ("Reset", "btn_red", "red", "red"))):
        button(draw, bx + (bw + 6) * i, py + ph - 26, bw, 18, name, bg, fg, accent)
    image.save(OUT / "settings-alerts.png")


def settings_display():
    image, draw = canvas()
    tabs(draw, 1)
    pw, ph = 620, 620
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

    text(draw, (cx, py + 214), "HUD PREVIEW", "gold", FS)
    draw.rectangle([cx, py + 232, cx + cw, py + 390], fill="#101B27", outline=C["border"])
    draw.rectangle([cx + cw - 132, py + 242, cx + cw - 12, py + 258],
                   fill=C["green_dark"], outline=C["green"])
    text(draw, (cx + cw - 124, py + 245), "connected · 12s", "green", FS)
    for i, (name, profit, level) in enumerate((("Rose Dragon", "+54.5M", "high"),
                                                ("Talisman", "+1.15M", "med"))):
        ty = py + 266 + i * 36
        draw.rectangle([cx + cw - 232, ty, cx + cw - 12, ty + 32],
                       fill=C["panel"], outline=C["border_light"])
        draw.rectangle([cx + cw - 232, ty, cx + cw - 229, ty + 32],
                       fill=C[conf_color(level, False)])
        text(draw, (cx + cw - 226, ty + 5), name, "text", FS)
        text(draw, (cx + cw - 120, ty + 5), profit, "green", FS)
        text(draw, (cx + cw - 226, ty + 18), "click to dismiss", "faint", FS)
    text(draw, (cx + 12, py + 360), "Top-right · newest first · max 3", "faint", FS)
    text(draw, (cx, py + 410), "Scale stays between 75% and 150%.", "faint", FS)
    text(draw, (cx, py + 426), "Colorblind changes colors, not confidence labels.", "faint", FS)

    bw = 104
    bx = cx + (cw - (bw * 3 + 12)) // 2
    for i, (name, bg, fg, accent) in enumerate((("Save", "btn_green", "green", "green"),
                                                 ("Cancel", "btn", "muted", "faint"),
                                                 ("Reset", "btn_red", "red", "red"))):
        button(draw, bx + (bw + 6) * i, py + ph - 26, bw, 18, name, bg, fg, accent)
    image.save(OUT / "settings-display.png")


def journal():
    image, draw = canvas()
    tabs(draw, 0)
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
        ("Shadow Fury", "SOLD", "11.2M", "+1.48M", "12.9M", "+1.30M", "+180K", "18.0h"),
        ("Mineral Talisman", "SOLD", "1.40M", "+210.0K", "1.65M", "+186.0K", "+24.0K", "6.4h"),
        ("Gemstone Gauntlet", "SOLD", "21.8M", "+2.60M", "24.7M", "+2.31M", "+290K", "20.2h"),
        ("Speedster Chestplate", "SOLD", "1.20M", "+180.0K", "1.42M", "+158.0K", "+22.0K", "9.0h"),
        ("Lucky Rod of the Sea", "OPEN", "12.4M", "+1.60M", "-", "-", "-", "-"),
        ("Mastiff Chestplate", "SOLD", "2.10M", "+310.0K", "2.48M", "+276.0K", "+34.0K", "11.0h"),
        ("Shark Scale Helmet", "SOLD", "3.40M", "+430.0K", "3.95M", "+384.0K", "+46.0K", "7.2h"),
        ("[Lvl 100] Giraffe", "SOLD", "28.5M", "+4.20M", "33.2M", "+3.72M", "+480K", "26.0h"),
        ("Pitchin' Magma Rod", "SOLD", "6.20M", "+820.0K", "7.18M", "+728.0K", "+92.0K", "14.0h"),
        ("Glossy Mineral Boots", "SOLD", "5.10M", "+720.0K", "5.92M", "+642.0K", "+78.0K", "13.0h"),
        ("Catacombs Expert Ring", "SOLD", "14.2M", "+1.80M", "16.3M", "+1.62M", "+180K", "17.0h"),
        ("Terminator", "SOLD", "310.0M", "+42.0M", "358.0M", "+37.8M", "+4.20M", "39.0h"),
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

    text(draw, (px + 10, py + ph - 48),
         "Auto journal mirrors purchases and sales from chat only. Every action stays manual.",
         "faint", FS)
    button(draw, px + 10, py + ph - 26, 96, 18, "Filter: All", "btn_blue", "blue", "blue")
    button(draw, px + 112, py + ph - 26, 110, 18, "Export CSV", "btn_green", "green", "green")
    image.save(OUT / "journal.png")


def status():
    image, draw = canvas()
    tabs(draw, 2)
    pw, ph = 680, 600
    px = (1280 - pw) // 2
    py = 36
    right = px + pw
    panel(draw, px, py, pw, ph)
    draw.rectangle([px + 1, py + 1, right - 2, py + 28], fill=C["header"])
    draw.rectangle([px + 1, py + 27, right - 2, py + 28], fill=C["gold"])
    text(draw, (px + 10, py + 8), "STATUS", "gold")
    pill(draw, px + 14, py + 38, "connected", "green", "green_dark")
    text(draw, (px + 92, py + 41), "Last update 12s ago", "muted", FS)

    y = py + 66

    def section(title):
        nonlocal y
        text(draw, (px + 14, y), title, "gold", FS)
        draw.rectangle([px + 14, y + 11, px + 70, y + 12], fill=C["border_light"])
        y += 20

    def row(label, value, color):
        nonlocal y
        text(draw, (px + 22, y), label, "faint", FS)
        text(draw, (px + 200, y), value, color, FS)
        y += 15

    section("FEED")
    row("Active BINs", "7,023", "text")
    row("Local sales", "218", "text")
    row("Opportunities", "23", "text")
    row("Watchlist", "4", "gold")
    row("Journal entries", "12", "text")

    y += 8
    section("SCANNER")
    row("Scan cadence", "60s full / 5s fast", "muted")
    row("Last scan", "12s ago", "green")
    row("Last error", "none", "muted")
    row("Baseline", "config/flipperino-sales.json", "faint")

    y += 8
    section("RUNTIME")
    row("HUD frame cost", "0.21 ms avg / 0.34 ms p99", "green")
    row("Version", "1.2.0", "text")
    row("Minecraft", "26.2", "text")
    row("Fabric API", "0.161.0+26.2", "text")

    y += 8
    section("NOTES")
    text(draw, (px + 22, y), "• One client worker; the HUD is local.", "faint", FS)
    text(draw, (px + 22, y + 16), "• No backend or API key required.", "faint", FS)
    text(draw, (px + 22, y + 32), "• Every purchase and sale is manual.", "faint", FS)

    y += 56
    section("RECENT SCANS")
    for x, label in ((px + 22, "TIME"), (px + 120, "PAGES"),
                      (px + 200, "NEW"), (px + 270, "SOLD"), (px + 340, "STATUS")):
        text(draw, (x, y), label, "faint", FS)
    y += 16
    for time, pages, new, sold in (("12s ago", "41", "12", "3"),
                                   ("72s ago", "41", "8", "1"),
                                   ("132s ago", "41", "15", "4"),
                                   ("192s ago", "41", "7", "2")):
        text(draw, (px + 22, y), time, "muted", FS)
        text(draw, (px + 120, y), pages, "muted", FS)
        text(draw, (px + 200, y), "+" + new, "green", FS)
        text(draw, (px + 270, y), sold, "text", FS)
        text(draw, (px + 340, y), "ok", "green", FS)
        y += 15

    button(draw, px + 14, py + ph - 26, 110, 18, "Rescan", "btn_green", "green", "green")
    button(draw, px + 130, py + ph - 26, 110, 18, "Settings", "btn_blue", "blue", "blue")
    button(draw, px + 246, py + ph - 26, 110, 18, "Help", "btn", "muted", "faint")
    image.save(OUT / "status.png")


def hud():
    image, draw = canvas(1280, 720)
    draw.rectangle([0, 0, 1280, 720], fill="#0B1620")
    draw.rectangle([30, 30, 900, 690], fill="#0E1A26", outline="#1E3040")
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

    # Toast detail card
    card_x, card_y, card_w, card_h = right - 250, y + 12, 250, 164
    panel(draw, card_x, card_y, card_w, card_h)
    draw.rectangle([card_x + 1, card_y + 1, card_x + card_w - 2, card_y + 24],
                   fill=C["header"])
    text(draw, (card_x + 10, card_y + 6), "TOAST DETAIL", "gold", FS)
    details = [
        ("Item", "[Lvl 151] Rose Dragon"),
        ("Buy", "402.5M"),
        ("Resale", "466.0M"),
        ("Net", "+54.5M · 13%"),
        ("Confidence", "MED"),
        ("Ends", "2h 14m"),
        ("Data", "12s ago"),
    ]
    dy = card_y + 34
    for label, value in details:
        text(draw, (card_x + 10, dy), label, "faint", FS)
        text(draw, (card_x + 92, dy), value, "text", FS)
        dy += 16

    text(draw, (56, 120), "1. Status pill: connected · 12s.", "muted", FS)
    text(draw, (56, 138), "2. Toast shows item, price, resale, net profit, confidence.", "muted", FS)
    text(draw, (56, 156), "3. Click any toast to dismiss it; it also expires on its timer.", "muted", FS)
    text(draw, (56, 174), "4. The stack is capped at three and newest is on top.", "muted", FS)
    text(draw, (56, 192), "5. Scale and colorblind palette follow Settings → Display.", "muted", FS)

    # Placement diagram: HUD anchored to the top-right safe area.
    box_x, box_y, box_w, box_h = 56, 230, 500, 310
    draw.rectangle([box_x, box_y, box_x + box_w, box_y + box_h], fill="#0B1620",
                   outline=C["border_light"])
    sx, sy, sw, sh = box_x + 18, box_y + 18, box_w - 36, box_h - 54
    draw.rectangle([sx, sy, sx + sw, sy + sh], fill="#101B27", outline=C["border"])
    text(draw, (sx + 8, sy + 8), "GAME VIEW", "faint", FS)

    draw.rectangle([sx + sw - 180, sy + 8, sx + sw - 8, sy + 30],
                   fill=C["green_dark"], outline=C["green"])
    text(draw, (sx + sw - 172, sy + 12), "connected · 12s", "green", FS)
    for i, (name, profit, level) in enumerate((
            ("Rose Dragon", "+54.5M", "high"),
            ("Talisman", "+1.15M", "med"),
            ("Pickonimbus", "+9.0K", "high"))):
        ty = sy + 36 + i * 32
        draw.rectangle([sx + sw - 180, ty, sx + sw - 8, ty + 28], fill=C["panel"],
                       outline=C["border_light"])
        draw.rectangle([sx + sw - 180, ty, sx + sw - 177, ty + 28],
                       fill=C[conf_color(level, False)])
        text(draw, (sx + sw - 174, ty + 4), name, "text", FS)
        text(draw, (sx + sw - 70, ty + 4), profit, "green", FS)
        text(draw, (sx + sw - 174, ty + 16), "click to dismiss", "faint", FS)

    slot = 26
    gap = 2
    total = 9 * slot + 8 * gap
    hx = sx + (sw - total) // 2
    hy = sy + sh - slot - 10
    draw.rectangle([hx - 4, hy - 4, hx + total + 3, hy + slot + 3], fill="#0A1018",
                   outline=C["border"])
    for i in range(9):
        hxx = hx + i * (slot + gap)
        draw.rectangle([hxx, hy, hxx + slot, hy + slot], fill=C["alt"],
                       outline=C["gold"] if i == 0 else C["border"])
    text(draw, (hx + 9, hy + 7), "H", "gold")
    text(draw, (hx, hy + slot + 8), "Selected slot 1 · overlay only", "faint", FS)
    text(draw, (box_x + 18, box_y + box_h - 22),
         "HUD anchor: top-right safe area", "faint", FS)

    # Settings card
    set_x, set_y, set_w, set_h = 580, 230, 280, 310
    panel(draw, set_x, set_y, set_w, set_h)
    draw.rectangle([set_x + 1, set_y + 1, set_x + set_w - 2, set_y + 26],
                   fill=C["header"])
    draw.rectangle([set_x + 1, set_y + 25, set_x + set_w - 2, set_y + 26], fill=C["gold"])
    text(draw, (set_x + 10, set_y + 7), "HUD SETTINGS", "gold", FS)
    text(draw, (set_x + 12, set_y + 40), "Display → HUD", "faint", FS)
    for i, (label, value, color) in enumerate((
            ("Show HUD", "ON", "green"),
            ("Scale", "100%", "blue"),
            ("Colorblind", "OFF", "muted"),
            ("Toast time", "12s", "muted"),
            ("Stack size", "3", "muted"))):
        yy = set_y + 62 + i * 26
        draw.rectangle([set_x + 12, yy, set_x + set_w - 12, yy + 20], fill=C["alt"],
                       outline=C["border"])
        text(draw, (set_x + 20, yy + 4), label, "muted", FS)
        text(draw, (set_x + set_w - 20 - draw.textbbox((0, 0), value, font=FS)[2],
                    yy + 4), value, color, FS)
    text(draw, (set_x + 12, set_y + 210), "HUD never intercepts clicks;", "faint", FS)
    text(draw, (set_x + 12, set_y + 224), "toasts dismiss on click only.", "faint", FS)
    image.save(OUT / "hud.png")


def chat():
    image, draw = canvas(1280, 720)
    draw.rectangle([0, 0, 1280, 720], fill="#0B1620")
    draw.rectangle([30, 30, 1250, 690], fill="#0E1A26", outline="#1E3040")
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

    card_x, card_y, card_w, card_h = 56, y + 24, 1168, 286
    panel(draw, card_x, card_y, card_w, card_h)
    right = card_x + card_w
    draw.rectangle([card_x + 1, card_y + 1, right - 2, card_y + 28], fill=C["header"])
    draw.rectangle([card_x + 1, card_y + 27, right - 2, card_y + 28], fill=C["gold"])
    text(draw, (card_x + 12, card_y + 8), "HOVER BREAKDOWN", "gold")
    text(draw, (right - 190, card_y + 9), "estimate only · not guaranteed", "faint", FS)

    left = card_x + 16
    col2 = left + (card_w - 32) // 2
    row = card_y + 42

    def kv(x, y, key, value, color):
        text(draw, (x, y), key, "faint", FS)
        text(draw, (x + 104, y), value, color, FS)

    kv(left, row, "Exact buy", "402,500,000", "text")
    kv(left, row + 18, "Resale low", "410,000,000", "blue")
    kv(left, row + 36, "Resale median", "466,000,000", "blue")
    kv(left, row + 54, "Resale high", "505,000,000", "blue")
    kv(left, row + 72, "Net low", "+7.60M", "green")
    kv(left, row + 90, "Net median", "+54.5M", "green")
    kv(left, row + 108, "Net high", "+91.2M", "green")

    kv(col2, row, "Listing fee", "1.86M", "orange")
    kv(col2, row + 18, "Collection tax", "6.98M", "orange")
    kv(col2, row + 36, "Total fees", "8.84M", "orange")
    kv(col2, row + 54, "Confidence", "MED", "orange")
    kv(col2, row + 72, "Data age", "12s ago", "muted")
    kv(col2, row + 90, "Time left", "2h 14m", "muted")
    kv(col2, row + 108, "Comparables", "6 in 168h", "muted")

    text(draw, (left, card_y + card_h - 28),
         "Few recent sales · Estimate only. Not guaranteed.", "orange", FS)
    image.save(OUT / "chat.png")


def explanation():
    image, draw = canvas()
    px, py, pw, ph = 220, 26, 840, 668
    right = px + pw
    panel(draw, px, py, pw, ph)
    draw.rectangle([px + 1, py + 1, right - 2, py + 38], fill=C["header"])
    draw.rectangle([px + 1, py + 37, right - 2, py + 38], fill=C["gold"])
    text(draw, (px + 16, py + 11), "VALUATION", "gold")
    text(draw, (px + 104, py + 12), "full reasoning · display-only", "faint", FS)
    pill(draw, right - 68, py + 11, "MED", conf_color("med", False), conf_bg("med", False))

    left = px + 18
    r = right - 18
    y = py + 58
    text(draw, (left, y), "Jaded Helmet of Divan", "gold", font(18))
    y += 24
    text(draw, (left, y), "DIVAN_HELMET · LEGENDARY · MINING_ARMOR", "faint", FS)
    y += 24
    text(draw, (left, y), "+2.40M", "green", font(24))
    text(draw, (left + 150, y + 8), "Margin 13%", "muted", FS)
    text(draw, (left + 270, y + 8), "post-fee, post-undercut", "faint", FS)
    y += 38

    def kv(key, value, color):
        nonlocal y
        text(draw, (left, y), key, "faint", FS)
        text(draw, (left + 190, y), value, color, FS)
        y += 17

    kv("Buy price", "18,900,000", "text")
    kv("Resale low / med / high", "19.4M / 21.4M / 23.2M", "blue")
    kv("Net profit range", "-73.9M to +28.3M", "green")
    kv("Fees", "642K listing + 642K tax = 1.28M", "orange")
    kv("Comparables", "6 BIN sales in 168h · recency weighted", "muted")
    kv("Confidence", "MED · active depth + sold history", "orange")
    kv("Time left", "2h 14m · data 12s ago", "muted")

    y += 10
    draw.rectangle([left, y, r, y + 1], fill=C["border"])
    y += 14
    text(draw, (left, y), "WHY THIS FLIP", "gold", FS)
    y += 18
    for reason in (
            "Active depth: 5 identical BINs; next-cheapest is 19.4M.",
            "Resale is capped at the next active listing minus a 1% undercut.",
            "6 exact-variant sales in the last 7 days support the estimate.",
            "Fees are applied before profit; a 13% net margin remains."):
        text(draw, (left + 8, y), "• " + reason, "muted", FS)
        y += 16

    y += 10
    text(draw, (left, y), "RECENT COMPARABLES", "gold", FS)
    y += 16
    for age, price, match in (("2h ago", "21.4M", "exact"),
                              ("9h ago", "20.8M", "exact"),
                              ("1d ago", "22.1M", "near")):
        text(draw, (left + 8, y), age, "faint", FS)
        text(draw, (left + 90, y), price, "blue", FS)
        text(draw, (left + 160, y), match, "muted", FS)
        y += 15

    y += 8
    text(draw, (left, y), "RISK FLAGS", "gold", FS)
    y += 16
    x = left
    for flag in ("THIN_COMPETITORS", "WEAK_COMPARABLES", "LOW_VOLUME"):
        x += pill(draw, x, y, flag, "orange", "orange_dark") + 6

    y += 30
    draw.rectangle([left, y, r, y + 66], fill=C["alt"], outline=C["border"])
    text(draw, (left + 12, y + 10), "PLAN", "gold", FS)
    text(draw, (left + 12, y + 28),
         "Buy at 18,900,000 · relist near 21.4M · hold ~36h", "text", FS)
    text(draw, (left + 12, y + 46),
         "Estimated post-fee profit +2.40M (13%). Confirm every step manually.",
         "muted", FS)

    actions = (("Back", "btn", "muted", "faint"),
               ("Watch", "btn_gold", "gold", "gold"),
               ("Log buy", "btn_blue", "blue", "blue"),
               ("Reload", "btn_green", "green", "green"),
               ("Open", "btn_green", "green", "green"))
    gap = 6
    bw = (pw - 36 - gap * (len(actions) - 1)) // len(actions)
    for i, (label, bg, fg, accent) in enumerate(actions):
        button(draw, left + (bw + gap) * i, py + ph - 30, bw, 20, label, bg, fg, accent)
    image.save(OUT / "explanation.png")


def cover():
    image = Image.new("RGB", (1280, 720), C["bg"])
    draw = ImageDraw.Draw(image)
    for yy in range(720):
        t = yy / 719
        color = tuple(int((1 - t) * a + t * b)
                      for a, b in zip((7, 10, 15), (16, 26, 38)))
        draw.line([(0, yy), (1280, yy)], fill=color)

    draw.rectangle([0, 0, 1280, 5], fill=C["gold"])
    draw.rectangle([0, 715, 1280, 720], fill=C["gold"])

    icon = Image.open(OUT.parent / "flipperino.png").convert("RGB")
    icon = icon.resize((112, 112), Image.Resampling.LANCZOS)
    image.paste(icon, (70, 64))

    text(draw, (202, 78), "FLIPPERINO", "gold", font(46))
    text(draw, (206, 134), "Standalone Hypixel SkyBlock flip scanner", "text", font(20))
    text(draw, (206, 164), "No backend · no API key · display-only", "muted", font(14))

    bullets = (
        "Scans the public auction API directly",
        "Decodes item NBT locally",
        "Values every exact item variant",
        "Alerts profitable BIN flips in chat",
        "Tracks a trade journal, HUD, and settings",
    )
    y = 270
    for bullet in bullets:
        draw.ellipse([74, y + 5, 80, y + 11], fill=C["green"])
        text(draw, (94, y), bullet, "muted", font(14))
        y += 32

    card_x, card_y, card_w, card_h = 680, 170, 530, 300
    panel(draw, card_x, card_y, card_w, card_h)
    right = card_x + card_w
    draw.rectangle([card_x + 1, card_y + 1, right - 2, card_y + 34], fill=C["header"])
    draw.rectangle([card_x + 1, card_y + 33, right - 2, card_y + 34], fill=C["gold"])
    text(draw, (card_x + 14, card_y + 10), "CHAT ALERT", "gold")
    pill(draw, right - 68, card_y + 10, "MED", conf_color("med", False),
         conf_bg("med", False))

    text(draw, (card_x + 16, card_y + 52), "» FLIP ", "gold")
    text(draw, (card_x + 84, card_y + 52), "[Lvl 151] Rose Dragon", "text")
    text(draw, (card_x + 16, card_y + 74), "buy 402.5M", "muted")
    text(draw, (card_x + 132, card_y + 74), "→", "gold")
    text(draw, (card_x + 160, card_y + 74), "sell 466.0M", "blue")
    text(draw, (card_x + 16, card_y + 96), "+54.5M", "green", font(18))
    text(draw, (card_x + 100, card_y + 98), "13% net", "green", FS)
    text(draw, (card_x + 16, card_y + 124), "MED · ends 2h 14m · Few recent sales", "orange", FS)
    text(draw, (card_x + 16, card_y + 150), "[View]   [Why]   [Watch]", "green", FS)

    draw.rectangle([card_x + 16, card_y + 174, right - 16, card_y + 175], fill=C["border"])
    text(draw, (card_x + 16, card_y + 188), "Hover for the full breakdown:", "faint", FS)
    for i, line in enumerate((
            "Resale 410.0M / 466.0M / 505.0M",
            "Net range +7.60M to +91.2M",
            "Fees 1.86M listing + 6.98M tax",
            "Comparables: 6 BIN sales in 168h")):
        text(draw, (card_x + 20, card_y + 206 + i * 16), line, "muted", FS)

    text(draw, (70, 660), "Minecraft 26.2", "faint", FS)
    text(draw, (190, 660), "Fabric Loader 0.20.1+", "faint", FS)
    text(draw, (370, 660), "Java 25", "faint", FS)
    text(draw, (470, 660), "Fabric API 0.161.0+", "faint", FS)
    image.save(OUT / "cover.png")


def gallery():
    target = OUT.parent / "modrinth"
    target.mkdir(parents=True, exist_ok=True)
    files = {
        "cover.png": "01-cover.png",
        "chat.png": "02-chat-alerts.png",
        "hud.png": "03-hud-toasts.png",
        "explanation.png": "04-explanation.png",
        "journal.png": "05-journal.png",
        "settings-general.png": "06-settings-general.png",
        "settings-alerts.png": "07-settings-alerts.png",
        "status.png": "08-status.png",
    }
    for src, dst in files.items():
        (target / dst).write_bytes((OUT / src).read_bytes())


if __name__ == "__main__":
    OUT.mkdir(parents=True, exist_ok=True)
    settings_general()
    settings_alerts()
    settings_display()
    journal()
    status()
    hud()
    chat()
    explanation()
    cover()
    gallery()
    print("wrote", sorted(p.name for p in OUT.glob("*.png")))
    print("wrote", sorted(p.name for p in (OUT.parent / "modrinth").glob("*.png")))

# Modrinth gallery

1280×720 (16:9) images for the Modrinth project gallery. Upload in this order:

| File | Caption |
| --- | --- |
| `01-cover.png` | Flipperino — standalone Hypixel SkyBlock flip scanner |
| `02-chat-alerts.png` | Chat alerts in three styles, with the hover breakdown |
| `03-hud-toasts.png` | Top-right HUD status pill and up to three dismissible toasts |
| `04-explanation.png` | Full valuation reasoning, comparables, fees, and plan |
| `05-journal.png` | Automatic trade journal with realized profit and estimate error |
| `06-settings-general.png` | Scanner, baseline, and privacy settings |
| `07-settings-alerts.png` | Alert style, channels, rate limits, and preview |
| `08-status.png` | Feed, scanner, runtime, and recent-scan status |

Regenerate everything from the same palette and layout constants as the mod:

```bash
python3 docs/ui/render.py
```

The Modrinth project icon is `docs/flipperino.png` (512×512). The jar embeds a 256×256 copy at
`mod/src/main/resources/assets/flipperino/icon.png`.

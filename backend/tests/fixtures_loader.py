import json
from dataclasses import dataclass
from pathlib import Path
from typing import Any

from flipperino.normalizer.nbt import DecodedItem, decode_item_bytes

NBT_DIR = Path(__file__).parent / "fixtures" / "nbt"


@dataclass(frozen=True, slots=True)
class SampleItem:
    name: str
    auction_id: str
    item_name: str
    tier: str
    encoded: str
    decoded: DecodedItem


def load_sample(name: str) -> SampleItem:
    encoded = (NBT_DIR / f"{name}.b64").read_text(encoding="utf-8").strip()
    meta: dict[str, Any] = json.loads((NBT_DIR / f"{name}.meta.json").read_text(encoding="utf-8"))
    return SampleItem(
        name=name,
        auction_id=str(meta["auction_id"]),
        item_name=str(meta["item_name"]),
        tier=str(meta["tier"]),
        encoded=encoded,
        decoded=decode_item_bytes(encoded),
    )

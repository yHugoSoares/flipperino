import pytest

from flipperino.normalizer.nbt import NormalizationError, decode_item_bytes, strip_colors
from tests.fixtures_loader import load_sample


@pytest.mark.parametrize(
    ("name", "item_id"),
    [
        ("weapon", "HYPERION"),
        ("pet", "PET"),
        ("armor", "SPEED_WITHER_BOOTS"),
    ],
)
def test_decodes_real_payloads(name: str, item_id: str) -> None:
    decoded = load_sample(name).decoded

    assert decoded.item_id == item_id
    assert decoded.display_name is not None
    assert decoded.extra_attributes


def test_strips_color_codes() -> None:
    assert strip_colors("§7[Lvl 94] §aMosquito") == "[Lvl 94] Mosquito"


def test_rejects_missing_item_bytes() -> None:
    with pytest.raises(NormalizationError, match="missing"):
        decode_item_bytes(None)
    with pytest.raises(NormalizationError, match="missing"):
        decode_item_bytes("   ")


def test_rejects_invalid_base64() -> None:
    with pytest.raises(NormalizationError, match="base64"):
        decode_item_bytes("not base64!!")


def test_rejects_invalid_nbt() -> None:
    import base64
    import gzip

    payload = base64.b64encode(gzip.compress(b"this is not nbt")).decode("ascii")
    with pytest.raises(NormalizationError, match="NBT"):
        decode_item_bytes(payload)

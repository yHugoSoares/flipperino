import base64
import gzip

import pytest

from flipperino.normalizer.nbt import (
    MAX_DECODED_BYTES,
    MAX_ENCODED_BYTES,
    NormalizationError,
    decode_item_bytes,
    strip_colors,
)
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
    payload = base64.b64encode(gzip.compress(b"this is not nbt")).decode("ascii")
    with pytest.raises(NormalizationError, match="NBT"):
        decode_item_bytes(payload)


def test_rejects_oversized_encoded_payload() -> None:
    with pytest.raises(NormalizationError, match="too large"):
        decode_item_bytes("A" * (MAX_ENCODED_BYTES + 1))


def test_rejects_gzip_bomb() -> None:
    bomb = base64.b64encode(gzip.compress(b"\0" * (MAX_DECODED_BYTES + 1))).decode("ascii")

    with pytest.raises(NormalizationError, match="size limit"):
        decode_item_bytes(bomb)

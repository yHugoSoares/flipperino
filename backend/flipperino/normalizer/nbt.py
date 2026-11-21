import base64
import io
import re
import zlib
from dataclasses import dataclass
from typing import Any

import nbtlib
from nbtlib.tag import Byte, Compound, Double, Float, Int, List, Long, Short, String

_COLOR_CODE = re.compile(r"§.")
# Item payloads are normally a few KiB. These bounds stop a malicious upstream response from
# turning into an unbounded allocation or a gzip bomb.
MAX_ENCODED_BYTES = 8 * 1024 * 1024
MAX_DECODED_BYTES = 16 * 1024 * 1024


class NormalizationError(RuntimeError):
    """Raised when an item payload cannot be decoded into canonical features."""


@dataclass(frozen=True, slots=True)
class DecodedItem:
    item_id: str
    stack_id: str | None
    extra_attributes: dict[str, Any]
    display_name: str | None
    lore: tuple[str, ...]


def strip_colors(text: str) -> str:
    return _COLOR_CODE.sub("", text)


def _gunzip_limited(data: bytes) -> bytes:
    decompressor = zlib.decompressobj(wbits=16 + zlib.MAX_WBITS)
    payload = decompressor.decompress(data, MAX_DECODED_BYTES + 1)
    if len(payload) > MAX_DECODED_BYTES or decompressor.unconsumed_tail:
        raise NormalizationError("item_bytes expands beyond the size limit")
    payload += decompressor.flush()
    if len(payload) > MAX_DECODED_BYTES:
        raise NormalizationError("item_bytes expands beyond the size limit")
    if not decompressor.eof:
        raise NormalizationError("item_bytes is not valid gzip")
    return payload


def _to_python(value: Any) -> Any:
    if isinstance(value, Compound):
        return {str(key): _to_python(item) for key, item in value.items()}
    if isinstance(value, List):
        return [_to_python(item) for item in value]
    if isinstance(value, String):
        return str(value)
    if isinstance(value, (Byte, Short, Int, Long)):
        return int(value)
    if isinstance(value, (Float, Double)):
        return float(value)
    if isinstance(value, (str, int, float, bool)) or value is None:
        return value
    return str(value)


def decode_item_bytes(encoded: str | None) -> DecodedItem:
    """Decode Hypixel's base64(gzip(NBT)) item payload into a small, typed view.

    The endpoint has historically used gzip, but a plain NBT payload is accepted as a fallback so
    a compression change does not break the whole pipeline.
    """

    if not encoded or not encoded.strip():
        raise NormalizationError("item_bytes is missing")
    if len(encoded) > MAX_ENCODED_BYTES:
        raise NormalizationError("item_bytes is too large")

    try:
        compressed = base64.b64decode(encoded.strip(), validate=True)
    except (ValueError, TypeError) as exc:
        raise NormalizationError("item_bytes is not valid base64") from exc
    if len(compressed) > MAX_DECODED_BYTES:
        raise NormalizationError("item_bytes is too large")

    try:
        payload = _gunzip_limited(compressed)
    except zlib.error:
        payload = compressed
    if len(payload) > MAX_DECODED_BYTES:
        raise NormalizationError("item_bytes is too large")

    try:
        root = nbtlib.File.parse(io.BytesIO(payload))
    except Exception as exc:  # nbtlib raises a variety of parse errors
        raise NormalizationError("item_bytes is not valid NBT") from exc

    try:
        stacks = root["i"]
        stack = stacks[0]
    except (KeyError, IndexError, TypeError) as exc:
        raise NormalizationError("item_bytes has no item stack") from exc

    tag = stack.get("tag") or {}
    extra_attributes = tag.get("ExtraAttributes")
    if extra_attributes is None:
        extra_attributes = {}
    if not isinstance(extra_attributes, Compound):
        raise NormalizationError("ExtraAttributes is not a compound")

    display = tag.get("display") or {}
    display_name = None
    lore: tuple[str, ...] = ()
    if isinstance(display, Compound):
        raw_name = display.get("Name")
        if raw_name is not None:
            display_name = strip_colors(str(raw_name))
        raw_lore = display.get("Lore")
        if isinstance(raw_lore, List):
            lore = tuple(strip_colors(str(line)) for line in raw_lore)

    stack_id = stack.get("id")
    stack_id_text = str(stack_id) if stack_id is not None else None
    extra = _to_python(extra_attributes)
    item_id = str(extra.get("id") or "")
    if not item_id and stack_id_text:
        item_id = stack_id_text.split(":")[-1].upper()

    return DecodedItem(
        item_id=item_id,
        stack_id=stack_id_text,
        extra_attributes=extra,
        display_name=display_name,
        lore=lore,
    )

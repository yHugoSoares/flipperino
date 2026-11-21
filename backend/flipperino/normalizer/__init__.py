"""Canonical item normalization for supported auction categories."""

from .categories import Category, classify
from .features import (
    NORMALIZER_VERSION,
    GemFeature,
    ItemFeatures,
    PetFeatures,
    canonical_json,
    compute_feature_hash,
)
from .nbt import DecodedItem, NormalizationError, decode_item_bytes
from .parser import normalize_item
from .repository import FeatureRecord, PendingAuction, SqlNormalizerRepository
from .service import BatchSummary, NormalizerService

__all__ = [
    "NORMALIZER_VERSION",
    "BatchSummary",
    "Category",
    "DecodedItem",
    "FeatureRecord",
    "GemFeature",
    "ItemFeatures",
    "NormalizationError",
    "NormalizerService",
    "PendingAuction",
    "PetFeatures",
    "SqlNormalizerRepository",
    "canonical_json",
    "classify",
    "compute_feature_hash",
    "decode_item_bytes",
    "normalize_item",
]

from datetime import date, datetime
from enum import StrEnum
from typing import Any

from sqlalchemy import (
    JSON,
    BigInteger,
    Boolean,
    Date,
    DateTime,
    Float,
    ForeignKey,
    Index,
    Integer,
    String,
    Text,
)
from sqlalchemy.dialects.postgresql import JSONB
from sqlalchemy.orm import DeclarativeBase, Mapped, mapped_column

# JSONB on PostgreSQL, plain JSON on SQLite so tests can run without a server.
JSONType = JSON().with_variant(JSONB(), "postgresql")


class Base(DeclarativeBase):
    pass


class AuctionStatus(StrEnum):
    ACTIVE = "active"
    SOLD = "sold"
    EXPIRED = "expired"


class SnapshotStatus(StrEnum):
    RUNNING = "running"
    COMPLETED = "completed"
    FAILED = "failed"


class AuctionRow(Base):
    __tablename__ = "auctions"

    auction_id: Mapped[str] = mapped_column(String(36), primary_key=True)
    seller_uuid: Mapped[str | None] = mapped_column(String(36), nullable=True, index=True)
    profile_id: Mapped[str | None] = mapped_column(String(36), nullable=True, index=True)
    item_name: Mapped[str | None] = mapped_column(Text, nullable=True)
    item_id: Mapped[str | None] = mapped_column(String(128), nullable=True)
    category: Mapped[str | None] = mapped_column(String(64), nullable=True)
    tier: Mapped[str | None] = mapped_column(String(32), nullable=True)
    starting_bid: Mapped[int] = mapped_column(BigInteger, default=0)
    highest_bid: Mapped[int] = mapped_column(BigInteger, default=0)
    bin: Mapped[bool] = mapped_column(Boolean, default=False)
    start_time: Mapped[datetime | None] = mapped_column(DateTime(timezone=True), nullable=True)
    end_time: Mapped[datetime | None] = mapped_column(DateTime(timezone=True), nullable=True)
    status: Mapped[str] = mapped_column(
        String(16), default=AuctionStatus.ACTIVE.value, index=True
    )
    first_seen_at: Mapped[datetime] = mapped_column(DateTime(timezone=True))
    last_seen_at: Mapped[datetime] = mapped_column(DateTime(timezone=True))
    last_snapshot_id: Mapped[int | None] = mapped_column(Integer, nullable=True)
    raw: Mapped[dict[str, Any] | None] = mapped_column(JSONType, nullable=True)

    __table_args__ = (
        Index("ix_auctions_item_id", "item_id"),
        Index("ix_auctions_status_end_time", "status", "end_time"),
    )


class SaleRow(Base):
    __tablename__ = "sales"

    id: Mapped[int] = mapped_column(Integer, primary_key=True, autoincrement=True)
    auction_id: Mapped[str] = mapped_column(String(36), unique=True, index=True)
    seller_uuid: Mapped[str | None] = mapped_column(String(36), nullable=True, index=True)
    buyer_uuid: Mapped[str | None] = mapped_column(String(36), nullable=True)
    item_id: Mapped[str | None] = mapped_column(String(128), nullable=True, index=True)
    price: Mapped[int] = mapped_column(BigInteger)
    bin: Mapped[bool] = mapped_column(Boolean, default=False)
    sold_at: Mapped[datetime] = mapped_column(DateTime(timezone=True), index=True)
    raw: Mapped[dict[str, Any] | None] = mapped_column(JSONType, nullable=True)


class SnapshotRunRow(Base):
    __tablename__ = "snapshot_runs"

    id: Mapped[int] = mapped_column(Integer, primary_key=True, autoincrement=True)
    started_at: Mapped[datetime] = mapped_column(DateTime(timezone=True))
    finished_at: Mapped[datetime | None] = mapped_column(DateTime(timezone=True), nullable=True)
    last_updated: Mapped[datetime | None] = mapped_column(DateTime(timezone=True), nullable=True)
    status: Mapped[str] = mapped_column(String(16), default=SnapshotStatus.RUNNING.value)
    pages_fetched: Mapped[int] = mapped_column(Integer, default=0)
    auctions_seen: Mapped[int] = mapped_column(Integer, default=0)
    new_count: Mapped[int] = mapped_column(Integer, default=0)
    active_count: Mapped[int] = mapped_column(Integer, default=0)
    sold_count: Mapped[int] = mapped_column(Integer, default=0)
    expired_count: Mapped[int] = mapped_column(Integer, default=0)
    unknown_sales: Mapped[int] = mapped_column(Integer, default=0)
    error: Mapped[str | None] = mapped_column(Text, nullable=True)


class ItemFeatureRow(Base):
    __tablename__ = "item_features"

    id: Mapped[int] = mapped_column(Integer, primary_key=True, autoincrement=True)
    auction_id: Mapped[str] = mapped_column(
        String(36),
        ForeignKey("auctions.auction_id", ondelete="CASCADE"),
        unique=True,
        index=True,
    )
    item_id: Mapped[str] = mapped_column(String(128), index=True)
    category: Mapped[str] = mapped_column(String(32), index=True)
    tier: Mapped[str | None] = mapped_column(String(32), nullable=True)
    feature_hash: Mapped[str] = mapped_column(String(64), index=True)
    normalizer_version: Mapped[str] = mapped_column(String(16), index=True)
    features: Mapped[dict[str, Any]] = mapped_column(JSONType)
    error: Mapped[str | None] = mapped_column(Text, nullable=True)
    normalized_at: Mapped[datetime] = mapped_column(DateTime(timezone=True))

    __table_args__ = (
        Index("ix_item_features_hash_version", "feature_hash", "normalizer_version"),
    )


class ValuationRow(Base):
    __tablename__ = "valuations"

    id: Mapped[int] = mapped_column(Integer, primary_key=True, autoincrement=True)
    auction_id: Mapped[str] = mapped_column(
        String(36),
        ForeignKey("auctions.auction_id", ondelete="CASCADE"),
        unique=True,
        index=True,
    )
    item_id: Mapped[str] = mapped_column(String(128), index=True)
    feature_hash: Mapped[str] = mapped_column(String(64), index=True)
    model_version: Mapped[str] = mapped_column(String(32), index=True)
    as_of: Mapped[datetime] = mapped_column(DateTime(timezone=True))
    buy_price: Mapped[int] = mapped_column(BigInteger)
    resale_low: Mapped[int | None] = mapped_column(BigInteger, nullable=True)
    resale_median: Mapped[int | None] = mapped_column(BigInteger, nullable=True)
    resale_high: Mapped[int | None] = mapped_column(BigInteger, nullable=True)
    market_ceiling: Mapped[int | None] = mapped_column(BigInteger, nullable=True)
    listing_fee: Mapped[int | None] = mapped_column(BigInteger, nullable=True)
    collection_tax: Mapped[int | None] = mapped_column(BigInteger, nullable=True)
    total_fees: Mapped[int | None] = mapped_column(BigInteger, nullable=True)
    net_profit_low: Mapped[int | None] = mapped_column(BigInteger, nullable=True)
    net_profit_median: Mapped[int | None] = mapped_column(BigInteger, nullable=True)
    net_profit_high: Mapped[int | None] = mapped_column(BigInteger, nullable=True)
    margin: Mapped[float | None] = mapped_column(Float, nullable=True)
    confidence: Mapped[str] = mapped_column(String(8))
    expected_hold_hours: Mapped[float] = mapped_column(Float)
    comparable_count: Mapped[int] = mapped_column(Integer)
    exact_count: Mapped[int] = mapped_column(Integer)
    effective_sample_size: Mapped[float] = mapped_column(Float)
    average_similarity: Mapped[float] = mapped_column(Float)
    newest_comparable_at: Mapped[datetime | None] = mapped_column(
        DateTime(timezone=True), nullable=True
    )
    risk_flags: Mapped[list[str]] = mapped_column(JSONType)
    reasoning: Mapped[list[str]] = mapped_column(JSONType)
    fee_schedule_date: Mapped[date] = mapped_column(Date)
    fees_in_game_verified: Mapped[bool] = mapped_column(Boolean)
    created_at: Mapped[datetime] = mapped_column(DateTime(timezone=True))

    __table_args__ = (
        Index("ix_valuations_hash_model", "feature_hash", "model_version"),
    )


class AlertRow(Base):
    __tablename__ = "alerts"

    id: Mapped[int] = mapped_column(Integer, primary_key=True, autoincrement=True)
    auction_id: Mapped[str] = mapped_column(
        String(36),
        ForeignKey("auctions.auction_id", ondelete="CASCADE"),
        unique=True,
        index=True,
    )
    item_id: Mapped[str] = mapped_column(String(128), index=True)
    feature_hash: Mapped[str] = mapped_column(String(64), index=True)
    net_profit: Mapped[int] = mapped_column(BigInteger)
    margin: Mapped[float] = mapped_column(Float)
    confidence: Mapped[str] = mapped_column(String(8))
    expected_hold_hours: Mapped[float] = mapped_column(Float)
    risk_flags: Mapped[list[str]] = mapped_column(JSONType)
    payload: Mapped[dict[str, Any]] = mapped_column(JSONType)
    first_seen_at: Mapped[datetime] = mapped_column(DateTime(timezone=True))
    updated_at: Mapped[datetime] = mapped_column(DateTime(timezone=True))
    active: Mapped[bool] = mapped_column(Boolean, default=True, index=True)




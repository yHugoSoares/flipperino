"""Valuation snapshots.

Revision ID: 0003_valuations
Revises: 0002_item_features
Create Date: 2026-11-20

"""

from collections.abc import Sequence

import sqlalchemy as sa
from alembic import op
from sqlalchemy.dialects import postgresql

revision: str = "0003_valuations"
down_revision: str | None = "0002_item_features"
branch_labels: str | Sequence[str] | None = None
depends_on: str | Sequence[str] | None = None


def upgrade() -> None:
    op.create_table(
        "valuations",
        sa.Column("id", sa.Integer(), autoincrement=True, nullable=False),
        sa.Column("auction_id", sa.String(length=36), nullable=False),
        sa.Column("item_id", sa.String(length=128), nullable=False),
        sa.Column("feature_hash", sa.String(length=64), nullable=False),
        sa.Column("model_version", sa.String(length=32), nullable=False),
        sa.Column("as_of", sa.DateTime(timezone=True), nullable=False),
        sa.Column("buy_price", sa.BigInteger(), nullable=False),
        sa.Column("resale_low", sa.BigInteger(), nullable=True),
        sa.Column("resale_median", sa.BigInteger(), nullable=True),
        sa.Column("resale_high", sa.BigInteger(), nullable=True),
        sa.Column("listing_fee", sa.BigInteger(), nullable=True),
        sa.Column("collection_tax", sa.BigInteger(), nullable=True),
        sa.Column("total_fees", sa.BigInteger(), nullable=True),
        sa.Column("net_profit_low", sa.BigInteger(), nullable=True),
        sa.Column("net_profit_median", sa.BigInteger(), nullable=True),
        sa.Column("net_profit_high", sa.BigInteger(), nullable=True),
        sa.Column("margin", sa.Float(), nullable=True),
        sa.Column("confidence", sa.String(length=8), nullable=False),
        sa.Column("expected_hold_hours", sa.Float(), nullable=False),
        sa.Column("comparable_count", sa.Integer(), nullable=False),
        sa.Column("exact_count", sa.Integer(), nullable=False),
        sa.Column("effective_sample_size", sa.Float(), nullable=False),
        sa.Column("average_similarity", sa.Float(), nullable=False),
        sa.Column("newest_comparable_at", sa.DateTime(timezone=True), nullable=True),
        sa.Column("risk_flags", postgresql.JSONB(astext_type=sa.Text()), nullable=False),
        sa.Column("reasoning", postgresql.JSONB(astext_type=sa.Text()), nullable=False),
        sa.Column("fee_schedule_date", sa.Date(), nullable=False),
        sa.Column("fees_in_game_verified", sa.Boolean(), nullable=False),
        sa.Column("created_at", sa.DateTime(timezone=True), nullable=False),
        sa.ForeignKeyConstraint(["auction_id"], ["auctions.auction_id"], ondelete="CASCADE"),
        sa.PrimaryKeyConstraint("id"),
    )
    op.create_index("ix_valuations_auction_id", "valuations", ["auction_id"], unique=True)
    op.create_index("ix_valuations_item_id", "valuations", ["item_id"])
    op.create_index("ix_valuations_feature_hash", "valuations", ["feature_hash"])
    op.create_index("ix_valuations_model_version", "valuations", ["model_version"])
    op.create_index(
        "ix_valuations_hash_model",
        "valuations",
        ["feature_hash", "model_version"],
    )


def downgrade() -> None:
    op.drop_index("ix_valuations_hash_model", table_name="valuations")
    op.drop_index("ix_valuations_model_version", table_name="valuations")
    op.drop_index("ix_valuations_feature_hash", table_name="valuations")
    op.drop_index("ix_valuations_item_id", table_name="valuations")
    op.drop_index("ix_valuations_auction_id", table_name="valuations")
    op.drop_table("valuations")

"""Initial collector tables.

Revision ID: 0001_initial
Revises:
Create Date: 2026-11-19

"""

from collections.abc import Sequence

import sqlalchemy as sa
from alembic import op
from sqlalchemy.dialects import postgresql

revision: str = "0001_initial"
down_revision: str | None = None
branch_labels: str | Sequence[str] | None = None
depends_on: str | Sequence[str] | None = None


def upgrade() -> None:
    op.create_table(
        "auctions",
        sa.Column("auction_id", sa.String(length=36), nullable=False),
        sa.Column("seller_uuid", sa.String(length=36), nullable=True),
        sa.Column("profile_id", sa.String(length=36), nullable=True),
        sa.Column("item_name", sa.Text(), nullable=True),
        sa.Column("item_id", sa.String(length=128), nullable=True),
        sa.Column("category", sa.String(length=64), nullable=True),
        sa.Column("tier", sa.String(length=32), nullable=True),
        sa.Column("starting_bid", sa.BigInteger(), nullable=False),
        sa.Column("highest_bid", sa.BigInteger(), nullable=False),
        sa.Column("bin", sa.Boolean(), nullable=False),
        sa.Column("start_time", sa.DateTime(timezone=True), nullable=True),
        sa.Column("end_time", sa.DateTime(timezone=True), nullable=True),
        sa.Column("status", sa.String(length=16), nullable=False),
        sa.Column("first_seen_at", sa.DateTime(timezone=True), nullable=False),
        sa.Column("last_seen_at", sa.DateTime(timezone=True), nullable=False),
        sa.Column("last_snapshot_id", sa.Integer(), nullable=True),
        sa.Column("raw", postgresql.JSONB(astext_type=sa.Text()), nullable=True),
        sa.PrimaryKeyConstraint("auction_id"),
    )
    op.create_index("ix_auctions_seller_uuid", "auctions", ["seller_uuid"])
    op.create_index("ix_auctions_profile_id", "auctions", ["profile_id"])
    op.create_index("ix_auctions_status", "auctions", ["status"])
    op.create_index("ix_auctions_item_id", "auctions", ["item_id"])
    op.create_index("ix_auctions_status_end_time", "auctions", ["status", "end_time"])

    op.create_table(
        "sales",
        sa.Column("id", sa.Integer(), autoincrement=True, nullable=False),
        sa.Column("auction_id", sa.String(length=36), nullable=False),
        sa.Column("seller_uuid", sa.String(length=36), nullable=True),
        sa.Column("buyer_uuid", sa.String(length=36), nullable=True),
        sa.Column("item_id", sa.String(length=128), nullable=True),
        sa.Column("price", sa.BigInteger(), nullable=False),
        sa.Column("bin", sa.Boolean(), nullable=False),
        sa.Column("sold_at", sa.DateTime(timezone=True), nullable=False),
        sa.Column("raw", postgresql.JSONB(astext_type=sa.Text()), nullable=True),
        sa.PrimaryKeyConstraint("id"),
    )
    op.create_index("ix_sales_auction_id", "sales", ["auction_id"], unique=True)
    op.create_index("ix_sales_seller_uuid", "sales", ["seller_uuid"])
    op.create_index("ix_sales_item_id", "sales", ["item_id"])
    op.create_index("ix_sales_sold_at", "sales", ["sold_at"])

    op.create_table(
        "snapshot_runs",
        sa.Column("id", sa.Integer(), autoincrement=True, nullable=False),
        sa.Column("started_at", sa.DateTime(timezone=True), nullable=False),
        sa.Column("finished_at", sa.DateTime(timezone=True), nullable=True),
        sa.Column("last_updated", sa.DateTime(timezone=True), nullable=True),
        sa.Column("status", sa.String(length=16), nullable=False),
        sa.Column("pages_fetched", sa.Integer(), nullable=False),
        sa.Column("auctions_seen", sa.Integer(), nullable=False),
        sa.Column("new_count", sa.Integer(), nullable=False),
        sa.Column("active_count", sa.Integer(), nullable=False),
        sa.Column("sold_count", sa.Integer(), nullable=False),
        sa.Column("expired_count", sa.Integer(), nullable=False),
        sa.Column("unknown_sales", sa.Integer(), nullable=False),
        sa.Column("error", sa.Text(), nullable=True),
        sa.PrimaryKeyConstraint("id"),
    )


def downgrade() -> None:
    op.drop_table("snapshot_runs")
    op.drop_table("sales")
    op.drop_index("ix_auctions_status_end_time", table_name="auctions")
    op.drop_index("ix_auctions_item_id", table_name="auctions")
    op.drop_index("ix_auctions_status", table_name="auctions")
    op.drop_index("ix_auctions_profile_id", table_name="auctions")
    op.drop_index("ix_auctions_seller_uuid", table_name="auctions")
    op.drop_table("auctions")

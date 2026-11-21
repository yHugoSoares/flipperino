"""Opportunity alerts.

Revision ID: 0004_alerts
Revises: 0003_valuations
Create Date: 2026-11-21

"""

from collections.abc import Sequence

import sqlalchemy as sa
from alembic import op
from sqlalchemy.dialects import postgresql

revision: str = "0004_alerts"
down_revision: str | None = "0003_valuations"
branch_labels: str | Sequence[str] | None = None
depends_on: str | Sequence[str] | None = None


def upgrade() -> None:
    op.create_table(
        "alerts",
        sa.Column("id", sa.Integer(), autoincrement=True, nullable=False),
        sa.Column("auction_id", sa.String(length=36), nullable=False),
        sa.Column("item_id", sa.String(length=128), nullable=False),
        sa.Column("feature_hash", sa.String(length=64), nullable=False),
        sa.Column("net_profit", sa.BigInteger(), nullable=False),
        sa.Column("margin", sa.Float(), nullable=False),
        sa.Column("confidence", sa.String(length=8), nullable=False),
        sa.Column("expected_hold_hours", sa.Float(), nullable=False),
        sa.Column("risk_flags", postgresql.JSONB(astext_type=sa.Text()), nullable=False),
        sa.Column("payload", postgresql.JSONB(astext_type=sa.Text()), nullable=False),
        sa.Column("first_seen_at", sa.DateTime(timezone=True), nullable=False),
        sa.Column("updated_at", sa.DateTime(timezone=True), nullable=False),
        sa.Column("active", sa.Boolean(), nullable=False),
        sa.ForeignKeyConstraint(["auction_id"], ["auctions.auction_id"], ondelete="CASCADE"),
        sa.PrimaryKeyConstraint("id"),
    )
    op.create_index("ix_alerts_auction_id", "alerts", ["auction_id"], unique=True)
    op.create_index("ix_alerts_item_id", "alerts", ["item_id"])
    op.create_index("ix_alerts_feature_hash", "alerts", ["feature_hash"])
    op.create_index("ix_alerts_active", "alerts", ["active"])


def downgrade() -> None:
    op.drop_index("ix_alerts_active", table_name="alerts")
    op.drop_index("ix_alerts_feature_hash", table_name="alerts")
    op.drop_index("ix_alerts_item_id", table_name="alerts")
    op.drop_index("ix_alerts_auction_id", table_name="alerts")
    op.drop_table("alerts")

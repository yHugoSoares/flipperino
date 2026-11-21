"""Item feature storage.

Revision ID: 0002_item_features
Revises: 0001_initial
Create Date: 2026-11-20

"""

from collections.abc import Sequence

import sqlalchemy as sa
from alembic import op
from sqlalchemy.dialects import postgresql

revision: str = "0002_item_features"
down_revision: str | None = "0001_initial"
branch_labels: str | Sequence[str] | None = None
depends_on: str | Sequence[str] | None = None


def upgrade() -> None:
    op.create_table(
        "item_features",
        sa.Column("id", sa.Integer(), autoincrement=True, nullable=False),
        sa.Column("auction_id", sa.String(length=36), nullable=False),
        sa.Column("item_id", sa.String(length=128), nullable=False),
        sa.Column("category", sa.String(length=32), nullable=False),
        sa.Column("tier", sa.String(length=32), nullable=True),
        sa.Column("feature_hash", sa.String(length=64), nullable=False),
        sa.Column("normalizer_version", sa.String(length=16), nullable=False),
        sa.Column("features", postgresql.JSONB(astext_type=sa.Text()), nullable=False),
        sa.Column("error", sa.Text(), nullable=True),
        sa.Column("normalized_at", sa.DateTime(timezone=True), nullable=False),
        sa.ForeignKeyConstraint(
            ["auction_id"],
            ["auctions.auction_id"],
            ondelete="CASCADE",
        ),
        sa.PrimaryKeyConstraint("id"),
    )
    op.create_index("ix_item_features_auction_id", "item_features", ["auction_id"], unique=True)
    op.create_index("ix_item_features_item_id", "item_features", ["item_id"])
    op.create_index("ix_item_features_category", "item_features", ["category"])
    op.create_index("ix_item_features_feature_hash", "item_features", ["feature_hash"])
    op.create_index("ix_item_features_normalizer_version", "item_features", ["normalizer_version"])
    op.create_index(
        "ix_item_features_hash_version",
        "item_features",
        ["feature_hash", "normalizer_version"],
    )


def downgrade() -> None:
    op.drop_index("ix_item_features_hash_version", table_name="item_features")
    op.drop_index("ix_item_features_normalizer_version", table_name="item_features")
    op.drop_index("ix_item_features_feature_hash", table_name="item_features")
    op.drop_index("ix_item_features_category", table_name="item_features")
    op.drop_index("ix_item_features_item_id", table_name="item_features")
    op.drop_index("ix_item_features_auction_id", table_name="item_features")
    op.drop_table("item_features")

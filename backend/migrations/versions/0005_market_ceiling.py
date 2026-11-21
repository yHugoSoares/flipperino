"""Market ceiling for valuations.

Revision ID: 0005_market_ceiling
Revises: 0004_alerts
Create Date: 2026-11-21

"""

from collections.abc import Sequence

import sqlalchemy as sa
from alembic import op

revision: str = "0005_market_ceiling"
down_revision: str | None = "0004_alerts"
branch_labels: str | Sequence[str] | None = None
depends_on: str | Sequence[str] | None = None


def upgrade() -> None:
    op.add_column(
        "valuations",
        sa.Column("market_ceiling", sa.BigInteger(), nullable=True),
    )


def downgrade() -> None:
    op.drop_column("valuations", "market_ceiling")

"""About you: date of birth and gender, asked once after signing up.

users.birth_date, users.gender (the phone number already had a column), and
users.needs_details: true for accounts made from now on until they answer,
false for everyone who is already here.

Only adds columns: rolling back the code without this migration is safe.

Revision ID: 0009
Revises: 0008
"""
from __future__ import annotations

import sqlalchemy as sa
from alembic import op


revision = '0009'
down_revision = '0008'
branch_labels = None
depends_on = None


def upgrade() -> None:
    op.add_column('users', sa.Column('birth_date', sa.Date(), nullable=True))
    op.add_column('users', sa.Column('gender', sa.String(length=10), nullable=True))
    op.add_column('users', sa.Column('needs_details', sa.Boolean(), server_default='false', nullable=False))


def downgrade() -> None:
    op.drop_column('users', 'needs_details')
    op.drop_column('users', 'gender')
    op.drop_column('users', 'birth_date')

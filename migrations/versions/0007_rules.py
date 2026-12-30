"""Agreeing to the app's rules, before other people can see what you write.

users.rules_version: the newest version of the rules this person agreed to
(0 = none yet); users.rules_accepted_at: when.

Only adds columns: rolling back the code without this migration is safe.

Revision ID: 0007
Revises: 0006
"""
from __future__ import annotations

import sqlalchemy as sa
from alembic import op


revision = '0007'
down_revision = '0006'
branch_labels = None
depends_on = None


def upgrade() -> None:
    op.add_column('users', sa.Column('rules_version', sa.Integer(), server_default='0', nullable=False))
    op.add_column('users', sa.Column('rules_accepted_at', sa.DateTime(timezone=True), nullable=True))


def downgrade() -> None:
    op.drop_column('users', 'rules_accepted_at')
    op.drop_column('users', 'rules_version')

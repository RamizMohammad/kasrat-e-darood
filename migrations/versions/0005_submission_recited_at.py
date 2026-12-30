"""submissions.recited_at: when the darood was recited, on the phone

Counts made without internet arrive later. created_at stays the moment the
server saved the row (undo window, boards, tie-breaks); recited_at is the day
the person recited, and decides today / month totals, the heat map and the
streak. Existing rows: the two are the same.

Rolling back the code without this migration is safe: the column fills itself.

Revision ID: 0005
Revises: 0004
"""
from __future__ import annotations

import sqlalchemy as sa
from alembic import op


revision = '0005'
down_revision = '0004'
branch_labels = None
depends_on = None


def upgrade() -> None:
    op.add_column('submissions', sa.Column('recited_at', sa.DateTime(timezone=True), nullable=True))
    op.execute("UPDATE submissions SET recited_at = created_at")
    op.alter_column('submissions', 'recited_at', nullable=False, server_default=sa.text('now()'))
    op.create_index('ix_submissions_user_recited', 'submissions',
                    ['user_id', sa.text('recited_at DESC')], unique=False)
    op.drop_index('ix_submissions_user_created', table_name='submissions')


def downgrade() -> None:
    op.create_index('ix_submissions_user_created', 'submissions',
                    ['user_id', sa.text('created_at DESC')], unique=False)
    op.drop_index('ix_submissions_user_recited', table_name='submissions')
    op.drop_column('submissions', 'recited_at')

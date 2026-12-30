"""Shared khatms, reports and hiding.

khatms / khatm_entries: a darood target many people fill together, by link;
reports: "tell us about a problem" on a public group or a khatm;
hides: what one person doesn't want to see again;
groups.under_review: enough people reported it, so Find groups leaves it out
until an admin has looked.

Only adds things: rolling back the code without this migration is safe.

Revision ID: 0006
Revises: 0005
"""
from __future__ import annotations

import sqlalchemy as sa
from alembic import op


revision = '0006'
down_revision = '0005'
branch_labels = None
depends_on = None


def _audit() -> list[sa.Column]:
    return [
        sa.Column('id', sa.UUID(), nullable=False),
        sa.Column('created_at', sa.DateTime(timezone=True), server_default=sa.text('now()'), nullable=False),
        sa.Column('updated_at', sa.DateTime(timezone=True), server_default=sa.text('now()'), nullable=False),
        sa.Column('created_by', sa.UUID(), nullable=True),
        sa.Column('updated_by', sa.UUID(), nullable=True),
        sa.Column('deleted', sa.Boolean(), server_default='false', nullable=False),
        sa.Column('version', sa.Integer(), server_default='1', nullable=False),
    ]


def upgrade() -> None:
    op.create_table(
        'khatms',
        sa.Column('code', sa.String(length=16), nullable=False),
        sa.Column('owner_id', sa.UUID(), nullable=False),
        sa.Column('group_id', sa.UUID(), nullable=True),
        sa.Column('recitation_id', sa.UUID(), nullable=False),
        sa.Column('title', sa.String(length=80), nullable=False),
        sa.Column('note', sa.String(length=300), nullable=True),
        sa.Column('target', sa.BigInteger(), nullable=False),
        sa.Column('total', sa.BigInteger(), server_default='0', nullable=False),
        sa.Column('ends_on', sa.Date(), nullable=False),
        sa.Column('guests', sa.Boolean(), server_default='true', nullable=False),
        sa.Column('closed_at', sa.DateTime(timezone=True), nullable=True),
        sa.Column('completed_at', sa.DateTime(timezone=True), nullable=True),
        sa.Column('under_review', sa.Boolean(), server_default='false', nullable=False),
        *_audit(),
        sa.ForeignKeyConstraint(['owner_id'], ['users.id'], name=op.f('fk_khatms_owner_id_users')),
        sa.ForeignKeyConstraint(['group_id'], ['groups.id'], name=op.f('fk_khatms_group_id_groups')),
        sa.ForeignKeyConstraint(['recitation_id'], ['recitations.id'],
                                name=op.f('fk_khatms_recitation_id_recitations')),
        sa.PrimaryKeyConstraint('id', name=op.f('pk_khatms')),
    )
    op.create_index('uq_khatms_code', 'khatms', ['code'], unique=True)
    op.create_index('ix_khatms_owner', 'khatms', ['owner_id'], postgresql_where=sa.text('deleted = false'))
    op.create_index('ix_khatms_group', 'khatms', ['group_id'],
                    postgresql_where=sa.text('group_id IS NOT NULL AND deleted = false'))

    op.create_table(
        'khatm_entries',
        sa.Column('khatm_id', sa.UUID(), nullable=False),
        sa.Column('user_id', sa.UUID(), nullable=True),
        sa.Column('submission_id', sa.UUID(), nullable=True),
        sa.Column('name', sa.String(length=60), nullable=True),
        sa.Column('count', sa.Integer(), nullable=False),
        sa.Column('client_uuid', sa.String(length=64), nullable=True),
        *_audit(),
        sa.CheckConstraint('count > 0', name=op.f('ck_khatm_entries_count_positive')),
        sa.ForeignKeyConstraint(['khatm_id'], ['khatms.id'], name=op.f('fk_khatm_entries_khatm_id_khatms')),
        sa.ForeignKeyConstraint(['user_id'], ['users.id'], name=op.f('fk_khatm_entries_user_id_users')),
        sa.PrimaryKeyConstraint('id', name=op.f('pk_khatm_entries')),
    )
    op.create_index('ix_khatm_entries_khatm_user', 'khatm_entries', ['khatm_id', 'user_id'],
                    postgresql_where=sa.text('deleted = false'))
    op.create_index('ix_khatm_entries_user', 'khatm_entries', ['user_id'],
                    postgresql_where=sa.text('user_id IS NOT NULL AND deleted = false'))
    op.create_index('uq_khatm_entries_submission', 'khatm_entries', ['submission_id'], unique=True,
                    postgresql_where=sa.text('submission_id IS NOT NULL'))
    op.create_index('uq_khatm_entries_client_uuid', 'khatm_entries', ['khatm_id', 'client_uuid'], unique=True,
                    postgresql_where=sa.text('client_uuid IS NOT NULL'))

    op.create_table(
        'reports',
        sa.Column('reporter_id', sa.UUID(), nullable=False),
        sa.Column('kind', sa.String(length=10), nullable=False),
        sa.Column('target_id', sa.UUID(), nullable=False),
        sa.Column('reason', sa.String(length=20), nullable=False),
        sa.Column('note', sa.String(length=300), nullable=True),
        sa.Column('decision', sa.String(length=10), nullable=True),
        sa.Column('decided_by', sa.UUID(), nullable=True),
        sa.Column('decided_at', sa.DateTime(timezone=True), nullable=True),
        *_audit(),
        sa.ForeignKeyConstraint(['reporter_id'], ['users.id'], name=op.f('fk_reports_reporter_id_users')),
        sa.PrimaryKeyConstraint('id', name=op.f('pk_reports')),
    )
    op.create_index('uq_reports_open', 'reports', ['reporter_id', 'kind', 'target_id'], unique=True,
                    postgresql_where=sa.text('decision IS NULL AND deleted = false'))
    op.create_index('ix_reports_open_target', 'reports', ['kind', 'target_id'],
                    postgresql_where=sa.text('decision IS NULL AND deleted = false'))

    op.create_table(
        'hides',
        sa.Column('user_id', sa.UUID(), nullable=False),
        sa.Column('kind', sa.String(length=10), nullable=False),
        sa.Column('target_id', sa.UUID(), nullable=False),
        *_audit(),
        sa.ForeignKeyConstraint(['user_id'], ['users.id'], name=op.f('fk_hides_user_id_users')),
        sa.PrimaryKeyConstraint('id', name=op.f('pk_hides')),
    )
    op.create_index('uq_hides_user_target', 'hides', ['user_id', 'kind', 'target_id'], unique=True)

    op.add_column('groups', sa.Column('under_review', sa.Boolean(), server_default='false', nullable=False))


def downgrade() -> None:
    op.drop_column('groups', 'under_review')
    for table in ('hides', 'reports', 'khatm_entries', 'khatms'):
        op.drop_table(table)

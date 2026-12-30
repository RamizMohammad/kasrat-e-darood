"""Hindi names for the library, and Hindi and Urdu names for its categories.

recitations.hindi_name, categories.hindi_name, categories.urdu_name; then the rows
that are already there are filled from app/data/library_names.py. Only empty
fields are filled.

Only adds columns: rolling back the code without this migration is safe.

Revision ID: 0008
Revises: 0007
"""
from __future__ import annotations

import sqlalchemy as sa
from alembic import op

from app.data import library_names

revision = '0008'
down_revision = '0007'
branch_labels = None
depends_on = None


def upgrade() -> None:
    op.add_column('recitations', sa.Column('hindi_name', sa.String(length=200), nullable=True))
    op.add_column('categories', sa.Column('hindi_name', sa.String(length=80), nullable=True))
    op.add_column('categories', sa.Column('urdu_name', sa.String(length=80), nullable=True))

    db = op.get_bind()
    for slug, (hindi, urdu) in library_names.CATEGORIES.items():
        db.execute(sa.text('UPDATE categories SET hindi_name = :hi, urdu_name = :ur, updated_at = now() WHERE slug = :slug'),
                   {'hi': hindi, 'ur': urdu, 'slug': slug})
    rows = db.execute(sa.text(
        'SELECT id, source_key, english_name, reference, sort_order FROM recitations WHERE group_id IS NULL')).all()
    for r in rows:
        hindi, urdu = library_names.names(source_key=r.source_key, english_name=r.english_name,
                                          reference=r.reference, sort_order=r.sort_order)
        if hindi or urdu:
            db.execute(sa.text(
                "UPDATE recitations SET hindi_name = COALESCE(NULLIF(hindi_name, ''), :hi), "
                "urdu_name = COALESCE(NULLIF(urdu_name, ''), :ur), updated_at = now() WHERE id = :id"),
                {'hi': hindi, 'ur': urdu, 'id': r.id})


def downgrade() -> None:
    op.drop_column('categories', 'urdu_name')
    op.drop_column('categories', 'hindi_name')
    op.drop_column('recitations', 'hindi_name')

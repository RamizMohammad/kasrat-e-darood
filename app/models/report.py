"""Reports on what people make public, and what a person chose not to see."""
from __future__ import annotations

import uuid
from datetime import datetime

from sqlalchemy import DateTime, Index, String, text as sql_text
from sqlalchemy.orm import Mapped, mapped_column

from app.models.base import AuditMixin, Base, uuid_col

_OPEN = "decision IS NULL AND deleted = false"


class Report(AuditMixin, Base):
    __tablename__ = "reports"

    reporter_id: Mapped[uuid.UUID] = uuid_col(fk="users.id")
    kind: Mapped[str] = mapped_column(String(10), nullable=False)       # group | khatm | user
    target_id: Mapped[uuid.UUID] = uuid_col()
    reason: Mapped[str] = mapped_column(String(20), nullable=False)     # rude | misleading | spam | other
    note: Mapped[str | None] = mapped_column(String(300))
    decision: Mapped[str | None] = mapped_column(String(10))            # None = open; keep | remove
    decided_by: Mapped[uuid.UUID | None] = uuid_col(nullable=True)
    decided_at: Mapped[datetime | None] = mapped_column(DateTime(timezone=True))

    __table_args__ = (
        Index("uq_reports_open", "reporter_id", "kind", "target_id", unique=True,
              postgresql_where=sql_text(_OPEN)),
        Index("ix_reports_open_target", "kind", "target_id", postgresql_where=sql_text(_OPEN)),
    )


class Hide(AuditMixin, Base):
    __tablename__ = "hides"

    user_id: Mapped[uuid.UUID] = uuid_col(fk="users.id")
    kind: Mapped[str] = mapped_column(String(10), nullable=False)
    target_id: Mapped[uuid.UUID] = uuid_col()

    __table_args__ = (Index("uq_hides_user_target", "user_id", "kind", "target_id", unique=True),)

"""Shared khatms: a darood target that many people fill together, by link."""
from __future__ import annotations

import uuid
from datetime import date, datetime

from sqlalchemy import BigInteger, Boolean, CheckConstraint, Date, DateTime, Index, Integer, String, text as sql_text
from sqlalchemy.orm import Mapped, mapped_column

from app.models.base import AuditMixin, Base, counter, uuid_col


class Khatm(AuditMixin, Base):
    __tablename__ = "khatms"

    # In the link: {INVITE_LINK_BASE}/k/{code}. Whoever has it can see the khatm.
    code: Mapped[str] = mapped_column(String(16), nullable=False)
    owner_id: Mapped[uuid.UUID] = uuid_col(fk="users.id")
    # Set when it was started inside a group: its members see it there.
    group_id: Mapped[uuid.UUID | None] = uuid_col(fk="groups.id", nullable=True)
    recitation_id: Mapped[uuid.UUID] = uuid_col(fk="recitations.id")
    title: Mapped[str] = mapped_column(String(80), nullable=False)       # who or what it is for
    note: Mapped[str | None] = mapped_column(String(300))
    target: Mapped[int] = mapped_column(BigInteger, nullable=False)
    total: Mapped[int] = counter()                                       # changed only by khatm_repo.add_total
    ends_on: Mapped[date] = mapped_column(Date, nullable=False)          # the last (IST) day
    # People without the app may add their count on the web page.
    guests: Mapped[bool] = mapped_column(Boolean, default=True, server_default="true", nullable=False)
    closed_at: Mapped[datetime | None] = mapped_column(DateTime(timezone=True))
    completed_at: Mapped[datetime | None] = mapped_column(DateTime(timezone=True))
    # Enough people reported it: the web page is off until an admin has looked.
    under_review: Mapped[bool] = mapped_column(Boolean, default=False, server_default="false", nullable=False)

    __table_args__ = (
        Index("uq_khatms_code", "code", unique=True),
        Index("ix_khatms_owner", "owner_id", postgresql_where=sql_text("deleted = false")),
        Index("ix_khatms_group", "group_id",
              postgresql_where=sql_text("group_id IS NOT NULL AND deleted = false")),
    )


class KhatmEntry(AuditMixin, Base):
    """One count in a khatm: from the app (user + their own submission) or
    from the web page (just a name)."""
    __tablename__ = "khatm_entries"

    khatm_id: Mapped[uuid.UUID] = uuid_col(fk="khatms.id")
    user_id: Mapped[uuid.UUID | None] = uuid_col(fk="users.id", nullable=True)
    submission_id: Mapped[uuid.UUID | None] = uuid_col(nullable=True)
    name: Mapped[str | None] = mapped_column(String(60))
    count: Mapped[int] = mapped_column(Integer, nullable=False)
    client_uuid: Mapped[str | None] = mapped_column(String(64))         # one form sent twice counts once

    __table_args__ = (
        CheckConstraint("count > 0", name="count_positive"),
        Index("ix_khatm_entries_khatm_user", "khatm_id", "user_id",
              postgresql_where=sql_text("deleted = false")),
        Index("ix_khatm_entries_user", "user_id",
              postgresql_where=sql_text("user_id IS NOT NULL AND deleted = false")),
        Index("uq_khatm_entries_submission", "submission_id", unique=True,
              postgresql_where=sql_text("submission_id IS NOT NULL")),
        Index("uq_khatm_entries_client_uuid", "khatm_id", "client_uuid", unique=True,
              postgresql_where=sql_text("client_uuid IS NOT NULL")),
    )

"""What a person tells about themselves after signing up ("About you")."""
from __future__ import annotations

from datetime import date

from app.core import clock
from app.core.exceptions import PermissionDeniedError, ValidationAppError
from app.models.user import User
from app.repositories.user_repo import user_repository
from app.schemas.user import MyDetails

# The privacy page and Google Play say the app is not for younger children.
MIN_AGE = 13
MAX_AGE = 120


def age_on(born: date, today: date) -> int:
    """Whole years. Born on 29 February: a year older on 1 March."""
    return today.year - born.year - ((today.month, today.day) < (born.month, born.day))


class UserService:
    async def save_details(self, user: User, data: MyDetails) -> User:
        age = age_on(data.birth_date, clock.local_today())
        if age < 0 or age > MAX_AGE:
            raise ValidationAppError("Check the date of birth", code="bad_birth_date")
        if age < MIN_AGE:                  # nothing of it is kept
            raise ValidationAppError(f"Accounts are for people of {MIN_AGE} or older", code="too_young")
        user.display_name = data.display_name
        user.birth_date = data.birth_date
        user.gender = data.gender
        user.phone = data.phone
        user.needs_details = False
        await user_repository.save(user)
        return user

    async def too_young(self, user: User) -> None:
        """A new account that turned out to be a child's: gone at once, without
        the emailed code. Only before the details are in, so a stolen session
        can never delete an account that is in use this way."""
        if not user.needs_details:
            raise PermissionDeniedError("Delete the account in Settings")
        from app.services.auth_service import auth_service
        await auth_service.forget(user)


user_service = UserService()

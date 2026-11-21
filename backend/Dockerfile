FROM python:3.12-slim

ENV PYTHONDONTWRITEBYTECODE=1 \
    PYTHONUNBUFFERED=1 \
    PIP_NO_CACHE_DIR=1 \
    PIP_DISABLE_PIP_VERSION_CHECK=1

WORKDIR /app

RUN groupadd --system app && useradd --system --gid app --create-home app

COPY pyproject.toml ./
COPY flipperino ./flipperino
COPY alembic.ini ./
COPY migrations ./migrations
RUN pip install --upgrade pip && pip install .

USER app

EXPOSE 8000

CMD ["uvicorn", "flipperino.main:app", "--host", "0.0.0.0", "--port", "8000", "--ws-max-size", "1048576"]

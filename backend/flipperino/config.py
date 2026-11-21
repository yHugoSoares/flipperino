from functools import lru_cache

from pydantic import Field
from pydantic_settings import BaseSettings, SettingsConfigDict


class Settings(BaseSettings):
    """Runtime configuration, sourced from FLIPPERINO_* environment variables or .env."""

    model_config = SettingsConfigDict(
        env_prefix="FLIPPERINO_",
        env_file=".env",
        env_file_encoding="utf-8",
        extra="ignore",
    )

    env: str = "dev"
    log_level: str = "INFO"
    database_url: str | None = None
    hypixel_api_key: str | None = None
    db_echo: bool = False

    service_name: str = "flipperino-api"
    service_version: str = "0.9.0"

    collector_enabled: bool = False
    collector_interval_seconds: int = Field(default=55, ge=5)
    collector_page_delay_seconds: float = Field(default=0.2, ge=0)
    collector_max_pages: int = Field(default=0, ge=0)
    collector_base_url: str = "https://api.hypixel.net"
    collector_user_agent: str = "Flipperino/0.9 (auction flip detector)"

    # The API is local-only by default. Host validation blocks DNS-rebinding requests and
    # browser origins are checked before a WebSocket is served.
    allowed_hosts: str = "localhost,127.0.0.1,[::1],testserver"
    allowed_origins: str = ""
    max_ws_connections: int = Field(default=64, ge=1)

    normalizer_batch_size: int = Field(default=1000, ge=1)
    normalizer_interval_seconds: int = Field(default=10, ge=1)

    valuation_ttl_minutes: int = Field(default=10, ge=1)
    ranking_interval_seconds: int = Field(default=60, ge=5)
    ranking_valuation_limit: int = Field(default=2000, ge=1)
    ranking_publish_limit: int = Field(default=200, ge=1)

    retention_days: int = Field(default=30, ge=1)
    cleanup_interval_hours: int = Field(default=24, ge=1)

    def allowed_host_list(self) -> list[str]:
        values = [item.strip().lower() for item in self.allowed_hosts.split(",") if item.strip()]
        return values or ["localhost", "127.0.0.1", "testserver"]

    def allowed_origin_set(self) -> set[str]:
        return {item.strip().lower() for item in self.allowed_origins.split(",") if item.strip()}


@lru_cache(maxsize=1)
def get_settings() -> Settings:
    return Settings()

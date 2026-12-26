from functools import lru_cache
from pathlib import Path

from pydantic import AliasChoices, Field
from pydantic_settings import BaseSettings, SettingsConfigDict


class Settings(BaseSettings):
    model_config = SettingsConfigDict(
        env_prefix="HERITAGE_",
        env_file=".env",
        extra="ignore",
    )

    java_api_base: str = "http://127.0.0.1:8088"
    database_path: Path = Path("data/agent_runs.db")
    tool_timeout_seconds: float = 12.0
    llm_api_key: str | None = Field(
        default=None,
        validation_alias=AliasChoices("HERITAGE_LLM_API_KEY", "DASHSCOPE_API_KEY"),
    )
    llm_base_url: str = "https://dashscope.aliyuncs.com/compatible-mode/v1"
    llm_model: str = "qwen-plus"
    cors_origins: str = "http://localhost:3000,http://127.0.0.1:3000,http://localhost:5173,http://127.0.0.1:5173"

    @property
    def cors_origin_list(self) -> list[str]:
        return [origin.strip() for origin in self.cors_origins.split(",") if origin.strip()]

    @property
    def planner_label(self) -> str:
        return "LLM_SUPERVISOR" if self.llm_api_key else "RULE_BASED_SUPERVISOR"


@lru_cache
def get_settings() -> Settings:
    return Settings()

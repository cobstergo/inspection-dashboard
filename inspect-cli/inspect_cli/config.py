"""配置管理 — 读取配置文件和环境变量。"""

import json
import os
from dataclasses import dataclass
from pathlib import Path

CONFIG_DIR = Path.home() / ".inspect-cli"
CONFIG_FILE = CONFIG_DIR / "config.json"
CREDENTIALS_FILE = CONFIG_DIR / "credentials.json"
PENDING_DIR = CONFIG_DIR / "pending_reports"


@dataclass
class Config:
    """地端配置。"""

    # 云端 API 地址
    cloud_url: str = "https://localhost:8080"

    # 客户端标识
    client_id: str = ""
    client_name: str = ""

    # 上报配置
    report_enabled: bool = True
    report_timeout: int = 10  # 上报读超时（秒）
    report_retry: int = 3  # 失败重试次数
    connect_timeout: int = 5  # 建连超时（秒）；与读超时分开，避免弱网下长时间占住进程
    retry_backoff_factor: float = 0.5  # 退避基数：0.5 → 0.5s / 1s / 2s …
    retry_backoff_jitter: float = 0.3  # 退避抖动（0~1）：避免同批设备同时重连造成惊群

    # 离线模式
    offline_enabled: bool = True
    offline_queue_dir: str = str(PENDING_DIR)
    offline_batch_size: int = 50  # 批量补传每批条数
    offline_max_entries: int = 500  # 队列条数上限；超出按最旧优先淘汰
    offline_max_bytes: int = 32 * 1024 * 1024  # 队列占用上限（32 MB），防止写满现场磁盘

    # 用户信息（从操作系统获取或手动配置）
    user_id: str = ""
    user_name: str = ""
    team: str = ""
    department: str = ""
    pdu: str = ""

    # API Token（从 credentials 文件加载）
    api_token: str = ""

    @property
    def report_url(self) -> str:
        return f"{self.cloud_url.rstrip('/')}/api/v1/inspect/report"

    @property
    def batch_report_url(self) -> str:
        return f"{self.cloud_url.rstrip('/')}/api/v1/inspect/report/batch"


def load_config(config_path: str | None = None) -> Config:
    """加载配置，优先级：命令行 > 环境变量 > 配置文件 > 默认值。"""
    path = Path(config_path) if config_path else CONFIG_FILE

    config = Config()

    if path.exists():
        with path.open(encoding="utf-8") as f:
            data = json.load(f)
        for key, value in data.items():
            if hasattr(config, key):
                setattr(config, key, value)

    # 环境变量覆盖
    env_map = {
        "INSPECT_CLOUD_URL": "cloud_url",
        "INSPECT_CLIENT_ID": "client_id",
        "INSPECT_CLIENT_NAME": "client_name",
        "INSPECT_USER_ID": "user_id",
        "INSPECT_USER_NAME": "user_name",
        "INSPECT_TEAM": "team",
        "INSPECT_DEPARTMENT": "department",
        "INSPECT_PDU": "pdu",
        "INSPECT_API_TOKEN": "api_token",
        "INSPECT_REPORT_ENABLED": "report_enabled",
        "INSPECT_OFFLINE_ENABLED": "offline_enabled",
    }
    for env_key, attr in env_map.items():
        val = os.environ.get(env_key)
        if val is not None:
            if attr == "report_enabled" or attr == "offline_enabled":
                setattr(config, attr, val.lower() in ("true", "1", "yes"))
            else:
                setattr(config, attr, val)

    # 自动检测用户名
    if not config.user_id:
        config.user_id = os.environ.get("USER", os.environ.get("USERNAME", ""))
    if not config.user_name:
        config.user_name = config.user_id

    return config


def load_credentials() -> dict:
    """从 credentials 文件加载 Token。"""
    if CREDENTIALS_FILE.exists():
        with CREDENTIALS_FILE.open(encoding="utf-8") as f:
            return json.load(f)
    return {}


def save_credentials(data: dict) -> None:
    """保存 Token 到 credentials 文件。"""
    CONFIG_DIR.mkdir(parents=True, exist_ok=True)
    with CREDENTIALS_FILE.open("w", encoding="utf-8") as f:
        json.dump(data, f, indent=2)


def get_token(config: Config) -> str:
    """获取有效的 API Token。"""
    # 优先使用配置文件中的 token
    if config.api_token:
        return config.api_token

    # 其次从 credentials 文件读取
    creds = load_credentials()
    return creds.get("access_token", "")

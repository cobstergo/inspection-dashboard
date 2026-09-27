"""离线队列管理 — 网络不通时本地缓存，联网后批量补传。"""

import json
import logging
from pathlib import Path

from .config import Config
from .models import ReportPayload

logger = logging.getLogger(__name__)


class OfflineQueue:
    """离线上报队列。

    工作流程（按设计文档 7.2）:
    1. 上报失败 → 序列化为 JSON 写入 ~/.inspect-cli/pending_reports/
    2. CLI 下次启动 或 手动触发 → 批量补传
    3. 补传成功 → 删除对应缓存文件
    """

    def __init__(self, config: Config):
        self.queue_dir = Path(config.offline_queue_dir)
        self.queue_dir.mkdir(parents=True, exist_ok=True)

    def save(self, payload: ReportPayload) -> Path:
        inspect_id = payload.inspect_item.inspect_id
        filename = f"{inspect_id}.json"
        file_path = self.queue_dir / filename
        try:
            with open(file_path, "w", encoding="utf-8") as f:
                json.dump(payload.model_dump(by_alias=True), f, indent=2, ensure_ascii=False)
            logger.info("Saved to offline queue: %s", file_path)
            return file_path
        except Exception as e:
            logger.error("Failed to write offline queue entry: %s", e)
            raise

    def list_pending(self) -> list[Path]:
        if not self.queue_dir.exists():
            return []
        return sorted(self.queue_dir.glob("*.json"))

    def count_pending(self) -> int:
        return len(self.list_pending())

    def remove(self, file_path: Path) -> None:
        if file_path.exists():
            file_path.unlink()
            logger.debug("Removed: %s", file_path)

    def clear_all(self) -> int:
        files = self.list_pending()
        count = 0
        for f in files:
            f.unlink()
            count += 1
        logger.info("Cleared %d offline queue entries", count)
        return count

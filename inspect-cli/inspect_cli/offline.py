"""离线队列管理 — 网络不通时本地缓存，联网后批量补传。

设计口径（边缘侧的「至少一次」投递）：

1. 上报失败 → 序列化为 JSON 写入 ``~/.inspect-cli/pending_reports/``
2. 下次启动或手动 ``flush`` → 批量补传
3. 补传成功 → 删除对应缓存文件

**有上限**：现场设备可能长期离线，队列若无上限就会把磁盘写满，
进而拖垮设备上的其它进程。超过上限时按**最旧优先**淘汰并告警 ——
牺牲最早的几条记录，保住设备可用性与最近的数据。
"""

import json
import logging
from pathlib import Path

from .config import Config
from .models import ReportPayload

logger = logging.getLogger(__name__)


class OfflineQueue:
    """离线上报队列（带上限与淘汰策略）。"""

    def __init__(self, config: Config):
        """初始化队列目录。

        Args:
            config: 地端配置，提供队列目录、最大条数与最大占用。
        """
        self.queue_dir = Path(config.offline_queue_dir)
        self.queue_dir.mkdir(parents=True, exist_ok=True)
        self.max_entries = max(1, config.offline_max_entries)
        self.max_bytes = max(1024, config.offline_max_bytes)

    def save(self, payload: ReportPayload) -> Path:
        """把一条待补传记录写入队列。

        Args:
            payload: 上报载荷。

        Returns:
            写入的文件路径。

        Raises:
            OSError: 队列目录不可写时向上抛出（调用方需知道「离线缓存也没成功」）。
        """
        inspect_id = payload.inspect_item.inspect_id
        file_path = self.queue_dir / f"{inspect_id}.json"
        try:
            with file_path.open("w", encoding="utf-8") as f:
                json.dump(payload.model_dump(by_alias=True), f, indent=2, ensure_ascii=False)
        except Exception as e:
            logger.error("Failed to write offline queue entry: %s", e)
            raise
        logger.info("Saved to offline queue: %s", file_path)
        self.enforce_limits()
        return file_path

    def enforce_limits(self) -> int:
        """按上限淘汰最旧的记录。

        条数与占用两个上限任一超限都会触发淘汰，直到都回到限内。
        淘汰即**丢弃**（不是移入回收站）：这些记录已经上报失败过一次，
        再占着磁盘只会让设备更不可用。

        Returns:
            本次淘汰的条数；0 表示未超限。
        """
        files = self.list_pending()
        if not files:
            return 0

        dropped = 0
        # list_pending 已按文件名（含日期与随机后缀）排序，这里改用修改时间更准确
        ordered = sorted(files, key=lambda p: p.stat().st_mtime)
        total = sum(p.stat().st_size for p in ordered)

        while ordered and (len(ordered) > self.max_entries or total > self.max_bytes):
            oldest = ordered.pop(0)
            size = oldest.stat().st_size
            oldest.unlink(missing_ok=True)
            total -= size
            dropped += 1

        if dropped:
            logger.warning(
                "Offline queue exceeded its limits, dropped %d oldest entries "
                "(now %d entries): raise offline_max_entries / offline_max_bytes if this "
                "device is expected to stay offline longer",
                dropped,
                len(ordered),
            )
        return dropped

    def list_pending(self) -> list[Path]:
        """列出待补传的记录。

        Returns:
            按文件名排序的文件路径列表；目录不存在时为空列表。
        """
        if not self.queue_dir.exists():
            return []
        return sorted(self.queue_dir.glob("*.json"))

    def count_pending(self) -> int:
        """待补传条数。

        Returns:
            队列中的文件数。
        """
        return len(self.list_pending())

    def remove(self, file_path: Path) -> None:
        """删除一条补传成功的记录。

        Args:
            file_path: 待删除的文件；不存在时静默跳过。
        """
        if file_path.exists():
            file_path.unlink()
            logger.debug("Removed: %s", file_path)

    def clear_all(self) -> int:
        """清空队列。

        Returns:
            被删除的记录条数。
        """
        files = self.list_pending()
        count = 0
        for f in files:
            f.unlink()
            count += 1
        logger.info("Cleared %d offline queue entries", count)
        return count

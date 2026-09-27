"""上报客户端 — 将巡检项生成行为异步上报到云端。

特性:
- 异步非阻塞：上报失败不影响代码生成主流程
- 自动重试：失败后重试 N 次（指数退避）
- 离线降级：网络不通时自动写入本地队列
"""

import json
import logging

import requests
from requests.adapters import HTTPAdapter
from urllib3.util.retry import Retry

from .config import Config
from .models import BatchReportRequest, BatchReportResponse, ReportPayload, ReportResponse
from .offline import OfflineQueue

logger = logging.getLogger(__name__)


class Reporter:
    """巡检项上报客户端。

    设计原则（按设计文档 3.1）：
    - 异步、非阻塞，不影响代码生成主流程
    - 网络不通时自动降级为离线队列
    - 支持批量补传
    """

    def __init__(self, config: Config):
        """初始化上报客户端。

        Args:
            config: 地端配置，提供上报地址、超时、重试与离线队列参数。
        """
        self.config = config
        self.offline_queue = OfflineQueue(config) if config.offline_enabled else None

        # 创建带重试的 session。
        # 三点是刻意配的：
        #   1. allowed_methods 必须显式包含 POST —— urllib3 默认只重试幂等方法，
        #      不配的话「上报失败自动重试」其实一次都不会发生；
        #      服务端按 X-Request-ID 幂等，重试是安全的。
        #   2. backoff_jitter 打散重试时刻：现场往往是几十上百台设备同时断网恢复，
        #      没有抖动会在同一秒一起敲服务端。
        #   3. respect_retry_after_header 让服务端（429/503）说了算。
        self.session = requests.Session()
        retry = Retry(
            total=config.report_retry,
            backoff_factor=config.retry_backoff_factor,
            backoff_jitter=config.retry_backoff_jitter,
            status_forcelist=[429, 500, 502, 503, 504],
            allowed_methods=frozenset({"POST"}),
            respect_retry_after_header=True,
        )
        adapter = HTTPAdapter(max_retries=retry)
        self.session.mount("http://", adapter)
        self.session.mount("https://", adapter)

    def _timeout(self) -> tuple[int, int]:
        """请求超时（建连, 读取）。

        分开配置的意义：弱网下建连可能很慢，但一旦连上返回很快；
        用单一超时要么误杀慢建连、要么让进程卡在坏链路上。

        Returns:
            ``(connect_timeout, read_timeout)`` 秒数元组。
        """
        return (self.config.connect_timeout, self.config.report_timeout)

    def report(self, payload: ReportPayload) -> ReportResponse:
        """上报单条巡检生成记录。"""
        request_id = payload.inspect_item.inspect_id + "-req"
        headers = self._build_headers(request_id)
        body = payload.model_dump(by_alias=True)

        logger.info(
            "Reporting inspection item: inspect_id=%s, type=%s, lines=%d",
            payload.inspect_item.inspect_id,
            payload.inspect_item.type,
            payload.generation.code_lines,
        )

        try:
            resp = self.session.post(
                self.config.report_url,
                json=body,
                headers=headers,
                timeout=self._timeout(),
            )
            if resp.status_code == 200:
                result = ReportResponse(**resp.json())
                if result.code == 0:
                    data = result.data or {}
                    logger.info("Report accepted: track_id=%s", data.get("track_id", "?"))
                else:
                    logger.warning(
                        "Cloud returned an error: code=%d, msg=%s", result.code, result.message
                    )
                return result
            if resp.status_code == 429:
                logger.warning("Rate limited (429), falling back to the offline queue")
                self._save_offline(payload)
                return ReportResponse(code=429, message="rate limited, queued offline")
            logger.error("Report failed with HTTP %d: %s", resp.status_code, resp.text[:200])
            self._save_offline(payload)
            return ReportResponse(code=resp.status_code, message=resp.text[:200])
        except (OSError, requests.ConnectionError, requests.Timeout) as e:
            logger.warning("Network unreachable: %s, falling back to the offline queue", e)
            self._save_offline(payload)
            return ReportResponse(code=-1, message=f"network error: {e}")
        except Exception as e:
            logger.error("Unexpected error while reporting: %s", e)
            self._save_offline(payload)
            return ReportResponse(code=-1, message=str(e))

    def flush_offline(self) -> dict:
        """刷新离线队列，批量补传所有待上报数据。"""
        if not self.offline_queue:
            return {"total": 0, "success": 0, "failed": 0}

        pending = self.offline_queue.list_pending()
        if not pending:
            logger.info("Offline queue is empty, nothing to flush")
            return {"total": 0, "success": 0, "failed": 0}

        logger.info("Flushing offline queue: %d entries pending", len(pending))
        total = len(pending)
        success = 0
        failed = 0
        failures = []

        batch = []
        for file_path in pending:
            try:
                with file_path.open(encoding="utf-8") as f:
                    data = json.load(f)
                batch.append(ReportPayload(**data))
            except Exception as e:
                logger.error("Failed to read offline file %s: %s", file_path, e)
                continue
            if len(batch) >= self.config.offline_batch_size:
                s, f, fl = self._batch_send(batch)
                success += s
                failed += f
                failures.extend(fl)
                batch = []
            if file_path.exists():
                file_path.unlink()

        if batch:
            s, f, fl = self._batch_send(batch)
            success += s
            failed += f
            failures.extend(fl)

        for fp in pending:
            if fp.exists():
                fp.unlink()

        result = {"total": total, "success": success, "failed": failed, "failures": failures}
        logger.info(
            "Offline flush finished: total=%d, success=%d, failed=%d", total, success, failed
        )
        return result

    def _batch_send(self, reports):
        request_id = "batch-" + reports[0].inspect_item.inspect_id
        batch_req = BatchReportRequest(reports=reports)
        headers = self._build_headers(request_id)
        try:
            resp = self.session.post(
                self.config.batch_report_url,
                json=batch_req.model_dump(by_alias=True),
                headers=headers,
                timeout=(self.config.connect_timeout, self.config.report_timeout * 2),
            )
            if resp.status_code == 200:
                result = BatchReportResponse(**resp.json())
                if result.data:
                    return (
                        result.data.get("success", 0),
                        result.data.get("failed", 0),
                        result.data.get("failures", []),
                    )
        except Exception as e:
            logger.error("Batch report failed: %s", e)
        return 0, len(reports), []

    def _save_offline(self, payload):
        if self.offline_queue:
            self.offline_queue.save(payload)
        else:
            logger.warning(
                "Offline mode is disabled, report data is lost: inspect_id=%s",
                payload.inspect_item.inspect_id,
            )

    def _build_headers(self, request_id):
        headers = {
            "Content-Type": "application/json",
            "X-Request-ID": request_id,
            "X-Client-ID": self.config.client_id,
        }
        token = self.config.api_token
        if token:
            headers["Authorization"] = f"Bearer {token}"
        return headers

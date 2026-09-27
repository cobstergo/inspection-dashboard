"""测试上报客户端。"""

import json
import tempfile
from pathlib import Path
from unittest.mock import patch

import pytest

from inspect_cli.config import Config
from inspect_cli.models import (
    GenerationInfo,
    InspectItemInfo,
    ReporterInfo,
    ReportPayload,
    generate_inspect_id,
)
from inspect_cli.offline import OfflineQueue
from inspect_cli.reporter import Reporter


@pytest.fixture
def config():
    return Config(
        cloud_url="http://localhost:8080",
        client_id="test-client",
        user_id="test.user",
        user_name="测试用户",
        team="infra-team",
        department="平台研发部",
        pdu="PDU-基础平台",
        api_token="test-token-xxx",
        report_enabled=True,
        offline_enabled=True,
        offline_queue_dir=str(Path(tempfile.mkdtemp()) / "pending"),
    )


@pytest.fixture
def sample_payload():
    return ReportPayload(
        reporter=ReporterInfo(
            user_id="test.user",
            user_name="测试用户",
            team="infra-team",
            department="平台研发部",
            pdu="PDU-基础平台",
        ),
        inspectItem=InspectItemInfo(
            inspect_id=generate_inspect_id(),
            type="disk_usage",
            target="web-server-01",
            category="infrastructure",
            omrp_address="http://10.0.1.50:8080",
            responsibility_area="test.user",
        ),
        generation=GenerationInfo(
            template_name="disk_usage.py.j2",
            template_version="1.2.0",
            cli_version="2.0.1",
            code_lines=32,
        ),
    )


class TestOfflineQueue:
    def test_save_and_list(self, config, sample_payload):
        queue = OfflineQueue(config)
        path = queue.save(sample_payload)
        assert path.exists()

        pending = queue.list_pending()
        assert len(pending) == 1
        assert pending[0] == path

    def test_save_content(self, config, sample_payload):
        queue = OfflineQueue(config)
        path = queue.save(sample_payload)

        with path.open(encoding="utf-8") as f:
            data = json.load(f)

        assert data["reporter"]["user_id"] == "test.user"
        assert data["inspectItem"]["type"] == "disk_usage"
        assert data["generation"]["code_lines"] == 32

    def test_clear_all(self, config, sample_payload):
        queue = OfflineQueue(config)
        queue.save(sample_payload)
        assert queue.count_pending() == 1
        queue.clear_all()
        assert queue.count_pending() == 0


class TestOfflineQueueLimits:
    """队列上限：现场长期离线时不能让缓存把设备磁盘写满。"""

    @staticmethod
    def _payload(inspect_id: str) -> ReportPayload:
        return ReportPayload(
            reporter=ReporterInfo(user_id="test.user", department="平台研发部", pdu="PDU-基础平台"),
            inspectItem=InspectItemInfo(
                inspect_id=inspect_id,
                type="disk_usage",
                target="web-server-01",
                category="infrastructure",
                omrp_address="http://10.0.1.50:8080",
                responsibility_area="test.user",
            ),
            generation=GenerationInfo(cli_version="2.0.1", code_lines=1),
        )

    def test_drops_oldest_when_entry_limit_exceeded(self, config, tmp_path):
        config.offline_queue_dir = str(tmp_path / "pending")
        config.offline_max_entries = 3
        queue = OfflineQueue(config)

        saved = [queue.save(self._payload(f"insp-20260927-{i:03d}")) for i in range(5)]

        pending = queue.list_pending()
        assert len(pending) == 3
        assert saved[0].name not in [p.name for p in pending], "最旧的记录应被淘汰"
        assert saved[4].name in [p.name for p in pending], "最新的记录必须保留"

    def test_drops_oldest_when_byte_limit_exceeded(self, config, tmp_path):
        config.offline_queue_dir = str(tmp_path / "pending")
        # 单条记录约 500+ 字节，把上限压到 1.5 KB，必然触发按占用淘汰
        config.offline_max_entries = 1000
        config.offline_max_bytes = 1536
        queue = OfflineQueue(config)

        for i in range(6):
            queue.save(self._payload(f"insp-20260927-{i:03d}"))

        pending = queue.list_pending()
        assert 0 < len(pending) < 6, "超占用上限时必须淘汰"
        total = sum(p.stat().st_size for p in pending)
        assert total <= config.offline_max_bytes


class TestReporter:
    @patch("inspect_cli.reporter.requests.Session.post")
    def test_report_success(self, mock_post, config, sample_payload):
        mock_post.return_value.status_code = 200
        mock_post.return_value.json.return_value = {
            "code": 0,
            "message": "ok",
            "data": {
                "track_id": "trk-20260609-001",
                "recorded_at": "2026-06-09T10:00:00",
                "is_duplicate": False,
            },
        }

        reporter = Reporter(config)
        resp = reporter.report(sample_payload)
        assert resp.code == 0
        assert resp.data["track_id"] == "trk-20260609-001"

    @patch("inspect_cli.reporter.requests.Session.post")
    def test_report_offline_fallback(self, mock_post, config, sample_payload):
        mock_post.side_effect = ConnectionError("网络不通")

        reporter = Reporter(config)
        resp = reporter.report(sample_payload)
        assert resp.code == -1

        # 验证离线队列中有数据
        queue = OfflineQueue(config)
        assert queue.count_pending() == 1


if __name__ == "__main__":
    pytest.main([__file__, "-v"])

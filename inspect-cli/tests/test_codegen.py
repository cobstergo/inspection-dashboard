"""CodeGenerator 单元测试 — 模板解析、渲染与上报载荷组装。

这些用例的价值在于：``codegen`` 曾是仓库里**缺失的模块**（``cli.py`` 一 import
就 ModuleNotFoundError，整个 CLI 起不来）。除了字段正确性，这里还用
``ast.parse`` 证明**生成的脚本语法合法**，避免「能生成但跑不起来」。
"""

import ast

import pytest

from inspect_cli.codegen import TEMPLATE_DEFAULTS, CodeGenerator
from inspect_cli.config import Config


@pytest.fixture
def config():
    """一份填好用户信息的地端配置。"""
    return Config(
        user_id="zhang.san",
        user_name="张三",
        team="无线运维",
        department="无线产品部",
        pdu="PDU-WL",
    )


@pytest.fixture
def generator(config):
    """绑定配置的代码生成器。"""
    return CodeGenerator(config)


class TestAvailableTypes:
    """模板清单。"""

    def test_lists_builtin_templates(self, generator):
        types = generator.available_types()
        assert "ping_check" in types
        assert "disk_usage" in types
        # 内置模板与默认参数表必须一一对应，否则新增模板会漏配默认值
        assert set(types) == set(TEMPLATE_DEFAULTS)


class TestGenerate:
    """渲染与载荷。"""

    def test_renders_builtin_template(self, generator, tmp_path):
        result = generator.generate(
            inspect_type="ping_check",
            target="web-server-01",
            category="infrastructure",
            omrp_address="http://10.0.1.50:8080",
            responsibility_area="zhang.san",
            output_dir=str(tmp_path),
        )

        content = (tmp_path / "inspect_ping_check_web-server-01.py").read_text(encoding="utf-8")
        # 生成物必须是合法 Python，且把目标渲染进去了
        ast.parse(content)
        assert 'host="web-server-01"' in content
        assert "张三" in content
        assert result["code_lines"] == len(content.splitlines())
        assert result["code_lines"] > 0

    def test_payload_carries_minimal_contract(self, generator, tmp_path):
        result = generator.generate(
            inspect_type="port_check",
            target="10.0.1.9",
            category="network",
            omrp_address="http://10.0.1.50:8080",
            responsibility_area="zhang.san",
            params={"port": 8080},
            output_dir=str(tmp_path),
            target_friendly_name="接入交换机",
        )
        payload = result["report_payload"]

        # 云端只依赖这三项关键信息：工号 + 巡检项ID + OMRP 链接
        assert payload.reporter.user_id == "zhang.san"
        assert payload.inspect_item.inspect_id == result["inspect_id"]
        assert payload.inspect_item.omrp_address == "http://10.0.1.50:8080"
        assert payload.inspect_item.inspect_id.startswith("insp-")
        assert payload.inspect_item.type == "port_check"
        assert payload.inspect_item.target_friendly_name == "接入交换机"
        assert payload.inspect_item.parameters == {"port": 8080}
        assert payload.generation.code_lines == result["code_lines"]

    def test_generated_at_is_utc_with_offset(self, generator, tmp_path):
        payload = generator.generate(
            inspect_type="ping_check",
            target="h1",
            category="infrastructure",
            omrp_address="http://omrp",
            responsibility_area="zhang.san",
            output_dir=str(tmp_path),
        )["report_payload"]

        # 时间必须带时区偏移（UTC），否则跨时区现场无法还原先后顺序
        assert payload.generation.generated_at.endswith("+00:00")

    def test_applies_template_defaults(self, generator, tmp_path):
        generator.generate(
            inspect_type="disk_usage",
            target="db-01",
            category="database",
            omrp_address="http://omrp",
            responsibility_area="zhang.san",
            params={"mount_point": "/data"},
            output_dir=str(tmp_path),
        )

        content = (tmp_path / "inspect_disk_usage_db-01.py").read_text(encoding="utf-8")
        ast.parse(content)
        assert "/data" in content
        # 未显式传 threshold 时必须落到默认值，而不是渲染成空字符串
        assert "80" in content

    def test_sanitises_target_in_filename(self, generator, tmp_path):
        result = generator.generate(
            inspect_type="ping_check",
            target="C:\\hosts\\web 01",
            category="infrastructure",
            omrp_address="http://omrp",
            responsibility_area="zhang.san",
            output_dir=str(tmp_path),
        )

        name = result["output_file"].rsplit("\\", 1)[-1].rsplit("/", 1)[-1]
        assert name == "inspect_ping_check_C_hosts_web_01.py"

    def test_unknown_type_reports_available_types(self, generator, tmp_path):
        with pytest.raises(ValueError) as excinfo:
            generator.generate(
                inspect_type="no_such_type",
                target="h1",
                category="infrastructure",
                omrp_address="http://omrp",
                responsibility_area="zhang.san",
                output_dir=str(tmp_path),
            )

        message = str(excinfo.value)
        assert "no_such_type" in message
        assert "ping_check" in message

    def test_missing_required_parameter_is_rejected(self, config, tmp_path):
        # 自定义模板可能引用任意变量；缺参数必须报错，而不是生成空值脚本
        user_dir = tmp_path / "user_templates"
        (user_dir / "custom").mkdir(parents=True)
        (user_dir / "custom" / "needs_param.py.j2").write_text(
            "THRESHOLD = {{ nowhere_defined }}\n", encoding="utf-8"
        )
        generator = CodeGenerator(config, user_template_dir=user_dir)

        with pytest.raises(ValueError, match="incomplete"):
            generator.generate(
                inspect_type="needs_param",
                target="h1",
                category="custom",
                omrp_address="http://omrp",
                responsibility_area="zhang.san",
                output_dir=str(tmp_path),
            )

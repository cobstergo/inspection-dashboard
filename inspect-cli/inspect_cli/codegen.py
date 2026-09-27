"""巡检脚本代码生成 — 模板渲染与上报载荷组装。

职责边界（Clean Code：一层只做一件事）：
    1. **找模板**：优先用 ``~/.inspect-cli/templates/<category>/<type>.py.j2``
       （由 ``inspect-cli add-template`` 写入），否则回退到包内置模板
       ``inspect_cli/templates/<type>.py.j2``
    2. **渲染**：用 Jinja2 渲染成可执行的巡检脚本，写进输出目录
    3. **组装载荷**：把「生成了哪个巡检项、多少行、用什么模板」打包成
       :class:`~inspect_cli.models.ReportPayload`，交给 :class:`Reporter` 上报

本模块**不做**网络请求、不打印、不退出进程 —— 那些是 CLI 层的事。
"""

import logging
import re
from datetime import datetime, timezone
from pathlib import Path
from typing import Any, Optional

from jinja2 import Environment, FileSystemLoader, StrictUndefined, TemplateNotFound

from . import __version__
from .config import Config
from .models import (
    GenerationInfo,
    InspectItemInfo,
    ReporterInfo,
    ReportPayload,
    generate_inspect_id,
)

logger = logging.getLogger(__name__)

#: 包内置模板目录
BUILTIN_TEMPLATE_DIR = Path(__file__).parent / "templates"

#: 用户自定义模板目录（``add-template`` 的落盘位置）
USER_TEMPLATE_DIR = Path.home() / ".inspect-cli" / "templates"

#: 目标名里可能出现的非法文件名字符（Windows 比 POSIX 严格，按严格的来）
_UNSAFE_FILENAME_CHARS = re.compile(r'[<>:"/\\|?*\s]+')

#: 各模板的默认参数。
#:
#: 模板变量是**平铺**在渲染上下文里的（例如 ``{{ threshold }}``），
#: 而这些参数在 CLI 上都是可选的。缺省值集中在这里，而不是散落在模板里写
#: ``{{ threshold | default(80) }}`` —— 这样「巡检类型的可调参数」有单一事实来源，
#: 新增模板时也会被这张表提醒到。
TEMPLATE_DEFAULTS: dict[str, dict[str, Any]] = {
    "disk_usage": {"mount_point": "/", "threshold": 80},
    "http_status": {"expected_status": 200},
    "port_check": {"port": 80},
    "process_status": {"process_name": ""},
    "ping_check": {},
    "db_connection": {},
}


class CodeGenerator:
    """把巡检类型 + 参数渲染成脚本，并生成对应的上报载荷。"""

    def __init__(self, config: Config, user_template_dir: Optional[Path] = None):
        """初始化生成器。

        Args:
            config: 地端配置，提供生成者信息（用户、团队、部门、PDU）与版本号。
            user_template_dir: 用户自定义模板目录；缺省为 ``~/.inspect-cli/templates``。
                显式传参是为了让测试不必去动私有属性，也方便多环境共用同一实现。
        """
        self.config = config
        self.user_template_dir = Path(user_template_dir) if user_template_dir else USER_TEMPLATE_DIR
        self._env = Environment(
            loader=FileSystemLoader([str(self.user_template_dir), str(BUILTIN_TEMPLATE_DIR)]),
            # 模板里用到但上下文没给的变量要立刻报错，而不是渲染成空字符串
            # —— 后者会生成 ``port=`` 这种能跑但没意义的脚本。
            undefined=StrictUndefined,
            keep_trailing_newline=True,
            trim_blocks=True,
            lstrip_blocks=True,
        )

    # ------------------------------------------------------------------
    # 公开接口
    # ------------------------------------------------------------------

    def available_types(self) -> list[str]:
        """列出内置支持的巡检类型（模板文件名去掉 ``.py.j2`` 后缀）。

        Returns:
            排序后的巡检类型列表，例如 ``['db_connection', 'disk_usage', ...]``。
        """
        return sorted(p.name[: -len(".py.j2")] for p in BUILTIN_TEMPLATE_DIR.glob("*.py.j2"))

    def generate(
        self,
        inspect_type: str,
        target: str,
        category: str,
        omrp_address: str,
        responsibility_area: str,
        params: Optional[dict[str, Any]] = None,
        output_dir: str = ".",
        target_friendly_name: Optional[str] = None,
    ) -> dict[str, Any]:
        """渲染一个巡检脚本，并返回落盘信息与上报载荷。

        Args:
            inspect_type: 巡检类型，对应模板名（见 :meth:`available_types`）。
            target: 巡检目标，通常是主机名或服务名。
            category: 巡检分类，如 ``infrastructure``。
            omrp_address: OMRP 地址，随上报回传云端留痕。
            responsibility_area: 责任田 / 负责人 user_id。
            params: 模板参数（threshold、port 等）；缺省项由 :data:`TEMPLATE_DEFAULTS` 补齐。
            output_dir: 生成脚本的输出目录，不存在会自动创建。
            target_friendly_name: 目标可读名称，仅用于展示与上报。

        Returns:
            含 ``output_file``（脚本路径）、``code_lines``（代码行数）、
            ``report_payload``（上报载荷）以及 ``inspect_id`` 的字典。

        Raises:
            ValueError: 模板不存在，或模板需要的参数在 ``params`` 与默认值里都找不到。
            OSError: 输出目录创建或文件写入失败（交由调用方决定如何提示）。
        """
        template = self._load_template(inspect_type, category)
        inspect_id = generate_inspect_id()
        generated_at = datetime.now(timezone.utc).isoformat()

        context: dict[str, Any] = {
            **TEMPLATE_DEFAULTS.get(inspect_type, {}),
            **(params or {}),
            "inspect_id": inspect_id,
            "target": target,
            "target_friendly_name": target_friendly_name or target,
            "category": category,
            "omrp_address": omrp_address,
            "responsibility_area": responsibility_area,
            "generated_at": generated_at,
            "generated_by": self._generated_by(),
            "cli_version": __version__,
        }

        content = self._render(template, context)
        output_file = self._write(content, output_dir, inspect_type, target)
        code_lines = len(content.splitlines())

        logger.info(
            "Generated inspection script: type=%s, target=%s, file=%s, lines=%d",
            inspect_type,
            target,
            output_file,
            code_lines,
        )

        return {
            "inspect_id": inspect_id,
            "output_file": str(output_file),
            "code_lines": code_lines,
            "report_payload": self._build_payload(
                inspect_id=inspect_id,
                inspect_type=inspect_type,
                target=target,
                target_friendly_name=target_friendly_name,
                category=category,
                omrp_address=omrp_address,
                responsibility_area=responsibility_area,
                generated_at=generated_at,
                code_lines=code_lines,
                template_name=template.name,
                params=context,
            ),
        }

    # ------------------------------------------------------------------
    # 内部实现
    # ------------------------------------------------------------------

    def _load_template(self, inspect_type: str, category: str):
        """按「用户模板 → 内置模板」的顺序找模板。

        Args:
            inspect_type: 巡检类型。
            category: 巡检分类，用于定位用户模板的子目录。

        Returns:
            Jinja2 模板对象。

        Raises:
            ValueError: 两个位置都没有对应模板。
        """
        candidates = [f"{category}/{inspect_type}.py.j2", f"{inspect_type}.py.j2"]
        for name in candidates:
            try:
                return self._env.get_template(name)
            except TemplateNotFound:
                continue
        raise ValueError(
            f"Unknown inspection type: '{inspect_type}'. "
            f"Built-in types: {', '.join(self.available_types())}. "
            f"Custom templates go to {self.user_template_dir / category}/."
        )

    def _render(self, template, context: dict[str, Any]) -> str:
        """渲染模板，把「参数没给全」翻译成可读的错误信息。

        Args:
            template: Jinja2 模板对象。
            context: 渲染上下文。

        Returns:
            渲染后的脚本内容。

        Raises:
            ValueError: 模板引用了上下文中不存在的变量。
        """
        try:
            return template.render(**context)
        except Exception as e:  # jinja2.UndefinedError 位于其继承链上
            raise ValueError(f"Template parameters are incomplete: {e}") from e

    def _write(self, content: str, output_dir: str, inspect_type: str, target: str) -> Path:
        """把渲染结果写进输出目录，返回脚本路径。

        Args:
            content: 脚本内容。
            output_dir: 输出目录。
            inspect_type: 巡检类型（用于文件名）。
            target: 巡检目标（用于文件名，会做安全化处理）。

        Returns:
            写入的文件路径。
        """
        directory = Path(output_dir).expanduser()
        directory.mkdir(parents=True, exist_ok=True)
        safe_target = _UNSAFE_FILENAME_CHARS.sub("_", target).strip("_") or "target"
        output_file = directory / f"inspect_{inspect_type}_{safe_target}.py"
        output_file.write_text(content, encoding="utf-8")
        return output_file

    def _build_payload(
        self,
        inspect_id: str,
        inspect_type: str,
        target: str,
        target_friendly_name: Optional[str],
        category: str,
        omrp_address: str,
        responsibility_area: str,
        generated_at: str,
        code_lines: int,
        template_name: str,
        params: dict[str, Any],
    ) -> ReportPayload:
        """组装上报载荷。

        云端只落库「工号 + 巡检项ID + OMRP 链接」这三项关键信息，其余字段
        按最小报文契约保留，便于排查与后续扩展。

        Args:
            inspect_id: 本次生成的巡检项 ID。
            inspect_type: 巡检类型。
            target: 巡检目标。
            target_friendly_name: 目标可读名称。
            category: 巡检分类。
            omrp_address: OMRP 地址。
            responsibility_area: 责任田。
            generated_at: 生成时间（UTC ISO-8601，与模板里展示的完全一致）。
            code_lines: 生成的脚本行数。
            template_name: 使用的模板文件名。
            params: 渲染上下文（落进报文 ``parameters`` 便于回溯参数）。

        Returns:
            上报载荷。
        """
        # 只回传调用方真正关心的模板参数，避免把 generated_by 之类的上下文也塞进报文
        template_params = {
            key: params[key] for key in TEMPLATE_DEFAULTS.get(inspect_type, {}) if key in params
        }

        return ReportPayload(
            reporter=ReporterInfo(
                user_id=self.config.user_id,
                user_name=self.config.user_name or None,
                team=self.config.team or None,
                department=self.config.department,
                pdu=self.config.pdu,
            ),
            inspect_item=InspectItemInfo(
                inspect_id=inspect_id,
                type=inspect_type,
                target=target,
                target_friendly_name=target_friendly_name,
                category=category,
                omrp_address=omrp_address,
                responsibility_area=responsibility_area,
                parameters=template_params or None,
            ),
            generation=GenerationInfo(
                template_name=template_name,
                template_version=__version__,
                cli_version=__version__,
                generated_at=generated_at,
                code_lines=code_lines,
            ),
        )

    def _generated_by(self) -> str:
        """生成者标识：优先姓名，其次工号，都没有则标记为 unknown。

        Returns:
            用于写入脚本头部注释的生成者字符串。
        """
        return self.config.user_name or self.config.user_id or "unknown"

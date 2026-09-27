"""数据模型 — 上报请求与响应的结构定义。"""

import uuid
from datetime import datetime, timezone
from typing import Optional

from pydantic import BaseModel, ConfigDict, Field


class ReporterInfo(BaseModel):
    """上报者信息。"""

    user_id: str
    user_name: Optional[str] = None
    team: Optional[str] = None
    department: str
    pdu: str


class InspectItemInfo(BaseModel):
    """巡检项信息。"""

    inspect_id: str
    type: str
    target: str
    target_friendly_name: Optional[str] = None
    category: str
    omrp_address: str
    responsibility_area: str
    parameters: Optional[dict] = None


class GenerationInfo(BaseModel):
    """生成元信息。"""

    template_name: Optional[str] = None
    template_version: Optional[str] = None
    cli_version: str = "2.0.1"
    generated_at: str = Field(default_factory=lambda: datetime.now(timezone.utc).isoformat())
    source_ip: Optional[str] = None
    hostname: Optional[str] = None
    code_lines: int = Field(ge=0)


class ReportPayload(BaseModel):
    """上报请求体（与设计文档 5.2.1 完全一致）。"""

    # Pydantic v2 写法：类内 model_config 取代 v1 的 class Config。
    # populate_by_name 让「按字段名」与「按 alias（inspectItem）」两种构造方式都能用。
    model_config = ConfigDict(populate_by_name=True)

    reporter: ReporterInfo
    inspect_item: InspectItemInfo = Field(alias="inspectItem")
    generation: GenerationInfo


class ReportResponse(BaseModel):
    """上报响应。"""

    code: int
    message: str
    data: Optional[dict] = None


class BatchReportRequest(BaseModel):
    """批量上报请求。"""

    reports: list[ReportPayload]


class BatchReportResponse(BaseModel):
    """批量上报响应。"""

    code: int
    message: str
    data: Optional[dict] = None


def generate_inspect_id() -> str:
    """生成巡检项唯一 ID: insp-YYYYMMDD-xxx"""
    today = datetime.now().strftime("%Y%m%d")
    suffix = uuid.uuid4().hex[:8]
    return f"insp-{today}-{suffix}"


def generate_request_id() -> str:
    """生成请求追踪 ID（幂等键）: req-YYYYMMDD-xxx"""
    today = datetime.now().strftime("%Y%m%d")
    suffix = uuid.uuid4().hex[:8]
    return f"req-{today}-{suffix}"

"""CLI 命令行入口 — 巡检项生成工具。

用法示例:
    inspect-cli generate --type disk_usage --target web-01 --category infrastructure \
        --omrp http://10.0.1.50:8080 --responsibility zhang.san

    inspect-cli config init           # 初始化配置
    inspect-cli config show           # 查看配置
    inspect-cli flush                 # 批量补传离线数据
    inspect-cli login --token <xxx>   # 设置 API Token
"""

import logging
import sys
from pathlib import Path

import click

from .config import load_config, save_credentials, Config
from .codegen import CodeGenerator
from .reporter import Reporter

logging.basicConfig(
    level=logging.INFO,
    format="[inspect-cli] %(levelname)s %(message)s",
)
logger = logging.getLogger(__name__)


@click.group()
@click.version_option(version="2.0.1", prog_name="inspect-cli")
@click.option("--config", "-c", "config_path", help="配置文件路径")
@click.option("--verbose", "-v", is_flag=True, help="详细输出")
@click.pass_context
def main(ctx, config_path, verbose):
    """巡检项生成与上报工具 — 地端子系统。

    用于生成标准化的巡检 Python 脚本，并在生成过程中向云端上报统计数据。
    """
    if verbose:
        logging.getLogger().setLevel(logging.DEBUG)

    ctx.ensure_object(dict)
    ctx.obj["config"] = load_config(config_path)


@main.command()
@click.option("--type", "-t", "inspect_type", required=True, help="巡检类型 (如 disk_usage, port_check)")
@click.option("--target", required=True, help="巡检目标 (主机名/服务名)")
@click.option("--category", "-C", required=True,
              type=click.Choice(["infrastructure", "application", "database",
                                  "middleware", "network", "security", "custom"]),
              help="巡检分类")
@click.option("--omrp", required=True, help="OMRP 地址 (运维管理资源平台 URL)")
@click.option("--responsibility", required=True, help="责任田 (负责人 user_id)")
@click.option("--target-name", help="目标友好名称")
@click.option("--threshold", type=int, help="阈值参数")
@click.option("--mount-point", default="/", help="挂载点 (磁盘巡检)")
@click.option("--port", type=int, help="端口号 (端口巡检)")
@click.option("--output", "-o", default="./inspects", help="输出目录")
@click.option("--no-report", is_flag=True, help="跳过上报（仅生成代码）")
@click.option("--offline", is_flag=True, help="强制离线模式")
@click.pass_context
def generate(ctx, inspect_type, target, category, omrp, responsibility,
             target_name, threshold, mount_point, port, output, no_report, offline):
    """生成巡检 Python 脚本并上报云端统计。

    \b
    示例:
      inspect-cli generate --type disk_usage --target web-server-01 \
          --category infrastructure --omrp http://10.0.1.50:8080 \
          --responsibility zhang.san --threshold 80
    """
    config: Config = ctx.obj["config"]

    # 构建参数
    params = {}
    if threshold is not None:
        params["threshold"] = threshold
    if mount_point != "/" or inspect_type in ("disk_usage",):
        params["mount_point"] = mount_point
    if port is not None:
        params["port"] = port

    # 生成代码
    click.echo("[inspect-cli] Generating...")
    generator = CodeGenerator(config)

    try:
        result = generator.generate(
            inspect_type=inspect_type,
            target=target,
            category=category,
            omrp_address=omrp,
            responsibility_area=responsibility,
            params=params,
            output_dir=output,
            target_friendly_name=target_name,
        )
    except Exception as e:
        click.echo(f"[inspect-cli] {click.style('ERROR', fg='red')} Generation failed: {e}", err=True)
        sys.exit(1)

    click.echo(f"[inspect-cli] {click.style('OK', fg='green')} "
               f"Generated: {result['output_file']} ({result['code_lines']} lines)")

    # 上报
    if no_report:
        click.echo("[inspect-cli] Report skipped (--no-report)")
        return

    if offline or not config.report_enabled:
        click.echo("[inspect-cli] Offline mode: data cached in the local queue")
        return

    click.echo("[inspect-cli] Reporting...")
    reporter = Reporter(config)
    report_response = reporter.report(result["report_payload"])

    if report_response.code == 0:
        data = report_response.data or {}
        click.echo(f"[inspect-cli] {click.style('OK', fg='green')} "
                   f"Reported to cloud stats (track_id: {data.get('track_id', '?')})")
    elif report_response.code == -1:
        click.echo(f"[inspect-cli] {click.style('WARN', fg='yellow')} "
                   f"Report failed, data cached in the offline queue")
    else:
        click.echo(f"[inspect-cli] {click.style('ERROR', fg='red')} "
                   f"Report failed: {report_response.message}")


@main.command()
@click.pass_context
def flush(ctx):
    """批量补传离线队列中的所有待上报数据。"""
    config: Config = ctx.obj["config"]
    reporter = Reporter(config)

    from .offline import OfflineQueue
    queue = OfflineQueue(config)
    count = queue.count_pending()

    if count == 0:
        click.echo("[inspect-cli] Offline queue is empty")
        return

    click.echo(f"[inspect-cli] Flushing {count} offline entries...")
    result = reporter.flush_offline()

    click.echo(f"[inspect-cli] {click.style('OK', fg='green')} "
               f"Flush finished: total={result['total']}, success={result['success']}, "
               f"failed={result['failed']}")


@main.group()
def config_cmd():
    """配置管理。"""
    pass


@config_cmd.command("init")
@click.option("--cloud-url", prompt="云端 API 地址", default="http://localhost:8080")
@click.option("--client-id", prompt="客户端 ID")
@click.option("--client-name", prompt="客户端名称")
@click.option("--user-id", prompt="用户 ID")
@click.option("--user-name", prompt="用户姓名")
@click.option("--team", prompt="团队", default="")
@click.option("--department", prompt="部门")
@click.option("--pdu", prompt="PDU")
def config_init(cloud_url, client_id, client_name, user_id, user_name, team, department, pdu):
    """初始化配置文件。"""
    from .config import CONFIG_DIR, CONFIG_FILE
    import json

    CONFIG_DIR.mkdir(parents=True, exist_ok=True)

    config_data = {
        "cloud_url": cloud_url,
        "client_id": client_id,
        "client_name": client_name,
        "user_id": user_id,
        "user_name": user_name,
        "team": team,
        "department": department,
        "pdu": pdu,
        "report_enabled": True,
        "offline_enabled": True,
    }

    with open(CONFIG_FILE, "w", encoding="utf-8") as f:
        json.dump(config_data, f, indent=2, ensure_ascii=False)

    click.echo(f"[inspect-cli] {click.style('OK', fg='green')} Configuration saved to {CONFIG_FILE}")


@config_cmd.command("show")
@click.pass_context
def config_show(ctx):
    """查看当前配置。"""
    config: Config = ctx.obj["config"]
    click.echo(f"cloud url:     {config.cloud_url}")
    click.echo(f"client id:     {config.client_id}")
    click.echo(f"user id:       {config.user_id}")
    click.echo(f"user name:     {config.user_name}")
    click.echo(f"team:          {config.team}")
    click.echo(f"department:    {config.department}")
    click.echo(f"pdu:           {config.pdu}")
    click.echo(f"report:        {'enabled' if config.report_enabled else 'disabled'}")
    click.echo(f"offline mode:  {'enabled' if config.offline_enabled else 'disabled'}")
    click.echo(f"api token:     {'set' if config.api_token else 'not set'}")

    from .offline import OfflineQueue
    queue = OfflineQueue(config)
    click.echo(f"offline queue: {queue.count_pending()} entries pending")


@main.command()
@click.option("--token", "-t", required=True, help="API Token")
def login(token):
    """设置 API Token。"""
    save_credentials({"access_token": token, "token_type": "Bearer"})
    click.echo(f"[inspect-cli] {click.style('OK', fg='green')} Token saved")


@main.command()
@click.argument("template_name")
@click.option("--type", "-t", "inspect_type", required=True)
@click.option("--category", "-C", required=True)
def add_template(template_name, inspect_type, category):
    """添加自定义巡检模板。

    从标准输入读取模板内容，保存为指定名称的模板文件。
    """
    template_dir = Path.home() / ".inspect-cli" / "templates" / category
    template_dir.mkdir(parents=True, exist_ok=True)

    filename = f"{inspect_type}.py.j2"
    filepath = template_dir / filename

    click.echo(f"Enter the {inspect_type} inspection template content (Ctrl+D to finish):")
    content = sys.stdin.read()

    with open(filepath, "w", encoding="utf-8") as f:
        f.write(content)

    click.echo(f"[inspect-cli] {click.style('OK', fg='green')} Template saved: {filepath}")


if __name__ == "__main__":
    main()

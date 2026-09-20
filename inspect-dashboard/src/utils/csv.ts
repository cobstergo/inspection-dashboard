/**
 * 导出 CSV 文件并触发浏览器下载。
 *
 * 与 demo 一致：内容前加 UTF-8 BOM，保证 Excel 打开时不出现中文乱码；
 * 含逗号、引号或换行的字段按 RFC 4180 用双引号包裹并转义。
 *
 * @param filename 下载文件名（含 .csv 后缀）
 * @param header   表头
 * @param rows     数据行，按表头顺序排列
 */
export function downloadCsv(
  filename: string,
  header: string[],
  rows: (string | number | null | undefined)[][],
): void {
  const esc = (v: string | number | null | undefined) => {
    const s = v === null || v === undefined ? '' : String(v);
    return /[",\n]/.test(s) ? `"${s.replace(/"/g, '""')}"` : s;
  };
  const content = `\uFEFF${[header, ...rows].map((r) => r.map(esc).join(',')).join('\r\n')}`;
  const blob = new Blob([content], { type: 'text/csv;charset=utf-8' });
  const url = URL.createObjectURL(blob);
  const a = document.createElement('a');
  a.href = url;
  a.download = filename;
  a.click();
  URL.revokeObjectURL(url);
}

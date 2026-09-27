package com.inspectstats.common;

/**
 * 落库用的领域取值。
 *
 * <p>这些字符串会直接写进数据库列，并且被页面、文档与 SQL 脚本引用，属于**对外契约**。
 * 散在各处的字面量一旦拼错（例如 {@code "unregisterd"}），不会报错，只会让看板少几行数据
 * —— 这类问题极难排查。集中成常量后，编译期就能挡住拼写错误。</p>
 *
 * <p><b>改动这里要同步三处</b>：数据库里已有的数据、{@code docs/巡检统计数据库设计.md}
 * 的字段说明、以及前端对取值的中文映射。</p>
 */
public final class InspectVocabulary {

    /** 提交类型：该巡检项的**首次**提交（看板「季度巡检项统计」统计的就是它）。 */
    public static final String SUBMIT_TYPE_NEW = "新增";

    /** 提交类型：该巡检项的后续提交。 */
    public static final String SUBMIT_TYPE_UPDATE = "更新";

    /**
     * 巡检项状态：上报时目录里没有该巡检项，自动登记的**占位记录**。
     *
     * <p>待人工或主数据补全模块、产品类型等字段，可用
     * {@code SELECT * FROM insp_item WHERE status = 'unregistered'} 挑出来。</p>
     */
    public static final String ITEM_STATUS_UNREGISTERED = "unregistered";

    /** 版本占位：上报报文没带 {@code template_version} 时写入，保证列有值。 */
    public static final String VERSION_UNKNOWN = "unknown";

    private InspectVocabulary() {}
}

package com.inspectstats.common;

import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.OptionalDouble;
import java.util.OptionalInt;

/**
 * MyBatis 结果行的取值助手。
 *
 * <p>看板的查询全部返回 {@code List<Map<String, Object>>}，取值时有两类坑：</p>
 * <ol>
 *   <li><b>行与列都可能是空的</b> —— MyBatis 的 selectOne 无匹配行时返回 null，
 *       聚合列也可能是 NULL；</li>
 *   <li><b>同一个列在不同数据库里类型不同</b> —— PostgreSQL 的 {@code COUNT}
 *       返回 BigInteger，SQLite 返回 Integer，直接强转会 ClassCastException。</li>
 * </ol>
 *
 * <p>本类把这两件事收口到一处，并提供三种语义明确的取法：</p>
 * <ul>
 *   <li>{@link #optStr} / {@link #optInt} / {@link #optDouble} —— 普通列：
 *       「缺失」与「0 / 空串」是两回事，用 {@link Optional} / {@link OptionalInt} /
 *       {@link OptionalDouble} 表达缺失（数值列用原始类型版本，免去装箱）；</li>
 *   <li>{@link #intOrNull} / {@link #doubleOrNull} —— DTO 字段边界：把「缺失」装箱成
 *       {@code null}，因为 JSON 契约里必须有 null；</li>
 *   <li>{@link #longOrZero} —— 聚合计数：COUNT 永远不会是 NULL，缺失即按 0 处理。</li>
 * </ul>
 *
 * <p>此前这两个服务各自维护了一份同名私有方法（{@code optValue}/{@code mapLong}），
 * 行为已经开始漂移，这里统一。</p>
 */
public final class RowValues {
    private RowValues() {}

    /**
     * 取一行里的某一列；行缺失或列为 null 都折叠成 {@link Optional#empty()}。
     *
     * @param row 结果行，可为 null
     * @param key 列名（与 SQL 的别名一致）
     * @return 列值；没有值时返回 {@link Optional#empty()}
     */
    public static Optional<Object> opt(Map<String, Object> row, String key) {
        return Optional.ofNullable(row).map(r -> r.get(key)).filter(Objects::nonNull);
    }

    /**
     * 取文本列；缺失返回 {@link Optional#empty()}，不返回空串。
     *
     * @param row 结果行，可为 null
     * @param key 列名
     * @return 列值的字符串形式；没有值时返回 {@link Optional#empty()}
     */
    public static Optional<String> optStr(Map<String, Object> row, String key) {
        return opt(row, key).map(Object::toString);
    }

    /**
     * 取整数列；缺失或非数值返回 {@link OptionalInt#empty()}。
     *
     * @param row 结果行，可为 null
     * @param key 列名
     * @return 整数值；没有值或类型不是数值时返回 {@link OptionalInt#empty()}
     */
    public static OptionalInt optInt(Map<String, Object> row, String key) {
        return optNumber(row, key).stream().mapToInt(Number::intValue).findFirst();
    }

    /**
     * 取小数列；缺失或非数值返回 {@link OptionalDouble#empty()}。
     *
     * <p><b>不要用 0 代替缺失</b>：运营指标里 0 表示「确实是 0」，缺失表示「未知」，
     * 前端对两者显示不同。</p>
     *
     * @param row 结果行，可为 null
     * @param key 列名
     * @return 小数值；没有值或类型不是数值时返回 {@link OptionalDouble#empty()}
     */
    public static OptionalDouble optDouble(Map<String, Object> row, String key) {
        return optNumber(row, key).stream().mapToDouble(Number::doubleValue).findFirst();
    }

    /**
     * 取整数列并装箱，缺失时给出 {@code null}。
     *
     * <p>专供 <b>DTO 字段</b>这类必须可空的边界：前端要靠 {@code null} 与 {@code 0} 的
     * 区别决定显示空白还是 0。需要区分「未知」与「0」时用 {@link #optInt}。</p>
     *
     * @param row 结果行，可为 null
     * @param key 列名
     * @return 装箱后的整数值；缺失时为 null
     */
    public static Integer intOrNull(Map<String, Object> row, String key) {
        OptionalInt value = optInt(row, key);
        return value.isPresent() ? value.getAsInt() : null;
    }

    /**
     * 取小数列并装箱，缺失时给出 {@code null}。
     *
     * <p>与 {@link #intOrNull} 同理，供 DTO 字段边界使用。</p>
     *
     * @param row 结果行，可为 null
     * @param key 列名
     * @return 装箱后的小数值；缺失时为 null
     */
    public static Double doubleOrNull(Map<String, Object> row, String key) {
        OptionalDouble value = optDouble(row, key);
        return value.isPresent() ? value.getAsDouble() : null;
    }

    /**
     * 取聚合计数列；缺失或非数值按 0 处理。
     *
     * @param row 结果行，可为 null
     * @param key 列名
     * @return 计数值；缺失时为 0
     */
    public static long longOrZero(Map<String, Object> row, String key) {
        return optNumber(row, key).map(Number::longValue).orElse(0L);
    }

    /**
     * 取数值列，屏蔽两种数据库的类型差异。
     *
     * @param row 结果行，可为 null
     * @param key 列名
     * @return 数值；没有值或类型不是 {@link Number} 时返回 {@link Optional#empty()}
     */
    private static Optional<Number> optNumber(Map<String, Object> row, String key) {
        return opt(row, key).filter(Number.class::isInstance).map(Number.class::cast);
    }
}

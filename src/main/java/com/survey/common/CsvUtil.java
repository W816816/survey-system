package com.survey.common;

/**
 * CSV 转义与 BOM 写出（方案 §4.7 口径；验收 DM-14 / DM-20）。
 *
 * <p>规则：字段含 {@code ,} {@code "} {@code \r} {@code \n} 任一 → 整体用 {@code "} 包裹，
 * 内部 {@code "} 双写（RFC 4180）。文件头写 UTF-8 BOM，Excel 直接双击打开中文不乱码。
 */
public final class CsvUtil {

    /** UTF-8 BOM：Excel 靠它识别编码。 */
    public static final String BOM = "\uFEFF";

    private CsvUtil() {
    }

    /** 单字段转义；null 视为空串。 */
    public static String escape(String raw) {
        if (raw == null || raw.isEmpty()) {
            return "";
        }
        boolean needQuote = raw.indexOf(',') >= 0 || raw.indexOf('"') >= 0
                || raw.indexOf('\r') >= 0 || raw.indexOf('\n') >= 0;
        if (!needQuote) {
            return raw;
        }
        return '"' + raw.replace("\"", "\"\"") + '"';
    }

    /** 一行（自动补行尾 CRLF，Excel 兼容最好）。 */
    public static String row(String... fields) {
        StringBuilder builder = new StringBuilder();
        for (int index = 0; index < fields.length; index++) {
            if (index > 0) {
                builder.append(',');
            }
            builder.append(escape(fields[index]));
        }
        return builder.append("\r\n").toString();
    }
}

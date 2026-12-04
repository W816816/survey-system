package com.survey.common;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.Map;

/**
 * 读取 classpath:mapper/*.sql 里的参数化 SQL（方案 §2.2：SQL 集中放 resources/mapper，每条带注释）。
 *
 * <p>文件格式：以 {@code -- @语句名} 开头，到下一个 {@code -- @} 或文件结束为止为该条 SQL。
 * 这样评审时能把 SQL 与需求书 §7 的条款逐条对上，且不引 MyBatis（§1.2）。
 */
public final class SqlLoader {

    private static final Logger log = LoggerFactory.getLogger(SqlLoader.class);
    private static final String PREFIX = "mapper/";
    private static final String MARKER = "-- @";

    private static final Map<String, String> CACHE = new HashMap<>();

    private SqlLoader() {
    }

    /**
     * @param file   mapper 目录下的文件名，如 {@code user.sql}
     * @param id     语句名
     */
    public static String get(String file, String id) {
        String key = file + "#" + id;
        synchronized (CACHE) {
            if (!CACHE.containsKey(key)) {
                CACHE.put(key, load(file, id));
            }
            String sql = CACHE.get(key);
            if (sql == null || sql.trim().isEmpty()) {
                throw new IllegalStateException("SQL 未找到: " + key);
            }
            return sql;
        }
    }

    private static String load(String file, String id) {
        try (InputStream in = SqlLoader.class.getClassLoader().getResourceAsStream(PREFIX + file)) {
            if (in == null) {
                throw new IllegalStateException("缺少 SQL 资源文件: " + PREFIX + file);
            }
            Map<String, StringBuilder> statements = parse(read(in));
            StringBuilder builder = statements.get(id);
            return builder == null ? null : builder.toString().trim();
        } catch (IOException ex) {
            log.error("读取 SQL 资源失败: {}", file, ex);
            throw new IllegalStateException("读取 SQL 资源失败: " + file, ex);
        }
    }

    private static String read(InputStream in) throws IOException {
        StringBuilder text = new StringBuilder();
        try (BufferedReader reader = new BufferedReader(new InputStreamReader(in, StandardCharsets.UTF_8))) {
            String line;
            while ((line = reader.readLine()) != null) {
                text.append(line).append('\n');
            }
        }
        return text.toString();
    }

    private static Map<String, StringBuilder> parse(String text) {
        Map<String, StringBuilder> statements = new HashMap<>();
        String currentId = null;
        StringBuilder current = null;
        for (String line : text.split("\n")) {
            String trimmed = line.trim();
            if (trimmed.startsWith(MARKER)) {
                currentId = trimmed.substring(MARKER.length()).trim();
                current = new StringBuilder();
                statements.put(currentId, current);
                continue;
            }
            if (current != null) {
                // 语句体内的普通注释行丢弃，其余原样保留
                if (trimmed.startsWith("--")) {
                    continue;
                }
                current.append(line).append(' ');
            }
        }
        return statements;
    }
}

package com.survey.mapper;

import com.survey.common.SqlLoader;
import com.survey.model.do_.SysUser;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.jdbc.support.GeneratedKeyHolder;
import org.springframework.jdbc.support.KeyHolder;
import org.springframework.stereotype.Repository;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.LocalDateTime;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * sys_user 数据访问（方案 §2.2）：只用 NamedParameterJdbcTemplate，SQL 全在 resources/mapper/user.sql。
 */
@Repository
public class UserMapper {

    private static final String FILE = "user.sql";

    /** 允许的用户列表筛选列（白名单列名 + 命名参数，杜绝拼接注入，DM-19）。 */
    private static final Map<String, String> FILTERS = new LinkedHashMap<>();

    static {
        FILTERS.put("role", " AND role = :role");
        FILTERS.put("status", " AND status = :status");
        FILTERS.put("keyword", " AND username LIKE :keyword ESCAPE '\\\\'");
    }

    private final NamedParameterJdbcTemplate jdbc;

    @Autowired
    public UserMapper(NamedParameterJdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    private static final RowMapper<SysUser> MAPPER = new RowMapper<SysUser>() {
        @Override
        public SysUser mapRow(ResultSet rs, int rowNum) throws SQLException {
            SysUser user = new SysUser();
            user.setId(rs.getLong("id"));
            user.setUsername(rs.getString("username"));
            user.setPassword(rs.getString("password"));
            user.setRole(rs.getString("role"));
            user.setCanPublish(rs.getInt("can_publish"));
            user.setStatus(rs.getInt("status"));
            Timestamp createTime = rs.getTimestamp("create_time");
            if (createTime != null) {
                user.setCreateTime(createTime.toLocalDateTime());
            }
            return user;
        }
    };

    /** 用户列表专用 RowMapper：不读 password 列（BR-02、DM-16）。 */
    private static final RowMapper<SysUser> LIST_MAPPER = new RowMapper<SysUser>() {
        @Override
        public SysUser mapRow(ResultSet rs, int rowNum) throws SQLException {
            SysUser user = new SysUser();
            user.setId(rs.getLong("id"));
            user.setUsername(rs.getString("username"));
            user.setRole(rs.getString("role"));
            user.setCanPublish(rs.getInt("can_publish"));
            user.setStatus(rs.getInt("status"));
            Timestamp createTime = rs.getTimestamp("create_time");
            if (createTime != null) {
                user.setCreateTime(createTime.toLocalDateTime());
            }
            return user;
        }
    };

    public SysUser findByUsername(String username) {
        MapSqlParameterSource params = new MapSqlParameterSource("username", username);
        return jdbc.query(SqlLoader.get(FILE, "findByUsername"), params, MAPPER)
                .stream().findFirst().orElse(null);
    }

    public SysUser findById(long id) {
        MapSqlParameterSource params = new MapSqlParameterSource("id", id);
        return jdbc.query(SqlLoader.get(FILE, "findById"), params, MAPPER)
                .stream().findFirst().orElse(null);
    }

    public boolean existsByUsername(String username) {
        MapSqlParameterSource params = new MapSqlParameterSource("username", username);
        Long count = jdbc.queryForObject(SqlLoader.get(FILE, "countByUsername"), params, Long.class);
        return count != null && count > 0;
    }

    /**
     * 插入用户并回自增 id。
     *
     * <p>canPublish 由调用方显式传入（注册路径固定 0，见方案 §4.2），不依赖 DDL 默认值。
     */
    public long insert(SysUser user) {
        MapSqlParameterSource params = new MapSqlParameterSource()
                .addValue("username", user.getUsername())
                .addValue("password", user.getPassword())
                .addValue("role", user.getRole())
                .addValue("canPublish", user.getCanPublish())
                .addValue("status", user.getStatus());
        KeyHolder keyHolder = new GeneratedKeyHolder();
        jdbc.update(SqlLoader.get(FILE, "insert"), params, keyHolder, new String[]{"id"});
        Number key = keyHolder.getKey();
        if (key == null) {
            throw new IllegalStateException("插入 sys_user 未取回自增主键");
        }
        return key.longValue();
    }

    public int updatePassword(long id, String passwordHash) {
        MapSqlParameterSource params = new MapSqlParameterSource()
                .addValue("id", id)
                .addValue("password", passwordHash);
        return jdbc.update(SqlLoader.get(FILE, "updatePassword"), params);
    }

    public int updateStatus(long id, int status) {
        MapSqlParameterSource params = new MapSqlParameterSource()
                .addValue("id", id)
                .addValue("status", status);
        return jdbc.update(SqlLoader.get(FILE, "updateStatus"), params);
    }

    public int updateCanPublish(long id, int canPublish) {
        MapSqlParameterSource params = new MapSqlParameterSource()
                .addValue("id", id)
                .addValue("canPublish", canPublish);
        return jdbc.update(SqlLoader.get(FILE, "updateCanPublish"), params);
    }

    /** FR-17/DM-16：管理员用户分页列表（仅查询非密码列，过滤条件走白名单列名 + 命名参数）。 */
    public List<SysUser> list(Map<String, Object> filters, int limit, long offset) {
        MapSqlParameterSource params = buildParams(filters)
                .addValue("limit", limit)
                .addValue("offset", offset);
        String sql = SqlLoader.get(FILE, "listUsersWhere").replace("/*filters*/", filterSql(filters))
                + " " + SqlLoader.get(FILE, "listUsersOrder");
        return jdbc.query(sql, params, LIST_MAPPER);
    }

    /** FR-17/DM-16：用户列表总数（与 {@link #list} 共享同一套白名单过滤条件）。 */
    public long count(Map<String, Object> filters) {
        String sql = SqlLoader.get(FILE, "countUsersWhere").replace("/*filters*/", filterSql(filters));
        Long total = jdbc.queryForObject(sql, buildParams(filters), Long.class);
        return total == null ? 0L : total;
    }

    private static String filterSql(Map<String, Object> filters) {
        if (filters == null || filters.isEmpty()) {
            return "";
        }
        StringBuilder builder = new StringBuilder();
        for (Map.Entry<String, Object> entry : filters.entrySet()) {
            String fragment = FILTERS.get(entry.getKey());
            if (fragment != null && entry.getValue() != null) {
                builder.append(fragment);
            }
        }
        return builder.toString();
    }

    private static MapSqlParameterSource buildParams(Map<String, Object> filters) {
        MapSqlParameterSource params = new MapSqlParameterSource();
        if (filters != null) {
            for (Map.Entry<String, Object> entry : filters.entrySet()) {
                if (FILTERS.containsKey(entry.getKey()) && entry.getValue() != null) {
                    params.addValue(entry.getKey(), entry.getValue());
                }
            }
        }
        return params;
    }

    /** 供测试清理使用：按用户名删除（不影响业务代码路径）。 */
    public int deleteByUsername(String username) {
        return jdbc.update("DELETE FROM sys_user WHERE username = :username",
                new MapSqlParameterSource("username", username));
    }

    /** LocalDateTime 转换辅助（后续步骤同样使用）。 */
    public static Timestamp toTimestamp(LocalDateTime time) {
        return time == null ? null : Timestamp.valueOf(time);
    }
}

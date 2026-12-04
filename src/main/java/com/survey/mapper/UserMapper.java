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

/**
 * sys_user 数据访问（方案 §2.2）：只用 NamedParameterJdbcTemplate，SQL 全在 resources/mapper/user.sql。
 */
@Repository
public class UserMapper {

    private static final String FILE = "user.sql";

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

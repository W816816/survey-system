package com.survey.common;

/**
 * 状态值 / 题型 / 角色 / 错误码常量集中定义（方案 §2.2，需求书 §9 可维护性要求）。
 */
public final class Constants {

    private Constants() {
    }

    /* ---------- 会话属性名（方案 §1.3） ---------- */
    public static final String SESSION_UID = "uid";
    public static final String SESSION_ROLE = "role";
    public static final String SESSION_CAN_PUBLISH = "canPublish";

    /* ---------- 角色（sys_user.role，需求书 §6.1） ---------- */
    public static final String ROLE_ADMIN = "ADMIN";
    public static final String ROLE_USER = "USER";

    /* ---------- 账号状态（sys_user.status） ---------- */
    public static final int USER_STATUS_ENABLED = 1;
    public static final int USER_STATUS_DISABLED = 0;

    /* ---------- 发布能力位（sys_user.can_publish，方案 §4.2：注册显式写 0） ---------- */
    public static final int CAN_PUBLISH_NO = 0;
    public static final int CAN_PUBLISH_YES = 1;

    /* ---------- 题型（question.q_type，需求书 §6.3） ---------- */
    public static final String Q_TYPE_SINGLE = "SINGLE";
    public static final String Q_TYPE_MULTI = "MULTI";
    public static final String Q_TYPE_TEXT = "TEXT";

    /* ---------- 问卷状态机（survey.status，方案 §4.3、DM-10） ---------- */
    public static final int SURVEY_DRAFT = 0;
    public static final int SURVEY_PUBLISHED = 1;
    public static final int SURVEY_CLOSED = 2;

    /* ---------- 逻辑删除位 ---------- */
    public static final int NOT_DELETED = 0;
    public static final int DELETED = 1;

    /* ---------- 账号密码规则（方案 §4.6） ---------- */
    public static final int USERNAME_MIN = 3;
    public static final int USERNAME_MAX = 50;
    public static final int PASSWORD_MIN = 8;
    public static final int PASSWORD_MAX = 32;
    public static final int LOGIN_FAIL_LIMIT = 5;
    public static final long LOGIN_LOCK_MILLIS = 10 * 60 * 1000L;

    /* ---------- 分页默认值（需求书 FR-02） ---------- */
    public static final int DEFAULT_PAGE = 1;
    public static final int DEFAULT_SIZE = 10;
    public static final int MAX_SIZE = 100;

    /* ---------- 填空题上限（方案 §4.5：500 字 < VARCHAR(1000)） ---------- */
    public static final int TEXT_ANSWER_MAX = 500;
    public static final int SURVEY_TITLE_MAX = 100;
}

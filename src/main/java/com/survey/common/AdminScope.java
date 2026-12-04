package com.survey.common;

/**
 * 管理端数据来源口径（方案 §4.1、§6.2 末行；验收 DM-17 的 /my-admin 部分）。
 *
 * <p>{@code ADMIN}：来自 {@code /api/admin/**}，只有 ADMIN 能进（AdminInterceptor 已挡），可管理<b>全部</b>问卷；
 * {@code MINE}：来自 {@code /api/my-admin/**}，can_publish 用户的入口，任何读写都必须附加
 * {@code creator_id = 当前用户} 条件——归属校验写在 service 层，越权一律 40401（不让越权者确认问卷存在）。
 *
 * <p>两个前缀复用同一套 service 方法，靠本枚举区分范围，避免把管理端逻辑抄两遍。
 */
public enum AdminScope {

    ADMIN,
    MINE;

    /**
     * 该范围下取问卷是否强制按创建人过滤。
     *
     * @param operatorUid 当前登录用户 uid（ADMIN 时也传，只是不参与过滤）
     * @return MINE 返回真正的创建人 uid；ADMIN 返回 {@code null} 表示「不按创建人过滤」
     */
    public Long creatorFilter(long operatorUid) {
        return this == MINE ? operatorUid : null;
    }
}

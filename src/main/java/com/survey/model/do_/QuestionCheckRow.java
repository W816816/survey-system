package com.survey.model.do_;

/**
 * 发布校验用的题目快照（方案 DM-09 / BR-04）：只取判定所需的四列，一次 SQL 带回，不做逐题查询。
 *
 * <p>{@code optionCount} 是<b>未逻辑删除</b>的选项数——§4.3 下被逻辑删除的选项不再算数，
 * 否则「把 3 个选项删到只剩 1 个」的选择题会被误判为可发布。
 */
public class QuestionCheckRow {

    private long id;
    private int type;
    private String title;
    private int optionCount;
    /** 题目序号：校验失败信息里要指认「第几题」，否则用户面对 5 道题得逐个试。 */
    private int sortOrder;

    public long getId() {
        return id;
    }

    public void setId(long id) {
        this.id = id;
    }

    public int getType() {
        return type;
    }

    public void setType(int type) {
        this.type = type;
    }

    public String getTitle() {
        return title;
    }

    public void setTitle(String title) {
        this.title = title;
    }

    public int getOptionCount() {
        return optionCount;
    }

    public void setOptionCount(int optionCount) {
        this.optionCount = optionCount;
    }

    public int getSortOrder() {
        return sortOrder;
    }

    public void setSortOrder(int sortOrder) {
        this.sortOrder = sortOrder;
    }
}

package com.survey.model.vo;

/**
 * 选项统计项（方案 §4.9、§6.2、§9 第 6 步；验收 DM-15）。
 *
 * <p>{@code percent} 的分母恒为该问卷的有效答卷数（BR-12），保留 1 位小数；
 * 若选项已被逻辑删除但仍被历史有效答卷引用，{@code deleted} 为 true 且 {@code content} 已追加「（已删除）」标注（§4.3）。
 */
public class StatOptionVO {

    private Long optionId;
    private String content;
    private int sortOrder;
    private boolean deleted;
    private int count;
    private double percent;

    public Long getOptionId() {
        return optionId;
    }

    public void setOptionId(Long optionId) {
        this.optionId = optionId;
    }

    public String getContent() {
        return content;
    }

    public void setContent(String content) {
        this.content = content;
    }

    public int getSortOrder() {
        return sortOrder;
    }

    public void setSortOrder(int sortOrder) {
        this.sortOrder = sortOrder;
    }

    public boolean isDeleted() {
        return deleted;
    }

    public void setDeleted(boolean deleted) {
        this.deleted = deleted;
    }

    public int getCount() {
        return count;
    }

    public void setCount(int count) {
        this.count = count;
    }

    public double getPercent() {
        return percent;
    }

    public void setPercent(double percent) {
        this.percent = percent;
    }
}

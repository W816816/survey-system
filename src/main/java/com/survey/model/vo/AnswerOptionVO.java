package com.survey.model.vo;

/**
 * 回看页的单个选项：{@code chosen} 标记答卷人当时是否选中（FR-14 的还原能力）。
 *
 * <p>选项本身来自 question_option（含逻辑删除的行），文案按原样还原，不重排。
 */
public class AnswerOptionVO {

    private Long id;
    private String content;
    private boolean chosen;

    public AnswerOptionVO() {
    }

    public AnswerOptionVO(Long id, String content, boolean chosen) {
        this.id = id;
        this.content = content;
        this.chosen = chosen;
    }

    public Long getId() {
        return id;
    }

    public void setId(Long id) {
        this.id = id;
    }

    public String getContent() {
        return content;
    }

    public void setContent(String content) {
        this.content = content;
    }

    public boolean isChosen() {
        return chosen;
    }

    public void setChosen(boolean chosen) {
        this.chosen = chosen;
    }
}

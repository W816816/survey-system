package com.survey.model.vo;

/**
 * 选项呈现体（FR-03/FR-04）：只出 id 与文案，顺序由 SQL 的 sort_order 决定。
 *
 * <p>前端渲染 radio/checkbox 时用 {@code label = A/B/C/D}（按下标推），不入库。
 */
public class OptionVO {

    private Long id;
    private String content;

    public OptionVO() {
    }

    public OptionVO(Long id, String content) {
        this.id = id;
        this.content = content;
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
}

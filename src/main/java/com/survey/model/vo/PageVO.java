package com.survey.model.vo;

import java.util.List;

/**
 * 分页返回体（方案 §6.1 的 {@code Page<T>}）：前台列表与后续管理端列表共用。
 *
 * <p>total 为满足过滤条件的总行数（不是本页条数），前端 el-pagination 需要它算页数。
 */
public class PageVO<T> {

    private List<T> list;
    private long total;
    private int page;
    private int size;

    public PageVO() {
    }

    public PageVO(List<T> list, long total, int page, int size) {
        this.list = list;
        this.total = total;
        this.page = page;
        this.size = size;
    }

    public List<T> getList() {
        return list;
    }

    public void setList(List<T> list) {
        this.list = list;
    }

    public long getTotal() {
        return total;
    }

    public void setTotal(long total) {
        this.total = total;
    }

    public int getPage() {
        return page;
    }

    public void setPage(int page) {
        this.page = page;
    }

    public int getSize() {
        return size;
    }

    public void setSize(int size) {
        this.size = size;
    }
}

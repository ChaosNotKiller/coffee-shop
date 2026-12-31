package com.xingchen.coffeeshop.common;

import java.util.List;

//{ "code": 0, "msg": "ok", "data": { "total": 8, "list": [ ... ] } }

public class PageResult<T> {

    private long total;
    private List<T> list;

    public PageResult() {
    }

    public PageResult(long total, List<T> list) {
        this.total = total;
        this.list = list;
    }

    public static int offset(int page, int size) {
        if (page < 1 || size < 1 || (long) (page - 1) * size > Integer.MAX_VALUE) {
            throw new BizException("页码和每页数量必须为正整数，页码不能过大");
        }
        return (page - 1) * size;
    }

    public static <T> PageResult<T> of(long total, List<T> list) {
        return new PageResult<>(total, list);
    }

    public long getTotal() {
        return total;
    }

    public void setTotal(long total) {
        this.total = total;
    }

    public List<T> getList() {
        return list;
    }

    public void setList(List<T> list) {
        this.list = list;
    }


}
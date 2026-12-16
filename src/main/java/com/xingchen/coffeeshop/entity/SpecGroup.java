package com.xingchen.coffeeshop.entity;


import java.util.ArrayList;

import java.util.List;

public class SpecGroup {

    private Long id;
    private String code;
    private String name;
    private Integer sort;
    private List<SpecOption> options = new ArrayList<>();

    public Long getId() {
        return id;
    }

    public void setId(Long id) {
        this.id = id;
    }

    public String getCode() {
        return code;
    }

    public void setCode(String code) {
        this.code = code;
    }

    public String getName() {
        return name;
    }

    public void setName(String name) {
        this.name = name;
    }

    public Integer getSort() {
        return sort;
    }

    public void setSort(Integer sort) {
        this.sort = sort;
    }

    public List<SpecOption> getOptions() {
        return options;
    }

    public void setOptions(List<SpecOption> options) {
        this.options = options;
    }
}

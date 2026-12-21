package com.xingchen.coffeeshop.dto;

import java.util.List;

public class OrderCreateRequest {

    private String remark;
    private List<Item> items;

    public String getRemark() {
        return remark;
    }

    public void setRemark(String remark) {
        this.remark = remark;
    }

    public List<Item> getItems() {
        return items;
    }

    public void setItems(List<Item> items) {
        this.items = items;
    }

    public static class Item {

        private Long productId;
        private Integer quantity;
        private List<Long> specOptionIds;

        public Long getProductId() {
            return productId;
        }

        public void setProductId(Long productId) {
            this.productId = productId;
        }

        public Integer getQuantity() {
            return quantity;
        }

        public void setQuantity(Integer quantity) {
            this.quantity = quantity;
        }

        public List<Long> getSpecOptionIds() {
            return specOptionIds;
        }

        public void setSpecOptionIds(List<Long> specOptionIds) {
            this.specOptionIds = specOptionIds;
        }
    }
}

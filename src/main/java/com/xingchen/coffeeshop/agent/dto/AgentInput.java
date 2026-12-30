package com.xingchen.coffeeshop.agent.dto;

import com.xingchen.coffeeshop.common.BizException;
import com.xingchen.coffeeshop.dto.OrderCreateRequest;
import tools.jackson.databind.JsonNode;

import java.util.ArrayList;
import java.util.List;

public class AgentInput {
    public static String text(JsonNode field, String name, int max) {
        if (field.isMissingNode() || field.isNull()) {
            return "";
        }
        if (!field.isString()) {
            throw new BizException(name + "必须是文本");
        }
        String value = field.asString().strip();
        if (value.codePointCount(0, value.length()) > max) {
            throw new BizException(name + "不能超过 " + max + " 字");
        }
        return value;
    }

    //防止传1.5 0 3号商品 sql报错 传超大额单

    public static long positive(JsonNode value, String name) {
        if (!value.isIntegralNumber() || !value.canConvertToLong() || value.longValue() < 1) {
            throw new BizException(name + "必须是正整数");
        }
        return value.longValue();
    }

    public static OrderCreateRequest order(JsonNode body) {
        if (body == null || !body.path("items").isArray()
                || body.path("items").isEmpty() || body.path("items").size() > 20) {
            throw new BizException("请提供 1~20 条商品明细");
        }
        OrderCreateRequest request = new OrderCreateRequest();
        request.setRemark(text(body.path("remark"), "备注", 255));
        List<OrderCreateRequest.Item> items = new ArrayList<>();
        for (JsonNode line : body.path("items")) {
            OrderCreateRequest.Item item = new OrderCreateRequest.Item();
            item.setProductId(positive(line.path("productId"), "商品 ID"));
            long quantity = positive(line.path("quantity"), "数量");
            if (quantity > 99) {
                throw new BizException("数量必须在 1~99 之间");
            }
            item.setQuantity((int) quantity);
            JsonNode options = line.path("specOptionIds");
            if (!options.isMissingNode() && (!options.isArray() || options.size() > 100)) {
                throw new BizException("规格选项必须是 ID 数组，最多 100 项");
            }
            List<Long> ids = new ArrayList<>();
            for (JsonNode option : options) {
                ids.add(positive(option, "规格 ID"));
            }
            item.setSpecOptionIds(ids);
            items.add(item);
        }
        request.setItems(items);
        return request;
    }

}

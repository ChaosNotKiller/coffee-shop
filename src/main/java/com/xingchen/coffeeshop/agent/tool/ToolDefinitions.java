package com.xingchen.coffeeshop.agent.tool;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

public class ToolDefinitions {
    private static final List<String> CUSTOMER = List.of("search_products", "get_product_specs",
            "get_my_orders", "get_my_order_detail", "prepare_order");
    private static final List<String> READ_ONLY = List.of("search_products", "get_product_specs",
            "query_orders", "get_order_detail");
    static final List<String> STAFF_STATUSES = List.of("PAID", "MAKING", "DONE");
    static final List<String> ALL_STATUSES = List.of("UNPAID", "PAID", "MAKING", "DONE", "CANCELLED");

    public static List<String> allowed(String role) {
        if ("CUSTOMER".equals(role)) {
            return CUSTOMER;
        }
        if ("STAFF".equals(role) || "ADMIN".equals(role)) {
            return READ_ONLY;
        }
        return List.of();
    }

    private static final Map<String, Object> ID = Map.of("type", "integer", "minimum", 1);
    private static final Map<String, Object> SIZE = Map.of("type", "integer", "minimum", 1, "maximum", 20);
    private static final Map<String, Object> KEYWORD = Map.of("type", "string", "maxLength", 80);

    public static List<Map<String, Object>> forRole(String role) {
        List<Map<String, Object>> tools = new ArrayList<>();
        boolean staff = "STAFF".equals(role);
        Map<String, Object> status = Map.of("type", "string", "enum", staff ? STAFF_STATUSES : ALL_STATUSES);
        for (String name : allowed(role)) {
            switch (name) {
                case "search_products" -> tools.add(function(name, "查询在售菜单。只按商品名片段或已知分类筛选。多款、预算或不确定分类时用 size=20 查全，再选符合条件的商品。",
                        Map.of("keyword", KEYWORD, "category", KEYWORD, "categoryId", ID, "size", SIZE)));
                case "get_product_specs" -> tools.add(function(name, "只查询规格和加价，不生成草稿。信息完整后必须再调用 prepare_order。",
                        Map.of("productId", ID), "productId"));
                case "get_my_orders" -> tools.add(function(name, "查询当前顾客自己的订单，默认按最新排列",
                        Map.of("status", status, "page", ID, "size", SIZE)));
                case "get_my_order_detail", "get_order_detail" -> tools.add(function(name,
                        "按订单 ID 查询权限内的订单明细", Map.of("orderId", ID), "orderId"));
                case "query_orders" -> {
                    if (staff) {
                        tools.add(function(name, "查询店员看板，默认 PAID；每次查一种状态",
                                Map.of("status", status, "size", SIZE)));
                    } else {
                        tools.add(function(name, "管理员按状态或日期分页查订单，日期格式 yyyy-MM-dd",
                                Map.of("status", status, "date", Map.of("type", "string"),
                                        "page", ID, "size", SIZE)));
                    }
                }
                case "prepare_order" -> {
                    Map<String, Object> line = object(Map.of(
                                    "productId", ID, "quantity", Map.of("type", "integer", "minimum", 1, "maximum", 99),
                                    "specOptionIds", Map.of("type", "array", "items", ID, "uniqueItems", true)),
                            "productId", "quantity", "specOptionIds");
                    tools.add(function(name, "显示草稿卡片的唯一工具，不会下单。点单信息完整、明确授权推荐、补齐规格、修改数量或备注时必须调用，一次传全部商品和启用的选项 ID。仅询价不调用。未授权的缺项先问。",
                            Map.of("items", Map.of("type", "array", "items", line, "minItems", 1, "maxItems", 20),
                                    "remark", Map.of("type", "string", "maxLength", 255)), "items"));
                }
            }
        }
        return tools;
    }

    private static Map<String, Object> object(Map<String, Object> fields, String... required) {
        return Map.of("type", "object", "properties", fields, "required", List.of(required),
                "additionalProperties", false);
    }

    private static Map<String, Object> function(String name, String description,
                                                Map<String, Object> fields, String... required) {
        return Map.of("type", "function", "function", Map.of("name", name, "description", description,
                "parameters", object(fields, required)));
    }
}

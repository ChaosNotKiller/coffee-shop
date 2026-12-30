package com.xingchen.coffeeshop.agent.tool;

import com.xingchen.coffeeshop.agent.dto.AgentInput;
import com.xingchen.coffeeshop.common.BizException;
import com.xingchen.coffeeshop.common.LoginUser;
import com.xingchen.coffeeshop.common.PageResult;
import com.xingchen.coffeeshop.dto.OrderCreateRequest;
import com.xingchen.coffeeshop.entity.Order;
import com.xingchen.coffeeshop.entity.OrderItem;
import com.xingchen.coffeeshop.entity.Product;
import com.xingchen.coffeeshop.entity.SpecGroup;
import com.xingchen.coffeeshop.service.CatalogService;
import com.xingchen.coffeeshop.service.OrderService;
import org.springframework.stereotype.Component;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static com.xingchen.coffeeshop.agent.dto.AgentInput.positive;
import static com.xingchen.coffeeshop.agent.dto.AgentInput.text;

@Component
public class AgentTools {
    private final CatalogService catalog;
    private final OrderService orders;
    private final ObjectMapper json;

    public AgentTools(CatalogService catalog, OrderService orders, ObjectMapper json) {
        this.catalog = catalog;
        this.orders = orders;
        this.json = json;
    }

    public Map<String, Object> execute(LoginUser user, String name, JsonNode arguments) {
        if (!ToolDefinitions.allowed(user.getRole()).contains(name)) {
            return Map.of("code", 403, "error", "无权限调用该工具");
        }
        try {
            JsonNode args = arguments.isString() ? json.readTree(arguments.asString()) : arguments;
            if (args == null || !args.isObject()) {
                return Map.of("code", 400, "error", "工具参数必须是 JSON 对象");
            }
            return switch (name) {
                case "search_products" -> search(args);
                case "get_product_specs" -> specs(positive(args.path("productId"), "商品 ID"));
                case "get_my_orders", "query_orders" -> queryOrders(user, args);
                case "get_my_order_detail", "get_order_detail" ->
                        detail(user, positive(args.path("orderId"), "订单 ID"));
                case "prepare_order" -> prepare(AgentInput.order(args));
                default -> Map.of("code", 403, "error", "无权限调用该工具");
            };
        } catch (OrderService.MissingSpecsException e) {
            return Map.of("code", 400, "error", "请向顾客询问缺少的规格，不要默认选择",
                    "productId", e.getProductId(), "missingGroups", e.getMissingGroups());
        } catch (BizException e) {
            return Map.of("code", e.getCode(), "error", e.getMessage());
        } catch (RuntimeException e) {
            return Map.of("code", 400, "error", "工具执行失败，请核对参数或稍后再试");
        }
    }

    private int size(JsonNode args) {
        return args.has("size") ? (int) Math.min(20, positive(args.path("size"), "每页条数")) : 8;
    }

    private Map<String, Object> search(JsonNode args) {
        String keyword = text(args.path("keyword"), "关键词", 80);
        String category = text(args.path("category"), "分类", 80);
        Long categoryId = args.has("categoryId") ? positive(args.path("categoryId"), "分类 ID") : null;
        int size = size(args);
        if (!category.isEmpty()) {
            categoryId = catalog.listCategories().stream().filter(c -> c.getName().equals(category))
                    .findFirst().orElseThrow(() -> new BizException("没有该分类，请改用商品关键词")).getId();
        }
        PageResult<Product> page = catalog.pageForCustomer(categoryId, keyword, 1, size);
        return Map.of("total", page.getTotal(), "products", page.getList().stream().map(p -> Map.of(
                "productId", p.getId(), "name", p.getName(), "category", p.getCategoryName(),
                "basePrice", p.getBasePrice())).toList());
    }

    private Map<String, Object> specs(long productId) {
        Product product = catalog.findProduct(productId);
        if (!"ON".equals(product.getStatus())) {
            throw new BizException("该商品已下架");
        }
        List<Map<String, Object>> groups = new ArrayList<>();
        for (SpecGroup group : catalog.listSpecs()) {
            var options = group.getOptions().stream().filter(o -> o.getEnabled() == 1)
                    .map(o -> Map.of("optionId", o.getId(), "label", o.getLabel(),
                            "extraPrice", o.getExtraPrice())).toList();
            if (!options.isEmpty()) {
                groups.add(Map.of("name", group.getName(), "required", true, "options", options));
            }
        }
        return Map.of("productId", productId, "name", product.getName(), "basePrice", product.getBasePrice(),
                "groups", groups, "rule", "每个有启用选项的组必选且只能选一项");
    }

    private Map<String, Object> queryOrders(LoginUser user, JsonNode args) {
        String status = text(args.path("status"), "订单状态", 20);
        int size = size(args);
        if ("STAFF".equals(user.getRole())) {
            List<Order> list = orders.listForStaff(status);
            return Map.of("total", list.size(), "orders", list.stream().limit(size).map(this::summary).toList());
        }
        if (!status.isEmpty() && !ToolDefinitions.ALL_STATUSES.contains(status)) {
            throw new BizException("订单状态不正确");
        }
        long page = args.has("page") ? positive(args.path("page"), "页码") : 1;
        if (page > 10000) {
            throw new BizException("页码过大");
        }
        PageResult<Order> result;
        if ("CUSTOMER".equals(user.getRole())) {
            result = orders.pageMyOrders(user.getId(), status, (int) page, size);
        } else {
            String date = text(args.path("date"), "日期", 10);
            if (!date.isEmpty()) {
                try {
                    LocalDate.parse(date);
                } catch (DateTimeParseException e) {
                    throw new BizException("日期应为有效的 yyyy-MM-dd");
                }
            }
            result = orders.pageForAdmin(status, date, null, (int) page, size);
        }
        return Map.of("total", result.getTotal(), "orders", result.getList().stream().map(this::summary).toList());
    }

    private Map<String, Object> summary(Order order) {
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("orderId", order.getId());
        data.put("orderNo", order.getOrderNo());
        data.put("status", order.getStatus());
        data.put("totalAmount", order.getTotalAmount());
        data.put("createdAt", order.getCreatedAt().toString());
        data.put("pickupNo", order.getPickupNo());
        return data;
    }

    private Map<String, Object> detail(LoginUser user, long orderId) {
        Order order = orders.getDetail(user.getId(), user.getRole(), orderId);
        if ("STAFF".equals(user.getRole()) && !ToolDefinitions.STAFF_STATUSES.contains(order.getStatus())) {
            throw new BizException(403, "店员只能查看待接单、制作中、已完成订单");
        }
        Map<String, Object> result = summary(order);
        result.put("items", order.getItems().stream().map(this::itemInfo).toList());
        return result;
    }

    private Map<String, Object> itemInfo(OrderItem item) {
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("productId", item.getProductId());
        data.put("productName", item.getProductName());
        data.put("quantity", item.getQuantity());
        data.put("specText", item.getSpecText());
        data.put("unitPrice", item.getUnitPrice());
        data.put("subtotal", item.getSubtotal());
        return data;
    }

    private Map<String, Object> prepare(OrderCreateRequest request) {
        Order preview = orders.previewOrder(request);
        List<Map<String, Object>> lines = new ArrayList<>();
        for (int i = 0; i < preview.getItems().size(); i++) {
            Map<String, Object> line = itemInfo(preview.getItems().get(i));
            line.put("specOptionIds", request.getItems().get(i).getSpecOptionIds());
            lines.add(line);
        }
        return Map.of("draft", Map.of("items", lines, "remark", request.getRemark(),
                "totalAmount", preview.getTotalAmount()));
    }
}

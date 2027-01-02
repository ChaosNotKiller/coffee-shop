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
import com.xingchen.coffeeshop.entity.SpecOption;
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

    public Map<String, Object> execute(LoginUser user, String name, JsonNode arguments,
                                       String recommendation, String previous) {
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
                case "get_product_specs" -> specs(positive(args.path("productId"), "商品 ID"), recommendation != null);
                case "get_my_orders", "query_orders" -> queryOrders(user, args);
                case "get_my_order_detail", "get_order_detail" ->
                        detail(user, positive(args.path("orderId"), "订单 ID"));
                case "prepare_order" -> prepare(AgentInput.order(args), recommendation, previous);
                default -> Map.of("code", 403, "error", "无权限调用该工具");
            };
        } catch (OrderService.MissingSpecsException e) {
            return Map.of("code", 400, "error", "请保留顾客指定项。已授权推荐时按启用选项补齐缺项后重试，否则询问缺少的规格",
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
        return Map.of("total", page.getTotal(), "products", page.getList().stream()
                .sorted((left, right) -> Boolean.compare(featured(right), featured(left)))
                .map(p -> Map.of("featured", featured(p),
                        "productId", p.getId(), "name", p.getName(), "category", p.getCategoryName(),
                        "basePrice", p.getBasePrice(), "description", p.getDescription() == null ? "" : p.getDescription())).toList());
    }

    private boolean featured(Product product) {
        String info = product.getName() + " " + product.getDescription();
        return info.contains("招牌") || info.contains("热销") || info.contains("爆款");
    }

    private SpecOption suggestedOption(SpecGroup group) {
        String preferred = switch (group.getCode()) {
            case "CUP" -> "中杯";
            case "TEMP" -> "冰";
            case "SUGAR" -> "五分糖";
            default -> "";
        };
        return group.getOptions().stream().filter(o -> preferred.equals(o.getLabel()))
                .findFirst().orElse(group.getOptions().getFirst());
    }

    private Map<String, Object> specs(long productId, boolean recommend) {
        Product product = catalog.findProduct(productId);
        if (!"ON".equals(product.getStatus())) {
            throw new BizException("该商品已下架");
        }
        List<Map<String, Object>> groups = new ArrayList<>();
        for (SpecGroup group : catalog.listSpecs()) {
            // 从当前启用选项中选，不能写死初始数据的 ID。
            List<SpecOption> enabled = group.getOptions();
            if (enabled.isEmpty()) {
                continue;
            }
            var options = enabled.stream().map(o -> Map.of("optionId", o.getId(), "label", o.getLabel(),
                    "extraPrice", o.getExtraPrice())).toList();
            Map<String, Object> fields = new LinkedHashMap<>();
            fields.put("name", group.getName());
            fields.put("required", true);
            fields.put("options", options);
            if (recommend) fields.put("suggestedOptionId", suggestedOption(group).getId());
            groups.add(fields);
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

    // 顾客授权后只补缺，明确说出的商品和选项比模型的建议优先。所有 ID 仍交给预览服务校验。
    private void completeRecommendation(OrderCreateRequest.Item item, String message, String previous) {
        boolean openChoice = message.matches("(?:请|麻烦)?(?:随便来一[个杯]|推荐一杯|你帮我选|帮我选一杯)[吧呀啊。！!？?]*");
        List<Product> menu = catalog.pageForCustomer(null, "", 1, 20).getList();
        if (openChoice) {
            menu.stream().filter(this::featured).findFirst().ifPresent(p -> item.setProductId(p.getId()));
        }

        // 换饮品时只认“换成”之后的目标，避免把“不要美式咖啡”识别为点美式。
        String target = message.replaceFirst("(?s)^.*(?:换成|改成|改为)", "");
        List<Product> named = menu.stream().filter(p -> target.contains(p.getName())
                && !target.contains("不要" + p.getName())).toList();
        if (named.size() == 1) {
            item.setProductId(named.getFirst().getId());
        }
        List<Long> ids = item.getSpecOptionIds();
        // Session 中只保存最终文字。上次只有一杯时才继承它的规格，不能将多杯混在一起。
        List<String> previousSpecs = previous.lines().filter(line -> line.startsWith("- 规格：")).toList();
        List<String> previousLabels = previousSpecs.size() == 1
                ? List.of(previousSpecs.getFirst().substring("- 规格：".length()).split(" / ")) : List.of();
        for (SpecGroup group : catalog.listSpecs()) {
            List<SpecOption> options = group.getOptions();
            List<SpecOption> selected = options.stream().filter(o -> ids.contains(o.getId())).toList();
            if (selected.size() > 1) {
                throw new BizException("每组只能选择一项，请核对规格");
            }
            // 明确指定的规格优先。替换上一杯时沿用原规格，其次才是本次建议。
            List<SpecOption> acceptable = options.stream()
                    .filter(o -> !target.contains("不要" + o.getLabel()) && !target.contains("不选" + o.getLabel()))
                    .toList();
            List<SpecOption> namedOptions = acceptable.stream()
                    .filter(o -> target.contains(o.getLabel())).toList();
            if (namedOptions.size() > 1 || acceptable.isEmpty()) {
                throw new BizException("请确认" + group.getName() + "只选一项");
            }
            SpecOption choice = namedOptions.isEmpty() ? null : namedOptions.getFirst();
            if (choice == null && !message.contains(group.getName())) {
                choice = acceptable.stream().filter(o -> previousLabels.contains(o.getLabel())).findFirst().orElse(null);
            }
            if (choice == null && (selected.isEmpty() || openChoice || !acceptable.contains(selected.getFirst()))) {
                SpecOption suggestion = suggestedOption(group);
                choice = acceptable.contains(suggestion) ? suggestion : acceptable.getFirst();
            }
            if (choice != null) {
                if (!selected.isEmpty()) ids.remove(selected.getFirst().getId());
                ids.add(choice.getId());
            }
        }
    }

    private Map<String, Object> prepare(OrderCreateRequest request, String recommendation, String previous) {
        if (recommendation != null && request.getItems().size() == 1) {
            completeRecommendation(request.getItems().getFirst(), recommendation, previous);
        }
        Order preview = orders.previewOrder(request);
        List<Map<String, Object>> lines = new ArrayList<>();
        for (int i = 0; i < preview.getItems().size(); i++) {
            Map<String, Object> line = itemInfo(preview.getItems().get(i));
            line.put("specOptionIds", request.getItems().get(i).getSpecOptionIds());
            lines.add(line);
        }
        Map<String, Object> draft = Map.of("items", lines, "remark", request.getRemark(),
                "totalAmount", preview.getTotalAmount());
        // 文本和卡片都来自同一次实际计价，不让模型另报金额或声称已付款。
        StringBuilder reply = new StringBuilder(recommendation == null ? "# 待确认草稿" : "# 为你推荐");
        for (OrderItem item : preview.getItems()) {
            reply.append("\n\n**").append(item.getProductName()).append("** × ").append(item.getQuantity());
            if (recommendation != null) {
                String detail = catalog.findProduct(item.getProductId()).getDescription();
                reply.append("\n推荐理由：").append(detail == null || detail.isBlank()
                        ? "按你的口味搭配了当前可选的规格" : detail.strip());
            }
            reply.append("\n- 规格：").append(item.getSpecText())
                    .append("\n- 小计：**¥").append(item.getSubtotal()).append("**");
        }
        if (!request.getRemark().isBlank()) reply.append("\n\n备注：").append(request.getRemark());
        reply.append("\n\n预估合计 **¥").append(preview.getTotalAmount()).append("**");
        return Map.of("draft", draft, "summary", reply.toString());
    }
}

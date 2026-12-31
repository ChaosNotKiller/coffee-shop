package com.xingchen.coffeeshop.service;

import com.xingchen.coffeeshop.common.BizException;
import com.xingchen.coffeeshop.common.PageResult;
import com.xingchen.coffeeshop.dto.OrderCreateRequest;
import com.xingchen.coffeeshop.entity.Order;
import com.xingchen.coffeeshop.entity.OrderItem;
import com.xingchen.coffeeshop.entity.Product;
import com.xingchen.coffeeshop.entity.SpecGroup;
import com.xingchen.coffeeshop.entity.SpecOption;
import com.xingchen.coffeeshop.mapper.OrderItemMapper;
import com.xingchen.coffeeshop.mapper.OrderMapper;
import com.xingchen.coffeeshop.mapper.ProductMapper;
import com.xingchen.coffeeshop.mapper.SpecMapper;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.TransactionTemplate;

import java.math.BigDecimal;
import java.sql.SQLException;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ThreadLocalRandom;
import java.util.stream.Collectors;


@Service
public class OrderService {

    public static final int PAY_TIMEOUT_MINUTES = 15;
    private static final int MAX_ORDER_NO_RETRIES = 3;
    private static final DateTimeFormatter ORDER_TIME = DateTimeFormatter.ofPattern("yyyyMMddHHmmssSSS");

    private final OrderMapper orderMapper;
    private final OrderItemMapper orderItemMapper;
    private final ProductMapper productMapper;
    private final SpecMapper specMapper;
    private final TransactionTemplate orderTransaction;

    public OrderService(OrderMapper orderMapper,
                        OrderItemMapper orderItemMapper,
                        ProductMapper productMapper,
                        SpecMapper specMapper,
                        PlatformTransactionManager transactionManager) {
        this.orderMapper = orderMapper;
        this.orderItemMapper = orderItemMapper;
        this.productMapper = productMapper;
        this.specMapper = specMapper;
        // TransactionTemplate事务
        this.orderTransaction = new TransactionTemplate(transactionManager);
        this.orderTransaction.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
    }

    public Order createOrder(Long userId, OrderCreateRequest req) {
        for (int retry = 0; retry <= MAX_ORDER_NO_RETRIES; retry++) {
            try {
                return orderTransaction.execute(status -> createOrderOnce(userId, req));
            } catch (DuplicateKeyException e) {
                // execute抛出异常事务回滚
                if (!isOrderNoConflict(e)) {
                    throw e;
                }
            }
        }
        throw new BizException(409, "订单号生成冲突，请重新提交订单");
    }

    private boolean isOrderNoConflict(DuplicateKeyException e) {
        if (!(e.getMostSpecificCause() instanceof SQLException sql) || sql.getErrorCode() != 1062) {
            return false;
        }
        String message = sql.getMessage();
        return message != null && message.matches("(?is).*for key '(?:t_order[.])?(?:uk_order_no|order_no)'");
    }

    public Order previewOrder(OrderCreateRequest req) {
        if (req == null || req.getItems() == null || req.getItems().isEmpty()) {
            throw new BizException("购物车是空的");
        }
        if (req.getRemark() != null && req.getRemark().codePointCount(0, req.getRemark().length()) > 255) {
            throw new BizException("备注最多 255 个字");
        }
        if (req.getItems().size() > 20) {
            throw new BizException("一次最多点 20 种商品");
        }

        List<SpecGroup> groups = specMapper.listGroups();
        Map<Long, Set<Long>> enabledOptionIdsByGroup = specMapper.listAllOptions().stream()
                .filter(o -> o.getEnabled() != null && o.getEnabled() == 1)
                .collect(Collectors.groupingBy(SpecOption::getGroupId,
                        Collectors.mapping(SpecOption::getId, Collectors.toSet())));
        List<SpecGroup> requiredGroups = groups.stream()
                .filter(group -> enabledOptionIdsByGroup.containsKey(group.getId()))
                .toList();

        List<OrderItem> items = new ArrayList<>();
        BigDecimal total = BigDecimal.ZERO;

        for (OrderCreateRequest.Item reqItem : req.getItems()) {
            if (reqItem == null || reqItem.getProductId() == null) {
                throw new BizException("商品参数不完整");
            }
            if (reqItem.getQuantity() == null || reqItem.getQuantity() < 1 || reqItem.getQuantity() > 99) {
                throw new BizException("商品数量必须在 1~99 之间");
            }
            Product product = productMapper.findById(reqItem.getProductId());
            if (product == null) {
                throw new BizException("商品不存在");
            }
            if (!"ON".equals(product.getStatus())) {
                throw new BizException("「" + product.getName() + "」已下架");
            }


            List<Long> optionIds = reqItem.getSpecOptionIds() == null
                    ? List.of() : reqItem.getSpecOptionIds();
            Map<Long, SpecOption> selectedByGroup = new LinkedHashMap<>();
            BigDecimal extra = BigDecimal.ZERO;
            for (Long optionId : optionIds) {
                if (optionId == null || optionId < 1) {
                    throw new BizException("无效的规格选项");
                }
                SpecOption option = findOption(optionId);
                if (!enabledOptionIdsByGroup.getOrDefault(option.getGroupId(), Set.of()).contains(option.getId())) {
                    throw new BizException("规格「" + option.getLabel() + "」已停用");
                }
                if (selectedByGroup.containsKey(option.getGroupId())) {
                    throw new BizException("同一个规格组只能选一个");
                }
                selectedByGroup.put(option.getGroupId(), option);
                extra = extra.add(option.getExtraPrice() == null ? BigDecimal.ZERO : option.getExtraPrice());
            }
            List<String> missing = requiredGroups.stream()
                    .filter(group -> !selectedByGroup.containsKey(group.getId()))
                    .map(SpecGroup::getName).toList();
            if (!missing.isEmpty()) {
                throw new MissingSpecsException(product, missing);
            }
            StringBuilder specText = new StringBuilder();
            for (SpecGroup group : groups) {
                SpecOption option = selectedByGroup.get(group.getId());
                if (option == null) {
                    continue;
                }
                if (specText.length() > 0) {
                    specText.append(" / ");
                }
                specText.append(option.getLabel());
            }

            BigDecimal unitPrice = product.getBasePrice().add(extra);
            BigDecimal subtotal = unitPrice.multiply(BigDecimal.valueOf(reqItem.getQuantity()));

            OrderItem item = new OrderItem();
            item.setProductId(product.getId());
            item.setProductName(product.getName());
            item.setSpecText(specText.toString());
            item.setUnitPrice(unitPrice);
            item.setQuantity(reqItem.getQuantity());
            item.setSubtotal(subtotal);
            items.add(item);
            total = total.add(subtotal);
        }

        if (total.compareTo(new BigDecimal("99999999.99")) > 0) {
            throw new BizException("订单金额过大，请减少数量后重试");
        }
        Order order = new Order();
        order.setTotalAmount(total);
        order.setRemark(req.getRemark());
        order.setItems(items);
        return order;
    }

    public static class MissingSpecsException extends BizException {
        private final Long productId;
        private final List<String> missingGroups;

        public MissingSpecsException(Product product, List<String> missingGroups) {
            super("请把「" + product.getName() + "」的每个规格组都选好");
            this.productId = product.getId();
            this.missingGroups = missingGroups;
        }

        public Long getProductId() {
            return productId;
        }

        public List<String> getMissingGroups() {
            return missingGroups;
        }
    }

    private Order createOrderOnce(Long userId, OrderCreateRequest req) {
        Order order = previewOrder(req);
        List<OrderItem> items = order.getItems();
        order.setOrderNo(generateOrderNo());
        order.setUserId(userId);
        order.setStatus(Order.UNPAID);
        order.setCreatedAt(LocalDateTime.now());
        if (orderMapper.insert(order) != 1 || order.getId() == null) {
            throw new BizException("订单保存失败，请重试");
        }

        for (OrderItem item : items) {
            item.setOrderId(order.getId());
        }
        if (orderItemMapper.batchInsert(items) != items.size()) {
            throw new BizException("订单明细保存不完整，请重试");
        }
        return order;
    }

    // 这是单实例自提店。查最大取餐号与更新订单需要串行，避免两人拿到同一个号。
    public synchronized Order pay(Long userId, Long orderId) {
        Order order = getOwnedOrder(userId, orderId);
        if (!Order.UNPAID.equals(order.getStatus())) {
            throw new BizException("当前订单状态不能支付");
        }
        if (order.getCreatedAt().plusMinutes(PAY_TIMEOUT_MINUTES).isBefore(LocalDateTime.now())) {
            orderMapper.cancelUnpaid(orderId, LocalDateTime.now());
            throw new BizException("订单已超过 15 分钟未支付，已自动取消");
        }

        LocalDateTime paidAt = LocalDateTime.now();
        LocalDate today = paidAt.toLocalDate();
        String pickupNo = String.format("%03d", orderMapper.maxPickupNo(today) + 1);
        int rows = orderMapper.pay(orderId, paidAt, pickupNo, today);
        if (rows == 0) {
            throw new BizException("支付失败，订单状态已变化，请刷新重试");
        }
        return getDetail(userId, "CUSTOMER", orderId);
    }

    public void cancelByCustomer(Long userId, Long orderId) {
        getOwnedOrder(userId, orderId);
        if (orderMapper.cancelUnpaid(orderId, LocalDateTime.now()) == 0) {
            throw new BizException("只有待支付的订单可以直接取消");
        }
    }

    public void requestCancel(Long userId, Long orderId) {
        getOwnedOrder(userId, orderId);
        if (orderMapper.requestCancel(orderId, LocalDateTime.now()) == 0) {
            throw new BizException("只有已支付且还没被接单的订单可以申请取消");
        }
    }

    public void accept(Long orderId) {
        if (orderMapper.accept(orderId, LocalDateTime.now()) == 0) {
            throw new BizException("该订单不能接单（可能已被接走或顾客申请了取消）");
        }
    }

    public void finish(Long orderId) {
        if (orderMapper.finish(orderId, LocalDateTime.now()) == 0) {
            throw new BizException("只有制作中的订单可以点完成");
        }
    }

    public void confirmCancel(Long orderId) {
        if (orderMapper.cancelPaid(orderId, LocalDateTime.now()) == 0) {
            throw new BizException("没有待处理的取消申请，请刷新订单");
        }
    }
    public void rejectCancel(Long orderId) {
        if (orderMapper.rejectCancel(orderId) == 0) {
            throw new BizException("没有待处理的取消申请");
        }
    }

    public PageResult<Order> pageMyOrders(Long userId, String status, int page, int size) {
        int offset = PageResult.offset(page, size);
        List<Order> list = orderMapper.pageByUser(userId, status, offset, size);
        list.forEach(o -> o.setItems(orderItemMapper.listByOrderId(o.getId())));
        return PageResult.of(orderMapper.countByUser(userId, status), list);
    }

    public PageResult<Order> pageForAdmin(String status, String date, String keyword, int page, int size) {
        LocalDateTime dateStart = null;
        LocalDateTime dateEnd = null;
        if (date != null && !date.trim().isEmpty()) {
            LocalDate d = LocalDate.parse(date.trim());
            dateStart = d.atStartOfDay();
            dateEnd = d.plusDays(1).atStartOfDay();
        }
        int offset = PageResult.offset(page, size);
        List<Order> list = orderMapper.pageForAdmin(status, dateStart, dateEnd, keyword, offset, size);
        list.forEach(o -> o.setItems(orderItemMapper.listByOrderId(o.getId())));
        return PageResult.of(orderMapper.countForAdmin(status, dateStart, dateEnd, keyword), list);
    }

    public List<Order> listForStaff(String status) {
        if (status == null || status.isEmpty()) {
            status = Order.PAID;
        }
        if (!Set.of(Order.PAID, Order.MAKING, Order.DONE).contains(status)) {
            throw new BizException(403, "店员只能查看待接单、制作中、已完成订单");
        }
        List<Order> list = orderMapper.listByStatus(status);
        list.forEach(o -> o.setItems(orderItemMapper.listByOrderId(o.getId())));
        return list;
    }

    public Order getDetail(Long currentUserId, String role, Long orderId) {
        Order order = orderMapper.findById(orderId);
        if (order == null) {
            throw new BizException("订单不存在");
        }
        if ("CUSTOMER".equals(role) && !order.getUserId().equals(currentUserId)) {
            throw new BizException(403, "只能查看自己的订单");
        }
        order.setItems(orderItemMapper.listByOrderId(orderId));
        return order;
    }

//每分钟执行一次，把 15 分钟还没支付的订单自动关闭

    @Scheduled(initialDelay = 20000, fixedDelay = 60000)
    public void autoCloseUnpaidOrders() {
        LocalDateTime now = LocalDateTime.now();
        int count = orderMapper.autoCloseUnpaid(now, now.minusMinutes(PAY_TIMEOUT_MINUTES));
        if (count > 0) {
            System.out.println("[定时任务] 自动关闭超时未支付订单 " + count + " 单");
        }
    }

    private Order getOwnedOrder(Long userId, Long orderId) {
        Order order = orderMapper.findById(orderId);
        if (order == null) {
            throw new BizException("订单不存在");
        }
        if (!order.getUserId().equals(userId)) {
            throw new BizException(403, "只能操作自己的订单");
        }
        return order;
    }

    private SpecOption findOption(Long optionId) {
        SpecOption option = specMapper.findOptionById(optionId);
        if (option == null) {
            throw new BizException("规格选项不存在");
        }
        return option;
    }

    private String generateOrderNo() {
        // C + 17 位毫秒时间 + 9 位随机数，共 27 个字符。
        int suffix = ThreadLocalRandom.current().nextInt(100_000_000, 1_000_000_000);
        return "C" + LocalDateTime.now().format(ORDER_TIME) + suffix;
    }
}

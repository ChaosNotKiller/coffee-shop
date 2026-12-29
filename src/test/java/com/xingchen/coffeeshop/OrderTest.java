package com.xingchen.coffeeshop;

import com.xingchen.coffeeshop.common.BizException;
import com.xingchen.coffeeshop.dto.OrderCreateRequest;
import com.xingchen.coffeeshop.entity.Order;
import com.xingchen.coffeeshop.entity.Product;
import com.xingchen.coffeeshop.entity.SpecGroup;
import com.xingchen.coffeeshop.entity.SpecOption;
import com.xingchen.coffeeshop.mapper.OrderItemMapper;
import com.xingchen.coffeeshop.mapper.OrderMapper;
import com.xingchen.coffeeshop.mapper.ProductMapper;
import com.xingchen.coffeeshop.mapper.SpecMapper;
import com.xingchen.coffeeshop.service.OrderService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.TransactionStatus;
import org.springframework.transaction.support.SimpleTransactionStatus;

import java.math.BigDecimal;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicLong;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class OrderTest {

    private OrderMapper orderMapper;
    private OrderItemMapper orderItemMapper;
    private ProductMapper productMapper;
    private SpecMapper specMapper;
    private OrderService orderService;

    private AtomicInteger commits;
    private AtomicInteger rollbacks;

    @BeforeEach
    void setUp() {
        orderMapper = mock(OrderMapper.class);
        orderItemMapper = mock(OrderItemMapper.class);
        productMapper = mock(ProductMapper.class);
        specMapper = mock(SpecMapper.class);

        commits = new AtomicInteger();
        rollbacks = new AtomicInteger();
        PlatformTransactionManager transactionManager = new PlatformTransactionManager() {
            @Override
            public TransactionStatus getTransaction(TransactionDefinition definition) {
                return new SimpleTransactionStatus();
            }

            @Override
            public void commit(TransactionStatus status) {
                commits.incrementAndGet();
            }

            @Override
            public void rollback(TransactionStatus status) {
                rollbacks.incrementAndGet();
            }
        };
        orderService = new OrderService(orderMapper, orderItemMapper, productMapper, specMapper, transactionManager);

        Product product = new Product();
        product.setId(1L);
        product.setName("美式");
        product.setBasePrice(new BigDecimal("12.00"));
        product.setStatus("ON");
        when(productMapper.findById(1L)).thenReturn(product);

        SpecGroup cup = new SpecGroup();
        cup.setId(1L);
        cup.setName("杯型");
        SpecGroup ice = new SpecGroup();
        ice.setId(2L);
        ice.setName("冰度");
        SpecOption medium = new SpecOption();
        medium.setId(1L);
        medium.setGroupId(1L);
        medium.setLabel("中杯");
        medium.setEnabled(1);
        SpecOption normalIce = new SpecOption();
        normalIce.setId(2L);
        normalIce.setGroupId(2L);
        normalIce.setLabel("正常冰");
        normalIce.setEnabled(1);
        normalIce.setExtraPrice(BigDecimal.ZERO);
        when(specMapper.listGroups()).thenReturn(List.of(cup, ice));
        when(specMapper.listAllOptions()).thenReturn(List.of(medium, normalIce));
        when(specMapper.findOptionById(1L)).thenReturn(medium);
        when(specMapper.findOptionById(2L)).thenReturn(normalIce);

        when(orderItemMapper.batchInsert(anyList()))
                .thenAnswer(call -> ((List<?>) call.getArgument(0)).size());
    }

    // 并发下单20个
    @Test
    void concurrentOrdersHaveUniqueOrderNo() throws Exception {
        AtomicLong id = new AtomicLong();
        when(orderMapper.insert(any(Order.class))).thenAnswer(call -> {
            Order order = call.getArgument(0);
            order.setId(id.incrementAndGet());
            return 1;
        });

        int count = 20;
        Set<String> orderNos = ConcurrentHashMap.newKeySet();
        try (ExecutorService pool = Executors.newFixedThreadPool(count)) {
            List<Future<Order>> futures = new ArrayList<>();
            for (int i = 0; i < count; i++) {
                futures.add(pool.submit(() -> orderService.createOrder(1L, newRequest())));
            }
            for (Future<Order> future : futures) {
                String orderNo = future.get().getOrderNo();
                assertEquals(27, orderNo.length());            // C + 17 位毫秒 + 9 位随机
                assertTrue(orderNo.matches("C\\d{26}"));
                assertTrue(orderNos.add(orderNo), "订单号重复了：" + orderNo);
            }
        }
        assertEquals(count, orderNos.size());
        assertEquals(count, commits.get());                    // 20 次都提交成功
        assertEquals(0, rollbacks.get());
    }

    // 撞了订单号
    @Test
    void retryWithNewOrderNoAfterOrderNoConflict() {
        List<String> triedNos = new ArrayList<>();
        AtomicInteger insertCount = new AtomicInteger();
        when(orderMapper.insert(any(Order.class))).thenAnswer(call -> {
            Order order = call.getArgument(0);
            triedNos.add(order.getOrderNo());
            if (insertCount.incrementAndGet() == 1) {
                throw new DuplicateKeyException("insert failed", orderNoConflict(order.getOrderNo()));
            }
            order.setId(1L);
            return 1;
        });

        Order order = orderService.createOrder(1L, newRequest());

        assertEquals(2, triedNos.size());                      // 试了两次：首次失败 + 重试一次
        assertNotEquals(triedNos.get(0), triedNos.get(1));     // 第二次换了一个新订单号
        assertEquals(triedNos.get(1), order.getOrderNo());
        assertEquals(1, rollbacks.get());                      // 第一次失败已回滚
        assertEquals(1, commits.get());                        // 第二次成功提交
    }

    // 连续撞号4次
    @Test
    void return409AfterFourOrderNoConflicts() {
        when(orderMapper.insert(any(Order.class))).thenAnswer(call -> {
            Order order = call.getArgument(0);
            throw new DuplicateKeyException("insert failed", orderNoConflict(order.getOrderNo()));
        });

        BizException e = assertThrows(BizException.class, () -> orderService.createOrder(1L, newRequest()));

        assertEquals(409, e.getCode());
        verify(orderMapper, times(4)).insert(any(Order.class)); // 首次 + 3 次重试 = 4 次
        assertEquals(4, rollbacks.get());                       // 每次都回滚了
        assertEquals(0, commits.get());                         // 一次都没提交
    }

    // 其他唯一键冲突
    @Test
    void otherUniqueKeyConflictIsNotRetried() {
        when(orderMapper.insert(any(Order.class))).thenAnswer(call -> {
            throw new DuplicateKeyException("insert failed",
                    new SQLException("Duplicate entry '1' for key 't_order_item.PRIMARY'", "23000", 1062));
        });

        assertThrows(DuplicateKeyException.class, () -> orderService.createOrder(1L, newRequest()));

        verify(orderMapper, times(1)).insert(any(Order.class)); // 只试了 1 次
        assertEquals(1, rollbacks.get());
    }

    // 模拟uk_order_no 冲突
    private SQLException orderNoConflict(String orderNo) {
        return new SQLException("Duplicate entry '" + orderNo + "' for key 't_order.uk_order_no'", "23000", 1062);
    }

    private OrderCreateRequest newRequest() {
        OrderCreateRequest.Item item = new OrderCreateRequest.Item();
        item.setProductId(1L);
        item.setQuantity(1);
        item.setSpecOptionIds(List.of(1L, 2L));

        OrderCreateRequest request = new OrderCreateRequest();
        request.setItems(List.of(item));
        return request;
    }
}
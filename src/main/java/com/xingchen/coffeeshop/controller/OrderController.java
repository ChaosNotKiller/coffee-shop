package com.xingchen.coffeeshop.controller;

import com.xingchen.coffeeshop.common.LoginUser;
import com.xingchen.coffeeshop.common.PageResult;
import com.xingchen.coffeeshop.common.Result;
import com.xingchen.coffeeshop.common.WebConfig;
import com.xingchen.coffeeshop.dto.OrderCreateRequest;
import com.xingchen.coffeeshop.entity.Order;
import com.xingchen.coffeeshop.service.OrderService;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;


@RestController
@RequestMapping("/api/orders")
public class OrderController {

    private final OrderService orderService;

    public OrderController(OrderService orderService) {
        this.orderService = orderService;
    }

    @PostMapping
    public Result<Order> create(@RequestBody OrderCreateRequest req, HttpServletRequest request) {
        LoginUser user = currentUser(request);
        return Result.ok(orderService.createOrder(user.getId(), req));
    }

    @PostMapping("/{id}/pay")
    public Result<Order> pay(@PathVariable Long id, HttpServletRequest request) {
        return Result.ok(orderService.pay(currentUser(request).getId(), id));
    }

    @PostMapping("/{id}/cancel")
    public Result<Void> cancel(@PathVariable Long id, HttpServletRequest request) {
        orderService.cancelByCustomer(currentUser(request).getId(), id);
        return Result.ok();
    }

    @PostMapping("/{id}/cancel-request")
    public Result<Void> requestCancel(@PathVariable Long id, HttpServletRequest request) {
        orderService.requestCancel(currentUser(request).getId(), id);
        return Result.ok();
    }

    @GetMapping
    public Result<PageResult<Order>> myOrders(
            @RequestParam(required = false) String status,
            @RequestParam(defaultValue = "1") int page,
            @RequestParam(defaultValue = "5") int size,
            HttpServletRequest request) {
        size = Math.min(size, 50);
        return Result.ok(orderService.pageMyOrders(currentUser(request).getId(), status, page, size));
    }

    @GetMapping("/{id}")
    public Result<Order> detail(@PathVariable Long id, HttpServletRequest request) {
        LoginUser user = currentUser(request);
        return Result.ok(orderService.getDetail(user.getId(), user.getRole(), id));
    }

    private LoginUser currentUser(HttpServletRequest request) {
        return (LoginUser) request.getSession(false).getAttribute(WebConfig.SESSION_KEY);
    }
}

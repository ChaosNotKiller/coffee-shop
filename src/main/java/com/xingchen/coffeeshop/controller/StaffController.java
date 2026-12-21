package com.xingchen.coffeeshop.controller;

import com.xingchen.coffeeshop.common.Result;
import com.xingchen.coffeeshop.entity.Order;
import com.xingchen.coffeeshop.service.OrderService;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;


@RestController
@RequestMapping("/api/staff")
public class StaffController {

    private final OrderService orderService;

    public StaffController(OrderService orderService) {
        this.orderService = orderService;
    }

    @GetMapping("/orders")
    public Result<List<Order>> orders(@RequestParam(required = false) String status) {
        return Result.ok(orderService.listForStaff(status));
    }


    @PostMapping("/orders/{id}/accept")
    public Result<Void> accept(@PathVariable Long id) {
        orderService.accept(id);
        return Result.ok();
    }


    @PostMapping("/orders/{id}/finish")
    public Result<Void> finish(@PathVariable Long id) {
        orderService.finish(id);
        return Result.ok();
    }


    @PostMapping("/orders/{id}/cancel")
    public Result<Void> confirmCancel(@PathVariable Long id) {
        orderService.confirmCancel(id);
        return Result.ok();
    }


    @PostMapping("/orders/{id}/reject-cancel")
    public Result<Void> rejectCancel(@PathVariable Long id) {
        orderService.rejectCancel(id);
        return Result.ok();
    }
}

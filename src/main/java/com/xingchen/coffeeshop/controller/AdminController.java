package com.xingchen.coffeeshop.controller;

import com.xingchen.coffeeshop.common.LoginUser;
import com.xingchen.coffeeshop.common.PageResult;
import com.xingchen.coffeeshop.common.Result;
import com.xingchen.coffeeshop.common.WebConfig;
import com.xingchen.coffeeshop.entity.Order;
import com.xingchen.coffeeshop.entity.Product;
import com.xingchen.coffeeshop.entity.SpecGroup;
import com.xingchen.coffeeshop.entity.User;
import com.xingchen.coffeeshop.service.AuthService;
import com.xingchen.coffeeshop.service.CatalogService;
import com.xingchen.coffeeshop.service.OrderService;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.bind.annotation.SessionAttribute;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;


@RestController
@RequestMapping("/api/admin")
public class AdminController {

    private final CatalogService catalogService;
    private final AuthService authService;
    private final OrderService orderService;

    public AdminController(CatalogService catalogService, AuthService authService, OrderService orderService) {
        this.catalogService = catalogService;
        this.authService = authService;
        this.orderService = orderService;
    }

    // ------------------------- 商品管理 -------------------------

    @GetMapping("/products")
    public Result<PageResult<Product>> products(
            @RequestParam(required = false) Long categoryId,
            @RequestParam(required = false) String keyword,
            @RequestParam(required = false) String status,
            @RequestParam(defaultValue = "1") int page,
            @RequestParam(defaultValue = "8") int size) {
        size = Math.min(size, 50);
        return Result.ok(catalogService.pageForAdmin(categoryId, keyword, status, page, size));
    }

    @PostMapping("/products")
    public Result<Void> createProduct(@RequestBody Product form) {
        catalogService.createProduct(form);
        return Result.ok();
    }

    @PutMapping("/products/{id}")
    public Result<Void> updateProduct(@PathVariable Long id, @RequestBody Product form) {
        form.setId(id);
        catalogService.updateProduct(form);
        return Result.ok();
    }

    @PutMapping("/products/{id}/status")
    public Result<Void> changeStatus(@PathVariable Long id, @RequestBody Map<String, String> body) {
        catalogService.changeStatus(id, body.get("status"));
        return Result.ok();
    }

    @DeleteMapping("/products/{id}")
    public Result<Void> deleteProduct(@PathVariable Long id) {
        catalogService.deleteProduct(id);
        return Result.ok();
    }

    //规格管理

    @GetMapping("/specs")
    public Result<List<SpecGroup>> specs() {
        return Result.ok(catalogService.listSpecsForAdmin());
    }

    @PutMapping("/spec-options/{id}")
    public Result<Void> updateSpecOption(@PathVariable Long id, @RequestBody Map<String, Object> body) {
        Object price = body.get("extraPrice");
        BigDecimal extraPrice = price == null ? BigDecimal.ZERO : new BigDecimal(price.toString());
        Integer enabled = body.get("enabled") == null ? 1 : Integer.valueOf(body.get("enabled").toString());
        catalogService.updateSpecOption(id, (String) body.get("label"), extraPrice, enabled);
        return Result.ok();
    }

    @PostMapping("/spec-options")
    public Result<Void> addSpecOption(@RequestBody Map<String, Object> body) {
        Long groupId = Long.valueOf(body.get("groupId").toString());
        Object price = body.get("extraPrice");
        BigDecimal extraPrice = price == null ? BigDecimal.ZERO : new BigDecimal(price.toString());
        catalogService.addSpecOption(groupId, (String) body.get("label"), extraPrice);
        return Result.ok();
    }

    //账号管理


    @GetMapping("/users")
    public Result<PageResult<User>> users(
            @RequestParam(required = false) String keyword,
            @RequestParam(required = false) String role,
            @RequestParam(defaultValue = "1") int page,
            @RequestParam(defaultValue = "8") int size) {
        size = Math.min(size, 50);
        return Result.ok(authService.pageUsers(keyword, role, page, size));
    }

    @PostMapping("/users")
    public Result<Void> createUser(@RequestBody User form) {
        authService.createStaff(form);
        return Result.ok();
    }

    @PutMapping("/users/{id}")
    public Result<Void> updateUser(@PathVariable Long id, @RequestBody User form,
                                   @SessionAttribute(WebConfig.SESSION_KEY) LoginUser current) {
        form.setId(id);
        authService.updateStaff(form, current.getId());
        return Result.ok();
    }

    @PutMapping("/users/{id}/password")
    public Result<Void> resetPassword(@PathVariable Long id, @RequestBody Map<String, String> body,
                                      @SessionAttribute(WebConfig.SESSION_KEY) LoginUser current) {
        authService.resetPassword(id, body.get("password"), current.getId());
        return Result.ok();
    }

    @PutMapping("/users/{id}/enabled")
    public Result<Void> changeEnabled(@PathVariable Long id, @RequestBody Map<String, Object> body,
                                      @SessionAttribute(WebConfig.SESSION_KEY) LoginUser current) {
        Integer enabled = body.get("enabled") instanceof Integer value ? value : null;
        authService.changeEnabled(id, enabled, current.getId());
        return Result.ok();
    }

    // 账号停用，保留订单归属
    @DeleteMapping("/users/{id}")
    public Result<Void> deleteUser(@PathVariable Long id,
                                   @SessionAttribute(WebConfig.SESSION_KEY) LoginUser current) {
        authService.changeEnabled(id, 0, current.getId());
        return Result.ok();
    }

    //订单管理

    @GetMapping("/orders")
    public Result<PageResult<Order>> orders(
            @RequestParam(required = false) String status,
            @RequestParam(required = false) String date,
            @RequestParam(required = false) String keyword,
            @RequestParam(defaultValue = "1") int page,
            @RequestParam(defaultValue = "8") int size) {
        size = Math.min(size, 50);
        return Result.ok(orderService.pageForAdmin(status, date, keyword, page, size));
    }

    @GetMapping("/orders/{id}")
    public Result<Order> orderDetail(@PathVariable Long id, HttpServletRequest request) {
        LoginUser current = (LoginUser) request.getSession(false).getAttribute(WebConfig.SESSION_KEY);
        return Result.ok(orderService.getDetail(current.getId(), current.getRole(), id));
    }
}

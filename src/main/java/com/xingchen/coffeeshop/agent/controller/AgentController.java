package com.xingchen.coffeeshop.agent.controller;

import com.xingchen.coffeeshop.agent.dto.AgentInput;
import com.xingchen.coffeeshop.agent.service.AgentService;
import com.xingchen.coffeeshop.common.BizException;
import com.xingchen.coffeeshop.common.LoginUser;
import com.xingchen.coffeeshop.common.Result;
import com.xingchen.coffeeshop.common.WebConfig;
import com.xingchen.coffeeshop.entity.Order;
import com.xingchen.coffeeshop.service.OrderService;
import jakarta.servlet.http.HttpSession;
import org.springframework.dao.DataAccessException;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import tools.jackson.databind.JsonNode;

import java.util.Map;

@RestController
@RequestMapping("/api/agent")
public class AgentController {
    private final AgentService agent;
    private final OrderService orders;

    public AgentController(AgentService agent, OrderService orders) {
        this.agent = agent;
        this.orders = orders;
    }

    @PostMapping("/chat")
    public Result<Map<String, Object>> chat(@RequestBody(required = false) JsonNode body, HttpSession session) {
        LoginUser user = (LoginUser) session.getAttribute(WebConfig.SESSION_KEY);
        String role = user.getRole();
        if (!"CUSTOMER".equals(role) && !"STAFF".equals(role) && !"ADMIN".equals(role)) {
            throw new BizException(403, "当前角色无权使用 AI 助手");
        }
        String message = body == null ? "" : AgentInput.text(body.path("message"), "消息", 500);
        if (message.isEmpty()) {
            throw new BizException(400, "请输入 1~500 字的消息");
        }
        return Result.ok(agent.chat(session, user, message));
    }

    // 顾客点击确认接口
    @PostMapping("/orders/confirm")
    public Result<Order> confirm(@RequestBody(required = false) JsonNode body, HttpSession session) {
        LoginUser user = (LoginUser) session.getAttribute(WebConfig.SESSION_KEY);
        if (!"CUSTOMER".equals(user.getRole())) {
            throw new BizException(403, "只有顾客可以确认下单");
        }
        try {
            return Result.ok(orders.createOrder(user.getId(), AgentInput.order(body)));
        } catch (DataAccessException e) {
            throw new BizException(409, "订单未能保存，请核对商品、规格和订单记录后再试");
        }
    }
}

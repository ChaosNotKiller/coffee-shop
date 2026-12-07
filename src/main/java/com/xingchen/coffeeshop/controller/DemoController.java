package com.xingchen.coffeeshop.controller;

import com.xingchen.coffeeshop.common.Result;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
public class DemoController {
    @RequestMapping("/api/demo/hello")
    public Result<String> hello(String name) {
        return Result.ok("hello " + name);
    }
}

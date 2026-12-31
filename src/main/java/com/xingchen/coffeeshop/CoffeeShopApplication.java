package com.xingchen.coffeeshop;

import org.springframework.boot.SpringApplication;
import org.springframework.scheduling.annotation.EnableScheduling;
import org.springframework.boot.autoconfigure.SpringBootApplication;

@SpringBootApplication
@EnableScheduling // 开启定时任务 给后面的下单15分钟定时关闭用
public class CoffeeShopApplication {

    public static void main(String[] args) {
        var context = SpringApplication.run(CoffeeShopApplication.class, args);
        String port = context.getEnvironment().getProperty("local.server.port");
        System.out.println("启动成功：http://localhost:" + port + "/login.html");
    }

}

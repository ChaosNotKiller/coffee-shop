package com.xingchen.coffeeshop.controller;

import com.xingchen.coffeeshop.common.PageResult;
import com.xingchen.coffeeshop.common.Result;
import com.xingchen.coffeeshop.entity.Category;
import com.xingchen.coffeeshop.entity.Product;
import com.xingchen.coffeeshop.entity.SpecGroup;
import com.xingchen.coffeeshop.service.CatalogService;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import java.util.List;

@RestController
@RequestMapping("/api")
public class CatalogController {

    private final CatalogService catalogService;

    public CatalogController(CatalogService catalogService) {
        this.catalogService = catalogService;
    }

    @GetMapping("/categories")
    public Result<List<Category>> categories(@RequestParam(defaultValue = "false") boolean onSale) {
        return Result.ok(onSale ? catalogService.listOnSaleCategories() : catalogService.listCategories());
    }

    @GetMapping("/specs")
    public Result<List<SpecGroup>> specs() {
        return Result.ok(catalogService.listSpecs());
    }

    @GetMapping("/products")
    public Result<PageResult<Product>> products(
            @RequestParam(required = false) Long categoryId,
            @RequestParam(required = false) String keyword,
            @RequestParam(defaultValue = "1") int page,
            @RequestParam(defaultValue = "8") int size) {
        size = Math.min(size, 50);
        return Result.ok(catalogService.pageForCustomer(categoryId, keyword, page, size));
    }

    @GetMapping("/products/{id}")
    public Result<Product> product(@PathVariable Long id) {
        return Result.ok(catalogService.findProduct(id));
    }
}
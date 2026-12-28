package com.xingchen.coffeeshop.service;

import com.xingchen.coffeeshop.common.BizException;
import com.xingchen.coffeeshop.common.PageResult;
import com.xingchen.coffeeshop.entity.Category;
import com.xingchen.coffeeshop.entity.Product;
import com.xingchen.coffeeshop.entity.SpecGroup;
import com.xingchen.coffeeshop.entity.SpecOption;
import com.xingchen.coffeeshop.mapper.CategoryMapper;
import com.xingchen.coffeeshop.mapper.ProductMapper;
import com.xingchen.coffeeshop.mapper.SpecMapper;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;


@Service
public class CatalogService {
    private final CategoryMapper categoryMapper;
    private final ProductMapper productMapper;
    private final SpecMapper specMapper;

    public CatalogService(CategoryMapper categoryMapper, ProductMapper productMapper, SpecMapper specMapper) {
        this.categoryMapper = categoryMapper;
        this.productMapper = productMapper;
        this.specMapper = specMapper;
    }


    public List<Category> listCategories() {
        return categoryMapper.listAll();
    }



    public List<SpecGroup> listSpecs() {
        List<SpecGroup> groups = specMapper.listGroups();
        List<SpecOption> options = specMapper.listAllOptions();
        Map<Long, List<SpecOption>> byGroup = options.stream()
                .collect(Collectors.groupingBy(SpecOption::getGroupId));

        for (SpecGroup group : groups) {
            List<SpecOption> list = new ArrayList<>(byGroup.getOrDefault(group.getId(), List.of()));
            // 只把启用中的选项给顾客看
            list.removeIf(o -> o.getEnabled() == null || o.getEnabled() == 0);
            list.sort(Comparator.comparing(SpecOption::getSort, Comparator.nullsLast(Integer::compareTo)));
            group.setOptions(list);
        }
        return groups;
    }

    public List<SpecGroup> listSpecsForAdmin() {
        List<SpecGroup> groups = specMapper.listGroups();
        Map<Long, List<SpecOption>> byGroup = specMapper.listAllOptions().stream()
                .collect(Collectors.groupingBy(SpecOption::getGroupId));
        for (SpecGroup group : groups) {
            group.setOptions(byGroup.getOrDefault(group.getId(), new ArrayList<>()));
        }
        return groups;
    }

    public void updateSpecOption(Long id, String label, BigDecimal extraPrice, Integer enabled) {
        if (specMapper.findOptionById(id) == null) {
            throw new BizException("规格选项不存在");
        }
        if (label == null || label.trim().isEmpty()) {
            throw new BizException("规格名称不能为空");
        }
        if (extraPrice == null || extraPrice.compareTo(BigDecimal.ZERO) < 0) {
            throw new BizException("加价不能是负数");
        }
        specMapper.updateOption(id, label.trim(), extraPrice, enabled == null ? 1 : enabled);
    }

    public void addSpecOption(Long groupId, String label, BigDecimal extraPrice) {
        boolean groupExists = specMapper.listGroups().stream().anyMatch(g -> g.getId().equals(groupId));
        if (!groupExists) {
            throw new BizException("规格组不存在");
        }
        if (label == null || label.trim().isEmpty()) {
            throw new BizException("规格名称不能为空");
        }
        if (extraPrice != null && extraPrice.compareTo(BigDecimal.ZERO) < 0) {
            throw new BizException("加价不能是负数");
        }
        SpecOption option = new SpecOption();
        option.setGroupId(groupId);
        option.setLabel(label.trim());
        option.setExtraPrice(extraPrice == null ? BigDecimal.ZERO : extraPrice);
        option.setSort(99);
        option.setEnabled(1);
        specMapper.insertOption(option);
    }

    public PageResult<Product> pageForCustomer(Long categoryId, String keyword, int page, int size) {
        int offset = (page - 1) * size;
        List<Product> list = productMapper.page("ON", categoryId, keyword, offset, size);
        long total = productMapper.count("ON", categoryId, keyword);
        return PageResult.of(total, list);
    }

    public PageResult<Product> pageForAdmin(Long categoryId, String keyword, String status, int page, int size) {
        int offset = (page - 1) * size;
        List<Product> list = productMapper.page(status, categoryId, keyword, offset, size);
        long total = productMapper.count(status, categoryId, keyword);
        return PageResult.of(total, list);
    }

    public Product findProduct(Long id) {
        Product product = productMapper.findById(id);
        if (product == null) {
            throw new BizException("商品不存在");
        }
        return product;
    }

    public void createProduct(Product form) {
        checkProduct(form);
        form.setStatus("ON");
        form.setSort(form.getSort() == null ? 0 : form.getSort());
        form.setCreatedAt(LocalDateTime.now());
        productMapper.insert(form);
    }

    public void updateProduct(Product form) {
        if (form.getId() == null) {
            throw new BizException("缺少商品 id");
        }
        checkProduct(form);
        form.setSort(form.getSort() == null ? 0 : form.getSort());
        productMapper.update(form);
    }

    public void changeStatus(Long id, String status) {
        if (!"ON".equals(status) && !"OFF".equals(status)) {
            throw new BizException("状态只能是 ON 或 OFF");
        }
        if (productMapper.updateStatus(id, status) == 0) {
            throw new BizException("商品不存在");
        }
    }

    public void deleteProduct(Long id) {
        String message = "该商品已有订单记录，请使用下架 OFF 而不是删除";
        if (productMapper.hasOrderItem(id)) {
            throw new BizException(message);
        }
        try {
            if (productMapper.deleteById(id) == 0) {
                throw new BizException("商品不存在");
            }
        } catch (DataIntegrityViolationException e) {
            // 检查和删除之间可能刚好有人下单，外键仍能拦住删除。
            throw new BizException(message);
        }
    }

    private void checkProduct(Product form) {
        if (form.getCategoryId() == null) {
            throw new BizException("请选择分类");
        }
        boolean categoryExists = categoryMapper.listAll().stream()
                .anyMatch(c -> c.getId().equals(form.getCategoryId()));
        if (!categoryExists) {
            throw new BizException("分类不存在");
        }
        if (form.getName() == null || form.getName().trim().isEmpty()) {
            throw new BizException("商品名称不能为空");
        }
        if (form.getBasePrice() == null || form.getBasePrice().compareTo(BigDecimal.ZERO) < 0) {
            throw new BizException("基础价格不能为空或负数");
        }
        form.setName(form.getName().trim());
    }
}

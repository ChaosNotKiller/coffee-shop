package com.xingchen.coffeeshop.mapper;

import com.xingchen.coffeeshop.entity.Category;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Select;

import java.util.List;

//商品分类
@Mapper
public interface CategoryMapper {

    @Select("select * from t_category order by sort, id")
    List<Category> listAll();

    @Select("select c.* from t_category c where exists "
            + "(select 1 from t_product p where p.category_id=c.id and p.status='ON') order by c.sort, c.id")
    List<Category> listOnSale();
}
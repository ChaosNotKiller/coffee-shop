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
}
package com.xingchen.coffeeshop.mapper;

import com.xingchen.coffeeshop.entity.Product;
import org.apache.ibatis.annotations.Delete;
import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Options;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;
import org.apache.ibatis.annotations.Update;

import java.util.List;

//商品 SQL
@Mapper
public interface ProductMapper {

    @Select("select p.*, c.name as category_name from t_product p "
            + "left join t_category c on c.id = p.category_id where p.id = #{id}")
    Product findById(@Param("id") Long id);
    //该sql语句使用了ai辅助 Java拼接sql语句麻烦
    @Select("""
            <script>
            select p.*, c.name as category_name
            from t_product p
            left join t_category c on c.id = p.category_id
            where 1 = 1
            <if test="status != null and status != ''">
                and p.status = #{status}
            </if>
            <if test="categoryId != null">
                and p.category_id = #{categoryId}
            </if>
            <if test="keyword != null and keyword != ''">
                and p.name like concat('%', #{keyword}, '%')
            </if>
            order by p.category_id, p.sort, p.id
            limit #{size} offset #{offset}
            </script>
            """)
    List<Product> page(@Param("status") String status,
                       @Param("categoryId") Long categoryId,
                       @Param("keyword") String keyword,
                       @Param("offset") int offset,
                       @Param("size") int size);

    @Select("""
            <script>
            select count(*) from t_product p
            left join t_category c on c.id = p.category_id
            where 1 = 1
            <if test="status != null and status != ''">
                and p.status = #{status}
            </if>
            <if test="categoryId != null">
                and p.category_id = #{categoryId}
            </if>
            <if test="keyword != null and keyword != ''">
                and p.name like concat('%', #{keyword}, '%')
            </if>
            </script>
            """)
    long count(@Param("status") String status,
               @Param("categoryId") Long categoryId,
               @Param("keyword") String keyword);

    @Insert("insert into t_product (category_id, name, description, image_url, base_price, status, sort, created_at) "
            + "values (#{categoryId}, #{name}, #{description}, #{imageUrl}, #{basePrice}, #{status}, #{sort}, #{createdAt})")
    @Options(useGeneratedKeys = true, keyProperty = "id")
    int insert(Product product);

    @Update("update t_product set category_id = #{categoryId}, name = #{name}, description = #{description}, "
            + "image_url = #{imageUrl}, base_price = #{basePrice}, sort = #{sort} where id = #{id}")
    int update(Product product);

    //    上下架
    @Update("update t_product set status = #{status} where id = #{id}")
    int updateStatus(@Param("id") Long id, @Param("status") String status);

    @Select("select exists(select 1 from t_order_item where product_id = #{id})")
    boolean hasOrderItem(@Param("id") Long id);

    @Delete("delete from t_product where id = #{id}")
    int deleteById(@Param("id") Long id);
}

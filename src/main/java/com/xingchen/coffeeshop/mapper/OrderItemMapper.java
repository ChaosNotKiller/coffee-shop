package com.xingchen.coffeeshop.mapper;

import com.xingchen.coffeeshop.entity.OrderItem;
import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

import java.util.List;

@Mapper
public interface OrderItemMapper {


    @Insert("""
            <script>
            insert into t_order_item (order_id, product_id, product_name, spec_text, unit_price, quantity, subtotal)
            values
            <foreach collection="items" item="it" separator=",">
                (#{it.orderId}, #{it.productId}, #{it.productName}, #{it.specText}, #{it.unitPrice}, #{it.quantity}, #{it.subtotal})
            </foreach>
            </script>
            """)
    int batchInsert(@Param("items") List<OrderItem> items);

    @Select("select * from t_order_item where order_id = #{orderId} order by id")
    List<OrderItem> listByOrderId(@Param("orderId") Long orderId);
}

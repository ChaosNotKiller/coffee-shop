package com.xingchen.coffeeshop.mapper;

import com.xingchen.coffeeshop.entity.Order;
import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Options;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;
import org.apache.ibatis.annotations.Update;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;


@Mapper
public interface OrderMapper {

    @Insert("insert into t_order (order_no, user_id, status, total_amount, remark, cancel_request, created_at) "
            + "values (#{orderNo}, #{userId}, #{status}, #{totalAmount}, #{remark}, 0, #{createdAt})")
    @Options(useGeneratedKeys = true, keyProperty = "id")
    int insert(Order order);

    @Select("select o.*, u.nickname as customer_name, u.username as customer_username, u.phone as customer_phone "
            + "from t_order o left join t_user u on u.id = o.user_id where o.id = #{id}")
    Order findById(@Param("id") Long id);

    @Select("""
            <script>
            select o.*, u.nickname as customer_name
            from t_order o
            left join t_user u on u.id = o.user_id
            where o.user_id = #{userId}
            <if test="status != null and status != ''">
                and o.status = #{status}
            </if>
            order by o.id desc
            limit #{size} offset #{offset}
            </script>
            """)
    List<Order> pageByUser(@Param("userId") Long userId,
                           @Param("status") String status,
                           @Param("offset") int offset,
                           @Param("size") int size);

    @Select("""
            <script>
            select count(*) from t_order o
            where o.user_id = #{userId}
            <if test="status != null and status != ''">
                and o.status = #{status}
            </if>
            </script>
            """)
    long countByUser(@Param("userId") Long userId, @Param("status") String status);

    @Select("""
            <script>
            select o.*, u.nickname as customer_name, u.username as customer_username, u.phone as customer_phone
            from t_order o
            left join t_user u on u.id = o.user_id
            where 1 = 1
            <if test="status != null and status != ''">
                and o.status = #{status}
            </if>
            <if test="dateStart != null">
                and o.created_at &gt;= #{dateStart} and o.created_at &lt; #{dateEnd}
            </if>
            <if test="keyword != null and keyword != ''">
                and (u.nickname like concat('%', #{keyword}, '%')
                     or u.username like concat('%', #{keyword}, '%')
                     or u.phone like concat('%', #{keyword}, '%')
                     or o.order_no like concat('%', #{keyword}, '%'))
            </if>
            order by o.id desc
            limit #{size} offset #{offset}
            </script>
            """)
    List<Order> pageForAdmin(@Param("status") String status,
                             @Param("dateStart") LocalDateTime dateStart,
                             @Param("dateEnd") LocalDateTime dateEnd,
                             @Param("keyword") String keyword,
                             @Param("offset") int offset,
                             @Param("size") int size);

    @Select("""
            <script>
            select count(*) from t_order o
            left join t_user u on u.id = o.user_id
            where 1 = 1
            <if test="status != null and status != ''">
                and o.status = #{status}
            </if>
            <if test="dateStart != null">
                and o.created_at &gt;= #{dateStart} and o.created_at &lt; #{dateEnd}
            </if>
            <if test="keyword != null and keyword != ''">
                and (u.nickname like concat('%', #{keyword}, '%')
                     or u.username like concat('%', #{keyword}, '%')
                     or u.phone like concat('%', #{keyword}, '%')
                     or o.order_no like concat('%', #{keyword}, '%'))
            </if>
            </script>
            """)
    long countForAdmin(@Param("status") String status,
                       @Param("dateStart") LocalDateTime dateStart,
                       @Param("dateEnd") LocalDateTime dateEnd,
                       @Param("keyword") String keyword);

    @Select("""
            <script>
            select o.*, u.nickname as customer_name, u.phone as customer_phone
            from t_order o
            left join t_user u on u.id = o.user_id
            where o.status = #{status}
            order by
            <choose>
                <when test="status == 'PAID'">o.paid_time asc</when>
                <otherwise>o.id desc</otherwise>
            </choose>
            limit 100
            </script>
            """)
    List<Order> listByStatus(@Param("status") String status);

    @Select("select coalesce(max(cast(pickup_no as unsigned)), 0) from t_order where pickup_date = #{date}")
    long maxPickupNo(@Param("date") LocalDate date);

    // ---------------- 状态流转（每条都带旧状态条件，防止乱改） ----------------

    @Update("update t_order set status = 'PAID', paid_time = #{paidTime}, pickup_no = #{pickupNo}, pickup_date = #{pickupDate} "
            + "where id = #{id} and status = 'UNPAID'")
    int pay(@Param("id") Long id,
            @Param("paidTime") LocalDateTime paidTime,
            @Param("pickupNo") String pickupNo,
            @Param("pickupDate") LocalDate pickupDate);

    @Update("update t_order set status = 'CANCELLED', cancel_time = #{now} where id = #{id} and status = 'UNPAID'")
    int cancelUnpaid(@Param("id") Long id, @Param("now") LocalDateTime now);

    @Update("update t_order set status = 'CANCELLED', cancel_time = #{now}, cancel_request = 0 "
            + "where id = #{id} and status = 'PAID' and cancel_request = 1")
    int cancelPaid(@Param("id") Long id, @Param("now") LocalDateTime now);

    @Update("update t_order set cancel_request = 1, cancel_request_time = #{now} "
            + "where id = #{id} and status = 'PAID' and cancel_request = 0")
    int requestCancel(@Param("id") Long id, @Param("now") LocalDateTime now);

    @Update("update t_order set cancel_request = 0 where id = #{id} and status = 'PAID' and cancel_request = 1")
    int rejectCancel(@Param("id") Long id);

    @Update("update t_order set status = 'MAKING', accept_time = #{now} "
            + "where id = #{id} and status = 'PAID' and cancel_request = 0")
    int accept(@Param("id") Long id, @Param("now") LocalDateTime now);

    @Update("update t_order set status = 'DONE', finish_time = #{now} where id = #{id} and status = 'MAKING'")
    int finish(@Param("id") Long id, @Param("now") LocalDateTime now);

    @Update("update t_order set status = 'CANCELLED', cancel_time = #{now} "
            + "where status = 'UNPAID' and created_at < #{deadline}")
    int autoCloseUnpaid(@Param("now") LocalDateTime now, @Param("deadline") LocalDateTime deadline);
}

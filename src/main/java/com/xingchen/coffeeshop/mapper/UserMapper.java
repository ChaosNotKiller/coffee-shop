package com.xingchen.coffeeshop.mapper;

import com.xingchen.coffeeshop.entity.User;
import org.apache.ibatis.annotations.*;
import java.util.List;



@Mapper
public interface UserMapper {

    @Select("SELECT * FROM t_user WHERE username = #{username}")
    User findByUsername(String username);

    @Select("SELECT * FROM t_user WHERE id = #{id}")
    User findById(Long id);

    // 新账号由后端明确写入启用状态和初始会话版本，忽略前端传入的状态。
    @Insert("INSERT INTO t_user (username, password, nickname, phone, role, enabled, session_version, created_at) "
            + "VALUES (#{username}, #{password}, #{nickname}, #{phone}, #{role}, #{enabled}, #{sessionVersion}, #{createdAt})")
    @Options(useGeneratedKeys = true, keyProperty = "id")
    int insert(User user);

    @Select("SELECT COUNT(*) FROM t_order WHERE user_id = #{id}")
    long countOrders(@Param("id") Long id);

    @Delete("DELETE FROM t_user WHERE id = #{id}")
    int deleteById(@Param("id") Long id);

    @Update("UPDATE t_user SET nickname = #{nickname}, phone = #{phone} WHERE id = #{id}")
    int updateProfile(User user);

    @Update("UPDATE t_user SET nickname = #{nickname}, phone = #{phone}, role = #{role} WHERE id = #{id}")
    int updateByAdmin(User user);

    @Update("UPDATE t_user SET password = #{password} WHERE id = #{id}")
    int updatePassword(@Param("id") Long id, @Param("password") String password);

    // 切换状态之前的所有会话失效
    @Update("UPDATE t_user SET enabled = #{enabled}, session_version = session_version + 1 "
            + "WHERE id = #{id} AND enabled != #{enabled}")
    int updateEnabled(@Param("id") Long id, @Param("enabled") int enabled);

    //分页查询
    @Select("""
            <script>
            select * from t_user
            where 1 = 1
            <if test="keyword != null and keyword != ''">
                and (username like concat('%', #{keyword}, '%') or nickname like concat('%', #{keyword}, '%'))
            </if>
            <if test="role != null and role != ''">
                and role = #{role}
            </if>
            order by id
            limit #{size} offset #{offset}
            </script>
            """)
    List<User> page(@Param("keyword") String keyword,
                    @Param("role") String role,
                    @Param("offset") int offset,
                    @Param("size") int size);


    @Select("""
            <script>
            select count(*) from t_user
            where 1 = 1
            <if test="keyword != null and keyword != ''">
                and (username like concat('%', #{keyword}, '%') or nickname like concat('%', #{keyword}, '%'))
            </if>
            <if test="role != null and role != ''">
                and role = #{role}
            </if>
            </script>
            """)
    long count(@Param("keyword") String keyword, @Param("role") String role);



}

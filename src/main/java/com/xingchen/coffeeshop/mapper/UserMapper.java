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

    @Insert("INSERT INTO t_user (username, password, nickname, phone, role, created_at) "
            + "VALUES (#{username}, #{password}, #{nickname}, #{phone}, #{role}, #{createdAt})")
    @Options(useGeneratedKeys = true, keyProperty = "id")
    int insert(User user);

    @Update("UPDATE t_user SET nickname = #{nickname}, phone = #{phone} WHERE id = #{id}")
    int updateProfile(User user);

    @Update("UPDATE t_user SET nickname = #{nickname}, phone = #{phone}, role = #{role} WHERE id = #{id}")
    int updateByAdmin(User user);

    @Update("UPDATE t_user SET password = #{password} WHERE id = #{id}")
    int updatePassword(@Param("id") Long id, @Param("password") String password);

    @Delete("DELETE FROM t_user WHERE id = #{id}")
    int deleteById(Long id);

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

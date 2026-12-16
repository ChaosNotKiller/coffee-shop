package com.xingchen.coffeeshop.mapper;


import com.xingchen.coffeeshop.entity.SpecGroup;
import com.xingchen.coffeeshop.entity.SpecOption;
import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Options;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;
import org.apache.ibatis.annotations.Update;

import java.math.BigDecimal;
import java.util.List;

@Mapper
public interface SpecMapper {
    @Select("select * from t_spec_group order by sort, id")
    List<SpecGroup> listGroups();

    @Select("select * from t_spec_option order by group_id, sort, id")
    List<SpecOption> listAllOptions();

    @Select("select * from t_spec_option where id = #{id}")
    SpecOption findOptionById(@Param("id") Long id);

    @Update("update t_spec_option set label = #{label}, extra_price = #{extraPrice}, enabled = #{enabled} where id = #{id}")
    int updateOption(@Param("id") Long id,
                     @Param("label") String label,
                     @Param("extraPrice") BigDecimal extraPrice,
                     @Param("enabled") Integer enabled);

    @Insert("insert into t_spec_option (group_id, label, extra_price, sort, enabled) "
            + "values (#{groupId}, #{label}, #{extraPrice}, #{sort}, #{enabled})")
    @Options(useGeneratedKeys = true, keyProperty = "id")
    int insertOption(SpecOption option);
}

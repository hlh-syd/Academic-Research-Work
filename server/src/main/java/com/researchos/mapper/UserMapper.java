package com.researchos.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.researchos.entity.UserEntity;
import org.apache.ibatis.annotations.Mapper;

@Mapper
public interface UserMapper extends BaseMapper<UserEntity> {
}

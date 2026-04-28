package com.researchos.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.researchos.entity.KnowledgeFileEntity;
import java.util.List;
import java.util.Map;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

@Mapper
public interface KnowledgeFileMapper extends BaseMapper<KnowledgeFileEntity> {
  @Select("""
      SELECT kf.*, f.name AS folder_name
      FROM knowledge_files kf
      JOIN knowledge_folders f ON f.id = kf.folder_id
      WHERE kf.user_id = #{userId}
      ORDER BY kf.created_at DESC
      """)
  List<Map<String, Object>> listWithFolderName(@Param("userId") Long userId);

  @Select("""
      SELECT kf.*, f.name AS folder_name
      FROM knowledge_files kf
      JOIN knowledge_folders f ON f.id = kf.folder_id
      WHERE kf.id = #{fileId} AND kf.user_id = #{userId}
      """)
  List<Map<String, Object>> oneWithFolderName(@Param("fileId") Long fileId, @Param("userId") Long userId);
}

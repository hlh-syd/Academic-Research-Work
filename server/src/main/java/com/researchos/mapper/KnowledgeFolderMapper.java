package com.researchos.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.researchos.entity.KnowledgeFolderEntity;
import java.util.List;
import java.util.Map;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

@Mapper
public interface KnowledgeFolderMapper extends BaseMapper<KnowledgeFolderEntity> {
  @Select("""
      SELECT f.id, f.name, f.created_at, f.updated_at, COUNT(kf.id) AS file_count
      FROM knowledge_folders f
      LEFT JOIN knowledge_files kf ON kf.folder_id = f.id
      WHERE f.user_id = #{userId}
      GROUP BY f.id
      ORDER BY f.created_at DESC
      """)
  List<Map<String, Object>> listWithFileCount(@Param("userId") Long userId);

  @Select("""
      SELECT f.id, f.name, f.created_at, f.updated_at, COUNT(kf.id) AS file_count
      FROM knowledge_folders f
      LEFT JOIN knowledge_files kf ON kf.folder_id = f.id
      WHERE f.id = #{folderId} AND f.user_id = #{userId}
      GROUP BY f.id
      """)
  List<Map<String, Object>> oneWithFileCount(@Param("folderId") Long folderId, @Param("userId") Long userId);
}

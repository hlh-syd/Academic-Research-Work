package com.researchos.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.researchos.entity.KnowledgeChunkEntity;
import java.util.List;
import java.util.Map;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

@Mapper
public interface KnowledgeChunkMapper extends BaseMapper<KnowledgeChunkEntity> {
  @Select("""
      SELECT kf.id AS file_id, kf.name, kc.chunk_index, kc.content,
             MATCH(kc.content) AGAINST(#{query} IN NATURAL LANGUAGE MODE) AS score
      FROM knowledge_chunks kc
      JOIN knowledge_files kf ON kf.id = kc.file_id
      WHERE kf.user_id = #{userId}
        AND (MATCH(kc.content) AGAINST(#{query} IN NATURAL LANGUAGE MODE)
             OR kc.content LIKE CONCAT('%', #{query}, '%'))
      ORDER BY score DESC, kf.created_at DESC
      LIMIT 20
      """)
  List<Map<String, Object>> searchMatches(@Param("userId") Long userId, @Param("query") String query);

  @Select("""
      SELECT kc.content
      FROM knowledge_chunks kc
      JOIN knowledge_files kf ON kf.id = kc.file_id
      WHERE kf.user_id = #{userId}
      ORDER BY kf.created_at DESC
      LIMIT #{limit}
      """)
  List<String> recentChunksByUser(@Param("userId") Long userId, @Param("limit") int limit);
}

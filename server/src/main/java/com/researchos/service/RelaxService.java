package com.researchos.service;

import com.researchos.dto.ApiDtos.BaziRequest;
import com.researchos.dto.ApiDtos.RelaxResponse;
import java.util.List;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class RelaxService {
  private final JdbcTemplate jdbc;

  public RelaxService(JdbcTemplate jdbc) {
    this.jdbc = jdbc;
  }

  @Transactional
  public RelaxResponse bazi(Long userId, BaziRequest request) {
    String result = request.birthDate() + " 的分析关键词：稳定推进、适合集中处理长期研究、注意阶段性休息。";
    jdbc.update("INSERT INTO relax_records (user_id, record_type, input_text, result_text) VALUES (?, ?, ?, ?)",
        userId, "BAZI", request.birthDate(), result);
    return new RelaxResponse(result);
  }

  @Transactional
  public RelaxResponse food(Long userId) {
    List<String> foods = List.of("菌菇鸡汤面", "番茄牛肉饭", "三文鱼沙拉", "虾仁蛋炒饭", "豆腐蔬菜煲");
    String result = foods.get((int) (System.currentTimeMillis() % foods.size()));
    jdbc.update("INSERT INTO relax_records (user_id, record_type, result_text) VALUES (?, ?, ?)", userId, "FOOD", result);
    return new RelaxResponse(result);
  }
}

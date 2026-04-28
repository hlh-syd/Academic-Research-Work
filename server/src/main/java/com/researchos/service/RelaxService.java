package com.researchos.service;

import com.researchos.dto.ApiDtos.BaziRequest;
import com.researchos.dto.ApiDtos.RelaxResponse;
import com.researchos.entity.RelaxRecordEntity;
import com.researchos.mapper.RelaxRecordMapper;
import java.util.List;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class RelaxService {
  private final RelaxRecordMapper relaxRecordMapper;

  public RelaxService(RelaxRecordMapper relaxRecordMapper) {
    this.relaxRecordMapper = relaxRecordMapper;
  }

  @Transactional
  public RelaxResponse bazi(Long userId, BaziRequest request) {
    String result = request.birthDate() + " 的分析关键词：稳定推进、适合集中处理长期研究、注意阶段性休息。";
    RelaxRecordEntity entity = new RelaxRecordEntity();
    entity.setUserId(userId);
    entity.setRecordType("BAZI");
    entity.setInputText(request.birthDate());
    entity.setResultText(result);
    relaxRecordMapper.insert(entity);
    return new RelaxResponse(result);
  }

  @Transactional
  public RelaxResponse food(Long userId) {
    List<String> foods = List.of("菌菇鸡汤面", "番茄牛肉饭", "三文鱼沙拉", "虾仁蛋炒饭", "豆腐蔬菜煲");
    String result = foods.get((int) (System.currentTimeMillis() % foods.size()));
    RelaxRecordEntity entity = new RelaxRecordEntity();
    entity.setUserId(userId);
    entity.setRecordType("FOOD");
    entity.setResultText(result);
    relaxRecordMapper.insert(entity);
    return new RelaxResponse(result);
  }
}

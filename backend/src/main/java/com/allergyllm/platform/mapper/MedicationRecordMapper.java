package com.allergyllm.platform.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.allergyllm.platform.medication.MedicationRecord;
import org.apache.ibatis.annotations.Mapper;

@Mapper
public interface MedicationRecordMapper extends BaseMapper<MedicationRecord> {
}

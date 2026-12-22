package cn.iocoder.yudao.module.hrm.dal.mysql.employee.info;

import cn.iocoder.yudao.framework.mybatis.core.mapper.BaseMapperX;
import cn.iocoder.yudao.framework.mybatis.core.query.LambdaQueryWrapperX;
import cn.iocoder.yudao.module.hrm.dal.dataobject.employee.info.HrmEmployeePersonalNoteDO;
import org.apache.ibatis.annotations.Mapper;

import java.time.LocalDateTime;
import java.util.List;

/**
 * HRM 员工个人备忘 Mapper
 *
 * @author 芋道源码
 */
@Mapper
public interface HrmEmployeePersonalNoteMapper extends BaseMapperX<HrmEmployeePersonalNoteDO> {

    default List<HrmEmployeePersonalNoteDO> selectListByEmployeeIdAndReminderTimeBetween(
            Long employeeId, LocalDateTime[] reminderTimes) {
        return selectList(new LambdaQueryWrapperX<HrmEmployeePersonalNoteDO>()
                .eq(HrmEmployeePersonalNoteDO::getEmployeeId, employeeId)
                .betweenIfPresent(HrmEmployeePersonalNoteDO::getReminderTime, reminderTimes)
                .orderByAsc(HrmEmployeePersonalNoteDO::getReminderTime)
                .orderByAsc(HrmEmployeePersonalNoteDO::getId));
    }

}

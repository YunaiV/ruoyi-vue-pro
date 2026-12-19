package cn.iocoder.yudao.module.mes.service.cal.team;

import cn.iocoder.yudao.module.mes.controller.admin.cal.team.vo.shift.MesCalTeamShiftListReqVO;
import cn.iocoder.yudao.module.mes.dal.dataobject.cal.team.MesCalTeamShiftDO;

import java.util.List;

/**
 * MES 班组排班 Service 接口
 *
 * @author 芋道源码
 */
public interface MesCalTeamShiftService {

    /**
     * 按排班计划生成班组排班记录
     *
     * @param planId 排班计划编号
     */
    void generateTeamShiftRecords(Long planId);

    /**
     * 查询符合条件的班组排班列表
     *
     * @param reqVO 查询条件
     * @return 班组排班列表
     */
    List<MesCalTeamShiftDO> getTeamShiftList(MesCalTeamShiftListReqVO reqVO);

    /**
     * 按排班计划编号删除所有排班记录
     *
     * @param planId 排班计划编号
     */
    void deleteTeamShiftByPlanId(Long planId);

    /**
     * 按班组编号删除所有排班记录
     *
     * @param teamId 班组编号
     */
    void deleteTeamShiftByTeamId(Long teamId);

}

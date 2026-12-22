package cn.iocoder.yudao.module.mes.service.cal.plan;

import cn.hutool.core.collection.CollUtil;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.common.util.object.BeanUtils;
import cn.iocoder.yudao.module.mes.controller.admin.cal.plan.vo.MesCalPlanPageReqVO;
import cn.iocoder.yudao.module.mes.controller.admin.cal.plan.vo.MesCalPlanSaveReqVO;
import cn.iocoder.yudao.module.mes.dal.dataobject.cal.plan.MesCalPlanDO;
import cn.iocoder.yudao.module.mes.dal.mysql.cal.plan.MesCalPlanMapper;
import cn.iocoder.yudao.module.mes.enums.cal.MesCalPlanStatusEnum;
import cn.iocoder.yudao.module.mes.enums.cal.MesCalShiftMethodEnum;
import cn.iocoder.yudao.module.mes.enums.cal.MesCalShiftTypeEnum;
import cn.iocoder.yudao.module.mes.service.cal.team.MesCalTeamShiftService;
import cn.hutool.core.util.ObjUtil;
import jakarta.annotation.Resource;
import com.google.common.annotations.VisibleForTesting;
import org.springframework.context.annotation.Lazy;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.validation.annotation.Validated;

import java.time.LocalDate;
import java.util.Collection;
import java.util.Collections;
import java.util.List;

import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception;
import static cn.iocoder.yudao.module.mes.enums.ErrorCodeConstants.*;

/**
 * MES 排班计划 Service 实现类
 *
 * @author 芋道源码
 */
@Service
@Validated
public class MesCalPlanServiceImpl implements MesCalPlanService {

    @Resource
    private MesCalPlanMapper planMapper;

    @Resource
    @Lazy // 延迟加载，避免循环依赖
    private MesCalPlanShiftService planShiftService;
    @Resource
    @Lazy // 延迟加载，避免循环依赖
    private MesCalPlanTeamService planTeamService;
    @Resource
    @Lazy // 延迟加载，避免循环依赖
    private MesCalTeamShiftService teamShiftService;

    @Override
    @Transactional(rollbackFor = Exception.class)
    public Long createPlan(MesCalPlanSaveReqVO createReqVO) {
        // 1. 校验编码唯一
        validatePlanCodeUnique(null, createReqVO.getCode());

        // 2. 插入计划
        MesCalPlanDO plan = BeanUtils.toBean(createReqVO, MesCalPlanDO.class);
        plan.setStatus(MesCalPlanStatusEnum.PREPARE.getStatus()); // 默认草稿
        planMapper.insert(plan);

        // 3. 自动生成默认班次
        if (plan.getShiftType() != null) {
            planShiftService.addDefaultPlanShift(plan.getId(), plan.getShiftType());
        }
        return plan.getId();
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void updatePlan(MesCalPlanSaveReqVO updateReqVO) {
        // 1.1 校验存在
        MesCalPlanDO existPlan = validatePlanExists(updateReqVO.getId());
        // 1.2 校验计划未确认（已确认不允许编辑）
        if (MesCalPlanStatusEnum.CONFIRMED.getStatus().equals(existPlan.getStatus())) {
            throw exception(CAL_PLAN_NOT_PREPARE);
        }
        // 1.3 校验编码唯一
        validatePlanCodeUnique(updateReqVO.getId(), updateReqVO.getCode());

        // 2.1 倒班字段联动清理：单白班不倒班，倒班方式非按天时不需要倒班天数
        updateReqVO.setStatus(null); // 不允许通过 update 修改状态，状态变更走专用接口
        boolean clearShiftMethod = MesCalShiftTypeEnum.SINGLE.getType().equals(updateReqVO.getShiftType());
        boolean clearShiftCount = clearShiftMethod || updateReqVO.getShiftMethod() == null
                || !MesCalShiftMethodEnum.DAY.getMethod().equals(updateReqVO.getShiftMethod());
        if (clearShiftMethod) {
            updateReqVO.setShiftMethod(null);
        }
        if (clearShiftCount) {
            updateReqVO.setShiftCount(null);
        }
        // 2.2 更新
        MesCalPlanDO updateObj = BeanUtils.toBean(updateReqVO, MesCalPlanDO.class);
        planMapper.updateForSave(updateObj, clearShiftMethod, clearShiftCount);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void confirmPlan(Long id) {
        // 1.1 校验存在 + 校验状态为草稿
        MesCalPlanDO plan = validatePlanPrepare(id);
        // 1.2 校验班组数量与轮班方式匹配
        validateTeamCountForConfirm(id, plan.getShiftType());

        // 2. 更新状态为已确认
        MesCalPlanDO updateObj = new MesCalPlanDO();
        updateObj.setId(id);
        updateObj.setStatus(MesCalPlanStatusEnum.CONFIRMED.getStatus());
        planMapper.updateById(updateObj);

        // 3. 生成班组排班记录
        teamShiftService.generateTeamShiftRecords(id);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void deletePlan(Long id) {
        // 1.1 校验存在 + 校验状态为草稿
        validatePlanPrepare(id);

        // 2.1 级联删除班次 + 班组关联
        planShiftService.deletePlanShiftByPlanId(id);
        planTeamService.deletePlanTeamByPlanId(id);
        // 2.2 删除计划
        planMapper.deleteById(id);
    }

    @Override
    public MesCalPlanDO getPlan(Long id) {
        return planMapper.selectById(id);
    }

    @Override
    public List<MesCalPlanDO> getPlanList(Collection<Long> ids) {
        if (CollUtil.isEmpty(ids)) {
            return Collections.emptyList();
        }
        return planMapper.selectByIds(ids);
    }

    @Override
    public PageResult<MesCalPlanDO> getPlanPage(MesCalPlanPageReqVO pageReqVO) {
        return planMapper.selectPage(pageReqVO);
    }

    @Override
    public List<MesCalPlanDO> getPlanListByStatusAndDay(Integer status, LocalDate day) {
        return planMapper.selectListByStatusAndDay(status, day);
    }

    @Override
    public MesCalPlanDO validatePlanPrepare(Long planId) {
        MesCalPlanDO plan = validatePlanExists(planId);
        if (ObjUtil.notEqual(MesCalPlanStatusEnum.PREPARE.getStatus(), plan.getStatus())) {
            throw exception(CAL_PLAN_NOT_PREPARE);
        }
        return plan;
    }

    /**
     * 校验排班计划存在
     */
    @VisibleForTesting
    MesCalPlanDO validatePlanExists(Long id) {
        MesCalPlanDO plan = planMapper.selectById(id);
        if (plan == null) {
            throw exception(CAL_PLAN_NOT_EXISTS);
        }
        return plan;
    }

    /**
     * 校验排班计划编码唯一
     */
    @VisibleForTesting
    void validatePlanCodeUnique(Long id, String code) {
        MesCalPlanDO plan = planMapper.selectByCode(code);
        if (plan == null) {
            return;
        }
        if (ObjUtil.notEqual(plan.getId(), id)) {
            throw exception(CAL_PLAN_CODE_DUPLICATE);
        }
    }

    /**
     * 确认排班计划时，校验班组数量是否与轮班方式匹配
     *
     * 排班只会使用轮班方式所需数量的班组，多出的班组不会参与轮休或替班，因此要求数量一致，避免被静默忽略 https://t.zsxq.com/XdcRW
     */
    @VisibleForTesting
    void validateTeamCountForConfirm(Long planId, Integer shiftType) {
        Long teamCount = planTeamService.getPlanTeamCountByPlanId(planId);
        MesCalShiftTypeEnum shiftTypeEnum = MesCalShiftTypeEnum.valueOf(shiftType);
        if (teamCount == null || teamCount != shiftTypeEnum.getRequiredTeamCount()) {
            throw exception(CAL_PLAN_TEAM_COUNT_NOT_MATCH);
        }
    }

}

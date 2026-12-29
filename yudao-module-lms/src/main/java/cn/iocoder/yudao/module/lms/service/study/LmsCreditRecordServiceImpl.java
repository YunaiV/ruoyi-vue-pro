package cn.iocoder.yudao.module.lms.service.study;

import cn.hutool.core.util.IdUtil;
import cn.hutool.core.util.ObjUtil;
import cn.hutool.core.util.StrUtil;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.module.lms.controller.admin.study.vo.credit.LmsCreditRecordCreateReqVO;
import cn.iocoder.yudao.module.lms.controller.admin.study.vo.credit.LmsCreditRecordPageReqVO;
import cn.iocoder.yudao.module.lms.controller.admin.study.vo.credit.LmsCreditSummaryPageReqVO;
import cn.iocoder.yudao.module.lms.dal.dataobject.course.LmsCourseDO;
import cn.iocoder.yudao.module.lms.dal.dataobject.study.LmsCreditRecordDO;
import cn.iocoder.yudao.module.lms.dal.dataobject.study.LmsEnrollmentDO;
import cn.iocoder.yudao.module.lms.dal.mysql.study.LmsCreditRecordMapper;
import cn.iocoder.yudao.module.lms.enums.study.LmsCreditBizTypeEnum;
import cn.iocoder.yudao.module.lms.enums.study.LmsEnrollmentStatusEnum;
import cn.iocoder.yudao.module.lms.service.course.LmsCourseService;
import cn.iocoder.yudao.module.system.api.dept.DeptApi;
import cn.iocoder.yudao.module.system.api.dept.dto.DeptRespDTO;
import cn.iocoder.yudao.module.system.api.user.AdminUserApi;
import cn.iocoder.yudao.module.system.api.user.dto.AdminUserRespDTO;
import jakarta.annotation.Resource;
import org.springframework.context.annotation.Lazy;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.validation.annotation.Validated;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Set;

import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.convertSet;

/**
 * LMS 年度学分 Service 实现类
 *
 * @author 芋道源码
 */
@Service
@Validated
public class LmsCreditRecordServiceImpl implements LmsCreditRecordService {

    @Resource
    private LmsCreditRecordMapper creditRecordMapper;

    @Resource
    @Lazy // 延迟，避免循环依赖报错
    private LmsEnrollmentService enrollmentService;
    @Resource
    private LmsCourseService courseService;

    @Resource
    private AdminUserApi adminUserApi;
    @Resource
    private DeptApi deptApi;

    @Override
    @Transactional(rollbackFor = Exception.class, isolation = Isolation.READ_COMMITTED) // 锁定课程后，读取最新的流水
    public void createCourseCreditRecord(Long enrollmentId) {
        // 1. 校验已完课且课程有学分
        LmsEnrollmentDO enrollment = enrollmentService.getEnrollment(enrollmentId);
        if (enrollment == null || ObjUtil.notEqual(enrollment.getStatus(), LmsEnrollmentStatusEnum.FINISHED.getStatus())) {
            return;
        }
        LmsCourseDO course = courseService.getCourse(enrollment.getCourseId());
        if (course == null || course.getCredit().signum() <= 0) {
            return;
        }

        // 2.1 每门课程每年最多入账一次；同一课程的自主选课与计划选课可能同时完课，锁定课程后再查重
        courseService.validateCourseExistsForUpdate(course.getId());
        LocalDateTime gainTime = enrollment.getFinishTime();
        String bizKey = String.format(LmsCreditRecordDO.BIZ_KEY_COURSE_FORMAT, course.getId(), gainTime.getYear());
        LmsCreditRecordDO existRecord = creditRecordMapper.selectByUserIdAndBizKey(enrollment.getUserId(), bizKey);
        if (existRecord != null) {
            return;
        }
        // 2.2 插入完课流水
        LmsCreditRecordDO record = new LmsCreditRecordDO().setUserId(enrollment.getUserId()).setDeptId(enrollment.getDeptId())
                .setBizType(LmsCreditBizTypeEnum.COURSE.getType()).setBizKey(bizKey).setEnrollmentId(enrollmentId)
                .setCourseId(course.getId()).setCredit(course.getCredit()).setCreditYear(gainTime.getYear())
                .setGainTime(gainTime).setRemark(StrUtil.maxLength("完成课程：" + course.getName(), 250));
        creditRecordMapper.insert(record);
    }

    @Override
    public Long createManualCreditRecord(LmsCreditRecordCreateReqVO createReqVO) {
        // 1. 校验学员存在
        AdminUserRespDTO user = adminUserApi.validateUser(createReqVO.getUserId());

        // 2. 插入调整流水；重复提交由 Controller 的 @Idempotent 拦截
        String bizKey = String.format(LmsCreditRecordDO.BIZ_KEY_MANUAL_FORMAT, IdUtil.fastSimpleUUID());
        LmsCreditRecordDO record = new LmsCreditRecordDO().setUserId(user.getId())
                .setDeptId(ObjUtil.defaultIfNull(user.getDeptId(), 0L)).setBizType(LmsCreditBizTypeEnum.MANUAL.getType())
                .setBizKey(bizKey).setCredit(createReqVO.getCredit()).setCreditYear(createReqVO.getCreditYear())
                .setRemark(createReqVO.getRemark())
                .setGainTime(ObjUtil.defaultIfNull(createReqVO.getGainTime(), LocalDateTime.now()));
        creditRecordMapper.insert(record);
        return record.getId();
    }

    @Override
    public PageResult<LmsCreditRecordDO> getCreditRecordPage(LmsCreditRecordPageReqVO pageReqVO) {
        // 1. 按昵称、部门过滤学员
        Set<Long> userIds = getUserIdsByNickname(pageReqVO.getNickname());
        if (userIds != null && userIds.isEmpty()) {
            return PageResult.empty();
        }
        Set<Long> deptIds = getDeptIdsWithChildren(pageReqVO.getDeptId());

        // 2. 查询学分流水分页
        return creditRecordMapper.selectPage(pageReqVO, userIds, deptIds);
    }

    @Override
    public PageResult<LmsCreditRecordDO> getCreditSummaryPage(LmsCreditSummaryPageReqVO pageReqVO) {
        // 1. 按昵称、部门过滤学员
        Set<Long> userIds = getUserIdsByNickname(pageReqVO.getNickname());
        if (userIds != null && userIds.isEmpty()) {
            return PageResult.empty();
        }
        Set<Long> deptIds = getDeptIdsWithChildren(pageReqVO.getDeptId());

        // 2. 按用户汇总分页
        return creditRecordMapper.selectPageGroupByUserId(pageReqVO, userIds, deptIds);
    }

    /**
     * 查询昵称匹配的用户编号
     *
     * @param nickname 用户昵称，模糊匹配
     * @return 用户编号集合；昵称为空时返回 null，表示不过滤
     */
    private Set<Long> getUserIdsByNickname(String nickname) {
        if (StrUtil.isBlank(nickname)) {
            return null;
        }
        List<AdminUserRespDTO> users = adminUserApi.getUserListByNickname(nickname);
        return convertSet(users, AdminUserRespDTO::getId);
    }

    /**
     * 查询部门及其子部门的编号
     *
     * @param deptId 部门编号
     * @return 部门编号集合；部门编号为空时返回 null，表示不过滤
     */
    private Set<Long> getDeptIdsWithChildren(Long deptId) {
        if (deptId == null) {
            return null;
        }
        List<DeptRespDTO> childDepts = deptApi.getChildDeptList(deptId);
        Set<Long> deptIds = convertSet(childDepts, DeptRespDTO::getId);
        deptIds.add(deptId);
        return deptIds;
    }

    @Override
    public List<LmsCreditRecordDO> getCreditRecordList(Long userId, Integer creditYear) {
        return creditRecordMapper.selectListByUserIdAndCreditYear(userId, creditYear);
    }

}

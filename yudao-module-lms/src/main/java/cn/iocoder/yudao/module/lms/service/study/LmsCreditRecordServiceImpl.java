package cn.iocoder.yudao.module.lms.service.study;

import cn.hutool.core.collection.CollUtil;
import cn.hutool.core.util.IdUtil;
import cn.hutool.core.util.ObjUtil;
import cn.hutool.core.util.StrUtil;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.common.util.collection.MapUtils;
import cn.iocoder.yudao.module.lms.controller.admin.study.vo.credit.LmsCreditRecordCreateReqVO;
import cn.iocoder.yudao.module.lms.controller.admin.study.vo.credit.LmsCreditRecordPageReqVO;
import cn.iocoder.yudao.module.lms.controller.admin.study.vo.credit.LmsCreditSummaryPageReqVO;
import cn.iocoder.yudao.module.lms.controller.admin.study.vo.credit.LmsCreditSummaryRespVO;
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

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception;
import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.convertList;
import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.convertSet;
import static cn.iocoder.yudao.module.lms.enums.ErrorCodeConstants.*;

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
        if (course == null || course.getCredit() == null || course.getCredit().signum() <= 0) {
            return;
        }

        // 2. 每门课程每年最多入账一次；同一课程的自主选课与计划选课可能同时完课，锁定课程后再查重
        courseService.validateCourseExistsForUpdate(course.getId());
        LocalDateTime gainTime = ObjUtil.defaultIfNull(enrollment.getFinishTime(), LocalDateTime.now());
        String bizKey = String.format("COURSE:%d:%d", course.getId(), gainTime.getYear());
        // TODO @AI：bizKey？是不是 DO 里枚举下格式？
        if (creditRecordMapper.selectByUserIdAndBizKey(enrollment.getUserId(), bizKey) != null) {
            return;
        }
        creditRecordMapper.insert(new LmsCreditRecordDO().setUserId(enrollment.getUserId()).setDeptId(enrollment.getDeptId())
                .setBizType(LmsCreditBizTypeEnum.COURSE.getType()).setBizKey(bizKey).setEnrollmentId(enrollmentId)
                .setCourseId(course.getId()).setCredit(course.getCredit()).setCreditYear(gainTime.getYear())
                .setGainTime(gainTime).setRemark(StrUtil.maxLength("完成课程：" + course.getName(), 250)));
    }

    @Override
    public Long createManualCreditRecord(LmsCreditRecordCreateReqVO createReqVO) {
        // 1.1 校验学分不为 0
        if (createReqVO.getCredit().compareTo(BigDecimal.ZERO) == 0) {
            throw exception(CREDIT_RECORD_CREDIT_ZERO);
        }
        // 1.2 校验学员存在
        AdminUserRespDTO user = adminUserApi.validateUser(createReqVO.getUserId());

        // 2. 插入调整流水；重复提交由 Controller 的 @Idempotent 拦截
        // TODO @AI：bizKey？是不是 DO 里枚举下格式？
        LmsCreditRecordDO record = new LmsCreditRecordDO().setUserId(user.getId())
                .setDeptId(ObjUtil.defaultIfNull(user.getDeptId(), 0L)).setBizType(LmsCreditBizTypeEnum.MANUAL.getType())
                .setBizKey("MANUAL:" + IdUtil.fastSimpleUUID()).setCredit(createReqVO.getCredit())
                .setCreditYear(createReqVO.getCreditYear()).setRemark(createReqVO.getRemark())
                .setGainTime(ObjUtil.defaultIfNull(createReqVO.getGainTime(), LocalDateTime.now()));
        creditRecordMapper.insert(record);
        return record.getId();
    }

    @Override
    public PageResult<LmsCreditRecordDO> getCreditRecordPage(LmsCreditRecordPageReqVO pageReqVO) {
        // 1.1 按昵称过滤学员
        Set<Long> userIds = null;
        if (StrUtil.isNotBlank(pageReqVO.getNickname())) {
            List<AdminUserRespDTO> users = adminUserApi.getUserListByNickname(pageReqVO.getNickname());
            if (CollUtil.isEmpty(users)) {
                return PageResult.empty();
            }
            userIds = convertSet(users, AdminUserRespDTO::getId);
        }
        // 1.2 按部门过滤学员，包含子部门
        Set<Long> deptIds = null;
        if (pageReqVO.getDeptId() != null) {
            List<DeptRespDTO> childDepts = deptApi.getChildDeptList(pageReqVO.getDeptId());
            deptIds = convertSet(childDepts, DeptRespDTO::getId);
            deptIds.add(pageReqVO.getDeptId());
        }

        // 2. 查询学分流水分页
        return creditRecordMapper.selectPage(pageReqVO, userIds, deptIds);
    }

    @Override
    public PageResult<LmsCreditSummaryRespVO> getCreditSummaryPage(LmsCreditSummaryPageReqVO pageReqVO) {
        // 1.1 按昵称过滤学员
        Set<Long> userIds = null;
        if (StrUtil.isNotBlank(pageReqVO.getNickname())) {
            List<AdminUserRespDTO> users = adminUserApi.getUserListByNickname(pageReqVO.getNickname());
            if (CollUtil.isEmpty(users)) {
                return PageResult.empty();
            }
            userIds = convertSet(users, AdminUserRespDTO::getId);
        }
        // 1.2 按部门过滤学员，包含子部门
        Set<Long> deptIds = null;
        if (pageReqVO.getDeptId() != null) {
            List<DeptRespDTO> childDepts = deptApi.getChildDeptList(pageReqVO.getDeptId());
            deptIds = convertSet(childDepts, DeptRespDTO::getId);
            deptIds.add(pageReqVO.getDeptId());
        }

        // 2. 按用户汇总分页
        PageResult<LmsCreditRecordDO> pageResult = creditRecordMapper.selectSummaryPage(pageReqVO, userIds, deptIds);
        if (CollUtil.isEmpty(pageResult.getList())) {
            return PageResult.empty(pageResult.getTotal());
        }

        // 3. 拼装返回；展示用户当前所在的部门
        Map<Long, AdminUserRespDTO> userMap = adminUserApi.getUserMap(convertSet(pageResult.getList(), LmsCreditRecordDO::getUserId));
        Map<Long, DeptRespDTO> deptMap = deptApi.getDeptMap(convertSet(userMap.values(), AdminUserRespDTO::getDeptId));
        List<LmsCreditSummaryRespVO> list = convertList(pageResult.getList(), record -> {
            LmsCreditSummaryRespVO summary = new LmsCreditSummaryRespVO().setUserId(record.getUserId())
                    .setTotalCredit(record.getCredit());
            MapUtils.findAndThen(userMap, record.getUserId(), user -> {
                summary.setNickname(user.getNickname()).setDeptId(user.getDeptId());
                MapUtils.findAndThen(deptMap, user.getDeptId(), dept -> summary.setDeptName(dept.getName()));
            });
            return summary;
        });
        return new PageResult<>(list, pageResult.getTotal());
    }

    @Override
    public List<LmsCreditRecordDO> getCreditRecordList(Long userId, Integer creditYear) {
        return creditRecordMapper.selectListByUserIdAndCreditYear(userId, creditYear);
    }

}

package cn.iocoder.yudao.module.exam.service.bank;

import cn.hutool.core.collection.CollUtil;
import cn.hutool.core.util.ObjUtil;
import cn.iocoder.yudao.framework.common.enums.CommonStatusEnum;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.common.util.object.BeanUtils;
import cn.iocoder.yudao.module.exam.controller.admin.bank.vo.ExamBankPageReqVO;
import cn.iocoder.yudao.module.exam.controller.admin.bank.vo.ExamBankSaveReqVO;
import cn.iocoder.yudao.module.exam.dal.dataobject.bank.ExamBankDO;
import cn.iocoder.yudao.module.exam.dal.mysql.bank.ExamBankMapper;
import cn.iocoder.yudao.module.exam.enums.category.ExamCategoryTypeEnum;
import cn.iocoder.yudao.module.exam.service.category.ExamCategoryService;
import cn.iocoder.yudao.module.exam.service.paper.ExamPaperService;
import cn.iocoder.yudao.module.exam.service.question.ExamQuestionService;
import cn.iocoder.yudao.module.system.api.user.AdminUserApi;
import cn.iocoder.yudao.module.system.api.dept.DeptApi;
import cn.iocoder.yudao.module.system.api.dept.dto.DeptRespDTO;
import cn.iocoder.yudao.module.system.api.user.dto.AdminUserRespDTO;
import com.google.common.annotations.VisibleForTesting;
import jakarta.annotation.Resource;
import org.springframework.context.annotation.Lazy;
import org.springframework.stereotype.Service;
import org.springframework.validation.annotation.Validated;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception;
import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.convertMap;
import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.convertSetByFlatMap;
import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.filterList;
import static cn.iocoder.yudao.module.exam.enums.ErrorCodeConstants.*;

/**
 * 考试题库 Service 实现类
 *
 * @author 芋道源码
 */
@Service
@Validated
public class ExamBankServiceImpl implements ExamBankService {

    @Resource
    private ExamBankMapper bankMapper;

    @Resource
    private ExamCategoryService categoryService;
    @Resource
    @Lazy // 延迟加载，避免循环依赖
    private ExamQuestionService questionService;
    @Resource
    @Lazy // 延迟加载，避免循环依赖
    private ExamPaperService paperService;
    @Resource
    @Lazy // 延迟加载，避免循环依赖
    private ExamBankDocumentService bankDocumentService;

    @Resource
    private AdminUserApi adminUserApi;
    @Resource
    private DeptApi deptApi;

    @Override
    public Long createBank(ExamBankSaveReqVO createReqVO) {
        // 校验数据
        validateBankSaveData(createReqVO);

        // 插入
        ExamBankDO bank = BeanUtils.toBean(createReqVO, ExamBankDO.class)
                .setPracticeDeptIds(buildPracticeDeptIds(createReqVO))
                .setPracticeUserIds(buildPracticeUserIds(createReqVO));
        bankMapper.insert(bank);
        return bank.getId();
    }

    @Override
    public void updateBank(ExamBankSaveReqVO updateReqVO) {
        // 校验存在
        validateBankExists(updateReqVO.getId());
        // 校验数据
        validateBankSaveData(updateReqVO);

        // 更新
        ExamBankDO updateObj = BeanUtils.toBean(updateReqVO, ExamBankDO.class)
                .setPracticeDeptIds(buildPracticeDeptIds(updateReqVO))
                .setPracticeUserIds(buildPracticeUserIds(updateReqVO));
        bankMapper.updateForSave(updateObj);
    }

    /**
     * 构建开放刷题的部门编号列表：开放刷题时按入参保存；不开放时清空
     *
     * @param reqVO 保存信息
     * @return 部门编号列表；与用户编号列表都为空时表示全员
     */
    private List<Long> buildPracticeDeptIds(ExamBankSaveReqVO reqVO) {
        return reqVO.getPracticeEnabled() && reqVO.getPracticeDeptIds() != null
                ? reqVO.getPracticeDeptIds() : new ArrayList<>();
    }

    /**
     * 构建开放刷题的用户编号列表：开放刷题时按入参去重后保存；不开放时清空
     *
     * @param reqVO 保存信息
     * @return 用户编号列表；与部门编号列表都为空时表示全员
     */
    private List<Long> buildPracticeUserIds(ExamBankSaveReqVO reqVO) {
        return reqVO.getPracticeEnabled() && reqVO.getPracticeUserIds() != null
                ? CollUtil.distinct(reqVO.getPracticeUserIds()) : new ArrayList<>();
    }

    /**
     * 校验题库的保存数据：名称唯一，分类存在、类型为题库且启用，指定的刷题用户存在且启用
     *
     * 停用的分类只用于回显，新增、编辑都要校验分类启用，分类没有变化也不豁免
     *
     * @param reqVO 保存信息
     */
    @VisibleForTesting
    void validateBankSaveData(ExamBankSaveReqVO reqVO) {
        validateBankNameUnique(reqVO.getId(), reqVO.getName());
        categoryService.validateCategory(reqVO.getCategoryId(), ExamCategoryTypeEnum.BANK.getType());
        // 不开放刷题时，用户编号列表会被清空，不需要校验
        if (reqVO.getPracticeEnabled() && CollUtil.isNotEmpty(reqVO.getPracticeUserIds())) {
            adminUserApi.validateUserList(new HashSet<>(reqVO.getPracticeUserIds()));
        }
    }

    /**
     * 校验题库名称唯一
     *
     * @param id 题库编号；新增时为空
     * @param name 题库名称
     */
    @VisibleForTesting
    void validateBankNameUnique(Long id, String name) {
        ExamBankDO bank = bankMapper.selectByName(name);
        if (bank != null && ObjUtil.notEqual(bank.getId(), id)) {
            throw exception(BANK_NAME_DUPLICATE, name);
        }
    }

    @Override
    public void deleteBank(Long id) {
        // 1.1 校验存在
        validateBankExists(id);
        // 1.2 校验没有试题，包含已停用的试题
        Long questionCount = questionService.getQuestionCountByBankId(id);
        if (questionCount > 0) {
            throw exception(BANK_HAS_QUESTION, questionCount);
        }
        // 1.3 校验没有被抽题规则使用
        Long ruleCount = paperService.getPaperRuleCountByBankId(id);
        if (ruleCount > 0) {
            throw exception(BANK_USED_BY_PAPER, ruleCount);
        }
        // 1.4 校验没有参考资料，包含已停用的参考资料
        Long documentCount = bankDocumentService.getDocumentCountByBankId(id);
        if (documentCount > 0) {
            throw exception(BANK_HAS_DOCUMENT, documentCount);
        }

        // 2. 删除
        bankMapper.deleteById(id);
    }

    /**
     * 校验题库存在
     *
     * @param id 题库编号
     * @return 题库
     */
    @VisibleForTesting
    ExamBankDO validateBankExists(Long id) {
        ExamBankDO bank = bankMapper.selectById(id);
        if (bank == null) {
            throw exception(BANK_NOT_EXISTS);
        }
        return bank;
    }

    @Override
    public ExamBankDO validateBank(Long id) {
        ExamBankDO bank = bankMapper.selectById(id);
        if (bank == null) {
            throw exception(BANK_NOT_EXISTS);
        }
        if (CommonStatusEnum.isDisable(bank.getStatus())) {
            throw exception(BANK_DISABLED, bank.getName());
        }
        return bank;
    }

    @Override
    public ExamBankDO validateBankPractice(Long id, Long userId) {
        // 1. 校验存在
        ExamBankDO bank = bankMapper.selectById(id);
        if (bank == null) {
            throw exception(PRACTICE_BANK_NOT_OPEN);
        }
        // 2. 校验对用户开放
        Set<Long> userDeptIds = getUserPracticeDeptIds(Collections.singletonList(bank), userId);
        if (!isPracticeOpen(bank, userId, userDeptIds)) {
            throw exception(PRACTICE_BANK_NOT_OPEN);
        }
        return bank;
    }

    @Override
    public ExamBankDO getBank(Long id) {
        return bankMapper.selectById(id);
    }

    @Override
    public PageResult<ExamBankDO> getBankPage(ExamBankPageReqVO pageReqVO) {
        Set<Long> categoryIds = pageReqVO.getCategoryId() == null ? null
                : categoryService.getCategoryIdsWithChildren(pageReqVO.getCategoryId());
        return bankMapper.selectPage(pageReqVO, categoryIds);
    }

    @Override
    public List<ExamBankDO> getEnableBankList() {
        return bankMapper.selectListByStatus(CommonStatusEnum.ENABLE.getStatus());
    }

    @Override
    public List<ExamBankDO> getSimpleBankList(Integer status) {
        return bankMapper.selectListByStatus(status);
    }

    @Override
    public List<ExamBankDO> getPracticeBankList(Long userId) {
        List<ExamBankDO> banks = bankMapper.selectListByPracticeEnabledAndStatus(
                true, CommonStatusEnum.ENABLE.getStatus());
        if (CollUtil.isEmpty(banks)) {
            return Collections.emptyList();
        }
        Set<Long> userDeptIds = getUserPracticeDeptIds(banks, userId);
        return filterList(banks, bank -> isPracticeOpen(bank, userId, userDeptIds));
    }

    /**
     * 查询用户命中的刷题部门编号：用户的所属部门，以及它在题库开放部门内的各级上级部门
     *
     * 所有题库的开放部门只批量查询 1 次，之后在内存中按上级部门回溯，避免逐个题库查询
     *
     * @param banks 题库列表
     * @param userId 用户编号
     * @return 部门编号集合；题库都没有指定部门，或用户为空、不存在、未分配部门时为空
     */
    private Set<Long> getUserPracticeDeptIds(Collection<ExamBankDO> banks, Long userId) {
        // 1. 查询开放部门，以及用户的所属部门
        Set<Long> practiceDeptIds = convertSetByFlatMap(banks, ExamBankDO::getPracticeDeptIds, List::stream);
        if (CollUtil.isEmpty(practiceDeptIds) || userId == null) {
            return Collections.emptySet();
        }
        AdminUserRespDTO user = adminUserApi.getUser(userId);
        if (user == null || user.getDeptId() == null) {
            return Collections.emptySet();
        }

        // 2. 从所属部门开始，逐级回溯上级部门；只在开放部门的下级部门内回溯
        List<DeptRespDTO> childDepts = deptApi.getChildDeptList(practiceDeptIds);
        Map<Long, DeptRespDTO> childDeptMap = convertMap(childDepts, DeptRespDTO::getId);
        Set<Long> userDeptIds = new HashSet<>();
        Long deptId = user.getDeptId();
        while (deptId != null && userDeptIds.add(deptId)) {
            DeptRespDTO dept = childDeptMap.get(deptId);
            deptId = dept != null ? dept.getParentId() : null;
        }
        return userDeptIds;
    }

    /**
     * 判断题库是否对用户开放刷题：未指定部门与用户时对全员开放，否则命中任意一项即可
     *
     * @param bank 题库
     * @param userId 用户编号
     * @param userDeptIds 用户命中的刷题部门编号，参见 {@link #getUserPracticeDeptIds(Collection, Long)}
     * @return 是否开放
     */
    private boolean isPracticeOpen(ExamBankDO bank, Long userId, Set<Long> userDeptIds) {
        if (CommonStatusEnum.isDisable(bank.getStatus()) || !bank.getPracticeEnabled()) {
            return false;
        }
        // 1. 未指定部门与用户，对全员开放
        if (CollUtil.isEmpty(bank.getPracticeDeptIds()) && CollUtil.isEmpty(bank.getPracticeUserIds())) {
            return true;
        }
        // 2. 命中个人授权
        if (userId != null && CollUtil.contains(bank.getPracticeUserIds(), userId)) {
            return true;
        }
        // 3. 命中部门授权，包含所选部门的下级部门
        return CollUtil.containsAny(bank.getPracticeDeptIds(), userDeptIds);
    }

    @Override
    public List<ExamBankDO> getBankList(Collection<Long> ids) {
        if (CollUtil.isEmpty(ids)) {
            return Collections.emptyList();
        }
        return bankMapper.selectByIds(ids);
    }

    @Override
    public Map<Long, Long> getBankCountMapByCategoryIds(Collection<Long> categoryIds) {
        if (CollUtil.isEmpty(categoryIds)) {
            return Collections.emptyMap();
        }
        return bankMapper.selectCountMapGroupByCategoryId(categoryIds);
    }

}

package cn.iocoder.yudao.module.exam.service.bank;

import cn.hutool.core.collection.CollUtil;
import cn.hutool.core.util.ObjUtil;
import cn.iocoder.yudao.framework.common.enums.CommonStatusEnum;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.common.util.object.BeanUtils;
import cn.iocoder.yudao.framework.datapermission.core.util.DataPermissionUtils;
import cn.iocoder.yudao.module.exam.controller.admin.bank.vo.ExamBankPageReqVO;
import cn.iocoder.yudao.module.exam.controller.admin.bank.vo.ExamBankSaveReqVO;
import cn.iocoder.yudao.module.exam.dal.dataobject.bank.ExamBankDO;
import cn.iocoder.yudao.module.exam.dal.mysql.bank.ExamBankMapper;
import cn.iocoder.yudao.module.exam.enums.category.ExamCategoryTypeEnum;
import cn.iocoder.yudao.module.exam.service.category.ExamCategoryService;
import cn.iocoder.yudao.module.exam.service.paper.ExamPaperService;
import cn.iocoder.yudao.module.exam.service.question.ExamQuestionService;
import cn.iocoder.yudao.module.system.api.dept.DeptApi;
import cn.iocoder.yudao.module.system.api.dept.dto.DeptRespDTO;
import cn.iocoder.yudao.module.system.api.user.AdminUserApi;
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
import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.convertSet;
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
    private AdminUserApi adminUserApi;
    @Resource
    private DeptApi deptApi;

    @Override
    public Long createBank(ExamBankSaveReqVO createReqVO) {
        // 校验数据
        validateBankSaveData(createReqVO);

        // 插入
        // TODO DONE @AI：应该 0 是不是 也是一个 categoryId 选择，这样就必须传递就 ok 拉？；ExamBankSaveReqVO.categoryId 已改为 @NotNull 必传（0 表示未分类），去掉 defaultIfNull 兜底
        ExamBankDO bank = BeanUtils.toBean(createReqVO, ExamBankDO.class)
                .setPracticeDeptIds(buildPracticeDeptIds(createReqVO));
        bankMapper.insert(bank);
        return bank.getId();
    }

    @Override
    public void updateBank(ExamBankSaveReqVO updateReqVO) {
        // 校验存在
        validateBankExists(updateReqVO.getId());
        // 校验数据
        validateBankSaveData(updateReqVO);

        // 更新（显式允许清空归属部门）
        // TODO DONE @AI：应该 0 是不是 也是一个 categoryId 选择，这样就必须传递就 ok 拉？；ExamBankSaveReqVO.categoryId 已改为 @NotNull 必传（0 表示未分类），去掉 defaultIfNull 兜底
        // TODO DONE @AI：Boolean.TRUE.equals(updateReqVO.getPracticeEnabled()) 是不是必须传递就 ok 拉；practiceEnabled 已 @NotNull 必传，由 BeanUtils.toBean 直接拷贝，buildPracticeDeptIds 同步去掉 Boolean.TRUE.equals
        ExamBankDO updateObj = BeanUtils.toBean(updateReqVO, ExamBankDO.class)
                .setPracticeDeptIds(buildPracticeDeptIds(updateReqVO));
        bankMapper.updateForSave(updateObj);
    }

    /**
     * 构建开放刷题的部门编号列表：开放刷题时按入参保存，未传表示全员；不开放时清空
     *
     * @param reqVO 保存信息
     * @return 部门编号列表；为空表示全员
     */
    private List<Long> buildPracticeDeptIds(ExamBankSaveReqVO reqVO) {
        return reqVO.getPracticeEnabled() && reqVO.getPracticeDeptIds() != null
                ? reqVO.getPracticeDeptIds() : new ArrayList<>();
    }

    /**
     * 校验题库的保存数据：名称唯一，分类存在、类型为题库且启用
     *
     * 停用的分类只用于回显，新增、编辑都要校验分类启用，分类没有变化也不豁免
     *
     * @param reqVO 保存信息
     */
    @VisibleForTesting
    void validateBankSaveData(ExamBankSaveReqVO reqVO) {
        validateBankNameUnique(reqVO.getId(), reqVO.getName());
        categoryService.validateCategory(reqVO.getCategoryId(), ExamCategoryTypeEnum.BANK.getType());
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
        ExamBankDO bank = bankMapper.selectById(id);
        if (bank == null || !isPracticeOpen(bank, getUserDeptId(userId))) {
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
        Long deptId = getUserDeptId(userId);
        return filterList(banks, bank -> isPracticeOpen(bank, deptId));
    }

    /**
     * 查询用户的所属部门编号
     *
     * @param userId 用户编号
     * @return 部门编号；用户为空、不存在或未分配部门时为空
     */
    private Long getUserDeptId(Long userId) {
        AdminUserRespDTO user = userId == null ? null : adminUserApi.getUser(userId);
        return user != null ? user.getDeptId() : null;
    }

    /**
     * 判断题库是否对指定部门开放刷题：开放范围为空表示全员，否则包含所选部门的下级部门
     */
    private boolean isPracticeOpen(ExamBankDO bank, Long deptId) {
        if (CommonStatusEnum.isDisable(bank.getStatus()) || !Boolean.TRUE.equals(bank.getPracticeEnabled())) {
            return false;
        }
        if (CollUtil.isEmpty(bank.getPracticeDeptIds())) {
            return true;
        }
        if (deptId == null) {
            return false;
        }
        Set<Long> allowedDeptIds = new HashSet<>(bank.getPracticeDeptIds());
        List<DeptRespDTO> children = DataPermissionUtils.executeIgnore(
                () -> deptApi.getChildDeptList(bank.getPracticeDeptIds()));
        allowedDeptIds.addAll(convertSet(children, DeptRespDTO::getId));
        return allowedDeptIds.contains(deptId);
    }

    @Override
    public Map<Long, ExamBankDO> getBankMap(Collection<Long> ids) {
        if (CollUtil.isEmpty(ids)) {
            return Collections.emptyMap();
        }
        return convertMap(bankMapper.selectByIds(ids), ExamBankDO::getId);
    }

    @Override
    public Map<Long, Long> getBankCountMapByCategoryIds(Collection<Long> categoryIds) {
        if (CollUtil.isEmpty(categoryIds)) {
            return Collections.emptyMap();
        }
        return bankMapper.selectCountMapGroupByCategoryId(categoryIds);
    }

}

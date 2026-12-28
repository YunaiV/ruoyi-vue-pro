package cn.iocoder.yudao.module.survey.service.survey;

import cn.hutool.core.collection.CollUtil;
import cn.hutool.core.map.MapUtil;
import cn.hutool.core.util.ObjUtil;
import cn.hutool.core.util.RandomUtil;
import cn.hutool.core.util.StrUtil;
import cn.iocoder.yudao.framework.common.enums.CommonStatusEnum;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.tenant.core.util.TenantUtils;
import cn.iocoder.yudao.module.survey.controller.admin.survey.vo.survey.SurveyCreateFromTemplateReqVO;
import cn.iocoder.yudao.module.survey.controller.admin.survey.vo.survey.SurveyCreateReqVO;
import cn.iocoder.yudao.module.survey.controller.admin.survey.vo.survey.SurveyPageReqVO;
import cn.iocoder.yudao.module.survey.controller.admin.survey.vo.survey.SurveyStatusCountRespVO;
import cn.iocoder.yudao.module.survey.controller.admin.survey.vo.survey.SurveyTransferOwnerReqVO;
import cn.iocoder.yudao.module.survey.controller.admin.survey.vo.survey.SurveyUpdateReqVO;
import cn.iocoder.yudao.module.survey.dal.dataobject.survey.SurveyDO;
import cn.iocoder.yudao.module.survey.dal.dataobject.survey.SurveyOptionQuotaDO;
import cn.iocoder.yudao.module.survey.dal.dataobject.survey.SurveyPermissionDO;
import cn.iocoder.yudao.module.survey.dal.dataobject.survey.SurveyVersionDO;
import cn.iocoder.yudao.module.survey.dal.mysql.answer.SurveyAnswerMapper;
import cn.iocoder.yudao.module.survey.dal.mysql.survey.SurveyMapper;
import cn.iocoder.yudao.module.survey.dal.mysql.survey.SurveyOptionQuotaMapper;
import cn.iocoder.yudao.module.survey.dal.mysql.survey.SurveyPermissionMapper;
import cn.iocoder.yudao.module.survey.dal.mysql.survey.SurveyTargetMapper;
import cn.iocoder.yudao.module.survey.dal.mysql.survey.SurveyVersionMapper;
import cn.iocoder.yudao.module.survey.dal.mysql.webhook.SurveyWebhookLogMapper;
import cn.iocoder.yudao.module.survey.enums.survey.SurveyAccessModeEnum;
import cn.iocoder.yudao.module.survey.enums.survey.SurveyPermissionLevelEnum;
import cn.iocoder.yudao.module.survey.enums.survey.SurveyResultTypeEnum;
import cn.iocoder.yudao.module.survey.enums.survey.SurveyStatusEnum;
import cn.iocoder.yudao.module.survey.framework.engine.core.schema.SurveySchema;
import cn.iocoder.yudao.module.survey.framework.engine.core.util.SurveySchemaUtils;
import cn.iocoder.yudao.module.survey.service.group.SurveyGroupService;
import cn.iocoder.yudao.module.survey.service.template.SurveyTemplateService;
import cn.iocoder.yudao.module.survey.util.SurveyContentUtils;
import cn.iocoder.yudao.module.survey.util.SurveySettingUtils;
import cn.iocoder.yudao.module.system.api.user.AdminUserApi;
import cn.iocoder.yudao.module.system.api.user.dto.AdminUserRespDTO;
import com.google.common.annotations.VisibleForTesting;
import jakarta.annotation.Resource;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.validation.annotation.Validated;

import java.util.Collection;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;

import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception;
import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.anyMatch;
import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.convertList;
import static cn.iocoder.yudao.module.survey.enums.ErrorCodeConstants.*;

/**
 * 问卷 Service 实现类
 *
 * @author 芋道源码
 */
@Service
@Validated
public class SurveyServiceImpl implements SurveyService {

    /**
     * 短码字符集，去掉易混淆的 0、O、1、l、I
     */
    // TODO @AI：是不是 str里封装一个类似的方法噢。
    private static final String CODE_CHARS = "23456789abcdefghijkmnopqrstuvwxyzABCDEFGHJKLMNPQRSTUVWXYZ";
    // TODO @AI：属性
    private static final int CODE_LENGTH = 10;
    // TODO @AI：属性
    private static final int CODE_RETRY_COUNT = 5;

    private static final int TITLE_MAX_LENGTH = 200;
    private static final String COPY_TITLE_SUFFIX = " - 副本";

    // TODO @AI：不要跨
    @Resource
    private SurveyMapper surveyMapper;
    @Resource
    private SurveyPermissionMapper permissionMapper;
    @Resource
    private SurveyVersionMapper versionMapper;
    @Resource
    private SurveyOptionQuotaMapper optionQuotaMapper;
    @Resource
    private SurveyTargetMapper targetMapper;
    @Resource
    private SurveyAnswerMapper answerMapper;
    @Resource
    private SurveyWebhookLogMapper webhookLogMapper;

    @Resource
    private SurveyPermissionService permissionService;
    @Resource
    private SurveyVersionService versionService;
    @Resource
    private SurveyGroupService groupService;
    @Resource
    private SurveyTemplateService templateService;
    @Resource
    private SurveyMessageService messageService;

    @Resource
    private AdminUserApi adminUserApi;

    // ========== 创建 ==========

    @Override
    public Long createSurvey(Long userId, SurveyCreateReqVO createReqVO) {
        // TODO @AI：beanutils；
        return createSurvey(userId, new SurveyDO()
                .setTitle(createReqVO.getTitle()).setDescription(createReqVO.getDescription())
                .setGroupId(createReqVO.getGroupId()).setAnonymous(createReqVO.getAnonymous())
                .setTags(createReqVO.getTags())
                .setContent(ObjUtil.defaultIfNull(createReqVO.getContent(), new SurveySchema())));
    }

    @Override
    public Long createSurveyFromTemplate(Long userId, SurveyCreateFromTemplateReqVO createReqVO) {
        // TODO @AI：beanutils；
        return createSurvey(userId, new SurveyDO()
                .setTitle(createReqVO.getTitle()).setGroupId(createReqVO.getGroupId())
                .setContent(templateService.getEnableTemplateSchema(createReqVO.getTemplateId())));
    }

    @Override
    public Long createSurvey(Long userId, SurveyDO survey) {
        // 1. 校验分组
        groupService.validateGroup(survey.getGroupId());

        // 2. 插入
        // TODO @AI：beanutils；
        survey.setOwnerId(userId).setCode(generateUniqueCode()).setStatus(SurveyStatusEnum.DRAFT.getStatus())
                .setDescription(StrUtil.nullToEmpty(survey.getDescription()))
                .setTags(CollUtil.distinct(CollUtil.emptyIfNull(survey.getTags())))
                .setAnonymous(Boolean.TRUE.equals(survey.getAnonymous()))
                .setAccessMode(ObjUtil.defaultIfNull(survey.getAccessMode(), SurveyAccessModeEnum.PUBLIC.getMode()))
                .setContent(SurveyContentUtils.clean(survey.getContent()))
                .setCollect(SurveySettingUtils.buildPortableCollect(survey.getCollect()))
                .setChannels(ObjUtil.defaultIfNull(survey.getChannels(), Collections.emptyList()))
                .setWebhooks(Collections.emptyList()).setPublicQueries(Collections.emptyList())
                .setAnswerCount(0).setViewCount(0);
        surveyMapper.insert(survey);
        return survey.getId();
    }

    /**
     * 生成未被使用的问卷短码；短码全局唯一，需要跨租户校验
     */
    // TODO @AI：全局在外面声明
    private String generateUniqueCode() {
        for (int i = 0; i < CODE_RETRY_COUNT; i++) {
            String code = generateCode();
            if (TenantUtils.executeIgnore(() -> surveyMapper.selectCount(SurveyDO::getCode, code)) == 0) {
                return code;
            }
        }
        throw exception(SURVEY_CODE_GENERATE_FAIL);
    }

    /**
     * 随机生成问卷短码
     */
    // TODO @AI：通用化；你调整的时候，也看看 exam、lms 等对话，保持风格的一致性；
    private static String generateCode() {
        Random random = RandomUtil.getSecureRandom();
        StringBuilder code = new StringBuilder(CODE_LENGTH);
        for (int i = 0; i < CODE_LENGTH; i++) {
            code.append(CODE_CHARS.charAt(random.nextInt(CODE_CHARS.length())));
        }
        return code.toString();
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public Long copySurvey(Long userId, Long id) {
        // 1. 校验
        SurveyDO source = permissionService.validatePermission(id, userId, SurveyPermissionLevelEnum.WRITE);

        // 2. 创建草稿；密码、Webhook 与公开查询不复制
        // TODO @AI：beanutils
        Long newId = createSurvey(userId, new SurveyDO()
                .setTitle(StrUtil.sub(source.getTitle(), 0, TITLE_MAX_LENGTH - COPY_TITLE_SUFFIX.length()) + COPY_TITLE_SUFFIX)
                .setDescription(source.getDescription()).setTags(source.getTags())
                .setGroupId(source.getGroupId()).setAnonymous(source.getAnonymous())
                .setAccessMode(source.getAccessMode()).setTargetScope(source.getTargetScope())
                .setPerTargetLimit(source.getPerTargetLimit()).setMaxAnswerCount(source.getMaxAnswerCount())
                .setStartTime(source.getStartTime()).setEndTime(source.getEndTime())
                .setContent(SurveySchemaUtils.copy(source.getContent()))
                .setCollect(source.getCollect()).setChannels(source.getChannels()));
        // 3. 复制名额，已占用数量从 0 开始
        List<SurveyOptionQuotaDO> quotas = convertList(optionQuotaMapper.selectListBySurveyId(id, null), quota ->
                new SurveyOptionQuotaDO().setSurveyId(newId).setQuestionKey(quota.getQuestionKey())
                        .setType(quota.getType()).setItemKey(quota.getItemKey()).setLimitCount(quota.getLimitCount())
                        .setUsedCount(0).setFullStrategy(quota.getFullStrategy()));
        if (CollUtil.isNotEmpty(quotas)) {
            optionQuotaMapper.insertBatch(quotas);
        }
        return newId;
    }

    // ========== 更新 ==========

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void updateSurvey(Long userId, SurveyUpdateReqVO updateReqVO) {
        // 1.1 锁定问卷后校验权限，避免期间提交答卷、发布或修改设置，导致匿名口径不一致
        SurveyDO survey = validateSurveyForUpdate(updateReqVO.getId(), userId, SurveyPermissionLevelEnum.WRITE);
        // 1.2 校验分组
        groupService.validateGroup(updateReqVO.getGroupId());
        // 1.3 校验匿名
        if (updateReqVO.getAnonymous() != null && ObjUtil.notEqual(updateReqVO.getAnonymous(), survey.getAnonymous())) {
            validateAnonymousChangeable(survey);
            if (Boolean.TRUE.equals(updateReqVO.getAnonymous())) {
                validateAnonymousSupported(survey);
            }
        }

        // 2.1 更新；标题、说明与匿名随发布生效
        surveyMapper.updateById(new SurveyDO().setId(survey.getId()).setTitle(updateReqVO.getTitle())
                .setDescription(StrUtil.nullToEmpty(updateReqVO.getDescription())).setAnonymous(updateReqVO.getAnonymous())
                .setTags(CollUtil.distinct(CollUtil.emptyIfNull(updateReqVO.getTags()))));
        // 2.2 更新分组，可置空
        if (ObjUtil.notEqual(updateReqVO.getGroupId(), survey.getGroupId())) {
            surveyMapper.updateGroupIdByIds(Collections.singleton(survey.getId()), updateReqVO.getGroupId());
        }
    }

    /**
     * 锁定问卷后校验权限，返回最新的问卷；须在事务内最先调用，使并发的转交、发布与状态变更依次执行
     */
    @VisibleForTesting
    SurveyDO validateSurveyForUpdate(Long id, Long userId, SurveyPermissionLevelEnum level) {
        if (surveyMapper.updateForExists(id) == 0) {
            throw exception(SURVEY_NOT_EXISTS);
        }
        return permissionService.validatePermission(id, userId, level);
    }

    /**
     * 校验匿名设置可修改：问卷不在收集中，且没有答卷
     */
    @VisibleForTesting
    void validateAnonymousChangeable(SurveyDO survey) {
        if (SurveyStatusEnum.COLLECTING.getStatus().equals(survey.getStatus())) {
            throw exception(SURVEY_ANONYMOUS_COLLECTING);
        }
        if (CollUtil.isNotEmpty(surveyMapper.selectIdListHasAnswer(Collections.singleton(survey.getId())))) {
            throw exception(SURVEY_ANONYMOUS_LOCKED);
        }
    }

    /**
     * 校验现有的投放设置可用于匿名问卷；公开投票结果与公开查询会让他人看到答案，需先关闭，否则切换后无法发布
     */
    @VisibleForTesting
    void validateAnonymousSupported(SurveyDO survey) {
        if (SurveyResultTypeEnum.VOTE.getType().equals(SurveySettingUtils.getCollect(survey).getResultType())) {
            throw exception(SETTING_ANONYMOUS_NOT_ALLOWED, "公开投票结果，请先关闭公开投票");
        }
        if (anyMatch(CollUtil.emptyIfNull(survey.getPublicQueries()),
                publicQuery -> Boolean.TRUE.equals(publicQuery.getEnabled()))) {
            throw exception(SETTING_ANONYMOUS_NOT_ALLOWED, "公开查询，请先停用");
        }
    }

    @Override
    public void updateSurveyListGroupId(Long userId, Collection<Long> ids, Long groupId) {
        if (CollUtil.isEmpty(ids)) {
            return;
        }
        // 1.1 校验分组
        groupService.validateGroup(groupId);
        // 1.2 校验问卷存在
        Set<Long> surveyIds = new HashSet<>(ids);
        List<SurveyDO> surveys = surveyMapper.selectSimpleListByIds(surveyIds);
        if (surveys.size() != surveyIds.size()) {
            throw exception(SURVEY_NOT_EXISTS);
        }
        // 1.3 校验权限；任一问卷无权限时整批拒绝
        Map<Long, Integer> levelMap = permissionService.getPermissionLevelMap(surveys, userId);
        if (anyMatch(surveyIds, id -> !SurveyPermissionLevelEnum.canWrite(levelMap.get(id)))) {
            throw exception(SURVEY_NO_PERMISSION);
        }

        // 2. 更新
        surveyMapper.updateGroupIdByIds(surveyIds, groupId);
    }

    @Override
    public void updateSurveyListGroupIdNullByGroupId(Long groupId) {
        surveyMapper.updateListGroupIdNullByGroupId(groupId);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void pauseSurvey(Long userId, Long id) {
        // 1. 校验
        SurveyDO survey = validateSurveyForUpdate(id, userId, SurveyPermissionLevelEnum.WRITE);
        if (ObjUtil.notEqual(survey.getStatus(), SurveyStatusEnum.COLLECTING.getStatus())) {
            throw exception(SURVEY_STATUS_ERROR);
        }

        // 2. 更新
        surveyMapper.updateById(new SurveyDO().setId(id).setStatus(SurveyStatusEnum.PAUSED.getStatus()));
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void resumeSurvey(Long userId, Long id) {
        // 1.1 校验权限
        SurveyDO survey = validateSurveyForUpdate(id, userId, SurveyPermissionLevelEnum.WRITE);
        // 1.2 校验线上版本；提交时按线上版本的匿名口径入库，两者不一致会导致全部提交失败
        SurveyVersionDO version = versionService.getVersion(id, survey.getVersion());
        if (version == null) {
            throw exception(SURVEY_NOT_PUBLISHED);
        }
        if (ObjUtil.notEqual(version.getAnonymous(), survey.getAnonymous())) {
            throw exception(SURVEY_ANONYMOUS_NOT_PUBLISHED);
        }
        // 1.3 校验状态
        if (ObjUtil.notEqual(survey.getStatus(), SurveyStatusEnum.PAUSED.getStatus())) {
            throw exception(SURVEY_STATUS_ERROR);
        }

        // 2. 更新
        surveyMapper.updateById(new SurveyDO().setId(id).setStatus(SurveyStatusEnum.COLLECTING.getStatus()));
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void transferSurveyOwner(Long userId, SurveyTransferOwnerReqVO reqVO) {
        // 1. 校验
        SurveyDO survey = permissionService.validatePermission(reqVO.getId(), userId, SurveyPermissionLevelEnum.OWNER);
        Long oldOwnerId = survey.getOwnerId();
        Long newOwnerId = reqVO.getNewOwnerId();
        if (ObjUtil.equal(oldOwnerId, newOwnerId)) {
            throw exception(SURVEY_TRANSFER_SELF);
        }
        AdminUserRespDTO newOwner = adminUserApi.getUser(newOwnerId);
        if (newOwner == null || CommonStatusEnum.isDisable(newOwner.getStatus())) {
            throw exception(SURVEY_OWNER_USER_INVALID);
        }

        // 2.1 更新负责人；负责人已变化时影响 0 行
        int updateCount = surveyMapper.updateByIdAndOwnerId(survey.getId(), oldOwnerId, new SurveyDO().setOwnerId(newOwnerId));
        if (updateCount == 0) {
            throw exception(SURVEY_STATUS_ERROR);
        }
        // 2.2 负责人不再是协作者
        permissionMapper.deleteBySurveyIdAndUserId(survey.getId(), newOwnerId);
        if (Boolean.TRUE.equals(reqVO.getKeepCollaborator())) {
            permissionMapper.insert(new SurveyPermissionDO().setSurveyId(survey.getId()).setUserId(oldOwnerId)
                    .setLevel(SurveyPermissionLevelEnum.WRITE.getLevel()));
        }

        // 3. 通知新负责人
        messageService.sendTransferOwnerMessage(newOwnerId, userId, survey.getTitle());
    }

    // ========== 删除与回收站 ==========

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void deleteSurvey(Long userId, Long id) {
        // 1. 校验
        SurveyDO survey = validateSurveyForUpdate(id, userId, SurveyPermissionLevelEnum.OWNER);
        if (SurveyStatusEnum.COLLECTING.getStatus().equals(survey.getStatus())) {
            throw exception(SURVEY_DELETE_FAIL_COLLECTING);
        }

        // 2. 移入回收站
        surveyMapper.updateById(new SurveyDO().setId(id).setStatus(SurveyStatusEnum.RECYCLED.getStatus()));
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void restoreSurvey(Long userId, Long id) {
        // 1. 校验
        SurveyDO survey = validateRecycledSurvey(userId, id);

        // 2. 恢复；发布过的恢复为已暂停，由负责人决定是否继续收集
        SurveyStatusEnum status = survey.getVersion() == null ? SurveyStatusEnum.DRAFT : SurveyStatusEnum.PAUSED;
        surveyMapper.updateById(new SurveyDO().setId(id).setStatus(status.getStatus()));
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void deleteSurveyPermanently(Long userId, Long id, String title) {
        // 1. 校验
        SurveyDO survey = validateRecycledSurvey(userId, id);
        if (ObjUtil.notEqual(survey.getTitle(), title)) {
            throw exception(SURVEY_PURGE_TITLE_NOT_MATCH);
        }

        // 2.1 删除问卷
        surveyMapper.deleteById(id);
        // 2.2 删除关联数据
        answerMapper.deleteListBySurveyId(id);
        webhookLogMapper.deleteListBySurveyId(id);
        optionQuotaMapper.deleteListBySurveyId(id);
        targetMapper.deleteListBySurveyId(id);
        permissionMapper.deleteListBySurveyId(id);
        versionMapper.deleteListBySurveyId(id);
    }

    /**
     * 锁定回收站中的问卷后，校验用户为负责人；须在事务内最先调用，使恢复与彻底删除依次执行
     */
    @VisibleForTesting
    SurveyDO validateRecycledSurvey(Long userId, Long id) {
        if (surveyMapper.updateForRecycled(id) == 0) {
            throw exception(SURVEY_NOT_IN_RECYCLE);
        }
        SurveyDO survey = surveyMapper.selectById(id);
        if (!SurveyPermissionLevelEnum.isOwner(permissionService.getPermissionLevel(survey, userId))) {
            throw exception(SURVEY_NO_PERMISSION);
        }
        return survey;
    }

    // ========== 查询 ==========

    @Override
    public SurveyDO getSurvey(Long userId, Long id) {
        return permissionService.validatePermission(id, userId, SurveyPermissionLevelEnum.READ);
    }

    @Override
    public List<SurveyDO> getSurveyList(Collection<Long> ids) {
        if (CollUtil.isEmpty(ids)) {
            return Collections.emptyList();
        }
        return surveyMapper.selectSimpleListByIds(ids);
    }

    @Override
    public PageResult<SurveyDO> getSurveyPage(Long userId, SurveyPageReqVO pageReqVO) {
        List<Long> groupIds = getGroupIds(pageReqVO.getGroupId());
        return surveyMapper.selectPage(pageReqVO, groupIds, userId, permissionService.isAdmin(userId));
    }

    /**
     * 查询要筛选的分组编号，包含下级分组；筛选未分组时返回空列表，由 Mapper 按空值查询
     */
    private List<Long> getGroupIds(Long groupId) {
        return SurveyPageReqVO.GROUP_ID_UNGROUPED.equals(groupId) ? Collections.emptyList()
                : groupService.getGroupIdListWithChildren(groupId);
    }

    @Override
    public SurveyStatusCountRespVO getSurveyStatusCount(Long userId, SurveyPageReqVO reqVO) {
        List<Long> groupIds = getGroupIds(reqVO.getGroupId());
        boolean admin = permissionService.isAdmin(userId);
        Long draft = surveyMapper.selectCountByStatus(reqVO, groupIds, userId, admin,
                SurveyStatusEnum.DRAFT.getStatus());
        Long collecting = surveyMapper.selectCountByStatus(reqVO, groupIds, userId, admin,
                SurveyStatusEnum.COLLECTING.getStatus());
        Long paused = surveyMapper.selectCountByStatus(reqVO, groupIds, userId, admin,
                SurveyStatusEnum.PAUSED.getStatus());
        return new SurveyStatusCountRespVO().setTotal(draft + collecting + paused)
                .setDraft(draft).setCollecting(collecting).setPaused(paused);
    }

    @Override
    public List<SurveyDO> getRecentSurveyList(Long userId, Integer status, int limit) {
        return surveyMapper.selectRecentList(userId, status, limit);
    }

    @Override
    public Map<Long, Integer> getSurveyCountMapByGroupId() {
        List<Map<String, Object>> rows = surveyMapper.selectCountMapsByGroupId();
        Map<Long, Integer> countMap = new HashMap<>();
        // TODO @AI：groupId、surveyCount 应该
        rows.forEach(row -> countMap.put(MapUtil.getLong(row, "group_id"), MapUtil.getInt(row, "survey_count")));
        return countMap;
    }

    @Override
    public Set<Long> getAnonymousLockedSurveyIds(Collection<Long> ids) {
        if (CollUtil.isEmpty(ids)) {
            return Collections.emptySet();
        }
        return new HashSet<>(surveyMapper.selectIdListHasAnswer(ids));
    }

}

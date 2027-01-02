package cn.iocoder.yudao.module.survey.service.survey;

import cn.hutool.core.collection.CollUtil;
import cn.hutool.core.io.FileUtil;
import cn.hutool.core.util.IdUtil;
import cn.hutool.core.util.ObjUtil;
import cn.hutool.core.util.RandomUtil;
import cn.hutool.core.util.StrUtil;
import cn.hutool.extra.spring.SpringUtil;
import cn.iocoder.yudao.framework.common.enums.CommonStatusEnum;
import cn.iocoder.yudao.framework.common.enums.ContentTypeEnum;
import cn.iocoder.yudao.framework.common.enums.UserTypeEnum;
import cn.iocoder.yudao.framework.common.exception.ServiceException;
import cn.iocoder.yudao.framework.common.pojo.CommonResult;
import cn.iocoder.yudao.framework.common.pojo.PageParam;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.common.util.collection.MapUtils;
import cn.iocoder.yudao.framework.common.util.object.BeanUtils;
import cn.iocoder.yudao.framework.common.util.string.StrUtils;
import cn.iocoder.yudao.framework.tenant.core.util.TenantUtils;
import cn.iocoder.yudao.module.infra.api.file.FileApi;
import cn.iocoder.yudao.module.survey.controller.admin.survey.vo.draft.SurveyAiFormulaReqVO;
import cn.iocoder.yudao.module.survey.controller.admin.survey.vo.draft.SurveyAiFormulaRespVO;
import cn.iocoder.yudao.module.survey.controller.admin.survey.vo.draft.SurveyAiGenerateReqVO;
import cn.iocoder.yudao.module.survey.controller.admin.survey.vo.draft.SurveyAiGenerateRespVO;
import cn.iocoder.yudao.module.survey.controller.admin.survey.vo.draft.SurveyAiGenerateStreamRespVO;
import cn.iocoder.yudao.module.survey.controller.admin.survey.vo.draft.SurveyDraftSaveReqVO;
import cn.iocoder.yudao.module.survey.controller.admin.survey.vo.draft.SurveyPublishCheckRespVO;
import cn.iocoder.yudao.module.survey.controller.admin.survey.vo.draft.SurveyQuestionImportExcelVO;
import cn.iocoder.yudao.module.survey.controller.admin.survey.vo.draft.SurveyQuestionImportRespVO;
import cn.iocoder.yudao.module.survey.controller.admin.survey.vo.setting.SurveySettingRespVO;
import cn.iocoder.yudao.module.survey.controller.admin.survey.vo.setting.SurveySettingUpdateChannelsReqVO;
import cn.iocoder.yudao.module.survey.controller.admin.survey.vo.setting.SurveySettingUpdateCollectReqVO;
import cn.iocoder.yudao.module.survey.controller.admin.survey.vo.setting.SurveySettingUpdateEvaluationReqVO;
import cn.iocoder.yudao.module.survey.controller.admin.survey.vo.setting.SurveySettingUpdateReportShareReqVO;
import cn.iocoder.yudao.module.survey.controller.admin.survey.vo.setting.SurveySettingUpdateShareQueriesReqVO;
import cn.iocoder.yudao.module.survey.controller.admin.survey.vo.setting.SurveySettingUpdateSyncApiReqVO;
import cn.iocoder.yudao.module.survey.controller.admin.survey.vo.setting.SurveySettingUpdateWebhooksReqVO;
import cn.iocoder.yudao.module.survey.controller.admin.survey.vo.setting.SurveyWordTemplateRespVO;
import cn.iocoder.yudao.module.survey.controller.admin.survey.vo.survey.SurveyCreateFromTemplateReqVO;
import cn.iocoder.yudao.module.survey.controller.admin.survey.vo.survey.SurveyCreateReqVO;
import cn.iocoder.yudao.module.survey.controller.admin.survey.vo.survey.SurveyExportRespVO;
import cn.iocoder.yudao.module.survey.controller.admin.survey.vo.survey.SurveyPageReqVO;
import cn.iocoder.yudao.module.survey.controller.admin.survey.vo.survey.SurveyRespVO;
import cn.iocoder.yudao.module.survey.controller.admin.survey.vo.survey.SurveyStatusCountRespVO;
import cn.iocoder.yudao.module.survey.controller.admin.survey.vo.survey.SurveyTransferOwnerReqVO;
import cn.iocoder.yudao.module.survey.controller.admin.survey.vo.survey.SurveyUpdateReqVO;
import cn.iocoder.yudao.module.survey.dal.dataobject.survey.SurveyDO;
import cn.iocoder.yudao.module.survey.dal.dataobject.survey.SurveyOptionQuotaDO;
import cn.iocoder.yudao.module.survey.dal.dataobject.survey.SurveyVersionDO;
import cn.iocoder.yudao.module.survey.dal.mysql.survey.SurveyMapper;
import cn.iocoder.yudao.module.survey.enums.survey.SurveyAccessModeEnum;
import cn.iocoder.yudao.module.survey.enums.survey.SurveyOptionQuotaTypeEnum;
import cn.iocoder.yudao.module.survey.enums.survey.SurveyPermissionLevelEnum;
import cn.iocoder.yudao.module.survey.enums.survey.SurveyResultTypeEnum;
import cn.iocoder.yudao.module.survey.enums.survey.SurveyStatusEnum;
import cn.iocoder.yudao.module.survey.framework.ai.core.SurveyAiClient;
import cn.iocoder.yudao.module.survey.framework.config.SurveyProperties;
import cn.iocoder.yudao.module.survey.framework.engine.core.check.SurveyCheckItem;
import cn.iocoder.yudao.module.survey.framework.engine.core.check.SurveySchemaChecker;
import cn.iocoder.yudao.module.survey.framework.engine.core.schema.SurveyQuestion;
import cn.iocoder.yudao.module.survey.framework.engine.core.schema.SurveySchema;
import cn.iocoder.yudao.module.survey.framework.engine.core.util.SurveySchemaUtils;
import cn.iocoder.yudao.module.survey.framework.engine.core.util.SurveySlotKeyUtils;
import cn.iocoder.yudao.module.survey.service.answer.SurveyAnswerQueryService;
import cn.iocoder.yudao.module.survey.service.answer.SurveyAnswerUpdateService;
import cn.iocoder.yudao.module.survey.service.group.SurveyGroupService;
import cn.iocoder.yudao.module.survey.service.sensitiveword.SurveySensitiveWordService;
import cn.iocoder.yudao.module.survey.service.survey.bo.SurveyPortalRespBO;
import cn.iocoder.yudao.module.survey.service.survey.bo.SurveyQuestionBuildReqBO;
import cn.iocoder.yudao.module.survey.service.template.SurveyTemplateService;
import cn.iocoder.yudao.module.survey.service.webhook.SurveyWebhookLogService;
import cn.iocoder.yudao.module.survey.util.SurveyAiUtils;
import cn.iocoder.yudao.module.survey.util.SurveyContentUtils;
import cn.iocoder.yudao.module.survey.util.SurveyFileUtils;
import cn.iocoder.yudao.module.survey.util.SurveyImportUtils;
import cn.iocoder.yudao.module.survey.util.SurveyPublishCheckUtils;
import cn.iocoder.yudao.module.survey.util.SurveyRespondentUtils;
import cn.iocoder.yudao.module.survey.util.SurveySettingUtils;
import cn.iocoder.yudao.module.survey.util.SurveySlotUtils;
import cn.iocoder.yudao.module.survey.util.SurveyWordPrintUtils;
import cn.iocoder.yudao.module.system.api.social.SocialClientApi;
import cn.iocoder.yudao.module.system.api.user.AdminUserApi;
import cn.iocoder.yudao.module.system.api.user.dto.AdminUserRespDTO;
import cn.iocoder.yudao.module.system.enums.social.SocialTypeEnum;
import com.google.common.annotations.VisibleForTesting;
import jakarta.annotation.Resource;
import lombok.SneakyThrows;
import lombok.extern.slf4j.Slf4j;
import org.springframework.ai.chat.messages.AssistantMessage;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.multipart.MultipartFile;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

import java.time.Duration;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Stream;

import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception;
import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.*;
import static cn.iocoder.yudao.module.survey.enums.ErrorCodeConstants.*;

/**
 * 问卷 Service 实现类
 *
 * @author 芋道源码
 */
@Service
@Validated
@Slf4j
public class SurveyServiceImpl implements SurveyService {

    /**
     * 问卷短码的长度
     */
    private static final int CODE_LENGTH = 10;
    /**
     * 短码重复时，最多生成的次数
     */
    private static final int CODE_RETRY_COUNT = 5;

    /**
     * 开放数据同步 API 密钥的长度
     */
    private static final int SYNC_API_KEY_LENGTH = 32;

    /**
     * 复制问卷时，追加在标题后的后缀
     */
    private static final String COPY_TITLE_SUFFIX = " - 副本";

    /**
     * AI 生成的超时时间；一次输出整份问卷，需要等待较久。流式生成时，为相邻两段内容的最长间隔
     */
    private static final Duration AI_TIMEOUT = Duration.ofSeconds(120);
    /**
     * AI 流式生成的总超时时间；持续有内容返回时，允许比同步生成更久
     */
    private static final Duration AI_STREAM_TIMEOUT = Duration.ofMinutes(5);

    @Resource
    private SurveyMapper surveyMapper;

    @Resource
    private SurveyPermissionService permissionService;
    @Resource
    private SurveyVersionService versionService;
    @Resource
    private SurveyOptionQuotaService optionQuotaService;
    @Resource
    private SurveyOptionSourceService optionSourceService;
    @Resource
    private SurveyRespondentService respondentService;
    @Resource
    private SurveyAnswerQueryService answerQueryService;
    @Resource
    private SurveyAnswerUpdateService answerUpdateService;
    @Resource
    private SurveyWebhookLogService webhookLogService;
    @Resource
    private SurveyGroupService groupService;
    @Resource
    private SurveyTemplateService templateService;
    @Resource
    private SurveySensitiveWordService sensitiveWordService;

    @Resource
    private AdminUserApi adminUserApi;
    @Resource
    private SocialClientApi socialClientApi;
    @Resource
    private FileApi fileApi;

    @Resource
    private SurveyAiClient aiClient;
    @Resource
    private SurveyProperties surveyProperties;

    // ========== 创建 ==========

    @Override
    public Long createSurvey(SurveyCreateReqVO createReqVO, Long userId) {
        SurveyDO survey = BeanUtils.toBean(createReqVO, SurveyDO.class)
                .setContent(ObjUtil.defaultIfNull(createReqVO.getContent(), new SurveySchema()));
        return createSurvey(survey, userId);
    }

    @Override
    public Long createSurveyFromTemplate(SurveyCreateFromTemplateReqVO createReqVO, Long userId) {
        SurveyDO survey = BeanUtils.toBean(createReqVO, SurveyDO.class)
                .setContent(templateService.getEnableTemplateSchema(createReqVO.getTemplateId()));
        return createSurvey(survey, userId);
    }

    /**
     * 创建问卷草稿；负责人、短码、状态与计数等受控字段，不使用传入值
     */
    private Long createSurvey(SurveyDO survey, Long userId) {
        // 1. 校验分组
        groupService.validateGroup(survey.getGroupId());

        // 2. 插入
        survey.setOwnerId(userId).setCode(generateUniqueCode()).setStatus(SurveyStatusEnum.DRAFT.getStatus())
                .setDescription(cleanDescription(survey.getDescription()))
                .setTags(CollUtil.emptyIfNull(survey.getTags()))
                .setAnonymous(ObjUtil.defaultIfNull(survey.getAnonymous(), false))
                .setAccessMode(ObjUtil.defaultIfNull(survey.getAccessMode(), SurveyAccessModeEnum.PUBLIC.getMode()))
                .setMaxAnswerCount(ObjUtil.defaultIfNull(survey.getMaxAnswerCount(), 0))
                .setContent(SurveyContentUtils.clean(survey.getContent()))
                .setCollect(SurveySettingUtils.buildPortableCollect(survey.getCollect()))
                .setChannels(ObjUtil.defaultIfNull(survey.getChannels(), Collections.emptyList()))
                .setWebhooks(Collections.emptyList()).setShareQueries(Collections.emptyList())
                .setDraftRevision(0).setAnswerCount(0).setViewCount(0);
        surveyMapper.insert(survey);
        return survey.getId();
    }

    /**
     * 清洗问卷说明；清洗会转义字符、补充链接属性，因此需要重新校验长度
     */
    private String cleanDescription(String description) {
        String result = StrUtil.nullToEmpty(SurveyContentUtils.cleanHtml(description));
        if (result.length() > SurveyDO.DESCRIPTION_MAX_LENGTH) {
            throw exception(SURVEY_CONTENT_TOO_LARGE, "问卷说明不能超过 " + SurveyDO.DESCRIPTION_MAX_LENGTH + " 个字符");
        }
        return result;
    }

    /**
     * 生成未被使用的问卷短码；短码全局唯一，需要跨租户校验
     */
    private String generateUniqueCode() {
        // TODO DONE @AI：直接 TenantUtils.executeIgnore( 放到循环外面，更干净点；；已放到循环外面
        String uniqueCode = TenantUtils.executeIgnore(() -> {
            for (int i = 0; i < CODE_RETRY_COUNT; i++) {
                String code = StrUtils.randomReadableString(CODE_LENGTH);
                if (surveyMapper.selectCount(SurveyDO::getCode, code) == 0) {
                    return code;
                }
            }
            return null;
        });
        // executeIgnore 会包装内部抛出的异常，因此在外面抛出
        if (uniqueCode == null) {
            throw exception(SURVEY_CODE_GENERATE_FAIL);
        }
        return uniqueCode;
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public Long copySurvey(Long id, Long userId) {
        // 1. 校验
        SurveyDO source = permissionService.validateSurveyWritable(id, userId);

        // 2. 创建草稿；编号、版本与审计字段清空，密码、Webhook 与公开查询由 createSurvey 清除
        SurveyDO survey = BeanUtils.toBean(source, SurveyDO.class).setId(null).setVersion(null)
                .setTitle(StrUtil.sub(source.getTitle(), 0,
                        SurveyDO.TITLE_MAX_LENGTH - COPY_TITLE_SUFFIX.length()) + COPY_TITLE_SUFFIX)
                .setContent(SurveySchemaUtils.copy(source.getContent()));
        survey.clean();
        Long newId = createSurvey(survey, userId);

        // 3. 复制名额，已占用数量从 0 开始
        optionQuotaService.copyQuotaList(id, newId);
        return newId;
    }

    // ========== 更新 ==========

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void updateSurvey(SurveyUpdateReqVO updateReqVO, Long userId) {
        // 1.1 校验权限
        SurveyDO survey = permissionService.validateSurveyWritable(updateReqVO.getId(), userId);
        // 1.2 校验分组
        groupService.validateGroup(updateReqVO.getGroupId());
        // 1.3 校验匿名
        if (updateReqVO.getAnonymous() != null && ObjUtil.notEqual(updateReqVO.getAnonymous(), survey.getAnonymous())) {
            validateAnonymousChangeable(survey);
            if (Boolean.TRUE.equals(updateReqVO.getAnonymous())) {
                validateAnonymousSupported(survey);
            }
        }

        // 2.1 更新；标题、说明与匿名随发布生效，变化时递增草稿修订号，避免被打开中的设计器覆盖
        SurveyDO updateObj = BeanUtils.toBean(updateReqVO, SurveyDO.class)
                .setDescription(cleanDescription(updateReqVO.getDescription()))
                .setTags(CollUtil.emptyIfNull(updateReqVO.getTags()))
                .setDraftRevision(null) // 由 updateDraft 校验并递增
                .setGroupId(null); // 分组可置空，由 2.2 单独更新
        if (isDraftChanged(survey, updateObj)) {
            updateDraft(survey, updateReqVO.getDraftRevision(), updateObj);
        } else {
            surveyMapper.updateById(updateObj);
        }
        // 2.2 更新分组，可置空
        if (ObjUtil.notEqual(updateReqVO.getGroupId(), survey.getGroupId())) {
            surveyMapper.updateGroupIdByIds(Collections.singleton(survey.getId()), updateReqVO.getGroupId());
        }
    }

    /**
     * 判断基础信息中随发布生效的标题、说明与匿名是否变化
     */
    private static boolean isDraftChanged(SurveyDO survey, SurveyDO updateObj) {
        return ObjUtil.notEqual(updateObj.getTitle(), survey.getTitle())
                || ObjUtil.notEqual(updateObj.getDescription(), StrUtil.nullToEmpty(survey.getDescription()))
                || (updateObj.getAnonymous() != null && ObjUtil.notEqual(updateObj.getAnonymous(), survey.getAnonymous()));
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
     * 校验现有的投放设置可用于匿名问卷；公开投票结果与公开查询会让他人看到答案，签到核销会关联到填写人，需先关闭
     */
    @VisibleForTesting
    void validateAnonymousSupported(SurveyDO survey) {
        if (SurveyResultTypeEnum.VOTE.getType().equals(SurveySettingUtils.getCollect(survey).getResultType())) {
            throw exception(SETTING_ANONYMOUS_NOT_ALLOWED, "公开投票结果，请先关闭公开投票");
        }
        if (SurveySettingUtils.isCheckInEnabled(survey)) {
            throw exception(SETTING_ANONYMOUS_NOT_ALLOWED, "签到核销，请先关闭签到核销");
        }
        if (anyMatch(CollUtil.emptyIfNull(survey.getShareQueries()),
                shareQuery -> Boolean.TRUE.equals(shareQuery.getEnabled()))) {
            throw exception(SETTING_ANONYMOUS_NOT_ALLOWED, "公开查询，请先停用");
        }
    }

    @Override
    public void updateSurveyListGroupId(Collection<Long> ids, Long groupId, Long userId) {
        if (CollUtil.isEmpty(ids)) {
            return;
        }
        // 1.1 校验分组
        groupService.validateGroup(groupId);
        // 1.2 校验问卷存在
        Set<Long> surveyIds = new HashSet<>(ids);
        List<SurveyDO> surveys = getSurveyList(surveyIds);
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
    public void pauseSurvey(Long id, Long userId) {
        // 1. 校验
        SurveyDO survey = permissionService.validateSurveyWritable(id, userId);
        if (ObjUtil.notEqual(survey.getStatus(), SurveyStatusEnum.COLLECTING.getStatus())) {
            throw exception(SURVEY_STATUS_ERROR);
        }

        // 2. 更新
        SurveyDO updateObj = new SurveyDO().setId(id).setStatus(SurveyStatusEnum.PAUSED.getStatus());
        surveyMapper.updateById(updateObj);
    }

    @Override
    public void resumeSurvey(Long id, Long userId) {
        // 1.1 校验权限
        SurveyDO survey = permissionService.validateSurveyWritable(id, userId);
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
        SurveyDO updateObj = new SurveyDO().setId(id).setStatus(SurveyStatusEnum.COLLECTING.getStatus());
        surveyMapper.updateById(updateObj);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void transferSurveyOwner(SurveyTransferOwnerReqVO reqVO, Long userId) {
        // 1. 校验
        SurveyDO survey = permissionService.validateSurveyOwner(reqVO.getId(), userId);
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
        SurveyDO updateObj = new SurveyDO().setOwnerId(newOwnerId);
        int updateCount = surveyMapper.updateByIdAndOwnerId(survey.getId(), oldOwnerId, updateObj);
        if (updateCount == 0) {
            throw exception(SURVEY_STATUS_ERROR);
        }
        // 2.2 更新协作者
        permissionService.updatePermissionListByTransfer(survey.getId(), oldOwnerId, newOwnerId, reqVO.getKeepCollaborator());
        // TODO DONE @AI：通知是我们自己 yy 的，还是对齐；；已删除转交负责人的站内信通知
    }

    // ========== 删除与回收站 ==========

    @Override
    public void deleteSurvey(Long id, Long userId) {
        // 1. 校验
        SurveyDO survey = permissionService.validateSurveyOwner(id, userId);
        if (SurveyStatusEnum.COLLECTING.getStatus().equals(survey.getStatus())) {
            throw exception(SURVEY_DELETE_FAIL_COLLECTING);
        }

        // 2. 移入回收站
        SurveyDO updateObj = new SurveyDO().setId(id).setStatus(SurveyStatusEnum.RECYCLED.getStatus());
        surveyMapper.updateById(updateObj);
    }

    @Override
    public void restoreSurvey(Long id, Long userId) {
        // 1. 校验
        SurveyDO survey = validateRecycledSurvey(id, userId);

        // 2. 恢复；发布过的恢复为已暂停，由负责人决定是否继续收集
        SurveyStatusEnum status = survey.getVersion() == null ? SurveyStatusEnum.DRAFT : SurveyStatusEnum.PAUSED;
        SurveyDO updateObj = new SurveyDO().setId(id).setStatus(status.getStatus());
        surveyMapper.updateById(updateObj);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void restoreSurveyList(List<Long> ids, Long userId) {
        // 逐个校验并恢复；任一问卷不能恢复时整批回滚
        convertSet(ids).forEach(id -> restoreSurvey(id, userId));
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void deleteSurveyPermanently(Long id, String title, Long userId) {
        // 1. 校验
        SurveyDO survey = validateRecycledSurvey(id, userId);
        if (ObjUtil.notEqual(survey.getTitle(), title)) {
            throw exception(SURVEY_PURGE_TITLE_NOT_MATCH);
        }

        // 2.1 删除问卷
        surveyMapper.deleteById(id);
        // 2.2 删除关联数据
        answerUpdateService.deleteAnswerListBySurveyId(id);
        webhookLogService.deleteWebhookLogListBySurveyId(id);
        optionQuotaService.deleteQuotaListBySurveyId(id);
        respondentService.deleteRespondentListBySurveyId(id);
        permissionService.deletePermissionListBySurveyId(id);
        versionService.deleteVersionListBySurveyId(id);
    }

    /**
     * 校验问卷在回收站中，且用户为负责人
     */
    @VisibleForTesting
    SurveyDO validateRecycledSurvey(Long id, Long userId) {
        SurveyDO survey = surveyMapper.selectById(id);
        if (survey == null || ObjUtil.notEqual(survey.getStatus(), SurveyStatusEnum.RECYCLED.getStatus())) {
            throw exception(SURVEY_NOT_IN_RECYCLE);
        }
        if (!SurveyPermissionLevelEnum.isOwner(permissionService.getPermissionLevel(survey, userId))) {
            throw exception(SURVEY_NO_PERMISSION);
        }
        return survey;
    }

    // ========== 查询 ==========

    @Override
    public SurveyDO getSurvey(Long id, Long userId) {
        return permissionService.validateSurveyReadable(id, userId);
    }

    @Override
    public SurveyDO validateSurveyExists(Long id) {
        SurveyDO survey = getActiveSurvey(id);
        if (survey == null) {
            throw exception(SURVEY_NOT_EXISTS);
        }
        return survey;
    }

    @Override
    public void lockSurvey(Long id) {
        surveyMapper.lockById(id);
    }

    @Override
    public List<SurveyDO> getSurveyList(Collection<Long> ids) {
        if (CollUtil.isEmpty(ids)) {
            return Collections.emptyList();
        }
        // TODO DONE @AI：是不是简单点，字段都查噢？性能应该还好吧；；已删除 selectSimpleListByIds，改用 selectByIds，回收站在此排除
        return filterList(surveyMapper.selectByIds(ids),
                survey -> SurveyStatusEnum.ACTIVE_STATUSES.contains(survey.getStatus()));
    }

    @Override
    public PageResult<SurveyDO> getSurveyPage(SurveyPageReqVO pageReqVO, Long userId) {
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
    public SurveyStatusCountRespVO getSurveyStatusCount(SurveyPageReqVO reqVO, Long userId) {
        List<Long> groupIds = getGroupIds(reqVO.getGroupId());
        boolean admin = permissionService.isAdmin(userId);
        Long draft = surveyMapper.selectCountByStatus(reqVO, groupIds, userId, admin, SurveyStatusEnum.DRAFT.getStatus());
        Long collecting = surveyMapper.selectCountByStatus(reqVO, groupIds, userId, admin, SurveyStatusEnum.COLLECTING.getStatus());
        Long paused = surveyMapper.selectCountByStatus(reqVO, groupIds, userId, admin, SurveyStatusEnum.PAUSED.getStatus());
        return new SurveyStatusCountRespVO().setTotal(draft + collecting + paused)
                .setDraft(draft).setCollecting(collecting).setPaused(paused);
    }

    @Override
    public List<SurveyDO> getRecentSurveyList(Integer status, int limit, Long userId) {
        return surveyMapper.selectRecentList(userId, status, limit);
    }

    @Override
    public Map<Long, Integer> getSurveyCountMapByGroupId() {
        return surveyMapper.selectSurveyCountMapByGroupId();
    }

    @Override
    public List<SurveyRespVO> buildSurveyVOList(List<SurveyDO> surveys, Long userId) {
        if (CollUtil.isEmpty(surveys)) {
            return Collections.emptyList();
        }
        // 1. 查询关联数据
        Set<Long> ids = convertSet(surveys, SurveyDO::getId);
        Map<Long, AdminUserRespDTO> userMap = adminUserApi.getUserMap(convertSet(surveys, SurveyDO::getOwnerId));
        Map<Long, Integer> levelMap = permissionService.getPermissionLevelMap(surveys, userId);
        Set<Long> changedIds = getUnpublishedChangeSurveyIds(surveys);
        Set<Long> lockedIds = getAnonymousLockedSurveyIds(ids);
        // 2. 拼装
        return BeanUtils.toBean(surveys, SurveyRespVO.class, vo -> {
            MapUtils.findAndThen(userMap, vo.getOwnerId(), owner -> vo.setOwnerName(owner.getNickname()));
            vo.setPermissionLevel(levelMap.get(vo.getId()))
                    .setHasUnpublishedChange(changedIds.contains(vo.getId()))
                    .setAnonymousLocked(lockedIds.contains(vo.getId()));
        });
    }

    /**
     * 获得匿名设置已锁定的问卷编号，即存在任意答卷（含作废与已删除）的问卷
     */
    @VisibleForTesting
    Set<Long> getAnonymousLockedSurveyIds(Collection<Long> ids) {
        return new HashSet<>(surveyMapper.selectIdListHasAnswer(ids));
    }

    // ========== 草稿与发布 ==========

    @Override
    public Integer saveDraft(SurveyDraftSaveReqVO saveReqVO, Long userId) {
        // 1. 校验权限
        SurveyDO survey = permissionService.validateSurveyWritable(saveReqVO.getId(), userId);

        // 2. 更新
        SurveyDO updateObj = new SurveyDO().setTitle(saveReqVO.getTitle())
                .setDescription(cleanDescription(saveReqVO.getDescription()))
                .setContent(SurveyContentUtils.clean(saveReqVO.getContent()));
        return updateDraft(survey, saveReqVO.getDraftRevision(), updateObj);
    }

    @Override
    public Integer restoreDraft(Long surveyId, Integer version, Integer draftRevision, Long userId) {
        // 1. 校验
        SurveyDO survey = permissionService.validateSurveyWritable(surveyId, userId);
        SurveyVersionDO versionDO = versionService.validateVersionExists(surveyId, version);

        // 2. 覆盖草稿
        SurveyDO updateObj = new SurveyDO().setTitle(versionDO.getTitle())
                .setDescription(versionDO.getDescription()).setContent(versionDO.getContent());
        return updateDraft(survey, draftRevision, updateObj);
    }

    /**
     * 更新草稿，并递增修订号；草稿已被他人修改时抛出异常
     *
     * @param survey 问卷
     * @param draftRevision 修改所基于的修订号；为空时取问卷当前的修订号
     * @param updateObj 更新内容
     * @return 最新的修订号
     */
    private Integer updateDraft(SurveyDO survey, Integer draftRevision, SurveyDO updateObj) {
        Integer oldRevision = ObjUtil.defaultIfNull(draftRevision, survey.getDraftRevision());
        int updateCount = surveyMapper.updateByIdAndDraftRevision(survey.getId(), oldRevision, updateObj);
        if (updateCount == 0) {
            throw exception(SURVEY_DRAFT_CONFLICT);
        }
        return oldRevision + 1;
    }

    /**
     * 获得有未发布修改的问卷编号，尚未发布的问卷也算
     */
    @VisibleForTesting
    Set<Long> getUnpublishedChangeSurveyIds(Collection<Long> ids) {
        if (CollUtil.isEmpty(ids)) {
            return Collections.emptySet();
        }
        List<SurveyDO> surveys = surveyMapper.selectByIds(ids);
        return getUnpublishedChangeSurveyIds(surveys);
    }

    /**
     * 获得有未发布修改的问卷编号，尚未发布的问卷也算
     *
     * @param surveys 问卷列表，须包含 content
     */
    private Set<Long> getUnpublishedChangeSurveyIds(List<SurveyDO> surveys) {
        return convertSet(surveys, SurveyDO::getId, survey ->
                SurveyContentUtils.hasUnpublishedChange(survey, survey.getVersion() == null ? null
                        : versionService.getVersionFromCache(survey.getId(), survey.getVersion())));
    }

    @Override
    public List<SurveyPublishCheckRespVO> checkPublish(Long id, Long userId) {
        return checkSurvey(permissionService.validateSurveyWritable(id, userId));
    }

    /**
     * 检查问卷草稿与投放设置是否可以发布，返回阻断发布的错误
     */
    @VisibleForTesting
    List<SurveyPublishCheckRespVO> checkSurvey(SurveyDO survey) {
        return checkSurvey(survey, optionSourceService.resolveSchemaOptions(survey.getContent()),
                optionSourceService::getOptionSourceError);
    }

    /**
     * 检查问卷草稿与投放设置是否可以发布；只查询数据库，不请求外部接口
     *
     * @param survey 问卷
     * @param content 已填充动态选项的草稿内容
     * @param optionSourceErrorFinder 查找题目的动态选项无法使用的原因，可以使用时返回 null
     */
    private List<SurveyPublishCheckRespVO> checkSurvey(SurveyDO survey, SurveySchema content,
                                                       Function<SurveyQuestion, String> optionSourceErrorFinder) {
        // 1.1 查询名单人数；没有固定名单的问卷不需要
        Long id = survey.getId();
        Integer respondentType = SurveyRespondentUtils.getAssignedRespondentType(survey);
        Long respondentCount = respondentType != null
                ? respondentService.getAssignedRespondentCount(id, respondentType) : null;
        // 1.2 查询已设置时段的预约题，以及已设置选项名额的题目
        List<SurveyOptionQuotaDO> quotas = optionQuotaService.getQuotaListBySurveyId(id);
        Set<String> bookingQuestionKeys = convertSet(quotas, SurveyOptionQuotaDO::getQuestionKey,
                quota -> SurveyOptionQuotaTypeEnum.BOOKING.getType().equals(quota.getType()));
        Set<String> optionQuotaQuestionKeys = convertSetByFlatMap(quotas,
                quota -> SurveyOptionQuotaTypeEnum.BOOKING.getType().equals(quota.getType()) ? Stream.empty()
                        : SurveySlotKeyUtils.getQuestionKeys(quota.getQuestionKey()).stream());
        // 1.3 查询历史版本的内容，按版本号倒序；已发布的版本不可变，从缓存读取；尚未发布过时没有历史版本
        List<SurveyVersionDO> versions = Collections.emptyList();
        if (survey.getVersion() != null) {
            versions = convertList(versionService.getVersionListBySurveyId(id),
                    version -> versionService.getVersionFromCache(id, version.getVersion()));
        }

        // 2. 检查；使用副本，避免将实时选项写入发布的版本
        SurveyDO resolvedSurvey = BeanUtils.toBean(survey, SurveyDO.class).setContent(content);
        return BeanUtils.toBean(SurveyPublishCheckUtils.check(resolvedSurvey, respondentCount, bookingQuestionKeys,
                optionQuotaQuestionKeys, versions, sensitiveWordService::findSensitiveWords,
                optionSourceErrorFinder), SurveyPublishCheckRespVO.class);
    }

    @Override
    public Integer publish(Long id, Integer draftRevision, Long userId) {
        // 1.1 校验权限
        SurveyDO survey = permissionService.validateSurveyWritable(id, userId);
        // 1.2 校验草稿没有被他人修改，避免发布用户没有看到的内容
        if (draftRevision != null && ObjUtil.notEqual(draftRevision, survey.getDraftRevision())) {
            throw exception(SURVEY_DRAFT_CONFLICT);
        }
        // 1.3 校验有未发布的修改；重复点击或重试的请求在此拦截
        if (!SurveyContentUtils.hasUnpublishedChange(survey, versionService.getVersion(id, survey.getVersion()))) {
            throw exception(SURVEY_NO_UNPUBLISHED_CHANGE);
        }
        // 1.4 重新检查；动态选项会请求外部接口，因此在事务外完成，避免长时间占用数据库连接
        SurveySchema content = optionSourceService.resolveSchemaOptions(survey.getContent());
        validatePublishCheck(checkSurvey(survey, content, optionSourceService::getOptionSourceError));

        // 2. 写入版本并切换
        return getSelf().publishSurvey(survey, content);
    }

    /**
     * 校验发布检查没有错误
     */
    private static void validatePublishCheck(List<SurveyPublishCheckRespVO> errors) {
        if (CollUtil.isNotEmpty(errors)) {
            throw exception(SURVEY_PUBLISH_CHECK_FAIL, errors.get(0).getMessage());
        }
    }

    /**
     * 写入不可变版本，并切换为线上版本
     *
     * @param survey 事务外检查通过的问卷
     * @param content 已填充动态选项的草稿内容
     * @return 版本号
     */
    @Transactional(rollbackFor = Exception.class)
    public Integer publishSurvey(SurveyDO survey, SurveySchema content) {
        Long id = survey.getId();
        // 1.1 锁定草稿；检查期间草稿被修改时影响 0 行
        if (surveyMapper.updateDraftRevisionCheck(id, survey.getDraftRevision()) == 0) {
            throw exception(SURVEY_DRAFT_CONFLICT);
        }
        // 1.2 复核投放设置、名单与名额，检查期间可能被修改；草稿未变化，动态选项沿用事务外的结果
        validatePublishCheck(checkSurvey(surveyMapper.selectById(id), content, question -> null));

        // 2.1 写入不可变版本
        SurveyVersionDO version = new SurveyVersionDO().setSurveyId(id).setTitle(survey.getTitle())
                .setDescription(survey.getDescription()).setAnonymous(survey.getAnonymous()).setContent(survey.getContent());
        versionService.createVersion(version);
        // 2.2 切换线上版本；草稿状态的问卷开始收集
        SurveyDO updateObj = new SurveyDO().setVersion(version.getVersion());
        if (SurveyStatusEnum.DRAFT.getStatus().equals(survey.getStatus())) {
            updateObj.setStatus(SurveyStatusEnum.COLLECTING.getStatus());
        }
        // 线上版本或状态已被其它请求修改时影响 0 行，抛出异常以回滚 2.1 写入的版本
        int updateCount = surveyMapper.updateByIdAndVersionAndStatus(id, survey.getVersion(), survey.getStatus(), updateObj);
        if (updateCount == 0) {
            throw exception(SURVEY_STATUS_ERROR);
        }
        return version.getVersion();
    }

    // ========== 投放设置 ==========

    @Override
    public SurveySettingRespVO getSurveySetting(Long surveyId, Long userId) {
        // 1. 构建投放设置
        SurveyDO survey = permissionService.validateSurveyReadable(surveyId, userId);
        SurveySettingRespVO respVO = SurveySettingUtils.buildSetting(survey, permissionService.getPermissionLevel(survey, userId))
                .setWechatMpConfigured(isWechatMpConfigured());

        // 2. 填充各渠道的有效答卷数；匿名问卷不展示渠道分布，避免按渠道推断谁填过
        if (CollUtil.isEmpty(respVO.getChannels()) || Boolean.TRUE.equals(survey.getAnonymous())) {
            return respVO;
        }
        Map<String, Long> answerCountMap = answerQueryService.getAnswerCountMapByChannelCode(surveyId);
        respVO.getChannels().forEach(channel ->
                channel.setAnswerCount(answerCountMap.getOrDefault(channel.getCode(), 0L)));
        return respVO;
    }

    @Override
    public boolean isWechatMpConfigured() {
        try {
            return CollUtil.contains(socialClientApi.getAvailableSocialTypeList(UserTypeEnum.MEMBER.getValue()),
                    SocialTypeEnum.WECHAT_MP.getType());
        } catch (Exception e) {
            // 只用于提示，查询失败时不影响打开投放设置
            log.warn("[isWechatMpConfigured][查询可用的社交平台失败]", e);
            return false;
        }
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void updateCollect(SurveySettingUpdateCollectReqVO updateReqVO, Long userId) {
        // 1.1 锁定问卷后再读取；数据接口、公开报表也保存在 collect 中，避免并发修改时互相覆盖
        surveyMapper.lockById(updateReqVO.getSurveyId());
        SurveyDO survey = permissionService.validateSurveyWritable(updateReqVO.getSurveyId(), userId);
        // 1.2 构建收集设置
        SurveyDO.Collect oldCollect = SurveySettingUtils.getCollect(survey);
        SurveyDO.Collect collect = BeanUtils.toBean(updateReqVO.getCollect(), SurveyDO.Collect.class);
        SurveySettingUtils.validatePassword(oldCollect.getPassword(), collect.getPassword());
        collect.setPassword(SurveySettingUtils.mergeSecret(oldCollect.getPassword(), collect.getPassword()))
                .setClosedMessage(SurveyContentUtils.cleanHtml(collect.getClosedMessage()))
                .setSubmitConfirmEnabled(Boolean.TRUE.equals(collect.getSubmitConfirmEnabled()))
                .setSubmitConfirmMessage(StrUtil.trimToNull(collect.getSubmitConfirmMessage()))
                .setResultMessage(SurveyContentUtils.cleanHtml(collect.getResultMessage()))
                .setResultImageUrl(StrUtil.trimToNull(collect.getResultImageUrl()))
                .setNotifyEmails(SurveySettingUtils.normalizeNotifyEmails(collect.getNotifyEmails()))
                .setAllowedWeekdays(SurveySettingUtils.normalizeWeekdays(collect.getAllowedWeekdays()))
                .setAuditEnabled(Boolean.TRUE.equals(collect.getAuditEnabled()))
                .setCheckInEnabled(Boolean.TRUE.equals(collect.getCheckInEnabled()))
                .setSwitchScreenMonitorEnabled(Boolean.TRUE.equals(collect.getSwitchScreenMonitorEnabled()))
                .setSyncApiEnabled(oldCollect.getSyncApiEnabled()).setSyncApiKey(oldCollect.getSyncApiKey())
                .setReportShareEnabled(oldCollect.getReportShareEnabled())
                .setReportSharePassword(oldCollect.getReportSharePassword());
        SurveySettingUtils.mergeWordTemplate(oldCollect, collect);
        Integer accessMode = updateReqVO.getAccessMode();
        boolean internal = SurveyAccessModeEnum.PRIVATE.getMode().equals(accessMode);
        // 内部员工按账号限次，同一出口 IP 会有多名员工
        if (internal || collect.getIpLimitCount() == null) {
            collect.setIpLimitPeriod(null).setIpLimitCount(null);
        }
        if (internal || collect.getDeviceLimitCount() == null) {
            collect.setDeviceLimitPeriod(null).setDeviceLimitCount(null);
        }
        SurveySettingUtils.normalizeWechat(collect, internal);
        // 内部员工不需要滑块验证
        if (internal || !Boolean.TRUE.equals(collect.getCaptchaEnabled())) {
            collect.setCaptchaAfterCount(null);
        }
        if (!collect.getSwitchScreenMonitorEnabled()) {
            collect.setMaxSwitchScreenCount(null);
        }

        // 2. 校验
        SurveySettingUtils.validateAccess(survey, updateReqVO, collect);
        SurveySettingUtils.validateResult(survey, collect);
        SurveySettingUtils.validateWechatShare(collect);
        Integer maxAnswerCount = ObjUtil.defaultIfNull(updateReqVO.getMaxAnswerCount(), 0);
        SurveySettingUtils.validateMaxAnswerCount(survey, maxAnswerCount);

        // 3. 更新；不适用的字段清空，避免切换模式后残留
        boolean identified = SurveyAccessModeEnum.isIdentified(accessMode);
        survey.setCollect(collect).setAccessMode(accessMode);
        collect.setTempSaveEnabled(SurveySettingUtils.isTempSaveEnabled(survey))
                .setFillLastAnswer(SurveySettingUtils.isFillLastAnswer(survey))
                .setRedirectWithAnswerId(SurveySettingUtils.isRedirectWithAnswerId(survey));
        surveyMapper.updateCollectById(survey
                .setRespondentScope(internal ? updateReqVO.getRespondentScope() : null)
                // 公开与密码访问无法识别填写人，只能按 IP、设备、微信号限次
                .setPerRespondentLimit(identified ? updateReqVO.getPerRespondentLimit() : null)
                .setStartTime(updateReqVO.getStartTime()).setEndTime(updateReqVO.getEndTime())
                .setMaxAnswerCount(maxAnswerCount));
    }

    @Override
    public SurveyWordTemplateRespVO uploadWordTemplate(Long surveyId, MultipartFile file, Long userId) {
        // 1.1 先校验编辑权限，避免无权限的用户触发文件解析
        permissionService.validateSurveyWritable(surveyId, userId);
        // 1.2 校验文件
        String name = FileUtil.getName(file.getOriginalFilename());
        byte[] content = validateWordTemplate(file, name);

        // 2. 上传；文件名由后端生成，避免覆盖与猜测
        String fileName = IdUtil.fastSimpleUUID() + "." + SurveyWordPrintUtils.TEMPLATE_EXTENSION;
        String url = fileApi.createFile(content, fileName, null, ContentTypeEnum.DOCX.getType());

        // 3. 更新；上传耗时较长，因此上传完成后才开启事务锁定问卷
        getSelf().updateWordTemplate(surveyId, url, name, userId);
        return new SurveyWordTemplateRespVO(url, name);
    }

    /**
     * 校验 Word 套打模板的文件名、大小与内容
     *
     * @return 文件内容
     */
    @SneakyThrows
    private static byte[] validateWordTemplate(MultipartFile file, String name) {
        if (!SurveyWordPrintUtils.TEMPLATE_EXTENSION.equalsIgnoreCase(FileUtil.extName(name))) {
            throw exception(WORD_TEMPLATE_INVALID, "只支持 .docx 格式");
        }
        if (name.length() > SurveyDO.WORD_PRINT_TEMPLATE_NAME_MAX_LENGTH) {
            throw exception(WORD_TEMPLATE_INVALID, "文件名不能超过 " + SurveyDO.WORD_PRINT_TEMPLATE_NAME_MAX_LENGTH + " 个字符");
        }
        if (file.isEmpty()) {
            throw exception(WORD_TEMPLATE_INVALID, "文件内容为空");
        }
        if (file.getSize() > SurveyWordPrintUtils.TEMPLATE_MAX_SIZE) {
            throw exception(WORD_TEMPLATE_INVALID, "文件不能超过 5 MB");
        }
        byte[] content = file.getBytes();
        SurveyFileUtils.validateFileContent(SurveyWordPrintUtils.TEMPLATE_EXTENSION, content);
        if (!SurveyWordPrintUtils.isValidTemplate(content)) {
            throw exception(WORD_TEMPLATE_INVALID, "文件已损坏，或不是有效的 Word 文档");
        }
        return content;
    }

    /**
     * 保存 Word 套打模板；需经代理对象调用，事务才会生效
     */
    @Transactional(rollbackFor = Exception.class)
    public void updateWordTemplate(Long surveyId, String url, String name, Long userId) {
        // 1. 锁定问卷后再校验，避免并发修改 collect 时互相覆盖
        surveyMapper.lockById(surveyId);
        SurveyDO survey = permissionService.validateSurveyWritable(surveyId, userId);

        // 2. 更新
        SurveyDO updateObj = new SurveyDO().setId(surveyId).setCollect(SurveySettingUtils.getCollect(survey)
                .setWordPrintTemplateUrl(url).setWordPrintTemplateName(name));
        surveyMapper.updateById(updateObj);
    }

    @Override
    public byte[] getWordPrintSample(Long surveyId, Long userId) {
        SurveyDO survey = permissionService.validateSurveyReadable(surveyId, userId);
        SurveySchema schema = survey.getVersion() != null
                ? versionService.getSchema(surveyId, survey.getVersion()) : survey.getContent();
        boolean anonymous = Boolean.TRUE.equals(survey.getAnonymous()) || answerQueryService.isAnonymousSurvey(surveyId);
        return SurveyWordPrintUtils.buildSampleTemplate(schema, anonymous);
    }

    @Override
    public void updateEvaluation(SurveySettingUpdateEvaluationReqVO updateReqVO, Long userId) {
        SurveyDO survey = permissionService.validateSurveyWritable(updateReqVO.getSurveyId(), userId);
        // 1. 校验；关闭时允许保存未填完的配置，便于以后再开启
        SurveySchema content = SurveyContentUtils.clean(survey.getContent().setEvaluation(updateReqVO.getEvaluation()));
        if (Boolean.TRUE.equals(updateReqVO.getEvaluation().getEnabled())) {
            SurveyCheckItem error = findFirst(SurveySchemaChecker.check(content),
                    item -> "evaluation".equals(item.getTarget()));
            if (error != null) {
                throw exception(EVALUATION_INVALID, error.getMessage());
            }
        }

        // 2. 测评随版本冻结，因此写入草稿；同时递增修订号，避免被打开中的设计器覆盖
        updateDraft(survey, null, new SurveyDO().setContent(content));
    }

    @Override
    public void updateChannels(SurveySettingUpdateChannelsReqVO updateReqVO, Long userId) {
        // 1. 校验
        SurveySettingUtils.validateChannels(updateReqVO.getChannels());
        permissionService.validateSurveyWritable(updateReqVO.getSurveyId(), userId);

        // 2. 更新
        SurveyDO updateObj = new SurveyDO().setId(updateReqVO.getSurveyId())
                .setChannels(SurveySettingUtils.buildChannels(updateReqVO.getChannels()));
        surveyMapper.updateById(updateObj);
    }

    @Override
    public void updateWebhooks(SurveySettingUpdateWebhooksReqVO updateReqVO, Long userId) {
        // 1. 校验
        SurveyDO survey = permissionService.validateSurveyWritable(updateReqVO.getSurveyId(), userId);

        // 2. 构建订阅
        Map<String, SurveyDO.Webhook> oldWebhookMap = convertMap(survey.getWebhooks(), SurveyDO.Webhook::getId);
        List<SurveyDO.Webhook> webhooks = new ArrayList<>();
        for (SurveySettingUpdateWebhooksReqVO.Webhook item : updateReqVO.getWebhooks()) {
            // 移除后的编号不会重复出现，避免同一编号提交两次
            SurveyDO.Webhook oldWebhook = StrUtil.isEmpty(item.getId()) ? null : oldWebhookMap.remove(item.getId());
            if (oldWebhook == null && StrUtil.isNotEmpty(item.getId())) {
                throw exception(WEBHOOK_NOT_EXISTS);
            }
            webhooks.add(SurveySettingUtils.buildWebhook(oldWebhook, item,
                    surveyProperties.getWebhookAllowPrivateAddress()));
        }

        // 3. 更新
        SurveyDO updateObj = new SurveyDO().setId(survey.getId()).setWebhooks(webhooks);
        surveyMapper.updateById(updateObj);
    }

    @Override
    public void updateShareQueries(SurveySettingUpdateShareQueriesReqVO updateReqVO, Long userId) {
        // 1. 校验
        SurveyDO survey = permissionService.validateSurveyWritable(updateReqVO.getSurveyId(), userId);

        // 2. 构建公开查询
        Map<String, SurveyQuestion> questionMap = SurveySlotUtils.getQuestionMap(survey,
                versionService.getVersion(survey.getId(), survey.getVersion()));
        Map<String, SurveyDO.ShareQuery> oldQueryMap = convertMap(survey.getShareQueries(), SurveyDO.ShareQuery::getQueryCode);
        List<SurveyDO.ShareQuery> shareQueries = convertList(updateReqVO.getShareQueries(), item -> {
            SurveyDO.ShareQuery oldQuery = StrUtil.isEmpty(item.getQueryCode()) ? null
                    : oldQueryMap.remove(item.getQueryCode());
            if (oldQuery == null && StrUtil.isNotEmpty(item.getQueryCode())) {
                throw exception(SETTING_INVALID, "公开查询「" + item.getName() + "」已被删除，请刷新后重试");
            }
            return Boolean.TRUE.equals(survey.getAnonymous()) ? SurveySettingUtils.buildAnonymousShareQuery(oldQuery, item)
                    : SurveySettingUtils.buildShareQuery(survey, questionMap, oldQuery, item);
        });

        // 3. 更新
        SurveyDO updateObj = new SurveyDO().setId(survey.getId()).setShareQueries(shareQueries);
        surveyMapper.updateById(updateObj);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void updateSyncApi(SurveySettingUpdateSyncApiReqVO updateReqVO, Long userId) {
        // 1. 锁定问卷后再校验，避免并发修改 collect 时互相覆盖
        surveyMapper.lockById(updateReqVO.getSurveyId());
        SurveyDO survey = permissionService.validateSurveyWritable(updateReqVO.getSurveyId(), userId);

        // 2. 构建设置；首次开启或要求重置时生成密钥，关闭后保留密钥，再次开启时继续使用
        boolean enabled = Boolean.TRUE.equals(updateReqVO.getEnabled());
        SurveyDO.Collect collect = SurveySettingUtils.getCollect(survey).setSyncApiEnabled(enabled);
        if (Boolean.TRUE.equals(updateReqVO.getResetApiKey())
                || (enabled && StrUtil.isEmpty(collect.getSyncApiKey()))) {
            collect.setSyncApiKey(RandomUtil.randomString(SYNC_API_KEY_LENGTH));
        }

        // 3. 更新
        SurveyDO updateObj = new SurveyDO().setId(survey.getId()).setCollect(collect);
        surveyMapper.updateById(updateObj);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void updateReportShare(SurveySettingUpdateReportShareReqVO updateReqVO, Long userId) {
        // 1.1 锁定问卷后再校验，避免并发修改 collect 时互相覆盖
        surveyMapper.lockById(updateReqVO.getSurveyId());
        SurveyDO survey = permissionService.validateSurveyWritable(updateReqVO.getSurveyId(), userId);
        // 1.2 校验密码；全为空白时视为不设密码，否则原样保存
        SurveyDO.Collect collect = SurveySettingUtils.getCollect(survey);
        String password = StrUtil.blankToDefault(updateReqVO.getPassword(), null);
        SurveySettingUtils.validatePassword(collect.getReportSharePassword(), password);

        // 2. 更新
        collect.setReportShareEnabled(updateReqVO.getEnabled()).setReportSharePassword(password);
        SurveyDO updateObj = new SurveyDO().setId(survey.getId()).setCollect(collect);
        surveyMapper.updateById(updateObj);
    }

    // ========== 导入导出 ==========

    @Override
    public SurveyExportRespVO exportSurvey(Long id, Long userId) {
        SurveyDO survey = permissionService.validateSurveyWritable(id, userId);
        return BeanUtils.toBean(survey, SurveyExportRespVO.class).setFormat(SurveyImportUtils.FORMAT)
                .setFormatVersion(SurveyImportUtils.FORMAT_VERSION);
    }

    @Override
    public Long importSurvey(String json, Long groupId, Long userId) {
        // 1. 解析
        SurveyExportRespVO exportVO = SurveyImportUtils.parseExportJson(json);

        // 2. 创建草稿；经代理对象调用，由参数校验检查标题、简介与标签
        return getSelf().createSurvey(BeanUtils.toBean(exportVO, SurveyCreateReqVO.class)
                .setGroupId(groupId), userId);
    }

    @Override
    public List<SurveyQuestionImportExcelVO> getQuestionImportTemplateList() {
        return SurveyImportUtils.buildQuestionTemplateList();
    }

    @Override
    public SurveyQuestionImportRespVO parseQuestionExcel(Long id, List<SurveyQuestionImportExcelVO> list, Long userId) {
        // 1. 校验
        permissionService.validateSurveyWritable(id, userId);
        if (CollUtil.isEmpty(list)) {
            throw exception(IMPORT_FILE_INVALID, "没有可导入的题目");
        }

        // 2. 逐行转换，记录失败的行
        return SurveyImportUtils.parseQuestionList(list);
    }

    // ========== AI 生成 ==========

    @Override
    public SurveyAiGenerateRespVO generateByAi(SurveyAiGenerateReqVO reqVO, Long userId) {
        // 1. 校验
        validateAiGenerate(reqVO, userId);

        // 2. 调用模型
        String text = callAi(SurveyAiUtils.getSystemPrompt(reqVO), SurveyAiUtils.buildUserPrompt(reqVO));

        // 3. 严格解析，并转换为完整题目
        return new SurveyAiGenerateRespVO().setQuestions(buildAiQuestions(SurveyAiUtils.parseQuestionList(text)));
    }

    @Override
    public Flux<CommonResult<SurveyAiGenerateStreamRespVO>> generateByAiStream(SurveyAiGenerateReqVO reqVO, Long userId) {
        // 1. 校验；在请求线程内完成，后续回调没有登录用户与租户上下文，不能访问数据库
        validateAiGenerate(reqVO, userId);

        // 2.1 调用模型，逐段返回正文与思考内容
        SurveyProperties.Ai ai = surveyProperties.getAi();
        StringBuffer content = new StringBuffer();
        return Flux.defer(() -> aiClient.stream(ai, SurveyAiUtils.getSystemPrompt(reqVO),
                        SurveyAiUtils.buildUserPrompt(reqVO), AI_STREAM_TIMEOUT))
                .timeout(AI_TIMEOUT)
                .map(this::buildAiStreamVO)
                .filter(respVO -> respVO.getDelta() != null || respVO.getReasoning() != null)
                .doOnNext(respVO -> content.append(StrUtil.nullToEmpty(respVO.getDelta())))
                // 2.2 全部返回后，严格解析并转换为完整题目
                .concatWith(Mono.fromSupplier(() -> new SurveyAiGenerateStreamRespVO().setFinished(true)
                        .setQuestions(buildAiQuestions(SurveyAiUtils.parseQuestionList(content.toString())))))
                .map(CommonResult::success)
                // 2.3 响应已经开始，失败时返回错误结果，不能再抛给全局异常处理
                .onErrorResume(ex -> Mono.just(buildAiStreamError(ai, ex)));
    }

    @Override
    public SurveyAiFormulaRespVO generateFormulaByAi(SurveyAiFormulaReqVO reqVO, Long userId) {
        // 1.1 校验问卷的编辑权限
        permissionService.validateSurveyWritable(reqVO.getSurveyId(), userId);
        // 1.2 校验 AI 配置
        validateAiConfig();

        // 2. 调用模型
        String text = callAi(SurveyAiUtils.FORMULA_SYSTEM_PROMPT, SurveyAiUtils.buildFormulaUserPrompt(reqVO));

        // 3. 严格解析，并校验语法与引用
        return new SurveyAiFormulaRespVO().setExpression(SurveyAiUtils.parseFormula(text, reqVO.getReferences()));
    }

    /**
     * 校验能否使用 AI 生成题目
     */
    @VisibleForTesting
    void validateAiGenerate(SurveyAiGenerateReqVO reqVO, Long userId) {
        // 1. 校验问卷的编辑权限；新建问卷时没有编号，无需校验
        if (reqVO.getId() != null) {
            permissionService.validateSurveyWritable(reqVO.getId(), userId);
        }
        // 2. 校验 AI 配置
        validateAiConfig();
    }

    /**
     * 校验已启用 AI，且连接配置完整
     */
    @VisibleForTesting
    void validateAiConfig() {
        SurveyProperties.Ai ai = surveyProperties.getAi();
        if (Boolean.FALSE.equals(ai.getEnabled())) {
            throw exception(AI_DISABLED);
        }
        if (StrUtil.hasBlank(ai.getBaseUrl(), ai.getModel(), ai.getApiKey())) {
            throw exception(AI_CONFIG_INVALID);
        }
    }

    /**
     * 调用模型，获得返回的文本
     */
    private String callAi(String systemPrompt, String userPrompt) {
        SurveyProperties.Ai ai = surveyProperties.getAi();
        try {
            return aiClient.call(ai, systemPrompt, userPrompt, AI_TIMEOUT);
        } catch (Exception ex) {
            log.error("[callAi][地址({}) 模型({}) 调用失败]", ai.getBaseUrl(), ai.getModel(), ex);
            throw exception(AI_CALL_FAIL);
        }
    }

    /**
     * 将模型返回的一段消息，转换为流式结果；没有新增内容的字段为空
     */
    private SurveyAiGenerateStreamRespVO buildAiStreamVO(AssistantMessage message) {
        return new SurveyAiGenerateStreamRespVO().setDelta(StrUtil.emptyToNull(message.getText()))
                .setReasoning(StrUtil.emptyToNull(SurveyAiUtils.getReasoningText(message))).setFinished(false);
    }

    /**
     * 将流式生成的异常，转换为错误结果
     */
    private CommonResult<SurveyAiGenerateStreamRespVO> buildAiStreamError(SurveyProperties.Ai ai, Throwable ex) {
        if (ex instanceof ServiceException) {
            return CommonResult.error((ServiceException) ex);
        }
        log.error("[buildAiStreamError][地址({}) 模型({}) 流式调用失败]", ai.getBaseUrl(), ai.getModel(), ex);
        return CommonResult.error(AI_CALL_FAIL);
    }

    /**
     * 将模型返回的描述转换为完整题目；模型输出不可信，与人工保存的内容使用同样的清洗与检查
     */
    private List<SurveyQuestion> buildAiQuestions(List<SurveyQuestionBuildReqBO> drafts) {
        try {
            SurveySchema schema = SurveyContentUtils.clean(new SurveySchema()
                    .setQuestions(convertList(drafts, SurveyContentUtils::buildQuestion)));
            if (CollUtil.isNotEmpty(SurveySchemaChecker.check(schema))) {
                throw exception(AI_RESULT_INVALID);
            }
            return schema.getQuestions();
        } catch (IllegalArgumentException | ServiceException ex) {
            log.warn("[buildAiQuestions][模型({}) 返回的题目不合法]", surveyProperties.getAi().getModel(), ex);
            throw exception(AI_RESULT_INVALID);
        }
    }

    // ========== 供模块内其它 Service 调用 ==========

    @Override
    public SurveyDO getActiveSurvey(Long id) {
        SurveyDO survey = surveyMapper.selectById(id);
        return survey != null && SurveyStatusEnum.ACTIVE_STATUSES.contains(survey.getStatus()) ? survey : null;
    }

    @Override
    public SurveyDO validateInternalSurvey(Long id) {
        SurveyDO survey = getActiveSurvey(id);
        if (survey == null || !SurveyAccessModeEnum.PRIVATE.getMode().equals(survey.getAccessMode())
                || !SurveyContentUtils.isPublished(survey)) {
            throw exception(SHARE_CODE_INVALID);
        }
        return survey;
    }

    @Override
    public SurveyDO getSurveyByCode(String code) {
        return surveyMapper.selectByCode(code);
    }

    @Override
    public PageResult<SurveyPortalRespBO> getTodoSurveyPage(PageParam pageParam, Long userId) {
        return surveyMapper.selectTodoPage(pageParam, userId, LocalDateTime.now());
    }

    @Override
    public PageResult<SurveyPortalRespBO> getDoneSurveyPage(PageParam pageParam, Long userId) {
        return surveyMapper.selectDonePage(pageParam, userId);
    }

    @Override
    public Long getHomeSurveyCount(Long userId, Integer status) {
        return surveyMapper.selectCountByVisible(userId, false, status);
    }

    @Override
    public Long getHomeAnswerCount(Long userId, Collection<Long> collaboratedSurveyIds) {
        return surveyMapper.selectAnswerCountSum(userId, collaboratedSurveyIds);
    }

    @Override
    public void increaseViewCount(Long id) {
        surveyMapper.updateViewCountIncr(id);
    }

    @Override
    public void updateAnswerCountForSubmit(Long id, Boolean anonymous, boolean screened) {
        int updateCount = screened ? surveyMapper.updateCollectStatusCheck(id, anonymous)
                : surveyMapper.updateAnswerCountIncr(id, anonymous);
        if (updateCount == 0) {
            throw buildNotSubmittableException(id, anonymous);
        }
    }

    /**
     * 构建问卷不能提交的异常，区分已停止、匿名设置变化与总量已满
     */
    private RuntimeException buildNotSubmittableException(Long surveyId, Boolean anonymous) {
        SurveyDO survey = surveyMapper.selectById(surveyId);
        if (survey == null || !SurveyStatusEnum.COLLECTING.getStatus().equals(survey.getStatus())) {
            return exception(SHARE_NOT_OPEN, "问卷已停止收集");
        }
        // 重新发布时修改了匿名设置，需要刷新后按新的设置填写
        if (ObjUtil.notEqual(survey.getAnonymous(), anonymous)) {
            return exception(SHARE_VERSION_OUTDATED);
        }
        return exception(ANSWER_TOTAL_FULL);
    }

    @Override
    public void updateAnswerCountForCreate(Long id) {
        // 与恢复答卷相同：只校验总量，不校验收集状态
        if (surveyMapper.updateAnswerCountForRestore(id) == 0) {
            throw exception(ANSWER_TOTAL_FULL);
        }
    }

    @Override
    public void updateAnswerCountForRestore(Long id) {
        if (surveyMapper.updateAnswerCountForRestore(id) == 0) {
            throw exception(ANSWER_RESTORE_TOTAL_FULL);
        }
    }

    @Override
    public void decreaseAnswerCount(Long id) {
        surveyMapper.updateAnswerCountDecr(id);
    }

    /**
     * 获得自身的代理对象，解决参数校验注解在类内调用时不生效的问题
     *
     * @return 自己
     */
    private SurveyServiceImpl getSelf() {
        return SpringUtil.getBean(getClass());
    }

}

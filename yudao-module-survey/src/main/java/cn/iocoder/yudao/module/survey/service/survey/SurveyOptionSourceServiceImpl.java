package cn.iocoder.yudao.module.survey.service.survey;

import cn.hutool.core.collection.CollUtil;
import cn.hutool.core.util.StrUtil;
import cn.iocoder.yudao.framework.common.biz.system.dict.dto.DictDataRespDTO;
import cn.iocoder.yudao.framework.common.enums.CommonStatusEnum;
import cn.iocoder.yudao.framework.common.exception.ServiceException;
import cn.iocoder.yudao.framework.common.util.object.BeanUtils;
import cn.iocoder.yudao.module.survey.dal.redis.survey.SurveyHttpOptionRedisDAO;
import cn.iocoder.yudao.module.survey.enums.survey.SurveyOptionSourceEnum;
import cn.iocoder.yudao.module.survey.enums.survey.SurveyQuestionTypeEnum;
import cn.iocoder.yudao.module.survey.framework.engine.core.schema.SurveyHttpOptionConfig;
import cn.iocoder.yudao.module.survey.framework.engine.core.schema.SurveyOption;
import cn.iocoder.yudao.module.survey.framework.engine.core.schema.SurveyQuestion;
import cn.iocoder.yudao.module.survey.framework.engine.core.schema.SurveySchema;
import cn.iocoder.yudao.module.survey.framework.engine.core.util.SurveySchemaUtils;
import cn.iocoder.yudao.module.survey.framework.engine.core.util.SurveyTextUtils;
import cn.iocoder.yudao.module.survey.framework.engine.core.util.SurveyValueUtils;
import cn.iocoder.yudao.module.survey.util.SurveyHttpOptionUtils;
import cn.iocoder.yudao.module.survey.util.SurveyNetworkUtils;
import cn.iocoder.yudao.module.survey.util.SurveyWebhookUtils;
import cn.iocoder.yudao.module.system.api.dict.DictDataApi;
import jakarta.annotation.Resource;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.validation.annotation.Validated;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception;
import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.convertList;
import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.convertMap;
import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.filterList;
import static cn.iocoder.yudao.module.survey.enums.ErrorCodeConstants.OPTION_SEARCH_QUESTION_INVALID;

/**
 * 问卷动态选项 Service 实现类
 *
 * 选项不随版本固化：系统字典每次实时读取；外部接口由后端代理拉取并短暂缓存，失败时使用题目中的兜底快照
 *
 * @author 芋道源码
 */
@Service
@Validated
@Slf4j
public class SurveyOptionSourceServiceImpl implements SurveyOptionSourceService {

    @Resource
    private SurveyHttpOptionRedisDAO httpOptionRedisDAO;

    @Resource
    private DictDataApi dictDataApi;

    @Override
    public List<SurveyOption> getDictOptionList(String dictType) {
        return buildDictOptionList(getDictDataList(dictType), CommonStatusEnum.ENABLE);
    }

    /**
     * 获得系统字典的全部选项，启用的在前，已停用的带有标记
     */
    private List<SurveyOption> getAllDictOptionList(String dictType) {
        List<DictDataRespDTO> dictDataList = getDictDataList(dictType);
        List<SurveyOption> options = buildDictOptionList(dictDataList, CommonStatusEnum.ENABLE);
        List<SurveyOption> disabledOptions = buildDictOptionList(dictDataList, CommonStatusEnum.DISABLE);
        return appendRemovedOptions(options, disabledOptions);
    }

    /**
     * 获得有值的字典数据，包含已停用的
     */
    private List<DictDataRespDTO> getDictDataList(String dictType) {
        if (StrUtil.isBlank(dictType)) {
            return Collections.emptyList();
        }
        return filterList(dictDataApi.getDictDataList(dictType), dictData -> StrUtil.isNotBlank(dictData.getValue()));
    }

    /**
     * 将指定状态的字典数据转换为选项
     */
    private static List<SurveyOption> buildDictOptionList(List<DictDataRespDTO> dictDataList, CommonStatusEnum status) {
        return SurveyHttpOptionUtils.distinctOptionList(convertList(dictDataList,
                dictData -> SurveyHttpOptionUtils.buildOption(dictData.getValue(), dictData.getLabel()),
                dictData -> status.getStatus().equals(dictData.getStatus())));
    }

    @Override
    public List<SurveyOption> fetchHttpOptionList(SurveyHttpOptionConfig config) {
        return SurveyHttpOptionUtils.fetchOptionList(SurveyHttpOptionUtils.normalizeConfig(config));
    }

    /**
     * 拉取外部接口的选项，优先读取缓存
     *
     * @return 选项列表；拉取失败时返回空，由调用方使用兜底快照
     */
    private Optional<List<SurveyOption>> getHttpOptionList(SurveyHttpOptionConfig config) {
        // 1. 读取缓存；最近失败过时不再请求，避免外部接口故障期间，每次打开问卷都要等待超时
        String cacheKey = SurveyHttpOptionUtils.buildCacheKey(config);
        List<SurveyOption> cacheOptions = httpOptionRedisDAO.get(cacheKey);
        if (cacheOptions != null) {
            return Optional.of(cacheOptions);
        }
        if (httpOptionRedisDAO.isFailed(cacheKey)) {
            return Optional.empty();
        }

        // 2. 拉取并缓存
        try {
            List<SurveyOption> options = SurveyHttpOptionUtils.fetchOptionList(config);
            httpOptionRedisDAO.set(cacheKey, options);
            return Optional.of(options);
        } catch (ServiceException e) {
            log.warn("[getHttpOptionList][url({}) 拉取外部选项失败，使用兜底快照，原因({})]",
                    SurveyWebhookUtils.maskUrl(config.getUrl()), e.getMessage());
            httpOptionRedisDAO.setFailed(cacheKey);
            return Optional.empty();
        }
    }

    @Override
    public SurveySchema resolveSchemaOptions(SurveySchema schema) {
        return resolveSchemaOptions(schema, Collections.emptyMap());
    }

    @Override
    public SurveySchema resolveSchemaOptions(SurveySchema schema, Map<String, Object> answers) {
        if (!SurveySchemaUtils.hasDynamicOption(schema)) {
            return schema;
        }
        SurveySchema result = SurveySchemaUtils.copy(schema);
        fillHistoryOptions(Collections.singletonList(result));
        SurveySchemaUtils.retainAnswerOptions(result, answers);
        return result;
    }

    @Override
    public void fillHistoryOptions(Collection<SurveySchema> schemas) {
        // 同一来源在多个版本、多道题中出现时，只读取一次
        Map<String, List<SurveyOption>> dictOptionMap = new HashMap<>();
        Map<SurveyHttpOptionConfig, Optional<List<SurveyOption>>> httpOptionMap = new HashMap<>();
        for (SurveySchema schema : schemas) {
            for (SurveyQuestion question : SurveySchemaUtils.getDynamicOptionQuestions(schema)) {
                List<SurveyOption> options;
                if (isDictSource(question)) {
                    options = dictOptionMap.computeIfAbsent(StrUtil.nullToEmpty(question.getOptionDictType()),
                            this::getAllDictOptionList);
                } else {
                    options = buildHttpOptionList(question, httpOptionMap);
                }
                // 后续会标注、合并各题的选项，因此不能共用对象
                question.setOptions(copyOptions(options));
            }
        }
    }

    /**
     * 构建外部接口题目的全部选项：实时选项在前，快照中已不存在的带有标记；拉取失败时为快照
     */
    private List<SurveyOption> buildHttpOptionList(SurveyQuestion question,
                                                   Map<SurveyHttpOptionConfig, Optional<List<SurveyOption>>> httpOptionMap) {
        List<SurveyOption> snapshots = CollUtil.emptyIfNull(question.getOptions());
        if (question.getOptionHttp() == null) {
            return snapshots;
        }
        SurveyHttpOptionConfig config = SurveyHttpOptionUtils.normalizeConfig(question);
        Optional<List<SurveyOption>> options = httpOptionMap.computeIfAbsent(config, this::getHttpOptionList);
        return options.map(liveOptions -> appendRemovedOptions(liveOptions, snapshots)).orElse(snapshots);
    }

    /**
     * 复制各级选项
     */
    private static List<SurveyOption> copyOptions(List<SurveyOption> options) {
        List<SurveyOption> result = new ArrayList<>();
        for (SurveyOption option : options) {
            result.add(BeanUtils.toBean(option, SurveyOption.class).setChildren(
                    CollUtil.isEmpty(option.getChildren()) ? null : copyOptions(option.getChildren())));
        }
        return result;
    }

    /**
     * 在当前选项之后，追加已不可选的历史选项并标记；级联逐级处理
     */
    private static List<SurveyOption> appendRemovedOptions(List<SurveyOption> options, List<SurveyOption> histories) {
        // 当前选项可能来自多题共用的缓存，追加下级前需要复制
        List<SurveyOption> result = copyOptions(options);
        Map<String, SurveyOption> optionMap = convertMap(result, SurveyOption::getKey);
        for (SurveyOption history : histories) {
            SurveyOption option = optionMap.get(history.getKey());
            if (option == null) {
                option = new SurveyOption().setKey(history.getKey()).setLabel(history.getLabel()).setRemoved(true);
                result.add(option);
            }
            if (CollUtil.isNotEmpty(history.getChildren())) {
                option.setChildren(appendRemovedOptions(CollUtil.emptyIfNull(option.getChildren()), history.getChildren()));
            }
        }
        return result;
    }

    @Override
    public List<SurveyOption> searchOptionList(SurveySchema schema, String questionKey, String keyword, Integer limit) {
        // 1. 校验题目
        SurveyQuestion question = SurveySchemaUtils.getQuestionMap(schema).get(questionKey);
        if (question == null || !SurveyQuestionTypeEnum.of(question.getType()).isChoice()) {
            throw exception(OPTION_SEARCH_QUESTION_INVALID);
        }

        // 2. 只填充该题的选项，避免请求其它题目的外部接口
        SurveySchema questionSchema = new SurveySchema().setQuestions(Collections.singletonList(question));
        List<SurveyOption> options = CollUtil.emptyIfNull(
                CollUtil.getFirst(resolveSchemaOptions(questionSchema).getQuestions()).getOptions());

        // 3. 按展示的文案过滤
        String text = StrUtil.trimToEmpty(keyword);
        return CollUtil.sub(filterList(options, option -> text.isEmpty() || StrUtil.containsIgnoreCase(
                SurveyTextUtils.toPlainText(option.getLabel()), text)), 0, limit);
    }

    @Override
    public String getOptionSourceError(SurveyQuestion question) {
        if (!SurveyValueUtils.isDynamicOption(question)) {
            return null;
        }
        // 1. 系统字典
        if (isDictSource(question)) {
            return CollUtil.isEmpty(question.getOptions()) ? "绑定的系统字典不存在或无可用项" : null;
        }
        // 2. 外部接口；配置自身的错误由内容检查提示，这里补充需要解析域名的部分
        SurveyHttpOptionConfig config = question.getOptionHttp();
        if (SurveyHttpOptionUtils.getConfigError(config) != null) {
            return null;
        }
        if (SurveyNetworkUtils.isForbiddenUrl(config.getUrl(), false)) {
            return "的外部接口地址不能是内网地址";
        }
        return CollUtil.isEmpty(question.getOptions()) ? "的外部接口没有可用选项，请检查接口，或先拉取一次作为兜底快照" : null;
    }

    private static boolean isDictSource(SurveyQuestion question) {
        return SurveyOptionSourceEnum.DICT.getSource().equals(question.getOptionSource());
    }

}

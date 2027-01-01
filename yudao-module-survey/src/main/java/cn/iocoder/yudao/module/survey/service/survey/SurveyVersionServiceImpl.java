package cn.iocoder.yudao.module.survey.service.survey;

import cn.hutool.extra.spring.SpringUtil;
import cn.iocoder.yudao.module.survey.dal.dataobject.survey.SurveyVersionDO;
import cn.iocoder.yudao.module.survey.dal.mysql.survey.SurveyVersionMapper;
import cn.iocoder.yudao.module.survey.framework.engine.core.schema.SurveySchema;
import cn.iocoder.yudao.module.survey.framework.engine.core.util.SurveySchemaUtils;
import cn.iocoder.yudao.module.survey.service.answer.bo.SurveyMergedQuestionRespBO;
import cn.iocoder.yudao.module.survey.util.SurveyQuestionUtils;
import jakarta.annotation.Resource;
import org.springframework.cache.annotation.Cacheable;
import org.springframework.stereotype.Service;
import org.springframework.validation.annotation.Validated;

import java.util.*;

import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception;
import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.convertList;
import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.convertMap;
import static cn.iocoder.yudao.module.survey.enums.ErrorCodeConstants.VERSION_NOT_EXISTS;

/**
 * 问卷发布版本 Service 实现类
 *
 * @author 芋道源码
 */
@Service
@Validated
public class SurveyVersionServiceImpl implements SurveyVersionService {

    @Resource
    private SurveyVersionMapper versionMapper;

    @Resource
    private SurveyOptionSourceService optionSourceService;

    @Override
    public SurveyVersionDO getVersion(Long surveyId, Integer version) {
        return version != null ? getSelf().getVersionFromCache(surveyId, version) : null;
    }

    @Override
    @Cacheable(cacheNames = "survey:version#24h", key = "#surveyId + ':' + #version", unless = "#result == null")
    public SurveyVersionDO getVersionFromCache(Long surveyId, Integer version) {
        return versionMapper.selectBySurveyIdAndVersion(surveyId, version);
    }

    @Override
    public SurveyVersionDO validateVersionExists(Long surveyId, Integer version) {
        SurveyVersionDO versionDO = getVersion(surveyId, version);
        if (versionDO == null) {
            throw exception(VERSION_NOT_EXISTS);
        }
        return versionDO;
    }

    @Override
    public SurveySchema getSchema(Long surveyId, Integer version) {
        return SurveySchemaUtils.copy(validateVersionExists(surveyId, version).getContent());
    }

    @Override
    public List<SurveySchema> getSchemaList(Long surveyId) {
        List<SurveyVersionDO> versions = getVersionListBySurveyId(surveyId);
        return convertList(versions, version -> getSchema(surveyId, version.getVersion()));
    }

    @Override
    public Map<String, SurveyMergedQuestionRespBO> getMergedQuestionMap(Long surveyId) {
        // 1. 获得各版本的内容，并填充动态选项
        List<SurveyVersionDO> versions = getVersionListBySurveyId(surveyId);
        Map<Integer, SurveySchema> schemaMap = convertMap(versions, SurveyVersionDO::getVersion,
                version -> getSchema(surveyId, version.getVersion()));
        optionSourceService.fillHistoryOptions(schemaMap.values());

        // 2. 合并
        return SurveyQuestionUtils.mergeQuestionMap(versions, schemaMap::get);
    }

    @Override
    public List<SurveyVersionDO> getVersionListBySurveyId(Long surveyId) {
        return versionMapper.selectListBySurveyId(surveyId);
    }

    @Override
    public void createVersion(SurveyVersionDO version) {
        Integer maxVersion = versionMapper.selectMaxVersionBySurveyId(version.getSurveyId());
        version.setVersion(maxVersion != null ? maxVersion + 1 : 1);
        versionMapper.insert(version);
    }

    @Override
    public void deleteVersionListBySurveyId(Long surveyId) {
        versionMapper.deleteListBySurveyId(surveyId);
    }

    /**
     * 获得自身的代理对象，解决缓存注解在类内调用时不生效的问题
     *
     * @return 自己
     */
    private SurveyVersionServiceImpl getSelf() {
        return SpringUtil.getBean(getClass());
    }

}

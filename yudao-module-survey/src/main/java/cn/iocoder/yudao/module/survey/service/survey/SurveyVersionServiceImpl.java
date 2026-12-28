package cn.iocoder.yudao.module.survey.service.survey;

import cn.hutool.core.collection.CollUtil;
import cn.hutool.extra.spring.SpringUtil;
import cn.iocoder.yudao.module.survey.dal.dataobject.survey.SurveyVersionDO;
import cn.iocoder.yudao.module.survey.dal.mysql.survey.SurveyVersionMapper;
import cn.iocoder.yudao.module.survey.framework.engine.core.schema.SurveySchema;
import cn.iocoder.yudao.module.survey.framework.engine.core.util.SurveySchemaUtils;
import cn.iocoder.yudao.module.survey.service.answer.bo.SurveyMergedQuestionBO;
import cn.iocoder.yudao.module.survey.util.SurveyMergedQuestionUtils;
import jakarta.annotation.Resource;
import org.springframework.cache.annotation.Cacheable;
import org.springframework.stereotype.Service;
import org.springframework.validation.annotation.Validated;

import java.util.*;

import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception;
import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.convertList;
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
    public Map<String, SurveyMergedQuestionBO> getMergedQuestionMap(Long surveyId) {
        List<SurveyVersionDO> versions = getVersionListBySurveyId(surveyId);
        return SurveyMergedQuestionUtils.mergeQuestionMap(versions, version -> getSchema(surveyId, version));
    }

    @Override
    public List<SurveyVersionDO> getVersionListBySurveyId(Long surveyId) {
        return versionMapper.selectListBySurveyId(surveyId);
    }

    @Override
    public List<SurveyVersionDO> getVersionList(Long surveyId, Collection<Integer> versions) {
        if (CollUtil.isEmpty(versions)) {
            return Collections.emptyList();
        }
        return versionMapper.selectListBySurveyIdAndVersions(surveyId, versions);
    }

    @Override
    public void createVersion(SurveyVersionDO version) {
        Integer maxVersion = versionMapper.selectMaxVersionBySurveyId(version.getSurveyId());
        // TODO @AI：version.setVersion(maxVersion != null ? maxVersion + 1 : 1) 不要这么连写；就是不要连写后，然后直接 insert；除非是 new 出来的；agents md 里写下；
        versionMapper.insert(version.setVersion(maxVersion != null ? maxVersion + 1 : 1));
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

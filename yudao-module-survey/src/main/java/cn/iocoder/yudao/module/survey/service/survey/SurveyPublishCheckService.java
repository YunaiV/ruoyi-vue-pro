package cn.iocoder.yudao.module.survey.service.survey;

import cn.iocoder.yudao.module.survey.controller.admin.survey.vo.draft.SurveyPublishCheckRespVO;
import cn.iocoder.yudao.module.survey.dal.dataobject.survey.SurveyDO;

import java.util.List;

/**
 * 问卷发布检查 Service 接口
 *
 * @author 芋道源码
 */
public interface SurveyPublishCheckService {

    /**
     * 检查问卷草稿与投放设置是否可以发布
     *
     * @param survey 问卷，须包含 content 与投放设置
     * @return 阻断发布的错误，为空表示可以发布
     */
    List<SurveyPublishCheckRespVO> checkSurvey(SurveyDO survey);

}

package cn.iocoder.yudao.module.survey.service.sensitiveword;

import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.module.survey.controller.admin.sensitiveword.vo.SurveySensitiveWordPageReqVO;
import cn.iocoder.yudao.module.survey.controller.admin.sensitiveword.vo.SurveySensitiveWordSaveReqVO;
import cn.iocoder.yudao.module.survey.dal.dataobject.sensitiveword.SurveySensitiveWordDO;
import jakarta.validation.Valid;

import java.util.List;

/**
 * 问卷敏感词 Service 接口
 *
 * @author 芋道源码
 */
public interface SurveySensitiveWordService {

    /**
     * 查找文本中的敏感词
     *
     * @param text 纯文本；富文本须先去掉 HTML 标签
     * @return 命中的原文片段，按首次出现的顺序去重；没有命中时返回空列表
     */
    List<String> findSensitiveWords(String text);

    /**
     * 新增敏感词
     *
     * @param createReqVO 新增信息
     * @return 敏感词编号
     */
    Long createSensitiveWord(@Valid SurveySensitiveWordSaveReqVO createReqVO);

    /**
     * 更新敏感词
     *
     * @param updateReqVO 更新信息
     */
    void updateSensitiveWord(@Valid SurveySensitiveWordSaveReqVO updateReqVO);

    /**
     * 删除敏感词
     *
     * @param id 敏感词编号
     */
    void deleteSensitiveWord(Long id);

    /**
     * 批量删除敏感词
     *
     * @param ids 敏感词编号列表
     */
    void deleteSensitiveWordList(List<Long> ids);

    /**
     * 查询敏感词
     *
     * @param id 敏感词编号
     * @return 敏感词
     */
    SurveySensitiveWordDO getSensitiveWord(Long id);

    /**
     * 查询敏感词分页
     *
     * @param pageReqVO 分页查询
     * @return 敏感词分页
     */
    PageResult<SurveySensitiveWordDO> getSensitiveWordPage(SurveySensitiveWordPageReqVO pageReqVO);

}

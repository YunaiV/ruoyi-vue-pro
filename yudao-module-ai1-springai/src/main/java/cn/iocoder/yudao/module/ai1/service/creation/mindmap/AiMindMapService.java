package cn.iocoder.yudao.module.ai1.service.creation.mindmap;

import cn.iocoder.yudao.framework.common.pojo.CommonResult;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.module.ai1.controller.admin.creation.mindmap.vo.AiMindMapGenerateReqVO;
import cn.iocoder.yudao.module.ai1.controller.admin.creation.mindmap.vo.AiMindMapGenerateRespVO;
import cn.iocoder.yudao.module.ai1.controller.admin.creation.mindmap.vo.AiMindMapPageReqVO;
import cn.iocoder.yudao.module.ai1.dal.dataobject.creation.mindmap.AiMindMapDO;
import reactor.core.publisher.Flux;

/**
 * AI 思维导图 Service 接口
 *
 * @author xiaoxin
 */
public interface AiMindMapService {

    /**
     * 生成思维导图（流式）
     *
     * @param generateReqVO 请求参数
     * @param userId        用户编号
     * @return 生成结果：每帧为本次内容片段，以及截至当前的用量
     */
    Flux<CommonResult<AiMindMapGenerateRespVO>> generateMindMap(AiMindMapGenerateReqVO generateReqVO, Long userId);

    /**
     * 删除思维导图
     *
     * @param id 编号
     */
    void deleteMindMap(Long id);

    /**
     * 查询思维导图
     *
     * @param id 编号
     * @return 思维导图
     */
    AiMindMapDO getMindMap(Long id);

    /**
     * 查询思维导图分页
     *
     * @param pageReqVO 分页查询
     * @return 思维导图分页
     */
    PageResult<AiMindMapDO> getMindMapPage(AiMindMapPageReqVO pageReqVO);

}

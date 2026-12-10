package cn.iocoder.yudao.module.ai1.service.creation.write;

import cn.iocoder.yudao.framework.common.pojo.CommonResult;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.module.ai1.controller.admin.creation.write.vo.AiWriteGenerateReqVO;
import cn.iocoder.yudao.module.ai1.controller.admin.creation.write.vo.AiWriteGenerateRespVO;
import cn.iocoder.yudao.module.ai1.controller.admin.creation.write.vo.AiWritePageReqVO;
import cn.iocoder.yudao.module.ai1.dal.dataobject.creation.write.AiWriteDO;
import reactor.core.publisher.Flux;

/**
 * AI 写作 Service 接口
 *
 * @author xiaoxin
 */
public interface AiWriteService {

    /**
     * 生成写作内容（流式）
     *
     * @param generateReqVO 作文生成请求参数
     * @param userId        用户编号
     * @return 生成结果：每帧为本次内容片段，以及截至当前的用量
     */
    Flux<CommonResult<AiWriteGenerateRespVO>> generateWriteContent(AiWriteGenerateReqVO generateReqVO, Long userId);

    /**
     * 删除写作
     *
     * @param id 编号
     */
    void deleteWrite(Long id);

    /**
     * 查询写作
     *
     * @param id 编号
     * @return AI 写作
     */
    AiWriteDO getWrite(Long id);

    /**
     * 查询写作分页
     *
     * @param pageReqVO 分页查询
     * @return AI 写作分页
     */
    PageResult<AiWriteDO> getWritePage(AiWritePageReqVO pageReqVO);

}

package cn.iocoder.yudao.module.im.service.face;

import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.module.im.controller.admin.manager.face.vo.item.ImFacePackItemPageReqVO;
import cn.iocoder.yudao.module.im.controller.admin.manager.face.vo.item.ImFacePackItemSaveReqVO;
import cn.iocoder.yudao.module.im.dal.dataobject.face.ImFacePackItemDO;
import jakarta.validation.Valid;

import java.util.Collection;
import java.util.List;

/**
 * IM 表情包项 Service 接口
 *
 * @author 芋道源码
 */
public interface ImFacePackItemService {

    // ==================== 用户端 ====================

    /**
     * 查询指定表情包下启用的表情列表
     *
     * @param packIds 表情包编号集合
     * @return 表情列表，按表情包、排序、编号升序
     */
    List<ImFacePackItemDO> getEnabledItemListByPackIds(Collection<Long> packIds);

    /**
     * 查询表情包下的表情数量；ImFacePackService 删除前校验「包下无项」用
     *
     * @param packId 表情包编号
     * @return 表情数量
     */
    Long getFacePackItemCountByPackId(Long packId);

    /**
     * 查询多个表情包下的表情数量合计；ImFacePackService 批量删除前校验用
     *
     * @param packIds 表情包编号集合
     * @return 表情数量合计
     */
    Long getFacePackItemCountByPackIds(Collection<Long> packIds);

    // ==================== 管理后台 ====================

    /**
     * 查询表情分页
     *
     * @param reqVO 分页查询条件
     * @return 表情分页
     */
    PageResult<ImFacePackItemDO> getFacePackItemPage(ImFacePackItemPageReqVO reqVO);

    /**
     * 查询表情
     *
     * @param id 表情编号
     * @return 表情
     */
    ImFacePackItemDO getFacePackItem(Long id);

    /**
     * 新增表情
     *
     * @param reqVO 新增请求
     * @return 表情编号
     */
    Long createFacePackItem(@Valid ImFacePackItemSaveReqVO reqVO);

    /**
     * 更新表情
     *
     * @param reqVO 更新请求
     */
    void updateFacePackItem(@Valid ImFacePackItemSaveReqVO reqVO);

    /**
     * 删除表情
     *
     * @param id 表情编号
     */
    void deleteFacePackItem(Long id);

    /**
     * 批量删除表情
     *
     * @param ids 表情编号列表
     */
    void deleteFacePackItemList(List<Long> ids);

}

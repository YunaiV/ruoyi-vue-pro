package cn.iocoder.yudao.module.im.service.face;

import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.module.im.controller.admin.face.vo.useritem.ImFaceUserItemSaveReqVO;
import cn.iocoder.yudao.module.im.controller.admin.manager.face.vo.useritem.ImFaceUserItemManagerPageReqVO;
import cn.iocoder.yudao.module.im.dal.dataobject.face.ImFaceUserItemDO;
import jakarta.validation.Valid;

import java.util.List;

/**
 * IM 用户私有表情 Service 接口
 *
 * @author 芋道源码
 */
public interface ImFaceUserItemService {

    /**
     * 查询用户的个人表情列表
     *
     * @param userId 用户编号
     * @return 个人表情列表
     */
    List<ImFaceUserItemDO> getFaceUserItemList(Long userId);

    /**
     * 新增个人表情
     *
     * @param userId 用户编号
     * @param reqVO  新增请求
     * @return 个人表情编号
     */
    Long createFaceUserItem(Long userId, @Valid ImFaceUserItemSaveReqVO reqVO);

    /**
     * 删除个人表情（校验归属当前用户）
     *
     * @param userId 用户编号
     * @param id     表情编号
     */
    void deleteFaceUserItem(Long userId, Long id);

    // ==================== 管理后台 ====================

    /**
     * 查询个人表情分页（不限用户）；管理后台审计 / 删除违规图用
     *
     * @param reqVO 分页查询条件
     * @return 个人表情分页
     */
    PageResult<ImFaceUserItemDO> getFaceUserItemPage(ImFaceUserItemManagerPageReqVO reqVO);

    /**
     * 删除个人表情（管理后台用，不做归属校验）
     *
     * @param id 表情编号
     */
    void deleteFaceUserItem(Long id);

}

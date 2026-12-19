package cn.iocoder.yudao.module.product.service.comment;

import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.module.product.api.comment.dto.ProductCommentCreateReqDTO;
import cn.iocoder.yudao.module.product.controller.admin.comment.vo.ProductCommentCreateReqVO;
import cn.iocoder.yudao.module.product.controller.admin.comment.vo.ProductCommentPageReqVO;
import cn.iocoder.yudao.module.product.controller.admin.comment.vo.ProductCommentReplyReqVO;
import cn.iocoder.yudao.module.product.controller.admin.comment.vo.ProductCommentUpdateVisibleReqVO;
import cn.iocoder.yudao.module.product.controller.app.comment.vo.AppCommentPageReqVO;
import cn.iocoder.yudao.module.product.dal.dataobject.comment.ProductCommentDO;
import org.springframework.stereotype.Service;
import org.springframework.validation.annotation.Validated;

/**
 * 商品评论 Service 接口
 *
 * @author wangzhs
 */
@Service
@Validated
public interface ProductCommentService {

    /**
     * 新增虚拟评价
     * 管理后台使用，不关联会员和订单
     *
     * @param createReqVO 创建信息
     */
    void createComment(ProductCommentCreateReqVO createReqVO);

    /**
     * 新增商品评论
     * 用户 App 评价订单项时使用
     *
     * @param createReqDTO 创建信息
     * @return 评论编号
     */
    Long createComment(ProductCommentCreateReqDTO createReqDTO);

    /**
     * 更新商品评价可见性
     *
     * @param updateReqVO 更新信息
     */
    void updateCommentVisible(ProductCommentUpdateVisibleReqVO updateReqVO);

    /**
     * 回复商品评价
     *
     * @param replyReqVO 回复信息
     * @param userId     回复的管理员编号
     */
    void replyComment(ProductCommentReplyReqVO replyReqVO, Long userId);

    /**
     * 【管理员】查询商品评价
     *
     * @param id 评价编号
     * @return 商品评价
     */
    ProductCommentDO getComment(Long id);

    /**
     * 【管理员】查询商品评价分页
     *
     * @param pageReqVO 分页查询
     * @return 商品评价分页
     */
    PageResult<ProductCommentDO> getCommentPage(ProductCommentPageReqVO pageReqVO);

    /**
     * 【会员】查询商品评价分页
     *
     * @param pageReqVO 分页查询
     * @param visible   是否可见
     * @return 商品评价分页
     */
    PageResult<ProductCommentDO> getCommentPage(AppCommentPageReqVO pageReqVO, Boolean visible);

}

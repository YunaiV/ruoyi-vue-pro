package cn.iocoder.yudao.module.report.controller.admin.ajreport.share;

import cn.hutool.core.util.StrUtil;
import cn.iocoder.yudao.framework.common.pojo.CommonResult;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.common.util.object.BeanUtils;
import cn.iocoder.yudao.module.report.controller.admin.ajreport.share.vo.AjShareCreateReqVO;
import cn.iocoder.yudao.module.report.controller.admin.ajreport.share.vo.AjShareCreateRespVO;
import cn.iocoder.yudao.module.report.controller.admin.ajreport.share.vo.AjShareDelayReqVO;
import cn.iocoder.yudao.module.report.controller.admin.ajreport.share.vo.AjSharePageReqVO;
import cn.iocoder.yudao.module.report.controller.admin.ajreport.share.vo.AjShareRespVO;
import cn.iocoder.yudao.module.report.dal.dataobject.ajreport.share.AjShareDO;
import cn.iocoder.yudao.module.report.service.ajreport.share.AjShareService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.annotation.Resource;
import jakarta.validation.Valid;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

import static cn.iocoder.yudao.framework.common.pojo.CommonResult.success;
import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.convertList;

/**
 * 管理后台 - AJ 报表分享
 *
 * 迁移自 AJ-Report 的报表分享。分享码（口令）只在创建响应里出现一次，其他接口都不返回
 *
 * @author 芋道源码
 */
@Tag(name = "管理后台 - AJ 报表分享")
@RestController
@RequestMapping("/report/aj/share")
@Validated
public class AjShareController {

    @Resource
    private AjShareService shareService;

    @PostMapping("/create")
    @Operation(summary = "新增 AJ 报表分享", description = "按报表类型要求 report:aj:dashboard:share（大屏）、report:aj:document:share（Excel、Word、PDF）或 report:aj:print:share（打印模板），在 Service 里判断")
    public CommonResult<AjShareCreateRespVO> createShare(@Valid @RequestBody AjShareCreateReqVO createReqVO) {
        return success(shareService.createShare(createReqVO));
    }

    @GetMapping("/page")
    @Operation(summary = "查询 AJ 报表分享分页")
    @PreAuthorize("@ss.hasPermission('report:aj:share:query')")
    public CommonResult<PageResult<AjShareRespVO>> getSharePage(@Validated AjSharePageReqVO pageReqVO) {
        PageResult<AjShareDO> pageResult = shareService.getSharePage(pageReqVO);
        return success(new PageResult<>(convertList(pageResult.getList(), share -> BeanUtils.toBean(share, AjShareRespVO.class,
                respVO -> respVO.setPasswordEnabled(StrUtil.isNotEmpty(share.getPassword())))), pageResult.getTotal()));
    }

    @PutMapping("/delay")
    @Operation(summary = "延期 AJ 报表分享", description = "在原过期时间上顺延；不重新生成令牌种子，已打开页面持有的访问令牌继续可用")
    @PreAuthorize("@ss.hasPermission('report:aj:share:delay')")
    public CommonResult<Boolean> delayShare(@Valid @RequestBody AjShareDelayReqVO delayReqVO) {
        shareService.delayShare(delayReqVO);
        return success(true);
    }

    @DeleteMapping("/delete")
    @Operation(summary = "删除 AJ 报表分享")
    @Parameter(name = "id", description = "编号", required = true, example = "1024")
    @PreAuthorize("@ss.hasPermission('report:aj:share:delete')")
    public CommonResult<Boolean> deleteShare(@RequestParam("id") Long id) {
        shareService.deleteShare(id);
        return success(true);
    }

    @DeleteMapping("/delete-list")
    @Operation(summary = "批量删除 AJ 报表分享")
    @Parameter(name = "ids", description = "编号数组", required = true)
    @PreAuthorize("@ss.hasPermission('report:aj:share:delete')")
    public CommonResult<Boolean> deleteShareList(@RequestParam("ids") List<Long> ids) {
        shareService.deleteShareList(ids);
        return success(true);
    }

}

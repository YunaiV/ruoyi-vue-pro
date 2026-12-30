package cn.iocoder.yudao.module.tms.controller.admin.md.cert;

import cn.iocoder.yudao.framework.common.pojo.CommonResult;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.common.util.object.BeanUtils;
import cn.iocoder.yudao.module.tms.controller.admin.md.cert.vo.TmsCertExpirePageReqVO;
import cn.iocoder.yudao.module.tms.controller.admin.md.cert.vo.TmsCertExpireRespVO;
import cn.iocoder.yudao.module.tms.controller.admin.md.cert.vo.TmsCertListReqVO;
import cn.iocoder.yudao.module.tms.controller.admin.md.cert.vo.TmsCertRespVO;
import cn.iocoder.yudao.module.tms.controller.admin.md.cert.vo.TmsCertSaveReqVO;
import cn.iocoder.yudao.module.tms.dal.dataobject.md.cert.TmsCertDO;
import cn.iocoder.yudao.module.tms.service.md.cert.TmsCertService;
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

import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.List;

import static cn.iocoder.yudao.framework.common.pojo.CommonResult.success;
import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.convertList;

@Tag(name = "管理后台 - TMS 运力证照")
@RestController
@RequestMapping("/tms/cert")
@Validated
public class TmsCertController {

    @Resource
    private TmsCertService certService;

    @PostMapping("/create")
    @Operation(summary = "新增运力证照", description = "同类型证照只保留一份，续期使用更新")
    @PreAuthorize("@ss.hasPermission('tms:cert:create')")
    public CommonResult<Long> createCert(@Valid @RequestBody TmsCertSaveReqVO createReqVO) {
        return success(certService.createCert(createReqVO));
    }

    @PutMapping("/update")
    @Operation(summary = "更新运力证照")
    @PreAuthorize("@ss.hasPermission('tms:cert:update')")
    public CommonResult<Boolean> updateCert(@Valid @RequestBody TmsCertSaveReqVO updateReqVO) {
        certService.updateCert(updateReqVO);
        return success(true);
    }

    @DeleteMapping("/delete")
    @Operation(summary = "删除运力证照")
    @Parameter(name = "id", description = "编号", required = true, example = "1024")
    @PreAuthorize("@ss.hasPermission('tms:cert:delete')")
    public CommonResult<Boolean> deleteCert(@RequestParam("id") Long id) {
        certService.deleteCert(id);
        return success(true);
    }

    @GetMapping("/list")
    @Operation(summary = "查询归属对象的运力证照列表")
    @PreAuthorize("@ss.hasPermission('tms:cert:query')")
    public CommonResult<List<TmsCertRespVO>> getCertList(@Valid TmsCertListReqVO listReqVO) {
        LocalDate today = LocalDate.now();
        List<TmsCertDO> list = certService.getCertList(listReqVO.getOwnerType(), listReqVO.getOwnerId());
        return success(convertList(list, cert -> {
            TmsCertRespVO vo = BeanUtils.toBean(cert, TmsCertRespVO.class)
                    .setState(certService.getCertState(cert, today));
            if (cert.getExpireDate() != null) {
                vo.setRemainDays((int) ChronoUnit.DAYS.between(today, cert.getExpireDate()));
            }
            return vo;
        }));
    }

    @GetMapping("/expire-page")
    @Operation(summary = "查询运力证照到期预警分页")
    @PreAuthorize("@ss.hasPermission('tms:cert:query')")
    public CommonResult<PageResult<TmsCertExpireRespVO>> getCertExpirePage(@Valid TmsCertExpirePageReqVO pageReqVO) {
        return success(certService.getCertExpirePage(pageReqVO));
    }

}

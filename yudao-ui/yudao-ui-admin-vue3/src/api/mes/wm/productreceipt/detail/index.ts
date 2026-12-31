import request from '@/config/axios'

// MES 产品收货单明细 VO
export interface WmProductRecptDetailVO {
  id: number // 编号
  lineId: number // 收货单行编号
  recptId: number // 收货单编号
  itemId: number // 物料编号
  itemCode: string // 物料编码
  itemName: string // 物料名称
  specification: string // 规格型号
  unitMeasureName: string // 计量单位名称
  quantity: number // 上架数量
  batchId: number // 批次编号
  warehouseId: number // 仓库编号
  warehouseName: string // 仓库名称
  locationId: number // 库区编号
  locationName: string // 库区名称
  areaId: number // 库位编号
  areaName: string // 库位名称
  remark: string // 备注
  createTime: string // 创建时间
}

// MES 产品收货单明细 API
export const WmProductRecptDetailApi = {
  // 查询产品收货单明细详情
  getProductRecptDetail: async (id: number) => {
    return await request.get({ url: '/mes/wm/product-recpt-detail/get?id=' + id })
  },

  // 查询产品收货单明细列表（按行编号）
  getProductRecptDetailListByLineId: async (lineId: number) => {
    return await request.get({ url: '/mes/wm/product-recpt-detail/list-by-line?lineId=' + lineId })
  },

  // 新增产品收货单明细
  createProductRecptDetail: async (data: WmProductRecptDetailVO) => {
    return await request.post({ url: '/mes/wm/product-recpt-detail/create', data })
  },

  // 修改产品收货单明细
  updateProductRecptDetail: async (data: WmProductRecptDetailVO) => {
    return await request.put({ url: '/mes/wm/product-recpt-detail/update', data })
  },

  // 删除产品收货单明细
  deleteProductRecptDetail: async (id: number) => {
    return await request.delete({ url: '/mes/wm/product-recpt-detail/delete?id=' + id })
  }
}

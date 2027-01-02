import request from '@/config/axios'

// MES 产品收货单行 VO
export interface WmProductRecptLineVO {
  id: number // 编号
  recptId: number // 收货单编号
  itemId: number // 物料编号
  itemCode: string // 物料编码
  itemName: string // 物料名称
  specification: string // 规格型号
  unitMeasureName: string // 计量单位名称
  receivedQuantity: number // 收货数量
  batchId: number // 批次编号
  batchCode: string // 批次号
  remark: string // 备注
  createTime: string // 创建时间
}

// MES 产品收货单行 API
export const WmProductRecptLineApi = {
  // 查询产品收货单行分页
  getProductRecptLinePage: async (params: any) => {
    return await request.get({ url: '/mes/wm/product-recpt-line/page', params })
  },

  // 查询产品收货单行详情
  getProductRecptLine: async (id: number) => {
    return await request.get({ url: '/mes/wm/product-recpt-line/get?id=' + id })
  },

  // 新增产品收货单行
  createProductRecptLine: async (data: WmProductRecptLineVO) => {
    return await request.post({ url: '/mes/wm/product-recpt-line/create', data })
  },

  // 修改产品收货单行
  updateProductRecptLine: async (data: WmProductRecptLineVO) => {
    return await request.put({ url: '/mes/wm/product-recpt-line/update', data })
  },

  // 删除产品收货单行
  deleteProductRecptLine: async (id: number) => {
    return await request.delete({ url: '/mes/wm/product-recpt-line/delete?id=' + id })
  }
}

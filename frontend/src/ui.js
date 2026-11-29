export const statusText = { SUBMITTED: '待受理', PROCESSING: '处理中', COMPLETED: '已完成' }
export const categoryText = { WATER_ELECTRIC: '水电设施', FURNITURE: '家具设备', DOOR_WINDOW: '门窗门锁', OTHER: '其他问题' }
export const applicationText = { PENDING: '待审批', APPROVED: '已通过', REJECTED: '已拒绝', WITHDRAWN: '已撤回' }
export const residenceText = { INITIAL: '入住', MOVE: '调宿', CHECKOUT: '退宿' }
export function date(value) {
  return value ? new Date(value).toLocaleString('zh-CN', { dateStyle: 'medium', timeStyle: 'short' }) : '—'
}
export function toCsv(headers, rows) {
  const cell = value => {
    let text = String(value ?? '')
    if (/^[\s]*[=+@-]|^[\t\r\n]/.test(text)) text = `'${text}`
    return `"${text.replaceAll('"', '""')}"`
  }
  return '\uFEFF' + [headers, ...rows].map(row => row.map(cell).join(',')).join('\r\n')
}
export function downloadCsv(name, headers, rows) {
  const url = URL.createObjectURL(new Blob([toCsv(headers, rows)], { type: 'text/csv;charset=utf-8' }))
  const link = document.createElement('a')
  link.href = url
  link.download = name
  document.body.append(link)
  link.click()
  link.remove()
  setTimeout(() => URL.revokeObjectURL(url), 1000)
}
export function pageItems(items, page, size) {
  const current = Math.min(Math.max(1, page), Math.max(1, Math.ceil(items.length / size)))
  return items.slice((current - 1) * size, current * size)
}

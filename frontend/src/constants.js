// 前端常量集中定义（方案 §2.2 可维护性要求）
export const API_PREFIX = ''

export const ROLE_ADMIN = 'ADMIN'
export const ROLE_USER = 'USER'

// 题型：与 DDL 的 question.type（TINYINT）一一对应，后端 Constants.Q_TYPE_* 同名（评审项 L-a）。
export const Q_TYPE_SINGLE = 1
export const Q_TYPE_MULTI = 2
export const Q_TYPE_TEXT = 3

export const Q_TYPE_LABEL = {
  [Q_TYPE_SINGLE]: '单选',
  [Q_TYPE_MULTI]: '多选',
  [Q_TYPE_TEXT]: '填空',
}

export const isChoiceType = (type) => type === Q_TYPE_SINGLE || type === Q_TYPE_MULTI

// 选项序号：A/B/C/D 由 sort_order 排好后的下标推出来，不入库（FR-03）
export const optionLabel = (index) => String.fromCharCode(65 + index)

// 与后端 §4.6 保持一致：用户名 3~50（BR-01），密码长度 8~32（§4.6）
export const USERNAME_MIN = 3
export const USERNAME_MAX = 50
export const PASSWORD_MIN = 8
export const PASSWORD_MAX = 32

// 方案 §4.5：填空题上限 500 字（< VARCHAR(1000)），前端 maxlength 只是体验，服务端仍校验
export const TEXT_ANSWER_MAX = 500

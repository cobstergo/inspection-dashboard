import { createContext, useContext } from 'react';

/**
 * Toast 的上下文与消费 Hook。
 *
 * 与 `feedback.tsx` 分开的理由有两个：
 *   1. **Fast Refresh**：同文件既导出组件又导出 Hook 时，React 无法只热更新组件，
 *      任何改动都会整页刷新；
 *   2. **依赖方向**：页面只依赖「怎么弹提示」，不依赖「提示长什么样」——
 *      把它们分开后，改样式不会牵动所有页面的 import。
 */

/** 一条待展示的 toast */
export interface ToastItem {
  /** 唯一标识，用于定时移除 */
  id: number;
  /** 展示文案 */
  msg: string;
  /** 成功（绿点）或失败（红点） */
  ok: boolean;
}

/** 推送一条 toast；ok 传 false 时显示为错误样式 */
export type PushToast = (msg: string, ok?: boolean) => void;

/** toast 推送函数的 context；默认空实现，使组件在 Provider 之外也能安全调用 */
export const ToastContext = createContext<PushToast>(() => {});

/**
 * 获取 toast 推送函数。
 *
 * @returns 调用后在右下角弹出一条提示，2.2 秒后自动消失
 */
export const useToast = () => useContext(ToastContext);

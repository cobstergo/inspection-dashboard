import React, { createContext, useCallback, useContext, useEffect, useRef, useState } from 'react';

/* ==================== 全局浮层提示 ==================== */

/**
 * 全局浮层提示宿主（demo 的 .tooltip）。
 *
 * 在 document 上监听 mouseover / mousemove / mouseout，任何带 `data-tip` 属性的元素
 * 悬停时即在光标右下方显示该属性文本。全局只需挂载一次。
 * 使用 textContent 而非 innerHTML 写入，避免数据内容被当作标记解析。
 */
export const TooltipHost: React.FC = () => {
  const ref = useRef<HTMLDivElement>(null);

  useEffect(() => {
    const tip = ref.current;
    if (!tip) return undefined;

    const onOver = (e: MouseEvent) => {
      const target = (e.target as HTMLElement | null)?.closest?.('[data-tip]');
      if (target) {
        tip.textContent = target.getAttribute('data-tip') || '';
        tip.style.display = 'block';
      }
    };
    const onMove = (e: MouseEvent) => {
      if (tip.style.display === 'block') {
        tip.style.left = `${e.clientX + 12}px`;
        tip.style.top = `${e.clientY + 14}px`;
      }
    };
    const onOut = (e: MouseEvent) => {
      const target = (e.target as HTMLElement | null)?.closest?.('[data-tip]');
      if (target) tip.style.display = 'none';
    };

    document.addEventListener('mouseover', onOver);
    document.addEventListener('mousemove', onMove);
    document.addEventListener('mouseout', onOut);
    return () => {
      document.removeEventListener('mouseover', onOver);
      document.removeEventListener('mousemove', onMove);
      document.removeEventListener('mouseout', onOut);
    };
  }, []);

  return <div className="tooltip" ref={ref} />;
};

/* ==================== Toast ==================== */

interface ToastItem {
  /** 唯一标识，用于定时移除 */
  id: number;
  /** 展示文案 */
  msg: string;
  /** 成功（绿点）或失败（红点） */
  ok: boolean;
}

/** 推送一条 toast；ok 传 false 时显示为错误样式 */
type PushToast = (msg: string, ok?: boolean) => void;

/** toast 推送函数的 context；默认空实现，使组件在 Provider 之外也能安全调用 */
const ToastContext = createContext<PushToast>(() => {});

/**
 * 获取 toast 推送函数。
 *
 * @returns 调用后在右下角弹出一条提示，2.2 秒后自动消失
 */
export const useToast = () => useContext(ToastContext);

/**
 * Toast 容器：通过 context 向下提供推送函数，并渲染右下角的提示列表。
 *
 * 需要包裹在所有会调用 useToast 的组件外层（当前挂在 main.tsx）。
 *
 * @param children 页面内容
 */
export const ToastProvider: React.FC<{ children: React.ReactNode }> = ({ children }) => {
  const [items, setItems] = useState<ToastItem[]>([]);

  const push = useCallback<PushToast>((msg, ok = true) => {
    const id = Date.now() + Math.random();
    setItems((prev) => [...prev, { id, msg, ok }]);
    window.setTimeout(() => setItems((prev) => prev.filter((i) => i.id !== id)), 2200);
  }, []);

  return (
    <ToastContext.Provider value={push}>
      {children}
      <div className="toasts">
        {items.map((t) => (
          <div className="toast" key={t.id}>
            <span className={`tick ${t.ok ? '' : 'err'}`} />
            {t.msg}
          </div>
        ))}
      </div>
    </ToastContext.Provider>
  );
};

/* ==================== 骨架屏遮罩 ==================== */

/**
 * 全屏骨架屏遮罩（demo 的 .skeleton-overlay）。
 *
 * 仅在首次加载、尚无数据可展示时显示，避免刷新时页面出现空白闪烁。
 *
 * @param show 是否显示
 */
export const SkeletonOverlay: React.FC<{ show: boolean }> = ({ show }) => (
  <div className={`skeleton-overlay ${show ? 'show' : ''}`} />
);

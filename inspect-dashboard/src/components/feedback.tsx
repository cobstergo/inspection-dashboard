import React, { createContext, useCallback, useContext, useEffect, useRef, useState } from 'react';

/* ==================== 全局浮层提示 ==================== */

/**
 * demo 的全局 tooltip：任何带 data-tip 的元素悬停即显示。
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
  id: number;
  msg: string;
  ok: boolean;
}

type PushToast = (msg: string, ok?: boolean) => void;

const ToastContext = createContext<PushToast>(() => {});

/** 获取 toast 推送函数 */
export const useToast = () => useContext(ToastContext);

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

export const SkeletonOverlay: React.FC<{ show: boolean }> = ({ show }) => (
  <div className={`skeleton-overlay ${show ? 'show' : ''}`} />
);

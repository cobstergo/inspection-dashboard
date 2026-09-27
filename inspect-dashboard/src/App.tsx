import React, { useCallback, useEffect, useState } from 'react';
import InspectStats from './pages/InspectStats';
import OpsCompare from './pages/OpsCompare';
import ItemInfo from './pages/ItemInfo';
import RecentUpdates from './pages/RecentUpdates';
import { TooltipHost } from './components/feedback';
import { useToast } from './components/toast';
import { PRODUCT_TYPES } from './api/inspect';

/** 4 个页签，对应设计文档第 3 章与 demo 的 nav */
type ViewKey = 'stats' | 'ops' | 'items' | 'recent';

/** 左侧导航项；ico 为 demo 使用的字符图标 */
const NAV: { key: ViewKey; ico: string; label: string }[] = [
  { key: 'stats', ico: '▦', label: '巡检项统计' },
  { key: 'ops', ico: '◎', label: '运营对比分析' },
  { key: 'items', ico: '☰', label: '巡检项基本信息' },
  { key: 'recent', ico: '↻', label: '最新更新的巡检项' },
];

/** 时间范围文案，键与后端 range 参数取值一致 */
const RANGES: Record<number, string> = { 7: '近7天', 14: '近14天', 30: '近30天', 90: '本季度' };

/** 时间范围可选项，顺序即工具栏中的展示顺序 */
const RANGE_KEYS = [7, 14, 30, 90];

/** 主题偏好的 localStorage 键 */
const THEME_KEY = 'inspect-dashboard-theme';

/** 合法页签集合，用于校验 hash 深链接 */
const VIEW_KEYS: ViewKey[] = ['stats', 'ops', 'items', 'recent'];

/** 支持 #stats / #ops / #items / #recent 深链接，刷新后停留在当前页签 */
const initialView = (): ViewKey => {
  const hash = window.location.hash.replace('#', '');
  return (VIEW_KEYS as string[]).includes(hash) ? (hash as ViewKey) : 'stats';
};

/** 数字补零到两位 */
const pad = (n: number) => (n < 10 ? `0${n}` : `${n}`);

/** 当前本地时间，格式 yyyy-MM-dd HH:mm，用于侧栏「数据更新时间」 */
const nowText = () => {
  const d = new Date();
  return `${d.getFullYear()}-${pad(d.getMonth() + 1)}-${pad(d.getDate())} ${pad(d.getHours())}:${pad(d.getMinutes())}`;
};

/**
 * 应用外壳：左侧导航 + 吸顶工具栏 + 筛选栏 + 当前视图。
 *
 * 全局状态集中在此：当前页签、深浅主题、时间范围、产品类型、两个列表视图各自的
 * 搜索词、刷新计数与数据更新时间。各页面的业务数据由页面自己按需拉取，
 * 通过 props 接收这些全局筛选条件。
 */
const App: React.FC = () => {
  const [view, setView] = useState<ViewKey>(initialView);
  const [theme, setTheme] = useState<'light' | 'dark'>(() =>
    localStorage.getItem(THEME_KEY) === 'dark' ? 'dark' : 'light'
  );
  const [range, setRange] = useState(14);
  const [productType, setProductType] = useState('');
  const [itemKeyword, setItemKeyword] = useState('');
  const [recentKeyword, setRecentKeyword] = useState('');
  const [refreshKey, setRefreshKey] = useState(0);
  const [lastUpdated, setLastUpdated] = useState(nowText);
  const [sidebarOpen, setSidebarOpen] = useState(false);
  const toast = useToast();

  useEffect(() => {
    document.documentElement.setAttribute('data-theme', theme);
    localStorage.setItem(THEME_KEY, theme);
  }, [theme]);

  useEffect(() => {
    if (window.location.hash.replace('#', '') !== view) {
      window.location.hash = view;
    }
  }, [view]);

  /** 手动刷新：递增 refreshKey 触发当前视图重新拉取，同时更新时间戳并给出提示 */
  const refresh = useCallback(() => {
    setRefreshKey((k) => k + 1);
    setLastUpdated(nowText());
    toast('已刷新数据');
  }, [toast]);

  /** 清空全部筛选条件（产品类型 + 两个视图各自的搜索关键字） */
  const clearAll = useCallback(() => {
    setProductType('');
    setItemKeyword('');
    setRecentKeyword('');
    toast('已清除筛选');
  }, [toast]);

  /** 切换浏览器全屏；当前环境不支持时给出错误提示 */
  const toggleFullscreen = useCallback(() => {
    if (document.fullscreenElement) {
      document.exitFullscreen().catch(() => undefined);
    } else {
      document.documentElement.requestFullscreen().catch(() => toast('当前环境不支持全屏', false));
    }
  }, [toast]);

  const activeKeyword = view === 'items' ? itemKeyword : view === 'recent' ? recentKeyword : '';

  /** 仅挂载当前视图，行为与 demo 的 .view.active 一致（切换带淡入动画） */
  const renderView = () => {
    switch (view) {
      case 'ops':
        return <OpsCompare refreshKey={refreshKey} />;
      case 'items':
        return (
          <ItemInfo
            productType={productType}
            onProductTypeChange={setProductType}
            keyword={itemKeyword}
            onKeywordChange={setItemKeyword}
            refreshKey={refreshKey}
          />
        );
      case 'recent':
        return (
          <RecentUpdates
            range={range}
            keyword={recentKeyword}
            onKeywordChange={setRecentKeyword}
            refreshKey={refreshKey}
          />
        );
      case 'stats':
      default:
        return (
          <InspectStats
            range={range}
            productType={productType}
            refreshKey={refreshKey}
            onDrill={setProductType}
          />
        );
    }
  };

  return (
    <>
      <div className={`app ${sidebarOpen ? 'sidebar-open' : ''}`}>
        <aside className="sidebar">
          <div className="brand">
            <div className="logo">巡</div>
            <div className="brand-txt">
              <b>巡检运营看板</b>
              <span>Inspection Ops Console</span>
            </div>
          </div>
          <nav className="nav">
            {NAV.map((n) => (
              <button
                key={n.key}
                className={`nav-item ${view === n.key ? 'active' : ''}`}
                onClick={() => {
                  setView(n.key);
                  setSidebarOpen(false);
                }}
              >
                <span className="ico">{n.ico}</span>
                {n.label}
              </button>
            ))}
          </nav>
          <div className="side-foot">
            <div className="side-card">
              <div className="side-card-title">数据更新时间</div>
              <div>{lastUpdated}</div>
            </div>
          </div>
        </aside>

        <div className="main">
          <header className="topbar">
            <div style={{ display: 'flex', alignItems: 'center', gap: 10 }}>
              <button
                className="icon-btn only-mobile"
                onClick={() => setSidebarOpen((o) => !o)}
                aria-label="打开菜单"
              >
                ☰
              </button>
              <div className="crumb">
                运营看板 <span>/</span> <b>{NAV.find((n) => n.key === view)?.label}</b>
              </div>
            </div>
            <div className="tb-right">
              <div className="seg" role="group" aria-label="时间范围">
                {RANGE_KEYS.map((r) => (
                  <button
                    key={r}
                    className={range === r ? 'active' : ''}
                    onClick={() => setRange(r)}
                  >
                    {RANGES[r]}
                  </button>
                ))}
              </div>
              <select
                className="sel"
                value={productType}
                onChange={(e) => setProductType(e.target.value)}
                aria-label="产品类型筛选"
              >
                <option value="">全部产品类型</option>
                {PRODUCT_TYPES.map((p) => (
                  <option key={p} value={p}>
                    {p}
                  </option>
                ))}
              </select>
              <button className="btn" onClick={refresh}>
                刷新
              </button>
              <button className="icon-btn" onClick={toggleFullscreen} aria-label="全屏">
                ⛶
              </button>
              <button
                className="icon-btn"
                onClick={() => setTheme((t) => (t === 'dark' ? 'light' : 'dark'))}
                aria-label="切换深浅主题"
              >
                {theme === 'dark' ? '☀' : '☾'}
              </button>
            </div>
          </header>

          <main className="content">
            <div className="filterbar">
              <span className="fchip mut">时间范围 · {RANGES[range]}</span>
              {productType && (
                <span className="fchip">
                  产品类型 · {productType}
                  <button onClick={() => setProductType('')} aria-label="清除产品类型">
                    ×
                  </button>
                </span>
              )}
              {activeKeyword && (
                <span className="fchip">
                  搜索 · {activeKeyword}
                  <button
                    onClick={() => (view === 'items' ? setItemKeyword('') : setRecentKeyword(''))}
                    aria-label="清除搜索"
                  >
                    ×
                  </button>
                </span>
              )}
              <button className="clear-all" onClick={clearAll}>
                清除筛选
              </button>
            </div>

            <section className="view active">{renderView()}</section>
          </main>
        </div>
      </div>

      <TooltipHost />
    </>
  );
};

export default App;

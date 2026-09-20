import React, { useRef, useEffect } from 'react';
import * as echarts from 'echarts';
import { Spin } from 'antd';

export interface EChartProps {
  option: echarts.EChartsOption;
  height?: number | string;
  loading?: boolean;
  style?: React.CSSProperties;
}

/**
 * ECharts 轻量封装。
 *
 * 相比旧实现修了三处问题：
 * 1. 用 ResizeObserver 监听容器尺寸（窗口 resize 覆盖不到侧栏折叠、页签切换等场景）；
 * 2. 卸载时 dispose 后把实例引用置空，否则 StrictMode 二次挂载会对已销毁实例 setOption；
 * 3. 初始化时机跟随 loading，保证 loading 分支换掉的根节点重新挂载后能拿到 ref。
 */
const EChart: React.FC<EChartProps> = ({ option, height = 300, loading, style }) => {
  const containerRef = useRef<HTMLDivElement>(null);
  const instanceRef = useRef<echarts.ECharts | undefined>(undefined);

  useEffect(() => {
    if (loading || !containerRef.current) return;
    if (!instanceRef.current) {
      instanceRef.current = echarts.init(containerRef.current);
    }
    instanceRef.current.setOption(option, true);
  }, [option, loading]);

  useEffect(() => {
    if (loading || !containerRef.current) return undefined;
    const observer = new ResizeObserver(() => instanceRef.current?.resize());
    observer.observe(containerRef.current);
    return () => observer.disconnect();
  }, [loading]);

  useEffect(() => () => {
    instanceRef.current?.dispose();
    instanceRef.current = undefined;
  }, []);

  if (loading) {
    return (
      <div style={{ height, display: 'flex', alignItems: 'center', justifyContent: 'center' }}>
        <Spin />
      </div>
    );
  }

  return <div ref={containerRef} style={{ height, width: '100%', ...style }} />;
};

export default EChart;
